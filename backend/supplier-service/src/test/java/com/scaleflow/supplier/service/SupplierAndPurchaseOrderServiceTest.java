package com.scaleflow.supplier.service;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.supplier.domain.*;
import com.scaleflow.supplier.dto.SupplierDtos.*;
import com.scaleflow.supplier.exception.InvalidPurchaseOrderStateException;
import com.scaleflow.supplier.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierAndPurchaseOrderServiceTest {

    @Mock private SupplierRepository supplierRepository;
    @Mock private SupplierProductRepository supplierProductRepository;
    @Mock private PurchaseOrderRepository poRepository;
    @Mock private PurchaseOrderStatusHistoryRepository historyRepository;
    @Mock private EventPublisher eventPublisher;

    @Test
    void supplier_duplicateCodeThrowsConflict() {
        var service = new SupplierService(supplierRepository, supplierProductRepository);
        when(supplierRepository.existsBySupplierCodeIgnoreCase("SUP-01")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new CreateSupplierRequest(
                "sup-01", "Acme Corp", "Jane", "jane@acme.com", "+1-555-0100", "123 St", "Austin", "TX", "USA", "78701"
        ))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void supplierCatalogue_duplicateProductThrowsConflict() {
        var service = new SupplierService(supplierRepository, supplierProductRepository);
        UUID supId = UUID.randomUUID();
        UUID prodId = UUID.randomUUID();
        when(supplierRepository.existsById(supId)).thenReturn(true);
        when(supplierProductRepository.existsBySupplierIdAndProductId(supId, prodId)).thenReturn(true);

        assertThatThrownBy(() -> service.addProduct(supId, new AddSupplierProductRequest(
                prodId, "SUP-SKU-1", BigDecimal.TEN, 5, 3, AvailabilityStatus.AVAILABLE
        ))).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void purchaseOrder_lifecyclePartialFullAndOverReceiptPrevention() {
        var poService = new PurchaseOrderService(poRepository, historyRepository, supplierRepository, supplierProductRepository, eventPublisher);
        UUID supId = UUID.randomUUID();
        UUID poId = UUID.randomUUID();
        UUID spId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        PurchaseOrder po = new PurchaseOrder(poId, "PO-TEST", supId, LocalDate.now(), LocalDate.now().plusDays(7), "USD", null);
        PurchaseOrderItem item = new PurchaseOrderItem(itemId, UUID.randomUUID(), spId, "Valve", "V-1", BigDecimal.TEN, 10, new BigDecimal("100.00"));
        po.addItem(item);
        po.transitionTo(PurchaseOrderStatus.SUBMITTED);
        po.transitionTo(PurchaseOrderStatus.ACKNOWLEDGED);

        when(poRepository.findById(poId)).thenReturn(Optional.of(po));

        // Partial receipt (4 of 10) -> PARTIALLY_RECEIVED
        PurchaseOrderResponse partial = poService.receiveItems(poId, new ReceiveItemsRequest(List.of(new ReceivedItemQuantity(itemId, 4)), "Batch 1"));
        assertThat(partial.status()).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED);

        // Over-receipt (7 > 6 remaining) -> rejected
        assertThatThrownBy(() -> poService.receiveItems(poId, new ReceiveItemsRequest(List.of(new ReceivedItemQuantity(itemId, 7)), "Too many")))
                .isInstanceOf(InvalidPurchaseOrderStateException.class);

        // Final receipt (6 of 6 remaining) -> RECEIVED
        PurchaseOrderResponse full = poService.receiveItems(poId, new ReceiveItemsRequest(List.of(new ReceivedItemQuantity(itemId, 6)), "Batch 2"));
        assertThat(full.status()).isEqualTo(PurchaseOrderStatus.RECEIVED);

        // Cannot cancel RECEIVED PO
        assertThatThrownBy(() -> poService.cancel(poId, "Too late"))
                .isInstanceOf(InvalidPurchaseOrderStateException.class);
    }
}
