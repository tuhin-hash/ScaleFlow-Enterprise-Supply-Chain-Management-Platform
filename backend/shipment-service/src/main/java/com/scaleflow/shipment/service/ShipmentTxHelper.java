package com.scaleflow.shipment.service;

import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.shipment.domain.*;
import com.scaleflow.shipment.dto.ShipmentDtos.InboundReceiptResponse;
import com.scaleflow.shipment.dto.ShipmentDtos.ShipmentResponse;
import com.scaleflow.shipment.dto.ShipmentDtos.TrackingEventResponse;
import com.scaleflow.shipment.repository.ShipmentReceiptRecordRepository;
import com.scaleflow.shipment.repository.ShipmentRepository;
import com.scaleflow.shipment.repository.ShipmentTrackingEventRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class ShipmentTxHelper {

    private final ShipmentRepository shipmentRepository;
    private final ShipmentTrackingEventRepository trackingRepository;
    private final ShipmentReceiptRecordRepository receiptRepository;

    public ShipmentTxHelper(
            ShipmentRepository shipmentRepository,
            ShipmentTrackingEventRepository trackingRepository,
            ShipmentReceiptRecordRepository receiptRepository
    ) {
        this.shipmentRepository = shipmentRepository;
        this.trackingRepository = trackingRepository;
        this.receiptRepository = receiptRepository;
    }

    @Transactional
    public Shipment createShipment(Shipment shipment, String initialLocation) {
        Shipment saved = shipmentRepository.saveAndFlush(shipment);
        trackingRepository.save(new ShipmentTrackingEvent(
                saved.getId(), null, ShipmentStatus.CREATED, initialLocation, "Shipment created"
        ));
        return saved;
    }

    @Transactional
    public Shipment transitionStatus(UUID shipmentId, ShipmentStatus next, String location, String description) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));
        ShipmentStatus prev = shipment.getStatus();
        shipment.transitionTo(next);
        Shipment saved = shipmentRepository.saveAndFlush(shipment);
        trackingRepository.save(new ShipmentTrackingEvent(shipmentId, prev, next, location, description));
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<ShipmentReceiptRecord> findReceipt(UUID shipmentId, String idempotencyKey) {
        return receiptRepository.findByShipmentIdAndIdempotencyKey(shipmentId, idempotencyKey);
    }

    @Transactional
    public ShipmentReceiptRecord createOrResetReceipt(
            UUID shipmentId, UUID poId, UUID warehouseId, String idempotencyKey, String summary
    ) {
        Optional<ShipmentReceiptRecord> existing = receiptRepository.findByShipmentIdAndIdempotencyKey(shipmentId, idempotencyKey);
        if (existing.isPresent()) {
            ShipmentReceiptRecord rec = existing.get();
            rec.resetForRetry();
            return receiptRepository.saveAndFlush(rec);
        }
        ShipmentReceiptRecord rec = new ShipmentReceiptRecord(
                UUID.randomUUID(), shipmentId, poId, warehouseId, idempotencyKey, summary
        );
        return receiptRepository.saveAndFlush(rec);
    }

    @Transactional
    public ShipmentReceiptRecord markReceiptFailed(UUID receiptId, String reason) {
        ShipmentReceiptRecord rec = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt record not found: " + receiptId));
        rec.markFailed(reason);
        return receiptRepository.saveAndFlush(rec);
    }

    @Transactional
    public InboundReceiptResponse completeInboundReceipt(
            UUID receiptId, UUID shipmentId, String location, String notes
    ) {
        ShipmentReceiptRecord rec = receiptRepository.findById(receiptId)
                .orElseThrow(() -> new ResourceNotFoundException("Receipt record not found: " + receiptId));
        rec.markCompleted();
        receiptRepository.saveAndFlush(rec);

        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));
        if (shipment.getStatus() != ShipmentStatus.DELIVERED) {
            ShipmentStatus prev = shipment.getStatus();
            shipment.transitionTo(ShipmentStatus.DELIVERED);
            shipment = shipmentRepository.saveAndFlush(shipment);
            trackingRepository.save(new ShipmentTrackingEvent(
                    shipmentId, prev, ShipmentStatus.DELIVERED, location,
                    notes != null ? notes : "Inbound delivery confirmed and inventory updated"
            ));
        }

        return new InboundReceiptResponse(
                rec.getId(), shipment.getId(), rec.getPurchaseOrderId(), rec.getWarehouseId(),
                rec.getStatus(), null, toResponse(shipment)
        );
    }

    @Transactional(readOnly = true)
    public ShipmentResponse toResponse(Shipment s) {
        List<TrackingEventResponse> events = trackingRepository.findAllByShipmentIdOrderByEventTimestampAsc(s.getId())
                .stream()
                .map(e -> new TrackingEventResponse(
                        e.getId(), e.getPreviousStatus(), e.getNewStatus(), e.getLocation(),
                        e.getDescription(), e.getEventTimestamp()
                ))
                .toList();

        return new ShipmentResponse(
                s.getId(), s.getShipmentNumber(), s.getOrderId(), s.getCustomerId(),
                s.getPurchaseOrderId(), s.getShipmentType(), s.getOriginAddress(),
                s.getDestinationAddress(), s.getCarrierName(), s.getTrackingNumber(),
                s.getStatus(), s.getEstimatedDeliveryDate(), s.getActualDeliveryDate(),
                s.getCreatedAt(), s.getUpdatedAt(), events
        );
    }
}
