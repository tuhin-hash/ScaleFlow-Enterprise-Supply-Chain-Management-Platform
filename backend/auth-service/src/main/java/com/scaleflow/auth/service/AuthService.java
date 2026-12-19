package com.scaleflow.auth.service;

import com.scaleflow.auth.domain.AuthAuditLog;
import com.scaleflow.auth.domain.RefreshToken;
import com.scaleflow.auth.domain.User;
import com.scaleflow.auth.dto.AuthDtos.*;
import com.scaleflow.auth.repository.AuthAuditLogRepository;
import com.scaleflow.auth.repository.RefreshTokenRepository;
import com.scaleflow.auth.repository.UserRepository;
import com.scaleflow.auth.security.JwtService;
import com.scaleflow.auth.security.TokenRevocationService;
import com.scaleflow.common.events.DomainEvent;
import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.InvalidTokenException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.common.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthAuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenRevocationService revocationService;
    private final EventPublisher eventPublisher;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuthAuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TokenRevocationService revocationService,
            EventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.revocationService = revocationService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            recordAudit(null, normalizedEmail, "USER_REGISTER", false, "Duplicate email");
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = new User(
                UUID.randomUUID(),
                normalizedEmail,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.role()
        );
        userRepository.save(user);
        recordAudit(user.getId(), user.getEmail(), "USER_REGISTER", true, "Role=" + user.getRole());

        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> {
                    recordAudit(null, normalizedEmail, "USER_LOGIN", false, "Unknown email");
                    return new UnauthorizedException("Invalid email or password");
                });

        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            recordAudit(user.getId(), user.getEmail(), "USER_LOGIN", false, "Bad credentials or disabled account");
            throw new UnauthorizedException("Invalid email or password");
        }

        recordAudit(user.getId(), user.getEmail(), "USER_LOGIN", true, "Login succeeded");
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = InvalidTokenException.class)
    public AuthResponse refresh(RefreshRequest request) {
        String tokenHash = sha256Hex(request.refreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));

        if (stored.isRevoked()) {
            // Refresh-token reuse detected: revoke all active refresh tokens for this user to contain session theft
            refreshTokenRepository.revokeAllActiveForUser(stored.getUserId());
            recordAudit(stored.getUserId(), null, "TOKEN_REFRESH_REUSE", false, "Revoked refresh token reused; all active sessions invalidated");
            throw new InvalidTokenException("Refresh token has been revoked; please sign in again");
        }
        if (stored.isExpired()) {
            recordAudit(stored.getUserId(), null, "TOKEN_REFRESH", false, "Refresh token expired");
            throw new InvalidTokenException("Refresh token is expired or revoked");
        }

        stored.revoke();
        refreshTokenRepository.save(stored);

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        recordAudit(user.getId(), user.getEmail(), "TOKEN_REFRESH", true, "Rotated refresh token");
        return issueTokens(user);
    }

    @Transactional
    public void logout(String accessToken, LogoutRequest request) {
        UUID userId = null;
        if (accessToken != null && !accessToken.isBlank()) {
            Claims claims = jwtService.parseAndValidate(accessToken);
            Instant expiresAt = claims.getExpiration() != null ? claims.getExpiration().toInstant() : null;
            revocationService.revokeJti(claims.getId(), expiresAt);
            userId = UUID.fromString(claims.getSubject());
        }
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            refreshTokenRepository.findByTokenHash(sha256Hex(request.refreshToken()))
                    .ifPresent(rt -> {
                        rt.revoke();
                        refreshTokenRepository.save(rt);
                    });
        }
        recordAudit(userId, null, "USER_LOGOUT", true, "Session revoked");
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toProfile(user);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = generateOpaqueToken();
        RefreshToken refreshEntity = new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                sha256Hex(rawRefreshToken),
                Instant.now().plusMillis(jwtService.getRefreshExpirationMs())
        );
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtService.getAccessExpirationSeconds(),
                toProfile(user)
        );
    }

    private void recordAudit(UUID userId, String email, String eventType, boolean success, String details) {
        String correlationId = MDC.get("correlationId");
        AuthAuditLog entry = new AuthAuditLog(userId, email, eventType, success, details, correlationId);
        auditLogRepository.save(entry);
        eventPublisher.publish(
                "auth.audit",
                DomainEvent.of(eventType, correlationId, Map.of(
                        "userId", userId != null ? userId.toString() : "",
                        "success", success,
                        "details", details
                ))
        );
    }

    private UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
