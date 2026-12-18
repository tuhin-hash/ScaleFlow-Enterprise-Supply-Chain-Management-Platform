package com.scaleflow.shipment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.shipment.client.InventoryClient;
import com.scaleflow.shipment.client.OrderClient;
import com.scaleflow.shipment.client.OrderClient.OrderSummary;
import com.scaleflow.shipment.client.SupplierClient;
import com.scaleflow.shipment.domain.ShipmentStatus;
import com.scaleflow.shipment.domain.ShipmentType;
import com.scaleflow.shipment.dto.ShipmentDtos.AdvanceStatusRequest;
import com.scaleflow.shipment.dto.ShipmentDtos.CreateShipmentRequest;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShipmentControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private OrderClient orderClient;
    @MockitoBean private SupplierClient supplierClient;
    @MockitoBean private InventoryClient inventoryClient;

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
    void customerOrderShipmentTrackingAndRbac() throws Exception {
        UUID customerA = UUID.randomUUID();
        UUID customerB = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        String whToken = tokenFor(UUID.randomUUID(), "WAREHOUSE_MANAGER");
        String custAToken = tokenFor(customerA, "CUSTOMER");
        String custBToken = tokenFor(customerB, "CUSTOMER");
        String supportToken = tokenFor(UUID.randomUUID(), "SUPPORT");

        when(orderClient.getOrder(orderId, whToken)).thenReturn(new OrderSummary(orderId, customerA, "CONFIRMED"));

        MvcResult res = mockMvc.perform(post("/api/v1/shipments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + whToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateShipmentRequest(
                                ShipmentType.CUSTOMER_ORDER, orderId, null,
                                "WH-BLR", "Bengaluru, IN", "BlueDart", "BD-10001", LocalDate.now().plusDays(3)
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andReturn();
        String shipmentId = objectMapper.readTree(res.getResponse().getContentAsString()).at("/data/id").asText();

        // Invalid transition CREATED -> DELIVERED rejected
        mockMvc.perform(post("/api/v1/shipments/" + shipmentId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + whToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdvanceStatusRequest(ShipmentStatus.DELIVERED, "Dest", "Skip"))))
                .andExpect(status().isConflict());

        // Valid transition CREATED -> READY_FOR_PICKUP
        mockMvc.perform(post("/api/v1/shipments/" + shipmentId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + whToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdvanceStatusRequest(ShipmentStatus.READY_FOR_PICKUP, "WH-BLR", "Packed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY_FOR_PICKUP"));

        // Customer A and SUPPORT can view; Customer B gets 403
        mockMvc.perform(get("/api/v1/shipments/tracking/BD-10001").header(HttpHeaders.AUTHORIZATION, "Bearer " + custAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trackingHistory.length()").value(2));

        mockMvc.perform(get("/api/v1/shipments/order/" + orderId).header(HttpHeaders.AUTHORIZATION, "Bearer " + supportToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/shipments/" + shipmentId).header(HttpHeaders.AUTHORIZATION, "Bearer " + custBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuatorHealthIsUp() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }
}
