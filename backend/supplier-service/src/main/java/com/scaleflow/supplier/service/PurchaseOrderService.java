package com.scaleflow.supplier.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.outbox.OutboxService;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.supplier.domain.*;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.exception.InvalidPurchaseOrderStateException;
import com.scaleflow.supplier.repository.PurchaseOrderRepository;
import com.scaleflow.supplier.repository.PurchaseOrderStatusHistoryRepository;
import com.scaleflow.supplier.repository.SupplierProductRepository;
import com.scaleflow.supplier.repository.SupplierRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PurchaseOrderService {

    private final PurchaseOrderRepository poRepository;
    private final PurchaseOrderStatusHistoryRepository historyRepository;
    private final SupplierRepository supplierRepository;
    private final SupplierProductRepository supplierProductRepository;
    private final OutboxService outboxService;

    public PurchaseOrderService(
            PurchaseOrderRepository poRepository,
            PurchaseOrderStatusHistoryRepository historyRepository,
            SupplierRepository supplierRepository,
            SupplierProductRepository supplierProductRepository,
            OutboxService outboxService
    ) {
        this.poRepository = poRepository;
        this.historyRepository = historyRepository;
        this.supplierRepository = supplierRepository;
        this.supplierProductRepository = supplierProductRepository;
        this.outboxService = outboxService;
    }

    @Transactional
    public PurchaseOrderResponse create(CreatePurchaseOrderRequest req) {
        Supplier supplier = supplierRepository.findById(req.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + req.supplierId()));
        if (supplier.getStatus() != SupplierStatus.ACTIVE) {
            throw new InvalidPurchaseOrderStateException("Cannot create purchase order for non-ACTIVE supplier");
        }

        UUID poId = UUID.randomUUID();
        String poNumber = "PO-" + poId.toString().substring(0, 8).toUpperCase();
        String currency = (req.currency() != null && !req.currency().isBlank()) ? req.currency().trim().toUpperCase() : "USD";
        PurchaseOrder po = new PurchaseOrder(poId, poNumber, req.supplierId(), LocalDate.now(), req.expectedDeliveryDate(), currency, req.notes());

        if (req.items() != null) {
            for (PurchaseOrderItemInput input : req.items()) {
                po.addItem(buildItem(supplier.getId(), input));
            }
        }

        poRepository.saveAndFlush(po);
        historyRepository.save(new PurchaseOrderStatusHistory(po.getId(), null, PurchaseOrderStatus.DRAFT, "Purchase order created"));
        return toResponse(po);
    }

    @Transactional
    public PurchaseOrderResponse addItem(UUID poId, PurchaseOrderItemInput input) {
        PurchaseOrder po = getEntity(poId);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidPurchaseOrderStateException("Items can only be added while purchase order is in DRAFT");
        }
        po.addItem(buildItem(po.getSupplierId(), input));
        poRepository.saveAndFlush(po);
        return toResponse(po);
    }

    @Transactional
    public PurchaseOrderResponse updateDraftItemQuantity(UUID poId, UUID itemId, int quantityOrdered) {
        PurchaseOrder po = getEntity(poId);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidPurchaseOrderStateException("Items can only be updated while purchase order is in DRAFT");
        }
        PurchaseOrderItem item = po.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order item not found: " + itemId));
        item.updateQuantityOrdered(quantityOrdered);
        po.recalculateTotals();
        poRepository.saveAndFlush(po);
        return toResponse(po);
    }

    @Transactional
    public PurchaseOrderResponse submit(UUID poId) {
        PurchaseOrder po = getEntity(poId);
        if (po.getItems().isEmpty()) {
            throw new InvalidPurchaseOrderStateException("Cannot submit a purchase order with no items");
        }
        return transition(po, PurchaseOrderStatus.SUBMITTED, "Submitted to supplier");
    }

    @Transactional
    public PurchaseOrderResponse acknowledge(UUID poId, String reason) {
        PurchaseOrder po = getEntity(poId);
        return transition(po, PurchaseOrderStatus.ACKNOWLEDGED, reason != null ? reason : "Acknowledged by supplier");
    }

    @Transactional
    public PurchaseOrderResponse receiveItems(UUID poId, ReceiveItemsRequest req) {
        PurchaseOrder po = getEntity(poId);
        if (po.getStatus() != PurchaseOrderStatus.ACKNOWLEDGED && po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new InvalidPurchaseOrderStateException("Cannot receive items when PO is in status " + po.getStatus());
        }

        for (ReceivedItemQuantity rec : req.items()) {
            PurchaseOrderItem item = po.getItems().stream()
                    .filter(i -> i.getId().equals(rec.purchaseOrderItemId()))
                    .findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Purchase order item not found: " + rec.purchaseOrderItemId()));
            if (rec.quantityReceived() > item.getRemainingQuantity()) {
                throw new InvalidPurchaseOrderStateException(
                        "Received quantity " + rec.quantityReceived() + " exceeds remaining quantity " + item.getRemainingQuantity()
                );
            }
            item.recordReceipt(rec.quantityReceived());
        }

        boolean allReceived = po.getItems().stream().allMatch(i -> i.getRemainingQuantity() == 0);
        PurchaseOrderStatus next = allReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED;
        String note = req.notes() != null ? req.notes() : (allReceived ? "All items received" : "Partial delivery received");
        return transition(po, next, note);
    }

    @Transactional
    public PurchaseOrderResponse cancel(UUID poId, String reason) {
        PurchaseOrder po = getEntity(poId);
        return transition(po, PurchaseOrderStatus.CANCELLED, reason != null ? reason : "Cancelled");
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getById(UUID poId) {
        return toResponse(getEntity(poId));
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> list(UUID supplierId, PurchaseOrderStatus status, Pageable pageable) {
        Specification<PurchaseOrder> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<PurchaseOrderResponse> page = poRepository.findAll(spec, pageable).map(this::toResponse);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private PurchaseOrderResponse transition(PurchaseOrder po, PurchaseOrderStatus next, String reason) {
        PurchaseOrderStatus prev = po.getStatus();
        if (!prev.canTransitionTo(next)) {
            throw new InvalidPurchaseOrderStateException("Invalid purchase order transition from " + prev + " to " + next);
        }
        po.transitionTo(next);
        poRepository.saveAndFlush(po);
        historyRepository.save(new PurchaseOrderStatusHistory(po.getId(), prev, next, reason));

        outboxService.enqueue(
                ScaleFlowTopics.SUPPLIER_EVENTS,
                DomainEvent.of(
                        "purchase-order." + next.name().toLowerCase(),
                        "PURCHASE_ORDER",
                        po.getId().toString(),
                        MDC.get("correlationId"),
                        null,
                        "supplier-service",
                        Map.of(
                                "purchaseOrderId", po.getId().toString(),
                                "poNumber", po.getPurchaseOrderNumber(),
                                "supplierId", po.getSupplierId().toString(),
                                "status", next.name()
                        )
                )
        );
        return toResponse(po);
    }

    private PurchaseOrderItem buildItem(UUID supplierId, PurchaseOrderItemInput input) {
        SupplierProduct sp = supplierProductRepository.findById(input.supplierProductId())
                .filter(item -> item.getSupplierId().equals(supplierId))
                .orElseThrow(() -> new ResourceNotFoundException("Supplier product not found for supplier: " + input.supplierProductId()));
        if (input.quantityOrdered() < sp.getMinimumOrderQuantity()) {
            throw new InvalidPurchaseOrderStateException(
                    "Quantity ordered " + input.quantityOrdered() + " is below MOQ " + sp.getMinimumOrderQuantity()
            );
        }
        BigDecimal unitCost = sp.getUnitCost().setScale(2, RoundingMode.HALF_UP);
        BigDecimal lineTotal = unitCost.multiply(BigDecimal.valueOf(input.quantityOrdered())).setScale(2, RoundingMode.HALF_UP);
        return new PurchaseOrderItem(
                UUID.randomUUID(),
                sp.getProductId(),
                sp.getId(),
                input.productNameSnapshot().trim(),
                sp.getSupplierSku(),
                unitCost,
                input.quantityOrdered(),
                lineTotal
        );
    }

    private PurchaseOrder getEntity(UUID poId) {
        return poRepository.findById(poId)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order not found: " + poId));
    }

    private PurchaseOrderResponse toResponse(PurchaseOrder po) {
        List<PurchaseOrderItemResponse> itemDtos = po.getItems().stream()
                .map(i -> new PurchaseOrderItemResponse(
                        i.getId(), i.getProductId(), i.getSupplierProductId(), i.getProductNameSnapshot(),
                        i.getSupplierSkuSnapshot(), i.getUnitCostSnapshot(), i.getQuantityOrdered(),
                        i.getQuantityReceived(), i.getLineTotal()
                ))
                .toList();
        List<PurchaseOrderHistoryResponse> historyDtos = historyRepository
                .findAllByPurchaseOrderIdOrderByCreatedAtAsc(po.getId()).stream()
                .map(h -> new PurchaseOrderHistoryResponse(h.getId(), h.getPreviousStatus(), h.getNewStatus(), h.getReason(), h.getCreatedAt()))
                .toList();

        return new PurchaseOrderResponse(
                po.getId(), po.getPurchaseOrderNumber(), po.getSupplierId(), po.getStatus(),
                po.getOrderDate(), po.getExpectedDeliveryDate(), po.getSubtotal(), po.getTotalAmount(),
                po.getCurrency(), po.getNotes(), po.getCreatedAt(), po.getUpdatedAt(), itemDtos, historyDtos
        );
    }
}
