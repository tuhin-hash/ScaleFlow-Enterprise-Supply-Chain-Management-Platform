package com.scaleflow.inventory.service;

import com.scaleflow.common.events.ScaleFlowTopics;
import com.scaleflow.common.outbox.OutboxService;
import com.scaleflow.inventory.domain.InventoryItem;
import com.scaleflow.inventory.domain.ReservationStatus;
import com.scaleflow.inventory.dto.InventoryDtos.InventoryItemResponse;
import com.scaleflow.inventory.dto.InventoryDtos.ReservationResponse;
import com.scaleflow.inventory.dto.InventoryDtos.ReserveStockRequest;
import com.scaleflow.inventory.dto.InventoryDtos.StockAdjustmentRequest;
import com.scaleflow.inventory.exception.ConcurrencyConflictException;
import com.scaleflow.inventory.exception.InsufficientStockException;
import com.scaleflow.inventory.repository.InventoryItemRepository;
import com.scaleflow.inventory.repository.ProductRepository;
import com.scaleflow.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryItemRepository inventoryRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private InventoryReservationTxHelper txHelper;
    @Mock
    private OutboxService outboxService;

    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        inventoryService = new InventoryService(
                inventoryRepository,
                productRepository,
                warehouseRepository,
                txHelper,
                outboxService
        );
    }

    @Test
    void adjustStock_belowThresholdPublishesLowStockEvent() {
        UUID productId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        when(productRepository.existsById(productId)).thenReturn(true);
        when(warehouseRepository.existsById(warehouseId)).thenReturn(true);
        when(inventoryRepository.findByProductIdAndWarehouseId(productId, warehouseId)).thenReturn(Optional.empty());
        when(inventoryRepository.saveAndFlush(any(InventoryItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        InventoryItemResponse res = inventoryService.adjustStock(
                new StockAdjustmentRequest(productId, warehouseId, 5, 10)
        );

        assertThat(res.availableQty()).isEqualTo(5);
        verify(outboxService, times(2)).enqueue(eq(ScaleFlowTopics.INVENTORY_EVENTS), any());
    }

    @Test
    void adjustStock_negativeResultThrowsInsufficientStock() {
        UUID productId = UUID.randomUUID();
        UUID warehouseId = UUID.randomUUID();
        InventoryItem existing = new InventoryItem(UUID.randomUUID(), productId, warehouseId, 3, 5);
        when(productRepository.existsById(productId)).thenReturn(true);
        when(warehouseRepository.existsById(warehouseId)).thenReturn(true);
        when(inventoryRepository.findByProductIdAndWarehouseId(productId, warehouseId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> inventoryService.adjustStock(
                new StockAdjustmentRequest(productId, warehouseId, -10, null)
        )).isInstanceOf(InsufficientStockException.class);
    }

    @Test
    void reserveStock_retriesOnOptimisticLockAndSucceeds() {
        var req = new ReserveStockRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 2, 15);
        var expected = new ReservationResponse(
                UUID.randomUUID(), req.orderId(), req.productId(), req.warehouseId(),
                2, ReservationStatus.RESERVED, Instant.now().plusSeconds(900), Instant.now()
        );

        when(txHelper.reserveOnce(req))
                .thenThrow(new ObjectOptimisticLockingFailureException(InventoryItem.class, UUID.randomUUID()))
                .thenReturn(expected);

        ReservationResponse actual = inventoryService.reserveStock(req);

        assertThat(actual.id()).isEqualTo(expected.id());
        verify(txHelper, times(2)).reserveOnce(req);
    }

    @Test
    void reserveStock_exhaustedRetriesThrowsConcurrencyConflict() {
        var req = new ReserveStockRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 2, 15);
        when(txHelper.reserveOnce(req))
                .thenThrow(new ObjectOptimisticLockingFailureException(InventoryItem.class, UUID.randomUUID()));

        assertThatThrownBy(() -> inventoryService.reserveStock(req))
                .isInstanceOf(ConcurrencyConflictException.class);

        verify(txHelper, times(5)).reserveOnce(req);
    }
}
