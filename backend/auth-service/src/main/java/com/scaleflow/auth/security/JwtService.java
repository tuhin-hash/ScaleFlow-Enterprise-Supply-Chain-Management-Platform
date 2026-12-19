package com.scaleflow.auth.security;

import com.scaleflow.auth.domain.User;
import com.scaleflow.common.exception.InvalidTokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    public static final String ISSUER = "scaleflow-auth";
    public static final String AUDIENCE = "scaleflow-api";

    private final JwtProperties properties;
    private final SecretKey signingKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(properties.accessExpirationMs());
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(ISSUER)
                .audience().add(AUDIENCE).and()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("roles", user.getRole().name())
                .claim("typ", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(ISSUER)
                    .requireAudience(AUDIENCE)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String role = claims.get("roles", String.class);
            if (claims.getSubject() == null || claims.getSubject().isBlank() || role == null || role.isBlank()) {
                throw new InvalidTokenException("Invalid JWT claims");
            }
            return claims;
        } catch (JwtException | IllegalArgumentException ex) {
            throw new InvalidTokenException("Invalid or expired JWT token");
        }
    }

    public long getAccessExpirationSeconds() {
        return properties.accessExpirationMs() / 1000;
    }

    public long getRefreshExpirationMs() {
        return properties.refreshExpirationMs();
    }
}
