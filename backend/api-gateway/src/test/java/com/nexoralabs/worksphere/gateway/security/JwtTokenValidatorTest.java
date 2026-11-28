package com.nexoralabs.worksphere.gateway.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtTokenValidatorTest {
    private static final String SECRET = "worksphere-test-jwt-secret-key-at-least-32-characters";
    private JwtTokenValidator validator;

    @BeforeEach
    void setUp() {
        validator = new JwtTokenValidator(SECRET);
    }

    @Test
    void acceptsValidSignedAccessToken() {
        assertDoesNotThrow(() -> validator.validateBearerToken("Bearer " + token(SECRET,
                Instant.now().plusSeconds(60), UUID.randomUUID().toString(), List.of("MANAGER"))));
    }

    @Test
    void rejectsExpiredAccessToken() {
        assertThrows(JwtTokenValidator.InvalidAccessTokenException.class,
                () -> validator.validateBearerToken("Bearer " + token(SECRET,
                        Instant.now().minusSeconds(10), UUID.randomUUID().toString(), List.of("MANAGER"))));
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        assertThrows(JwtTokenValidator.InvalidAccessTokenException.class,
                () -> validator.validateBearerToken("Bearer " + token("different-test-signing-key-with-at-least-32-characters",
                        Instant.now().plusSeconds(60), UUID.randomUUID().toString(), List.of("MANAGER"))));
    }

    @Test
    void rejectsMissingBearerPrefix() {
        assertThrows(JwtTokenValidator.InvalidAccessTokenException.class,
                () -> validator.validateBearerToken("not-a-bearer-token"));
    }

    private String token(String secret, Instant expiresAt, String subject, List<String> roles) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(subject).claim("roles", roles).issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt)).signWith(key).compact();
    }
}