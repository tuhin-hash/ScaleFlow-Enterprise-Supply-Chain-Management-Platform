package com.scaleflow.order.service;

import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.order.domain.Order;
import com.scaleflow.order.domain.OrderItem;
import com.scaleflow.order.domain.OrderStatus;
import com.scaleflow.order.domain.OrderStatusHistory;
import com.scaleflow.order.dto.OrderDtos.*;
import com.scaleflow.order.repository.OrderRepository;
import com.scaleflow.order.repository.OrderStatusHistoryRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Executes short-lived database transactions so remote HTTP calls are never held inside a DB transaction.
 */
@Component
public class OrderTxHelper {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;

    public OrderTxHelper(OrderRepository orderRepository, OrderStatusHistoryRepository historyRepository) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
    }

    @Transactional(readOnly = true)
    public Optional<Order> findByIdempotencyKey(UUID userId, String idempotencyKey) {
        return orderRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
    }

    @Transactional
    public Order createPendingOrder(Order order) {
        Order saved = orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(saved.getId(), null, OrderStatus.PENDING, "Order created"));
        return saved;
    }

    @Transactional
    public Order markPaymentPending(UUID orderId, Map<UUID, UUID> itemReservations) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        for (OrderItem item : order.getItems()) {
            UUID resId = itemReservations.get(item.getId());
            if (resId != null) {
                item.assignReservationId(resId);
            }
        }
        OrderStatus prev = order.getStatus();
        order.transitionTo(OrderStatus.PAYMENT_PENDING, null, false);
        Order saved = orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(orderId, prev, OrderStatus.PAYMENT_PENDING, "Inventory reserved; awaiting payment"));
        return saved;
    }

    @Transactional
    public Order markConfirmed(UUID orderId, Map<UUID, UUID> itemReservations) {
        return markConfirmed(orderId, itemReservations, null);
    }

    @Transactional
    public Order markConfirmed(UUID orderId, Map<UUID, UUID> itemReservations, UUID paymentId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (itemReservations != null) {
            for (OrderItem item : order.getItems()) {
                UUID resId = itemReservations.get(item.getId());
                if (resId != null) {
                    item.assignReservationId(resId);
                }
            }
        }
        if (paymentId != null) {
            order.assignPaymentId(paymentId);
        }
        OrderStatus prev = order.getStatus();
        order.transitionTo(OrderStatus.CONFIRMED, null, false);
        Order saved = orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(orderId, prev, OrderStatus.CONFIRMED, "Payment succeeded and order confirmed"));
        return saved;
    }

    @Transactional
    public Order markFailed(UUID orderId, Map<UUID, UUID> partialReservations, String reason, boolean compensationRequired) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (partialReservations != null) {
            for (OrderItem item : order.getItems()) {
                UUID resId = partialReservations.get(item.getId());
                if (resId != null) {
                    item.assignReservationId(resId);
                }
            }
        }
        OrderStatus prev = order.getStatus();
        String truncatedReason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
        order.transitionTo(OrderStatus.FAILED, truncatedReason, compensationRequired);
        Order saved = orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(orderId, prev, OrderStatus.FAILED, truncatedReason));
        return saved;
    }

    @Transactional
    public Order markCancelled(UUID orderId, String reason) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        OrderStatus prev = order.getStatus();
        String effectiveReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Cancelled by user";
        order.transitionTo(OrderStatus.CANCELLED, effectiveReason, false);
        Order saved = orderRepository.saveAndFlush(order);
        historyRepository.save(new OrderStatusHistory(orderId, prev, OrderStatus.CANCELLED, effectiveReason));
        return saved;
    }

    @Transactional(readOnly = true)
    public OrderResponse toResponse(Order order) {
        List<OrderItemResponse> itemDtos = order.getItems().stream()
                .map(i -> new OrderItemResponse(
                        i.getId(),
                        i.getProductId(),
                        i.getWarehouseId(),
                        i.getSkuSnapshot(),
                        i.getProductNameSnapshot(),
                        i.getUnitPrice(),
                        i.getQuantity(),
                        i.getLineTotal(),
                        i.getReservationId()
                ))
                .toList();

        List<OrderStatusHistoryResponse> historyDtos = historyRepository
                .findAllByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(h -> new OrderStatusHistoryResponse(
                        h.getId(),
                        h.getPreviousStatus(),
                        h.getNewStatus(),
                        h.getReason(),
                        h.getCreatedAt()
                ))
                .toList();

        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getUserId(),
                order.getStatus(),
                order.getSubtotal(),
                order.getTotalAmount(),
                order.getCurrency(),
                order.getIdempotencyKey(),
                order.getFailureReason(),
                order.isCompensationRequired(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                itemDtos,
                historyDtos
        );
    }
}
