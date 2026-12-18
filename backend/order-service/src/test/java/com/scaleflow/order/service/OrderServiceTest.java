package com.scaleflow.order.service;

import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.order.client.InventoryClient;
import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReservationResult;
import com.scaleflow.order.client.InventoryClientDtos.ReserveStockPayload;
import com.scaleflow.order.domain.Order;
import com.scaleflow.order.domain.OrderStatus;
import com.scaleflow.order.dto.OrderDtos.CreateOrderRequest;
import com.scaleflow.order.dto.OrderDtos.OrderItemRequest;
import com.scaleflow.order.dto.OrderDtos.OrderResponse;
import com.scaleflow.order.exception.IdempotencyConflictException;
import com.scaleflow.order.exception.InvalidOrderStateException;
import com.scaleflow.order.exception.InventoryReservationException;
import com.scaleflow.order.exception.InventoryUnavailableException;
import com.scaleflow.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderTxHelper txHelper;
    @Mock
    private InventoryClient inventoryClient;
    @Mock
    private EventPublisher eventPublisher;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, txHelper, inventoryClient, eventPublisher);
    }

    @Test
    void lifecycleTransitionsFollowStateMachine() {
        assertThat(OrderStatus.PENDING.canTransitionTo(OrderStatus.CONFIRMED)).isTrue();
        assertThat(OrderStatus.PENDING.canTransitionTo(OrderStatus.FAILED)).isTrue();
        assertThat(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStatus.FAILED.canTransitionTo(OrderStatus.CONFIRMED)).isFalse();
        assertThat(OrderStatus.CANCELLED.canTransitionTo(OrderStatus.CONFIRMED)).isFalse();
    }

    @Test
    void createOrder_calculatesServerTotalsAndConfirms() {
        UUID userId = UUID.randomUUID();
        UUID prodId = UUID.randomUUID();
        UUID whId = UUID.randomUUID();
        UUID resId = UUID.randomUUID();

        when(txHelper.findByIdempotencyKey(userId, "idem-1")).thenReturn(Optional.empty());
        when(inventoryClient.getProduct(prodId, "jwt")).thenReturn(
                new ProductSnapshot(prodId, "SKU-1", "Industrial Pump", new BigDecimal("50.00"), true)
        );
        when(txHelper.createPendingOrder(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(inventoryClient.reserveStock(any(ReserveStockPayload.class), eq("jwt"))).thenReturn(
                new ReservationResult(resId, UUID.randomUUID(), prodId, whId, 3, "RESERVED", Instant.now().plusSeconds(900))
        );
        when(txHelper.markConfirmed(any(), any())).thenAnswer(inv -> {
            Order o = new Order(inv.getArgument(0), "ORD-TEST", userId, new BigDecimal("150.00"), new BigDecimal("150.00"), "USD", "idem-1", "hash");
            o.transitionTo(OrderStatus.CONFIRMED, null, false);
            return o;
        });
        when(txHelper.toResponse(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            return new OrderResponse(o.getId(), o.getOrderNumber(), userId, o.getStatus(), o.getSubtotal(), o.getTotalAmount(), "USD", "idem-1", null, false, Instant.now(), Instant.now(), List.of(), List.of());
        });

        OrderResponse res = orderService.createOrder(
                userId,
                "idem-1",
                new CreateOrderRequest(List.of(new OrderItemRequest(prodId, whId, 3)), "USD"),
                "jwt"
        );

        assertThat(res.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(res.totalAmount()).isEqualByComparingTo("150.00");
        verify(eventPublisher).publish(eq("order.confirmed"), any());
    }

    @Test
    void createOrder_idempotencyMismatchThrowsConflict() {
        UUID userId = UUID.randomUUID();
        Order existing = new Order(UUID.randomUUID(), "ORD-1", userId, BigDecimal.TEN, BigDecimal.TEN, "USD", "idem-dup", "different-hash");
        when(txHelper.findByIdempotencyKey(userId, "idem-dup")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> orderService.createOrder(
                userId,
                "idem-dup",
                new CreateOrderRequest(List.of(new OrderItemRequest(UUID.randomUUID(), UUID.randomUUID(), 1)), "USD"),
                "jwt"
        )).isInstanceOf(IdempotencyConflictException.class);

        verifyNoInteractions(inventoryClient);
    }

    @Test
    void createOrder_partialReservationFailureCompensatesAndMarksFailed() {
        UUID userId = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID wh = UUID.randomUUID();
        UUID res1 = UUID.randomUUID();

        when(txHelper.findByIdempotencyKey(userId, "idem-partial")).thenReturn(Optional.empty());
        when(inventoryClient.getProduct(p1, "jwt")).thenReturn(new ProductSnapshot(p1, "S1", "Item 1", BigDecimal.TEN, true));
        when(inventoryClient.getProduct(p2, "jwt")).thenReturn(new ProductSnapshot(p2, "S2", "Item 2", BigDecimal.TEN, true));
        when(txHelper.createPendingOrder(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        when(inventoryClient.reserveStock(argThat(p -> p != null && p.productId().equals(p1)), eq("jwt")))
                .thenReturn(new ReservationResult(res1, UUID.randomUUID(), p1, wh, 1, "RESERVED", Instant.now().plusSeconds(900)));
        when(inventoryClient.reserveStock(argThat(p -> p != null && p.productId().equals(p2)), eq("jwt")))
                .thenThrow(new InventoryReservationException("Insufficient stock", HttpStatus.CONFLICT));

        assertThatThrownBy(() -> orderService.createOrder(
                userId,
                "idem-partial",
                new CreateOrderRequest(List.of(new OrderItemRequest(p1, wh, 1), new OrderItemRequest(p2, wh, 5)), "USD"),
                "jwt"
        )).isInstanceOf(InventoryReservationException.class);

        verify(inventoryClient).releaseReservation(res1, "jwt");
        verify(txHelper).markFailed(any(), argThat(Map -> Map.isEmpty()), contains("Insufficient stock"), eq(false));
        verify(eventPublisher).publish(eq("order.failed"), any());
    }

    @Test
    void createOrder_compensationFailurePreservesRecoverableState() {
        UUID userId = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID wh = UUID.randomUUID();
        UUID res1 = UUID.randomUUID();

        when(txHelper.findByIdempotencyKey(userId, "idem-comp-fail")).thenReturn(Optional.empty());
        when(inventoryClient.getProduct(p1, "jwt")).thenReturn(new ProductSnapshot(p1, "S1", "Item 1", BigDecimal.TEN, true));
        when(inventoryClient.getProduct(p2, "jwt")).thenReturn(new ProductSnapshot(p2, "S2", "Item 2", BigDecimal.TEN, true));
        when(txHelper.createPendingOrder(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        when(inventoryClient.reserveStock(argThat(p -> p != null && p.productId().equals(p1)), eq("jwt")))
                .thenReturn(new ReservationResult(res1, UUID.randomUUID(), p1, wh, 1, "RESERVED", Instant.now().plusSeconds(900)));
        when(inventoryClient.reserveStock(argThat(p -> p != null && p.productId().equals(p2)), eq("jwt")))
                .thenThrow(new InventoryReservationException("Insufficient stock", HttpStatus.CONFLICT));
        doThrow(new InventoryUnavailableException("Timeout releasing"))
                .when(inventoryClient).releaseReservation(res1, "jwt");

        assertThatThrownBy(() -> orderService.createOrder(
                userId,
                "idem-comp-fail",
                new CreateOrderRequest(List.of(new OrderItemRequest(p1, wh, 1), new OrderItemRequest(p2, wh, 5)), "USD"),
                "jwt"
        )).isInstanceOf(InventoryReservationException.class);

        verify(txHelper).markFailed(any(), argThat(m -> m.containsValue(res1)), contains("Compensation failed"), eq(true));
    }

    @Test
    void cancelOrder_failedOrderThrowsInvalidState() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Order failed = new Order(orderId, "ORD-FAIL", userId, BigDecimal.TEN, BigDecimal.TEN, "USD", "k1", "h1");
        failed.transitionTo(OrderStatus.FAILED, "Stock out", false);
        when(orderRepository.findById(orderId)).thenReturn(Optional.of(failed));

        assertThatThrownBy(() -> orderService.cancelOrder(orderId, userId, false, "Changed mind", "jwt"))
                .isInstanceOf(InvalidOrderStateException.class);
    }
}
