package com.scaleflow.inventory.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.common.outbox.OutboxService;
import com.scaleflow.inventory.domain.InventoryItem;
import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.exception.ConcurrencyConflictException;
import com.scaleflow.inventory.exception.InsufficientStockException;
import com.scaleflow.inventory.repository.InventoryItemRepository;
import com.scaleflow.inventory.repository.ProductRepository;
import com.scaleflow.inventory.repository.WarehouseRepository;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryService {

    public static final String INVENTORY_SUMMARY_CACHE = "inventorySummary";
    private static final int MAX_RESERVATION_RETRIES = 5;

    private final InventoryItemRepository inventoryRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryReservationTxHelper txHelper;
    private final OutboxService outboxService;

    public InventoryService(
            InventoryItemRepository inventoryRepository,
            ProductRepository productRepository,
            WarehouseRepository warehouseRepository,
            InventoryReservationTxHelper txHelper,
            OutboxService outboxService
    ) {
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
        this.txHelper = txHelper;
        this.outboxService = outboxService;
    }

    @Transactional
    @CacheEvict(value = INVENTORY_SUMMARY_CACHE, key = "#request.productId()")
    public InventoryItemResponse adjustStock(StockAdjustmentRequest request) {
        if (!productRepository.existsById(request.productId())) {
            throw new ResourceNotFoundException("Product not found: " + request.productId());
        }
        if (!warehouseRepository.existsById(request.warehouseId())) {
            throw new ResourceNotFoundException("Warehouse not found: " + request.warehouseId());
        }

        InventoryItem item = inventoryRepository
                .findByProductIdAndWarehouseId(request.productId(), request.warehouseId())
                .orElseGet(() -> new InventoryItem(
                        UUID.randomUUID(),
                        request.productId(),
                        request.warehouseId(),
                        0,
                        request.reorderThreshold() != null ? request.reorderThreshold() : 10
                ));

        if (item.getAvailableQty() + request.delta() < 0) {
            throw new InsufficientStockException("Adjustment would result in negative available stock");
        }
        item.adjustAvailable(request.delta());
        if (request.reorderThreshold() != null) {
            item.updateReorderThreshold(request.reorderThreshold());
        }

        InventoryItem saved = inventoryRepository.saveAndFlush(item);

        String correlationId = MDC.get("correlationId");
        outboxService.enqueue(
                ScaleFlowTopics.INVENTORY_EVENTS,
                DomainEvent.of(
                        "inventory.stock-adjusted",
                        "INVENTORY",
                        saved.getProductId().toString(),
                        correlationId,
                        null,
                        "inventory-service",
                        Map.of(
                                "productId", saved.getProductId().toString(),
                                "warehouseId", saved.getWarehouseId().toString(),
                                "delta", request.delta(),
                                "availableQty", saved.getAvailableQty(),
                                "reorderThreshold", saved.getReorderThreshold()
                        )
                )
        );

        if (saved.getAvailableQty() <= saved.getReorderThreshold()) {
            outboxService.enqueue(
                    ScaleFlowTopics.INVENTORY_EVENTS,
                    DomainEvent.of(
                            "inventory.low-stock",
                            "INVENTORY",
                            saved.getProductId().toString(),
                            correlationId,
                            null,
                            "inventory-service",
                            Map.of(
                                    "productId", saved.getProductId().toString(),
                                    "warehouseId", saved.getWarehouseId().toString(),
                                    "availableQty", saved.getAvailableQty(),
                                    "reorderThreshold", saved.getReorderThreshold()
                            )
                    )
            );
        }

        return toResponse(saved);
    }

    @CacheEvict(value = INVENTORY_SUMMARY_CACHE, key = "#request.productId()")
    public ReservationResponse reserveStock(ReserveStockRequest request) {
        for (int attempt = 1; attempt <= MAX_RESERVATION_RETRIES; attempt++) {
            try {
                return txHelper.reserveOnce(request);
            } catch (ObjectOptimisticLockingFailureException ex) {
                if (attempt == MAX_RESERVATION_RETRIES) {
                    throw new ConcurrencyConflictException("Concurrent stock update conflict; please retry");
                }
            }
        }
        throw new ConcurrencyConflictException("Concurrent stock update conflict; please retry");
    }

    @CacheEvict(value = INVENTORY_SUMMARY_CACHE, allEntries = true)
    public ReservationResponse releaseReservation(UUID reservationId) {
        for (int attempt = 1; attempt <= MAX_RESERVATION_RETRIES; attempt++) {
            try {
                return txHelper.releaseOnce(reservationId);
            } catch (ObjectOptimisticLockingFailureException ex) {
                if (attempt == MAX_RESERVATION_RETRIES) {
                    throw new ConcurrencyConflictException("Concurrent stock release conflict; please retry");
                }
            }
        }
        throw new ConcurrencyConflictException("Concurrent stock release conflict; please retry");
    }

    @Transactional(readOnly = true)
    @Cacheable(value = INVENTORY_SUMMARY_CACHE, key = "#productId")
    public ProductInventorySummaryResponse getProductInventory(UUID productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found: " + productId);
        }
        List<InventoryItemResponse> items = inventoryRepository.findAllByProductId(productId).stream()
                .map(this::toResponse)
                .toList();
        int totalAvailable = items.stream().mapToInt(InventoryItemResponse::availableQty).sum();
        int totalReserved = items.stream().mapToInt(InventoryItemResponse::reservedQty).sum();
        return new ProductInventorySummaryResponse(productId, totalAvailable, totalReserved, items);
    }

    private InventoryItemResponse toResponse(InventoryItem i) {
        return new InventoryItemResponse(
                i.getId(),
                i.getProductId(),
                i.getWarehouseId(),
                i.getAvailableQty(),
                i.getReservedQty(),
                i.getReorderThreshold(),
                i.getVersion(),
                i.getUpdatedAt()
        );
    }
}
