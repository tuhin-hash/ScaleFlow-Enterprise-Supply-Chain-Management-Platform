package com.scaleflow.notification.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.notification.domain.NotificationChannel;
import com.scaleflow.notification.dto.NotificationDtos.*;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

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
    void healthEndpointIsAccessible() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void recipientNotificationsOwnershipUnreadCountAndMarkRead() throws Exception {
        UUID customerA = UUID.randomUUID();
        UUID customerB = UUID.randomUUID();
        String adminToken = tokenFor(UUID.randomUUID(), "ADMIN");
        String tokenA = tokenFor(customerA, "CUSTOMER");
        String tokenB = tokenFor(customerB, "CUSTOMER");

        // Admin dispatches in-app notification for customerA
        CreateNotificationRequest req = new CreateNotificationRequest(
                customerA, null, "ORDER_CONFIRMED", NotificationChannel.IN_APP,
                null, null, "Order Confirmed", "Your order ORD-200 is confirmed",
                "ORDER", UUID.randomUUID(), 3, null
        );
        MvcResult created = mockMvc.perform(post("/api/v1/notifications/internal/dispatch")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .header("Idempotency-Key", "int-disp-" + customerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SENT"))
                .andReturn();

        String notifId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // CustomerA sees unread count = 1
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1));

        // CustomerB cannot mark CustomerA's notification as read (IDOR protection)
        mockMvc.perform(post("/api/v1/notifications/" + notifId + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // CustomerA marks as read
        mockMvc.perform(post("/api/v1/notifications/" + notifId + "/read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READ"));

        // Unread count is now 0
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
    }

    @Test
    void templateAdministrationRbacPreviewAndEventProcessing() throws Exception {
        String adminToken = tokenFor(UUID.randomUUID(), "ADMIN");
        String customerToken = tokenFor(UUID.randomUUID(), "CUSTOMER");

        // Customer cannot create templates
        CreateTemplateRequest tplReq = new CreateTemplateRequest(
                "SHIPMENT_DELIVERED_EMAIL",
                "Shipment Delivered Email",
                NotificationChannel.EMAIL,
                "Shipment {{shipmentNumber}} Delivered",
                "Your shipment {{shipmentNumber}} has been delivered."
        );
        mockMvc.perform(post("/api/v1/notifications/templates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tplReq)))
                .andExpect(status().isForbidden());

        // Admin creates template
        MvcResult createdTpl = mockMvc.perform(post("/api/v1/notifications/templates")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tplReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.templateCode").value("SHIPMENT_DELIVERED_EMAIL"))
                .andReturn();

        String tplId = objectMapper.readTree(createdTpl.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // Preview rendered template
        mockMvc.perform(post("/api/v1/notifications/templates/" + tplId + "/preview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PreviewTemplateRequest(Map.of("shipmentNumber", "SHP-999")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subject").value("Shipment SHP-999 Delivered"));

        // Deactivate and reactivate
        mockMvc.perform(post("/api/v1/notifications/templates/" + tplId + "/deactivate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(post("/api/v1/notifications/templates/" + tplId + "/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));

        // Internal event endpoint processes payment.failed with simulated failure, then retry succeeds
        UUID recipientId = UUID.randomUUID();
        NotificationEventRequest evt = new NotificationEventRequest(
                UUID.randomUUID(), "payment.failed", recipientId, "buyer@example.com",
                NotificationChannel.EMAIL, Map.of("orderNumber", "ORD-55"), EmailSimulationMode.FAILURE
        );
        MvcResult evtRes = mockMvc.perform(post("/api/v1/notifications/internal/events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(evt)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andReturn();

        String failedId = objectMapper.readTree(evtRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/notifications/internal/" + failedId + "/retry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .param("simulationMode", "SUCCESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SENT"));
    }
}
