package com.scaleflow.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaleflow.auth.domain.Role;
import com.scaleflow.auth.dto.AuthDtos.LoginRequest;
import com.scaleflow.auth.dto.AuthDtos.RefreshRequest;
import com.scaleflow.auth.dto.AuthDtos.RegisterRequest;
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
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthHardeningIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Value("${scaleflow.jwt.secret}")
    private String jwtSecret;

    @Test
    void refreshTokenReuseInvalidatesAllActiveSessionsAndWrongIssuerRejected() throws Exception {
        String email = "reuse-" + UUID.randomUUID() + "@scaleflow.test";
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(
                                email, "StrongPass!123", "Reuse Tester", Role.CUSTOMER
                        ))))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andReturn();

        String rt1 = objectMapper.readTree(reg.getResponse().getContentAsString()).path("data").path("refreshToken").asText();
        String customerAccessToken = objectMapper.readTree(reg.getResponse().getContentAsString()).path("data").path("accessToken").asText();

        // Rotate rt1 -> rt2
        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(rt1))))
                .andExpect(status().isOk())
                .andReturn();
        String rt2 = objectMapper.readTree(rotated.getResponse().getContentAsString()).path("data").path("refreshToken").asText();

        // Replay old revoked rt1 -> detected as reuse, revokes rt2 as well!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(rt1))))
                .andExpect(status().isUnauthorized());

        // Legitimate rt2 is now invalidated by reuse containment!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshRequest(rt2))))
                .andExpect(status().isUnauthorized());

        // CUSTOMER cannot access /actuator/metrics
        mockMvc.perform(get("/actuator/metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerAccessToken))
                .andExpect(status().isForbidden());

        // Forged JWT with wrong issuer is rejected with 401
        String badIssuer = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer("wrong-issuer")
                .audience().add("scaleflow-api").and()
                .subject(UUID.randomUUID().toString())
                .claim("roles", "ADMIN")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + badIssuer))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanAccessActuatorMetricsAndLoginReturnsTokens() throws Exception {
        String email = "admin-m-" + UUID.randomUUID() + "@scaleflow.test";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest(
                                email, "StrongPass!123", "Metrics Admin", Role.ADMIN
                        ))))
                .andExpect(status().isCreated());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "StrongPass!123"))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(login.getResponse().getContentAsString()).path("data").path("accessToken").asText();

        mockMvc.perform(get("/actuator/metrics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
