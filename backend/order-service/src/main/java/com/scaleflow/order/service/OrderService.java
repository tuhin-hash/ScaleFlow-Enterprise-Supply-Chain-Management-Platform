package com.scaleflow.order.service;

import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.order.client.InventoryClient;
import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReservationResult;
import com.scaleflow.order.client.InventoryClientDtos.ReserveStockPayload;
import com.scaleflow.order.domain.Order;
import com.scaleflow.order.domain.OrderItem;
import com.scaleflow.order.domain.OrderStatus;
import com.scaleflow.order.dto.OrderDtos.*;
import com.scaleflow.order.exception.ForbiddenOrderAccessException;
import com.scaleflow.order.exception.IdempotencyConflictException;
import com.scaleflow.order.exception.InvalidOrderStateException;
import com.scaleflow.order.exception.InventoryReservationException;
import com.scaleflow.order.repository.OrderRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderTxHelper txHelper;
    private final InventoryClient inventoryClient;
    private final EventPublisher eventPublisher;

    public OrderService(
            OrderRepository orderRepository,
            OrderTxHelper txHelper,
            InventoryClient inventoryClient,
            EventPublisher eventPublisher
    ) {
        this.orderRepository = orderRepository;
        this.txHelper = txHelper;
        this.inventoryClient = inventoryClient;
        this.eventPublisher = eventPublisher;
    }

    public record OrderCreationResult(OrderResponse order, boolean created) {
    }

    public OrderResponse createOrder(
            UUID userId,
            String idempotencyKey,
            CreateOrderRequest request,
            String bearerToken
    ) {
        return createOrderWithResult(userId, idempotencyKey, request, bearerToken).order();
    }

    public OrderCreationResult createOrderWithResult(
            UUID userId,
            String idempotencyKey,
            CreateOrderRequest request,
            String bearerToken
    ) {
        String normalizedKey = idempotencyKey.trim();
        String currency = (request.currency() != null && !request.currency().isBlank())
                ? request.currency().trim().toUpperCase()
                : "USD";
        String requestHash = computeRequestHash(request.items(), currency);

        Optional<Order> existing = txHelper.findByIdempotencyKey(userId, normalizedKey);
        if (existing.isPresent()) {
            return new OrderCreationResult(resolveIdempotentOrder(existing.get(), requestHash), false);
        }

        // 1. Fetch product snapshots from Inventory Service outside any DB transaction
        Map<UUID, ProductSnapshot> productsById = new HashMap<>();
        for (OrderItemRequest itemReq : request.items()) {
            productsById.computeIfAbsent(itemReq.productId(), id -> inventoryClient.getProduct(id, bearerToken));
        }

        // 2. Build order & calculate monetary totals on the server
        UUID orderId = UUID.randomUUID();
        String orderNumber = "ORD-" + orderId.toString().substring(0, 8).toUpperCase();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<OrderItem> builtItems = new ArrayList<>();

        for (OrderItemRequest itemReq : request.items()) {
            ProductSnapshot product = productsById.get(itemReq.productId());
            if (!product.active()) {
                throw new InventoryReservationException("Product is inactive: " + product.sku(), HttpStatus.CONFLICT);
            }
            BigDecimal unitPrice = product.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(itemReq.quantity())).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(lineTotal);

            builtItems.add(new OrderItem(
                    UUID.randomUUID(),
                    product.id(),
                    itemReq.warehouseId(),
                    product.sku(),
                    product.name(),
                    unitPrice,
                    itemReq.quantity(),
                    lineTotal
            ));
        }

        Order pendingOrder = new Order(orderId, orderNumber, userId, subtotal, subtotal, currency, normalizedKey, requestHash);
        builtItems.forEach(pendingOrder::addItem);

        // 3. Persist PENDING order in short DB transaction
        try {
            pendingOrder = txHelper.createPendingOrder(pendingOrder);
        } catch (DataIntegrityViolationException ex) {
            Order concurrent = txHelper.findByIdempotencyKey(userId, normalizedKey)
                    .orElseThrow(() -> ex);
            return new OrderCreationResult(resolveIdempotentOrder(concurrent, requestHash), false);
        }

        // 4. Reserve stock for each item via Inventory Service REST API
        Map<UUID, UUID> succeededReservations = new LinkedHashMap<>();
        try {
            for (OrderItem item : pendingOrder.getItems()) {
                ReservationResult res = inventoryClient.reserveStock(
                        new ReserveStockPayload(pendingOrder.getId(), item.getProductId(), item.getWarehouseId(), item.getQuantity(), 15),
                        bearerToken
                );
                succeededReservations.put(item.getId(), res.id());
            }

            // 5. All reservations succeeded -> CONFIRMED
            Order confirmed = txHelper.markConfirmed(pendingOrder.getId(), succeededReservations);
            eventPublisher.publish(
                    "order.confirmed",
                    DomainEvent.of("order.confirmed", MDC.get("correlationId"), Map.of(
                            "orderId", confirmed.getId().toString(),
                            "orderNumber", confirmed.getOrderNumber(),
                            "totalAmount", confirmed.getTotalAmount()
                    ))
            );
            return new OrderCreationResult(txHelper.toResponse(confirmed), true);
        } catch (RuntimeException ex) {
            // 6. Reservation failed -> compensate any already-reserved items
            List<UUID> compensationFailures = new ArrayList<>();
            Map<UUID, UUID> uncompensatedReservations = new LinkedHashMap<>();

            for (Map.Entry<UUID, UUID> entry : succeededReservations.entrySet()) {
                try {
                    inventoryClient.releaseReservation(entry.getValue(), bearerToken);
                } catch (RuntimeException compEx) {
                    log.error("Compensation release failed for reservation {}: {}", entry.getValue(), compEx.getMessage());
                    compensationFailures.add(entry.getValue());
                    uncompensatedReservations.put(entry.getKey(), entry.getValue());
                }
            }

            boolean compensationRequired = !compensationFailures.isEmpty();
            String failureMsg = compensationRequired
                    ? ex.getMessage() + " | Compensation failed for reservations: " + compensationFailures
                    : ex.getMessage();

            txHelper.markFailed(pendingOrder.getId(), uncompensatedReservations, failureMsg, compensationRequired);
            eventPublisher.publish(
                    "order.failed",
                    DomainEvent.of("order.failed", MDC.get("correlationId"), Map.of(
                            "orderId", pendingOrder.getId().toString(),
                            "compensationRequired", compensationRequired,
                            "reason", failureMsg != null ? failureMsg : "Reservation failed"
                    ))
            );
            throw ex;
        }
    }

    public OrderResponse cancelOrder(UUID orderId, UUID requesterId, boolean isAdmin, String reason, String bearerToken) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        enforceOwnership(order, requesterId, isAdmin);

        if (!order.getStatus().canTransitionTo(OrderStatus.CANCELLED)) {
            throw new InvalidOrderStateException("Order in status " + order.getStatus() + " cannot be cancelled");
        }

        // Release any reserved stock idempotently via Inventory Service
        for (OrderItem item : order.getItems()) {
            if (item.getReservationId() != null) {
                inventoryClient.releaseReservation(item.getReservationId(), bearerToken);
            }
        }

        Order cancelled = txHelper.markCancelled(orderId, reason);
        eventPublisher.publish(
                "order.cancelled",
                DomainEvent.of("order.cancelled", MDC.get("correlationId"), Map.of(
                        "orderId", cancelled.getId().toString(),
                        "orderNumber", cancelled.getOrderNumber()
                ))
        );
        return txHelper.toResponse(cancelled);
    }

    @Transactional(readOnly = true)
    public OrderResponse getById(UUID orderId, UUID requesterId, boolean isAdmin) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        enforceOwnership(order, requesterId, isAdmin);
        return txHelper.toResponse(order);
    }

    @Transactional(readOnly = true)
    public OrderResponse getByOrderNumber(String orderNumber, UUID requesterId, boolean isAdmin) {
        Order order = orderRepository.findByOrderNumber(orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));
        enforceOwnership(order, requesterId, isAdmin);
        return txHelper.toResponse(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listOrders(
            UUID requesterId,
            boolean isAdmin,
            OrderStatus status,
            Instant fromDate,
            Instant toDate,
            Pageable pageable
    ) {
        Specification<Order> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isAdmin) {
                predicates.add(cb.equal(root.get("userId"), requesterId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<OrderResponse> page = orderRepository.findAll(spec, pageable).map(txHelper::toResponse);
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private OrderResponse resolveIdempotentOrder(Order existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException("Idempotency-Key already used with a different order payload");
        }
        return txHelper.toResponse(existing);
    }

    private void enforceOwnership(Order order, UUID requesterId, boolean isAdmin) {
        if (!isAdmin && !order.getUserId().equals(requesterId)) {
            throw new ForbiddenOrderAccessException("You do not have permission to access this order");
        }
    }

    private String computeRequestHash(List<OrderItemRequest> items, String currency) {
        String canonical = items.stream()
                .map(i -> i.productId() + ":" + i.warehouseId() + ":" + i.quantity())
                .sorted()
                .collect(Collectors.joining("|")) + "|" + currency;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
