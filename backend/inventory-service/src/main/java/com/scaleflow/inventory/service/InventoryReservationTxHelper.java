package com.scaleflow.inventory.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.common.outbox.OutboxService;
import com.scaleflow.inventory.domain.InventoryItem;
import com.scaleflow.inventory.domain.ReservationStatus;
import com.scaleflow.inventory.domain.StockReservation;
import com.scaleflow.inventory.dto.InventoryDtos.ReservationResponse;
import com.scaleflow.inventory.dto.InventoryDtos.ReserveStockRequest;
import com.scaleflow.inventory.exception.InsufficientStockException;
import com.scaleflow.inventory.exception.InvalidStateTransitionException;
import com.scaleflow.inventory.repository.InventoryItemRepository;
import com.scaleflow.inventory.repository.StockReservationRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

/**
 * Executes single optimistic-lock reservation/release attempts in isolated transactions
 * so retries on ObjectOptimisticLockingFailureException read a fresh database state.
 */
@Component
public class InventoryReservationTxHelper {

    private final InventoryItemRepository inventoryRepository;
    private final StockReservationRepository reservationRepository;
    private final OutboxService outboxService;

    public InventoryReservationTxHelper(
            InventoryItemRepository inventoryRepository,
            StockReservationRepository reservationRepository,
            OutboxService outboxService
    ) {
        this.inventoryRepository = inventoryRepository;
        this.reservationRepository = reservationRepository;
        this.outboxService = outboxService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReservationResponse reserveOnce(ReserveStockRequest request) {
        InventoryItem item = inventoryRepository
                .findByProductIdAndWarehouseId(request.productId(), request.warehouseId())
                .orElseThrow(() -> new ResourceNotFoundException("Inventory record not found for product and warehouse"));

        if (item.getAvailableQty() < request.quantity()) {
            throw new InsufficientStockException(
                    "Insufficient stock: available=" + item.getAvailableQty() + ", requested=" + request.quantity()
            );
        }

        item.reserve(request.quantity());
        inventoryRepository.saveAndFlush(item);

        int ttlMinutes = request.ttlMinutes() != null ? request.ttlMinutes() : 15;
        StockReservation reservation = new StockReservation(
                UUID.randomUUID(),
                request.orderId(),
                request.productId(),
                request.warehouseId(),
                request.quantity(),
                Instant.now().plus(ttlMinutes, ChronoUnit.MINUTES)
        );
        reservationRepository.save(reservation);

        if (item.getAvailableQty() <= item.getReorderThreshold()) {
            outboxService.enqueue(
                    ScaleFlowTopics.INVENTORY_EVENTS,
                    DomainEvent.of(
                            "inventory.low-stock",
                            "INVENTORY",
                            item.getProductId().toString(),
                            MDC.get("correlationId"),
                            request.orderId() != null ? request.orderId().toString() : null,
                            "inventory-service",
                            Map.of(
                                    "productId", item.getProductId().toString(),
                                    "warehouseId", item.getWarehouseId().toString(),
                                    "availableQty", item.getAvailableQty(),
                                    "reorderThreshold", item.getReorderThreshold()
                            )
                    )
            );
        }

        return toResponse(reservation);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ReservationResponse releaseOnce(UUID reservationId) {
        StockReservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock reservation not found: " + reservationId));

        if (reservation.getStatus() == ReservationStatus.RELEASED) {
            return toResponse(reservation);
        }
        if (reservation.getStatus() == ReservationStatus.COMMITTED) {
            throw new InvalidStateTransitionException("Cannot release a committed reservation");
        }

        InventoryItem item = inventoryRepository
                .findByProductIdAndWarehouseId(reservation.getProductId(), reservation.getWarehouseId())
                .orElseThrow(() -> new ResourceNotFoundException("Inventory record not found for reservation"));

        item.release(reservation.getQuantity());
        inventoryRepository.saveAndFlush(item);

        reservation.markReleased();
        reservationRepository.save(reservation);
        return toResponse(reservation);
    }

    private ReservationResponse toResponse(StockReservation r) {
        return new ReservationResponse(
                r.getId(),
                r.getOrderId(),
                r.getProductId(),
                r.getWarehouseId(),
                r.getQuantity(),
                r.getStatus(),
                r.getExpiresAt(),
                r.getCreatedAt()
        );
    }
}
