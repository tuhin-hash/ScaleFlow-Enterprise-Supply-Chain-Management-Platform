package com.scaleflow.shipment.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.shipment.client.InventoryClient;
import com.scaleflow.shipment.client.OrderClient;
import com.scaleflow.shipment.client.OrderClient.OrderSummary;
import com.scaleflow.shipment.client.SupplierClient;
import com.scaleflow.shipment.client.SupplierClient.PurchaseOrderLine;
import com.scaleflow.shipment.client.SupplierClient.PurchaseOrderSummary;
import com.scaleflow.shipment.client.SupplierClient.ReceiveLine;
import com.scaleflow.shipment.domain.*;
import com.scaleflow.shipment.dto.ShipmentDtos.*;
import com.scaleflow.shipment.exception.ForbiddenShipmentAccessException;
import com.scaleflow.shipment.exception.InvalidShipmentStateException;
import com.scaleflow.shipment.repository.ShipmentRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final ShipmentTxHelper txHelper;
    private final OrderClient orderClient;
    private final SupplierClient supplierClient;
    private final InventoryClient inventoryClient;
    private final EventPublisher eventPublisher;

    public ShipmentService(
            ShipmentRepository shipmentRepository,
            ShipmentTxHelper txHelper,
            OrderClient orderClient,
            SupplierClient supplierClient,
            InventoryClient inventoryClient,
            EventPublisher eventPublisher
    ) {
        this.shipmentRepository = shipmentRepository;
        this.txHelper = txHelper;
        this.orderClient = orderClient;
        this.supplierClient = supplierClient;
        this.inventoryClient = inventoryClient;
        this.eventPublisher = eventPublisher;
    }

    public ShipmentResponse createShipment(CreateShipmentRequest req, String bearerToken) {
        String tracking = req.trackingNumber().trim().toUpperCase();
        if (shipmentRepository.existsByTrackingNumberIgnoreCase(tracking)) {
            throw new DuplicateResourceException("Tracking number already exists: " + tracking);
        }

        UUID customerId = null;
        if (req.shipmentType() == ShipmentType.CUSTOMER_ORDER) {
            if (req.orderId() == null) {
                throw new InvalidShipmentStateException("orderId is required for CUSTOMER_ORDER shipment");
            }
            OrderSummary order = orderClient.getOrder(req.orderId(), bearerToken);
            if (!"CONFIRMED".equalsIgnoreCase(order.status())) {
                throw new InvalidShipmentStateException("Order must be CONFIRMED to create shipment; current=" + order.status());
            }
            customerId = order.userId();
        } else {
            if (req.purchaseOrderId() == null) {
                throw new InvalidShipmentStateException("purchaseOrderId is required for SUPPLIER_INBOUND shipment");
            }
            PurchaseOrderSummary po = supplierClient.getPurchaseOrder(req.purchaseOrderId(), bearerToken);
            if (!"ACKNOWLEDGED".equalsIgnoreCase(po.status()) && !"PARTIALLY_RECEIVED".equalsIgnoreCase(po.status())) {
                throw new InvalidShipmentStateException("Purchase order must be ACKNOWLEDGED or PARTIALLY_RECEIVED; current=" + po.status());
            }
        }

        UUID id = UUID.randomUUID();
        String shipmentNumber = "SHP-" + id.toString().substring(0, 8).toUpperCase();
        Shipment shipment = new Shipment(
                id, shipmentNumber, req.orderId(), customerId, req.purchaseOrderId(),
                req.shipmentType(), req.originAddress().trim(), req.destinationAddress().trim(),
                req.carrierName().trim(), tracking, req.estimatedDeliveryDate()
        );

        Shipment saved = txHelper.createShipment(shipment, req.originAddress().trim());
        eventPublisher.publish("shipment.created", DomainEvent.of("shipment.created", MDC.get("correlationId"), Map.of(
                "shipmentId", saved.getId().toString(),
                "shipmentType", saved.getShipmentType().name()
        )));
        return txHelper.toResponse(saved);
    }

    @Transactional
    public ShipmentResponse updateCarrierTracking(UUID id, UpdateCarrierTrackingRequest req) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + id));
        String tracking = req.trackingNumber().trim().toUpperCase();
        if (!shipment.getTrackingNumber().equalsIgnoreCase(tracking)
                && shipmentRepository.existsByTrackingNumberIgnoreCase(tracking)) {
            throw new DuplicateResourceException("Tracking number already exists: " + tracking);
        }
        shipment.updateCarrierTracking(req.carrierName().trim(), tracking, req.estimatedDeliveryDate());
        shipmentRepository.saveAndFlush(shipment);
        return txHelper.toResponse(shipment);
    }

    public ShipmentResponse advanceStatus(UUID id, AdvanceStatusRequest req) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + id));
        if (!shipment.getStatus().canTransitionTo(req.newStatus())) {
            throw new InvalidShipmentStateException("Invalid shipment transition from " + shipment.getStatus() + " to " + req.newStatus());
        }
        if (shipment.getShipmentType() == ShipmentType.SUPPLIER_INBOUND && req.newStatus() == ShipmentStatus.DELIVERED) {
            throw new InvalidShipmentStateException("Inbound supplier shipments must be delivered via /inbound-deliveries");
        }
        Shipment updated = txHelper.transitionStatus(id, req.newStatus(), req.location(), req.description().trim());
        eventPublisher.publish("shipment.status-changed", DomainEvent.of("shipment." + req.newStatus().name().toLowerCase(), MDC.get("correlationId"), Map.of(
                "shipmentId", id.toString(),
                "status", req.newStatus().name()
        )));
        return txHelper.toResponse(updated);
    }

    public InboundReceiptResponse confirmInboundDelivery(
            UUID shipmentId,
            String idempotencyKey,
            InboundDeliveryRequest req,
            String bearerToken
    ) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));

        if (shipment.getShipmentType() != ShipmentType.SUPPLIER_INBOUND || shipment.getPurchaseOrderId() == null) {
            throw new InvalidShipmentStateException("Inbound delivery confirmation is only valid for SUPPLIER_INBOUND shipments");
        }

        // Idempotent replay if already completed
        String normalizedKey = idempotencyKey.trim();
        var existingOpt = txHelper.findReceipt(shipmentId, normalizedKey);
        if (existingOpt.isPresent() && existingOpt.get().getStatus() == ReceiptStatus.COMPLETED) {
            ShipmentReceiptRecord completed = existingOpt.get();
            return new InboundReceiptResponse(
                    completed.getId(), shipment.getId(), completed.getPurchaseOrderId(),
                    completed.getWarehouseId(), completed.getStatus(), null, txHelper.toResponse(shipment)
            );
        }

        if (shipment.getStatus() != ShipmentStatus.IN_TRANSIT && shipment.getStatus() != ShipmentStatus.OUT_FOR_DELIVERY) {
            throw new InvalidShipmentStateException("Shipment must be IN_TRANSIT or OUT_FOR_DELIVERY before inbound receipt; current=" + shipment.getStatus());
        }

        // 1. Validate PO and remaining quantities via Supplier Service
        PurchaseOrderSummary po = supplierClient.getPurchaseOrder(shipment.getPurchaseOrderId(), bearerToken);
        if (!"ACKNOWLEDGED".equalsIgnoreCase(po.status()) && !"PARTIALLY_RECEIVED".equalsIgnoreCase(po.status())) {
            throw new InvalidShipmentStateException("Purchase order is not receivable in status " + po.status());
        }
        Map<UUID, PurchaseOrderLine> poLines = po.items().stream()
                .collect(Collectors.toMap(PurchaseOrderLine::id, l -> l));

        for (InboundDeliveryItem item : req.items()) {
            PurchaseOrderLine line = poLines.get(item.purchaseOrderItemId());
            if (line == null) {
                throw new ResourceNotFoundException("PO item not found: " + item.purchaseOrderItemId());
            }
            int remaining = line.quantityOrdered() - line.quantityReceived();
            if (item.quantityReceived() > remaining) {
                throw new InvalidShipmentStateException("Received quantity " + item.quantityReceived() + " exceeds remaining PO quantity " + remaining);
            }
        }

        String summary = req.items().stream()
                .map(i -> i.productId() + ":" + i.quantityReceived())
                .collect(Collectors.joining(","));

        ShipmentReceiptRecord receipt = txHelper.createOrResetReceipt(
                shipmentId, shipment.getPurchaseOrderId(), req.warehouseId(), normalizedKey, summary
        );

        // 2. Adjust inventory via Inventory Service REST API (never touch inventory DB directly)
        try {
            for (InboundDeliveryItem item : req.items()) {
                inventoryClient.adjustStock(item.productId(), req.warehouseId(), item.quantityReceived(), bearerToken);
            }
        } catch (RuntimeException ex) {
            txHelper.markReceiptFailed(receipt.getId(), ex.getMessage());
            throw ex;
        }

        // 3. Record received quantities in Supplier Service
        try {
            List<ReceiveLine> receiveLines = req.items().stream()
                    .map(i -> new ReceiveLine(i.purchaseOrderItemId(), i.quantityReceived()))
                    .toList();
            supplierClient.receiveItems(shipment.getPurchaseOrderId(), receiveLines, req.notes(), bearerToken);
        } catch (RuntimeException ex) {
            txHelper.markReceiptFailed(receipt.getId(), "Inventory updated but PO update failed: " + ex.getMessage());
            throw ex;
        }

        // 4. Mark receipt COMPLETED and shipment DELIVERED
        InboundReceiptResponse response = txHelper.completeInboundReceipt(receipt.getId(), shipmentId, req.location(), req.notes());
        eventPublisher.publish("shipment.inbound-delivered", DomainEvent.of("shipment.inbound-delivered", MDC.get("correlationId"), Map.of(
                "shipmentId", shipmentId.toString(),
                "purchaseOrderId", shipment.getPurchaseOrderId().toString()
        )));
        return response;
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getById(UUID id, UUID requesterId, boolean isCustomerOnly) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + id));
        enforceCustomerAccess(shipment, requesterId, isCustomerOnly);
        return txHelper.toResponse(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getByTrackingNumber(String trackingNumber, UUID requesterId, boolean isCustomerOnly) {
        Shipment shipment = shipmentRepository.findByTrackingNumberIgnoreCase(trackingNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found for tracking: " + trackingNumber));
        enforceCustomerAccess(shipment, requesterId, isCustomerOnly);
        return txHelper.toResponse(shipment);
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getByOrderId(UUID orderId, UUID requesterId, boolean isCustomerOnly) {
        List<Shipment> list = shipmentRepository.findAllByOrderId(orderId);
        if (isCustomerOnly) {
            for (Shipment s : list) {
                enforceCustomerAccess(s, requesterId, true);
            }
        }
        return list.stream().map(txHelper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ShipmentResponse> getByPurchaseOrderId(UUID purchaseOrderId) {
        return shipmentRepository.findAllByPurchaseOrderId(purchaseOrderId).stream()
                .map(txHelper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentResponse> list(
            ShipmentStatus status,
            ShipmentType type,
            UUID requesterId,
            boolean isCustomerOnly,
            Pageable pageable
    ) {
        Specification<Shipment> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (isCustomerOnly) {
                predicates.add(cb.equal(root.get("customerId"), requesterId));
                predicates.add(cb.equal(root.get("shipmentType"), ShipmentType.CUSTOMER_ORDER));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("shipmentType"), type));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<ShipmentResponse> page = shipmentRepository.findAll(spec, pageable).map(txHelper::toResponse);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private void enforceCustomerAccess(Shipment shipment, UUID requesterId, boolean isCustomerOnly) {
        if (isCustomerOnly && (shipment.getShipmentType() != ShipmentType.CUSTOMER_ORDER
                || !requesterId.equals(shipment.getCustomerId()))) {
            throw new ForbiddenShipmentAccessException("You do not have permission to view this shipment");
        }
    }
}
