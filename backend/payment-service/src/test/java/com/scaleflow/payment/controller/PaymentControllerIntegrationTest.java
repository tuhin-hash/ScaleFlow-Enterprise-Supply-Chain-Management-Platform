package com.scaleflow.payment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.payment.domain.PaymentMethod;
import com.scaleflow.payment.dto.PaymentDtos.CreatePaymentRequest;
import com.scaleflow.payment.dto.PaymentDtos.RefundRequest;
import com.scaleflow.payment.dto.PaymentDtos.SimulationMode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void paymentIdempotencyOwnershipTransactionsAndRefundFlow() throws Exception {
        UUID customerA = UUID.randomUUID();
        UUID customerB = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        String tokenA = tokenFor(customerA, "CUSTOMER");
        String tokenB = tokenFor(customerB, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");
        String idemKey = "pay-" + UUID.randomUUID();

        var req = new CreatePaymentRequest(orderId, new BigDecimal("120.00"), "USD", PaymentMethod.SIMULATED_CARD, SimulationMode.SUCCESS);

        MvcResult res = mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andReturn();

        String paymentId = objectMapper.readTree(res.getResponse().getContentAsString()).at("/data/id").asText();

        // Duplicate idempotency replay -> 200 OK
        mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(paymentId));

        // Ownership enforcement: Customer B -> 403
        mockMvc.perform(get("/api/v1/payments/" + paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Admin can lookup by orderId and view transactions
        mockMvc.perform(get("/api/v1/payments/order/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(paymentId));

        mockMvc.perform(get("/api/v1/payments/" + paymentId + "/transactions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // Partial refund (50.00) -> PARTIALLY_REFUNDED
        mockMvc.perform(post("/api/v1/payments/" + paymentId + "/refund")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", "ref-1-" + paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefundRequest(new BigDecimal("50.00"), "Partial", SimulationMode.SUCCESS))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        mockMvc.perform(get("/api/v1/payments/" + paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIALLY_REFUNDED"));

        // Remaining refund (70.00) -> REFUNDED
        mockMvc.perform(post("/api/v1/payments/" + paymentId + "/refund")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .header("Idempotency-Key", "ref-2-" + paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefundRequest(new BigDecimal("70.00"), "Rest", SimulationMode.SUCCESS))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        mockMvc.perform(get("/api/v1/payments/" + paymentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"));
    }

    @Test
    void actuatorHealthIsAccessible() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
