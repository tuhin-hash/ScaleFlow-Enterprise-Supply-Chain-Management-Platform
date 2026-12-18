package com.scaleflow.inventory.service;

import com.scaleflow.inventory.dto.InventoryDtos.*;
import com.scaleflow.inventory.repository.InventoryItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class InventoryConcurrencyTest {

    @Autowired
    private CategoryService categoryService;
    @Autowired
    private ProductService productService;
    @Autowired
    private WarehouseService warehouseService;
    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private InventoryItemRepository inventoryRepository;

    @Test
    void concurrentReservationsNeverOversellOrProduceNegativeStock() throws InterruptedException {
        CategoryResponse cat = categoryService.create(new CreateCategoryRequest("CONC-" + UUID.randomUUID().toString().substring(0, 6), "Concurrency Cat", null));
        ProductResponse prod = productService.create(new CreateProductRequest("CONC-SKU-" + UUID.randomUUID().toString().substring(0, 6), "Bolt", null, cat.id(), BigDecimal.TEN));
        WarehouseResponse wh = warehouseService.create(new CreateWarehouseRequest("CONC-WH-" + UUID.randomUUID().toString().substring(0, 6), "Hub", "Pune"));

        inventoryService.adjustStock(new StockAdjustmentRequest(prod.id(), wh.id(), 10, 2));

        int threads = 10;
        int qtyPerOrder = 3;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                try {
                    startGate.await();
                    inventoryService.reserveStock(new ReserveStockRequest(UUID.randomUUID(), prod.id(), wh.id(), qtyPerOrder, 15));
                    successes.incrementAndGet();
                } catch (Exception e) {
                    failures.incrementAndGet();
                } finally {
                    doneGate.countDown();
                }
            }));
        }

        startGate.countDown();
        assertThat(doneGate.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        var item = inventoryRepository.findByProductIdAndWarehouseId(prod.id(), wh.id()).orElseThrow();
        assertThat(item.getAvailableQty()).isGreaterThanOrEqualTo(0);
        assertThat(item.getReservedQty()).isEqualTo(successes.get() * qtyPerOrder);
        assertThat(item.getAvailableQty() + item.getReservedQty()).isEqualTo(10);
        assertThat(successes.get()).isLessThanOrEqualTo(3);
        assertThat(successes.get() + failures.get()).isEqualTo(threads);
    }
}
