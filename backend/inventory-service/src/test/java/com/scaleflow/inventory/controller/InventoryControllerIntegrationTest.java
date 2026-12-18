package com.scaleflow.inventory.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.inventory.dto.InventoryDtos.*;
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
class InventoryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${scaleflow.jwt.secret}")
    private String jwtSecret;

    private String tokenForRole(String role) {
        return Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("roles", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void fullCatalogWarehouseAndReservationFlowWithRbac() throws Exception {
        String managerToken = tokenForRole("WAREHOUSE_MANAGER");
        String customerToken = tokenForRole("CUSTOMER");

        // Customer cannot create categories
        mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCategoryRequest("FORBID", "Forbidden", null))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        // Warehouse manager creates category
        MvcResult catRes = mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateCategoryRequest("VALVES", "Industrial Valves", "Flow control"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID categoryId = UUID.fromString(objectMapper.readTree(catRes.getResponse().getContentAsString()).at("/data/id").asText());

        // Warehouse manager creates product
        MvcResult prodRes = mockMvc.perform(post("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProductRequest(
                                "VLV-001", "Gate Valve 2in", "Stainless steel", categoryId, new BigDecimal("125.50")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sku").value("VLV-001"))
                .andReturn();
        UUID productId = UUID.fromString(objectMapper.readTree(prodRes.getResponse().getContentAsString()).at("/data/id").asText());

        // Customer searches product catalog
        mockMvc.perform(get("/api/v1/products?query=valve&page=0&size=10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // Warehouse manager creates warehouse
        MvcResult whRes = mockMvc.perform(post("/api/v1/warehouses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWarehouseRequest("WH-BLR", "Bengaluru Hub", "Bengaluru, IN"))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID warehouseId = UUID.fromString(objectMapper.readTree(whRes.getResponse().getContentAsString()).at("/data/id").asText());

        // Adjust stock +20
        mockMvc.perform(post("/api/v1/inventory/adjust")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StockAdjustmentRequest(productId, warehouseId, 20, 5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableQty").value(20));

        // Reserve 6 units
        MvcResult resResult = mockMvc.perform(post("/api/v1/inventory/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReserveStockRequest(UUID.randomUUID(), productId, warehouseId, 6, 15))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("RESERVED"))
                .andReturn();
        UUID reservationId = UUID.fromString(objectMapper.readTree(resResult.getResponse().getContentAsString()).at("/data/id").asText());

        // Release reservation -> stock returns to 20
        mockMvc.perform(post("/api/v1/inventory/reservations/" + reservationId + "/release")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RELEASED"));

        mockMvc.perform(get("/api/v1/inventory/" + productId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAvailable").value(20))
                .andExpect(jsonPath("$.data.totalReserved").value(0));
    }

    @Test
    void actuatorHealthIsAccessible() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
