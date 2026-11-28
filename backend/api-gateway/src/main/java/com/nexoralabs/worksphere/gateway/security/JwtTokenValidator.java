package com.nexoralabs.worksphere.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenValidator {
    private final SecretKey signingKey;

    public JwtTokenValidator(@Value("${auth.jwt.secret:}") String secret) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("AUTH_JWT_SECRET must contain at least 32 characters");
        }
        signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public void validateBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")
                || authorizationHeader.length() <= "Bearer ".length()) {
            throw new InvalidAccessTokenException();
        }
        String token = authorizationHeader.substring("Bearer ".length());
        try {
            Claims claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
            UUID.fromString(claims.getSubject());
            if (claims.getExpiration() == null || !claims.getExpiration().toInstant().isAfter(Instant.now())
                    || !(claims.get("roles") instanceof Collection<?> roles)
                    || roles.stream().anyMatch(role -> !(role instanceof String))) {
                throw new InvalidAccessTokenException();
            }
        } catch (JwtException | IllegalArgumentException exception) {
            throw new InvalidAccessTokenException();
        }
    }

    public static final class InvalidAccessTokenException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}