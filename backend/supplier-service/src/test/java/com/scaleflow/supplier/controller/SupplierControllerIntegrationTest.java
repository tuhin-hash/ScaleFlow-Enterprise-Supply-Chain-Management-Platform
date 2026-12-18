package com.scaleflow.supplier.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.supplier.domain.AvailabilityStatus;
import com.scaleflow.supplier.dto.SupplierDtos.*;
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
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SupplierControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Value("${scaleflow.jwt.secret}")
    private String jwtSecret;

    private String tokenFor(String role) {
        return Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("roles", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void supplierCatalogueAndPurchaseOrderLifecycleWithRbac() throws Exception {
        String procToken = tokenFor("PROCUREMENT_MANAGER");
        String whToken = tokenFor("WAREHOUSE_MANAGER");
        String custToken = tokenFor("CUSTOMER");

        // Customer forbidden
        mockMvc.perform(get("/api/v1/suppliers").header(HttpHeaders.AUTHORIZATION, "Bearer " + custToken))
                .andExpect(status().isForbidden());

        // Register supplier
        var supReq = new CreateSupplierRequest("SUP-IND-01", "Bharat Steel", "Rao", "rao@bsteel.in", "+91-9800000000", "Plot 12", "Pune", "MH", "India", "411001");
        MvcResult supRes = mockMvc.perform(post("/api/v1/suppliers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + procToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(supReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.supplierCode").value("SUP-IND-01"))
                .andReturn();
        UUID supplierId = UUID.fromString(objectMapper.readTree(supRes.getResponse().getContentAsString()).at("/data/id").asText());

        // Search supplier
        mockMvc.perform(get("/api/v1/suppliers?companyName=bharat&city=pune&status=ACTIVE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + whToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // Add product to supplier catalogue
        UUID productId = UUID.randomUUID();
        MvcResult catRes = mockMvc.perform(post("/api/v1/suppliers/" + supplierId + "/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + procToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AddSupplierProductRequest(
                                productId, "BS-PUMP-9", new BigDecimal("45.00"), 5, 4, AvailabilityStatus.AVAILABLE
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID supProdId = UUID.fromString(objectMapper.readTree(catRes.getResponse().getContentAsString()).at("/data/id").asText());

        // Create PO -> Submit -> Acknowledge -> Receive
        MvcResult poRes = mockMvc.perform(post("/api/v1/purchase-orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + procToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreatePurchaseOrderRequest(
                                supplierId, LocalDate.now().plusDays(5), "USD", "Restock",
                                List.of(new PurchaseOrderItemInput(supProdId, "Industrial Pump", 10))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String poId = objectMapper.readTree(poRes.getResponse().getContentAsString()).at("/data/id").asText();
        String poItemId = objectMapper.readTree(poRes.getResponse().getContentAsString()).at("/data/items/0/id").asText();

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/submit").header(HttpHeaders.AUTHORIZATION, "Bearer " + procToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("SUBMITTED"));

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/acknowledge").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor("SUPPLIER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("ACKNOWLEDGED"));

        mockMvc.perform(post("/api/v1/purchase-orders/" + poId + "/receive")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + whToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ReceiveItemsRequest(
                                List.of(new ReceivedItemQuantity(UUID.fromString(poItemId), 10)), "Full delivery"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RECEIVED"));
    }

    @Test
    void actuatorHealthIsUp() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }
}
