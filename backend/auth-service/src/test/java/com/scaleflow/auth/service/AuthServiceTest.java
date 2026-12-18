package com.scaleflow.auth.service;

import com.scaleflow.auth.domain.RefreshToken;
import com.scaleflow.auth.domain.Role;
import com.scaleflow.auth.domain.User;
import com.scaleflow.auth.dto.AuthDtos.*;
import com.scaleflow.auth.repository.AuthAuditLogRepository;
import com.scaleflow.auth.repository.RefreshTokenRepository;
import com.scaleflow.auth.repository.UserRepository;
import com.scaleflow.auth.security.JwtProperties;
import com.scaleflow.auth.security.JwtService;
import com.scaleflow.auth.security.TokenRevocationService;
import com.scaleflow.common.events.EventPublisher;
import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.InvalidTokenException;
import com.scaleflow.common.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private AuthAuditLogRepository auditLogRepository;
    @Mock
    private EventPublisher eventPublisher;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private TokenRevocationService revocationService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        jwtService = new JwtService(new JwtProperties(
                "unit-test-secret-key-must-be-at-least-32-bytes-long",
                900_000L,
                604_800_000L
        ));
        revocationService = new TokenRevocationService(
                new ConcurrentMapCacheManager(TokenRevocationService.REVOKED_JTI_CACHE)
        );
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                auditLogRepository,
                passwordEncoder,
                jwtService,
                revocationService,
                eventPublisher
        );
    }

    @Test
    void register_createsUserHashesPasswordAndIssuesTokens() {
        when(userRepository.existsByEmailIgnoreCase("alice@scaleflow.io")).thenReturn(false);

        AuthResponse response = authService.register(
                new RegisterRequest("Alice@ScaleFlow.io", "StrongPass123!", "Alice Carter", Role.CUSTOMER)
        );

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.user().email()).isEqualTo("alice@scaleflow.io");
        assertThat(response.user().role()).isEqualTo(Role.CUSTOMER);
        verify(userRepository).save(any(User.class));
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        verify(auditLogRepository).save(any());
        verify(eventPublisher).publish(eq("auth.audit"), any());
    }

    @Test
    void register_duplicateEmailThrowsConflict() {
        when(userRepository.existsByEmailIgnoreCase("alice@scaleflow.io")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice@scaleflow.io", "StrongPass123!", "Alice", Role.CUSTOMER)
        )).isInstanceOf(DuplicateResourceException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void login_wrongPasswordThrowsUnauthorized() {
        User user = new User(UUID.randomUUID(), "bob@scaleflow.io", passwordEncoder.encode("CorrectPass1!"), "Bob", Role.SUPPLIER);
        when(userRepository.findByEmailIgnoreCase("bob@scaleflow.io")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("bob@scaleflow.io", "WrongPass")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_expiredTokenThrowsInvalidToken() {
        RefreshToken expired = new RefreshToken(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "some-hash",
                Instant.now().minusSeconds(60)
        );
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest("raw-token")))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void logout_revokesAccessJtiInCache() {
        User user = new User(UUID.randomUUID(), "carol@scaleflow.io", passwordEncoder.encode("Pass1234!"), "Carol", Role.ADMIN);
        String jwt = jwtService.generateAccessToken(user);
        String jti = jwtService.parseAndValidate(jwt).getId();

        authService.logout(jwt, null);

        assertThat(revocationService.isRevoked(jti)).isTrue();
    }
}
