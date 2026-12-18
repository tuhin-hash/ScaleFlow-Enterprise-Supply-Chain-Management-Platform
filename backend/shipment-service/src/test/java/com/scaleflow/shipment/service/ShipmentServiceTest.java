package com.scaleflow.shipment.service;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.shipment.client.InventoryClient;
import com.scaleflow.shipment.client.OrderClient;
import com.scaleflow.shipment.client.SupplierClient;
import com.scaleflow.shipment.client.SupplierClient.PurchaseOrderLine;
import com.scaleflow.shipment.client.SupplierClient.PurchaseOrderSummary;
import com.scaleflow.shipment.domain.*;
import com.scaleflow.shipment.dto.ShipmentDtos.*;
import com.scaleflow.shipment.exception.DownstreamServiceException;
import com.scaleflow.shipment.exception.InvalidShipmentStateException;
import com.scaleflow.shipment.repository.ShipmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock private ShipmentRepository shipmentRepository;
    @Mock private ShipmentTxHelper txHelper;
    @Mock private OrderClient orderClient;
    @Mock private SupplierClient supplierClient;
    @Mock private InventoryClient inventoryClient;
    @Mock private EventPublisher eventPublisher;

    private ShipmentService shipmentService;

    @BeforeEach
    void setUp() {
        shipmentService = new ShipmentService(shipmentRepository, txHelper, orderClient, supplierClient, inventoryClient, eventPublisher);
    }

    @Test
    void shipmentTransitionsRejectInvalidChanges() {
        assertThat(ShipmentStatus.CREATED.canTransitionTo(ShipmentStatus.READY_FOR_PICKUP)).isTrue();
        assertThat(ShipmentStatus.IN_TRANSIT.canTransitionTo(ShipmentStatus.DELIVERED)).isTrue();
        assertThat(ShipmentStatus.CREATED.canTransitionTo(ShipmentStatus.DELIVERED)).isFalse();
        assertThat(ShipmentStatus.CANCELLED.canTransitionTo(ShipmentStatus.IN_TRANSIT)).isFalse();
    }

    @Test
    void createShipment_duplicateTrackingThrowsConflict() {
        when(shipmentRepository.existsByTrackingNumberIgnoreCase("TRK-1")).thenReturn(true);

        assertThatThrownBy(() -> shipmentService.createShipment(new CreateShipmentRequest(
                ShipmentType.CUSTOMER_ORDER, UUID.randomUUID(), null, "Origin", "Dest", "DHL", "trk-1", LocalDate.now().plusDays(2)
        ), "jwt")).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void inboundDelivery_updatesInventoryAndPurchaseOrderWithIdempotency() {
        UUID shipId = UUID.randomUUID();
        UUID poId = UUID.randomUUID();
        UUID poItemId = UUID.randomUUID();
        UUID prodId = UUID.randomUUID();
        UUID whId = UUID.randomUUID();

        Shipment shipment = new Shipment(shipId, "SHP-1", null, null, poId, ShipmentType.SUPPLIER_INBOUND, "Sup", "WH", "FedEx", "TRK-IN", LocalDate.now());
        shipment.transitionTo(ShipmentStatus.READY_FOR_PICKUP);
        shipment.transitionTo(ShipmentStatus.PICKED_UP);
        shipment.transitionTo(ShipmentStatus.IN_TRANSIT);

        when(shipmentRepository.findById(shipId)).thenReturn(Optional.of(shipment));
        when(txHelper.findReceipt(shipId, "rcpt-1")).thenReturn(Optional.empty());
        when(supplierClient.getPurchaseOrder(poId, "jwt")).thenReturn(
                new PurchaseOrderSummary(poId, "ACKNOWLEDGED", List.of(new PurchaseOrderLine(poItemId, prodId, 10, 0)))
        );
        UUID receiptId = UUID.randomUUID();
        when(txHelper.createOrResetReceipt(eq(shipId), eq(poId), eq(whId), eq("rcpt-1"), any()))
                .thenReturn(new ShipmentReceiptRecord(receiptId, shipId, poId, whId, "rcpt-1", "sum"));
        when(txHelper.completeInboundReceipt(eq(receiptId), eq(shipId), any(), any()))
                .thenReturn(new InboundReceiptResponse(receiptId, shipId, poId, whId, ReceiptStatus.COMPLETED, null, null));

        var req = new InboundDeliveryRequest(whId, List.of(new InboundDeliveryItem(poItemId, prodId, 6)), "Dock A", "Batch 1");
        InboundReceiptResponse res = shipmentService.confirmInboundDelivery(shipId, "rcpt-1", req, "jwt");

        assertThat(res.receiptStatus()).isEqualTo(ReceiptStatus.COMPLETED);
        verify(inventoryClient).adjustStock(prodId, whId, 6, "jwt");
        verify(supplierClient).receiveItems(eq(poId), any(), eq("Batch 1"), eq("jwt"));

        // Duplicate idempotency key replays COMPLETED without calling inventory again
        ShipmentReceiptRecord completedRec = new ShipmentReceiptRecord(receiptId, shipId, poId, whId, "rcpt-1", "sum");
        completedRec.markCompleted();
        when(txHelper.findReceipt(shipId, "rcpt-1")).thenReturn(Optional.of(completedRec));

        InboundReceiptResponse replay = shipmentService.confirmInboundDelivery(shipId, "rcpt-1", req, "jwt");
        assertThat(replay.receiptStatus()).isEqualTo(ReceiptStatus.COMPLETED);
        verifyNoMoreInteractions(inventoryClient);
    }

    @Test
    void inboundDelivery_inventoryUnavailablePreservesFailedReceiptForRetry() {
        UUID shipId = UUID.randomUUID();
        UUID poId = UUID.randomUUID();
        UUID poItemId = UUID.randomUUID();
        UUID prodId = UUID.randomUUID();
        UUID whId = UUID.randomUUID();

        Shipment shipment = new Shipment(shipId, "SHP-2", null, null, poId, ShipmentType.SUPPLIER_INBOUND, "Sup", "WH", "UPS", "TRK-ERR", LocalDate.now());
        shipment.transitionTo(ShipmentStatus.READY_FOR_PICKUP);
        shipment.transitionTo(ShipmentStatus.PICKED_UP);
        shipment.transitionTo(ShipmentStatus.IN_TRANSIT);

        when(shipmentRepository.findById(shipId)).thenReturn(Optional.of(shipment));
        when(txHelper.findReceipt(shipId, "rcpt-retry")).thenReturn(Optional.empty());
        when(supplierClient.getPurchaseOrder(poId, "jwt")).thenReturn(
                new PurchaseOrderSummary(poId, "ACKNOWLEDGED", List.of(new PurchaseOrderLine(poItemId, prodId, 10, 0)))
        );
        UUID receiptId = UUID.randomUUID();
        when(txHelper.createOrResetReceipt(eq(shipId), eq(poId), eq(whId), eq("rcpt-retry"), any()))
                .thenReturn(new ShipmentReceiptRecord(receiptId, shipId, poId, whId, "rcpt-retry", "sum"));
        doThrow(new DownstreamServiceException("Inventory Service unavailable", HttpStatus.SERVICE_UNAVAILABLE))
                .when(inventoryClient).adjustStock(prodId, whId, 5, "jwt");

        var req = new InboundDeliveryRequest(whId, List.of(new InboundDeliveryItem(poItemId, prodId, 5)), "Dock B", "Retry test");
        assertThatThrownBy(() -> shipmentService.confirmInboundDelivery(shipId, "rcpt-retry", req, "jwt"))
                .isInstanceOf(DownstreamServiceException.class);

        verify(txHelper).markReceiptFailed(eq(receiptId), contains("unavailable"));
        verify(txHelper, never()).completeInboundReceipt(any(), any(), any(), any());
        assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.IN_TRANSIT);

        // Retry succeeds once inventory recovers
        doNothing().when(inventoryClient).adjustStock(prodId, whId, 5, "jwt");
        when(txHelper.completeInboundReceipt(eq(receiptId), eq(shipId), any(), any()))
                .thenReturn(new InboundReceiptResponse(receiptId, shipId, poId, whId, ReceiptStatus.COMPLETED, null, null));

        InboundReceiptResponse retried = shipmentService.confirmInboundDelivery(shipId, "rcpt-retry", req, "jwt");
        assertThat(retried.receiptStatus()).isEqualTo(ReceiptStatus.COMPLETED);
    }

    @Test
    void inboundDelivery_overReceiptRejected() {
        UUID shipId = UUID.randomUUID();
        UUID poId = UUID.randomUUID();
        UUID poItemId = UUID.randomUUID();

        Shipment shipment = new Shipment(shipId, "SHP-3", null, null, poId, ShipmentType.SUPPLIER_INBOUND, "Sup", "WH", "UPS", "TRK-OVER", LocalDate.now());
        shipment.transitionTo(ShipmentStatus.READY_FOR_PICKUP);
        shipment.transitionTo(ShipmentStatus.PICKED_UP);
        shipment.transitionTo(ShipmentStatus.IN_TRANSIT);

        when(shipmentRepository.findById(shipId)).thenReturn(Optional.of(shipment));
        when(txHelper.findReceipt(shipId, "rcpt-over")).thenReturn(Optional.empty());
        when(supplierClient.getPurchaseOrder(poId, "jwt")).thenReturn(
                new PurchaseOrderSummary(poId, "PARTIALLY_RECEIVED", List.of(new PurchaseOrderLine(poItemId, UUID.randomUUID(), 10, 7)))
        );

        assertThatThrownBy(() -> shipmentService.confirmInboundDelivery(
                shipId, "rcpt-over",
                new InboundDeliveryRequest(UUID.randomUUID(), List.of(new InboundDeliveryItem(poItemId, UUID.randomUUID(), 5)), null, null),
                "jwt"
        )).isInstanceOf(InvalidShipmentStateException.class);
    }
}
