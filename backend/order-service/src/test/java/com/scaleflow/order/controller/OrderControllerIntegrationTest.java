package com.scaleflow.order.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.order.client.InventoryClient;
import com.scaleflow.order.client.InventoryClientDtos.ProductSnapshot;
import com.scaleflow.order.client.InventoryClientDtos.ReservationResult;
import com.scaleflow.order.client.PaymentClient;
import com.scaleflow.order.client.PaymentClientDtos.PaymentResult;
import com.scaleflow.order.client.PaymentClientDtos.RefundResult;
import com.scaleflow.order.dto.OrderDtos.CancelOrderRequest;
import com.scaleflow.order.dto.OrderDtos.CreateOrderRequest;
import com.scaleflow.order.dto.OrderDtos.OrderItemRequest;
import com.scaleflow.order.exception.InventoryReservationException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InventoryClient inventoryClient;

    @MockitoBean
    private PaymentClient paymentClient;

    @Value("${scaleflow.jwt.secret}")
    private String jwtSecret;

    private String tokenFor(UUID userId, String role) {
        return Jwts.builder()
                .subject(userId.toString())
                .claim("roles", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void createRetrieveListAndCancelPaidOrderWithRefundAndOwnership() throws Exception {
        UUID customerA = UUID.randomUUID();
        UUID customerB = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        String tokenA = tokenFor(customerA, "CUSTOMER");
        String tokenB = tokenFor(customerB, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        UUID prodId = UUID.randomUUID();
        UUID whId = UUID.randomUUID();
        UUID resId = UUID.randomUUID();
        UUID payId = UUID.randomUUID();

        when(inventoryClient.getProduct(prodId, tokenA))
                .thenReturn(new ProductSnapshot(prodId, "SKU-500", "Gearbox", new BigDecimal("75.00"), true));
        when(inventoryClient.reserveStock(any(), eq(tokenA)))
                .thenReturn(new ReservationResult(resId, UUID.randomUUID(), prodId, whId, 2, "RESERVED", Instant.now().plusSeconds(900)));
        when(paymentClient.processPayment(any(), any(), eq(tokenA)))
                .thenReturn(new PaymentResult(payId, "PAY-100", UUID.randomUUID(), new BigDecimal("150.00"), "SUCCEEDED", null));
        when(paymentClient.refundPayment(eq(payId), any(), any(), eq(tokenA)))
                .thenReturn(new RefundResult(UUID.randomUUID(), payId, "REF-100", new BigDecimal("150.00"), "SUCCEEDED"));

        var createReq = new CreateOrderRequest(List.of(new OrderItemRequest(prodId, whId, 2)), "USD");
        String idemKey = "order-" + UUID.randomUUID();

        // Create order -> 201 CONFIRMED
        MvcResult createRes = mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.totalAmount").value(150.00))
                .andReturn();

        String orderId = objectMapper.readTree(createRes.getResponse().getContentAsString()).at("/data/id").asText();
        String orderNumber = objectMapper.readTree(createRes.getResponse().getContentAsString()).at("/data/orderNumber").asText();

        // Duplicate idempotency key returns 200 OK
        mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));

        // Ownership enforcement: Customer B gets 403
        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // Admin can view by orderNumber
        mockMvc.perform(get("/api/v1/orders/number/" + orderNumber)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(orderId));

        // Customer A cancels paid order -> refunds payment & releases reservation
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CancelOrderRequest("No longer needed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        verify(paymentClient).refundPayment(eq(payId), any(), any(), eq(tokenA));
        verify(inventoryClient).releaseReservation(resId, tokenA);
    }

    @Test
    void insufficientInventoryReturns409AndMarksOrderFailed() throws Exception {
        UUID customer = UUID.randomUUID();
        String token = tokenFor(customer, "CUSTOMER");
        UUID prodId = UUID.randomUUID();
        UUID whId = UUID.randomUUID();

        when(inventoryClient.getProduct(prodId, token))
                .thenReturn(new ProductSnapshot(prodId, "SKU-600", "Motor", new BigDecimal("100.00"), true));
        when(inventoryClient.reserveStock(any(), eq(token)))
                .thenThrow(new InventoryReservationException("Insufficient stock", HttpStatus.CONFLICT));

        var req = new CreateOrderRequest(List.of(new OrderItemRequest(prodId, whId, 5)), "USD");

        mockMvc.perform(post("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("Idempotency-Key", "fail-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVENTORY_RESERVATION_FAILED"));
    }

    @Test
    void rbacAndHealth() throws Exception {
        String supplierToken = tokenFor(UUID.randomUUID(), "SUPPLIER");

        mockMvc.perform(get("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + supplierToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
