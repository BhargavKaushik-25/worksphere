package com.nexoralabs.worksphere.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class BearerJwtAuthenticationFilterTest {

    private static final String SECRET = "shared-test-secret-that-is-at-least-32-characters";
    private static final String WRONG_SECRET = "different-test-secret-that-is-at-least-32-chars";

    private final BearerJwtAuthenticationFilter filter = new BearerJwtAuthenticationFilter(SECRET);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validTokenPopulatesUuidPrincipalAndRoleAuthorities() throws Exception {
        UUID userId = UUID.randomUUID();
        MockHttpServletRequest request = request(token(SECRET, userId, List.of("USER", "ADMIN"),
                Instant.now().plusSeconds(60)));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertEquals(userId, authentication.getPrincipal());
        assertEquals(List.of("ROLE_USER", "ROLE_ADMIN"),
                authentication.getAuthorities().stream().map(Object::toString).toList());
    }

    @Test
    void expiredTokenRemainsUnauthenticated() throws Exception {
        MockHttpServletRequest request = request(token(SECRET, UUID.randomUUID(), List.of("USER"),
                Instant.now().minusSeconds(60)));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void malformedTokenRemainsUnauthenticated() throws Exception {
        MockHttpServletRequest request = request("not-a-jwt");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void wrongKeyTokenRemainsUnauthenticated() throws Exception {
        MockHttpServletRequest request = request(token(WRONG_SECRET, UUID.randomUUID(), List.of("USER"),
                Instant.now().plusSeconds(60)));

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private MockHttpServletRequest request(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        return request;
    }

    private String token(String secret, UUID userId, List<String> roles, Instant expiration) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("roles", roles)
                .issuedAt(Date.from(now)).expiration(Date.from(expiration)).signWith(key).compact();
    }
}