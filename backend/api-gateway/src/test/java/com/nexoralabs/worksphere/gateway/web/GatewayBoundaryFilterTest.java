package com.nexoralabs.worksphere.gateway.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.gateway.security.JwtTokenValidator;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

class GatewayBoundaryFilterTest {
    private static final String SECRET = "worksphere-test-jwt-secret-key-at-least-32-characters";
    private GatewayBoundaryFilter filter;

    @BeforeEach
    void setUp() {
        filter = new GatewayBoundaryFilter(new JwtTokenValidator(SECRET), new ObjectMapper());
    }

    @Test
    void rejectsProtectedRequestWithoutTokenAndReturnsCorrelationId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/tasks").build());

        filter.filter(exchange, ignored -> reactor.core.publisher.Mono.empty()).block();

        assertEquals(401, exchange.getResponse().getStatusCode().value());
        assertNotNull(exchange.getResponse().getHeaders().getFirst(GatewayBoundaryFilter.CORRELATION_ID_HEADER));
        JsonNode body = json(exchange.getResponse().getBodyAsString().block());
        assertEquals("UNAUTHORIZED", body.get("errorCode").asText());
        assertFalse(body.has("exception"));
    }

    @Test
    void forwardsValidBearerTokenAndValidCorrelationId() {
        String correlationId = UUID.randomUUID().toString();
        String authorization = "Bearer " + token();
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/tasks")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .header(GatewayBoundaryFilter.CORRELATION_ID_HEADER, correlationId).build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, next -> {
            forwarded.set(next);
            return reactor.core.publisher.Mono.empty();
        }).block();

        assertEquals(authorization, forwarded.get().getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        assertEquals(correlationId, forwarded.get().getRequest().getHeaders()
                .getFirst(GatewayBoundaryFilter.CORRELATION_ID_HEADER));
        assertEquals(correlationId, exchange.getResponse().getHeaders()
                .getFirst(GatewayBoundaryFilter.CORRELATION_ID_HEADER));
    }

    @Test
    void permitsOnlyTheDocumentedLoginRouteWithoutToken() {
        MockServerWebExchange login = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/auth/login").build());
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(login, next -> {
            forwarded.set(next);
            return reactor.core.publisher.Mono.empty();
        }).block();

        assertNotNull(forwarded.get());

        MockServerWebExchange undocumentedAuthPath = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/unknown").build());
        filter.filter(undocumentedAuthPath, ignored -> reactor.core.publisher.Mono.empty()).block();
        assertEquals(401, undocumentedAuthPath.getResponse().getStatusCode().value());
    }

    @Test
    void permitsReadinessHealthProbeWithoutToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health/readiness").build());

        filter.filter(exchange, ignored -> reactor.core.publisher.Mono.empty()).block();

        assertEquals(null, exchange.getResponse().getStatusCode());
    }

    @Test
    void mapsBackendTimeoutToSafeGatewayTimeout() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/tasks")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token()).build());

        filter.filter(exchange, ignored -> reactor.core.publisher.Mono.error(new TimeoutException("internal detail")))
                .block();

        assertEquals(504, exchange.getResponse().getStatusCode().value());
        JsonNode body = json(exchange.getResponse().getBodyAsString().block());
        assertEquals("GATEWAY_TIMEOUT", body.get("errorCode").asText());
        assertFalse(body.toString().contains("internal detail"));
    }

    @Test
    void replacesMalformedCorrelationId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/auth/login")
                .header(GatewayBoundaryFilter.CORRELATION_ID_HEADER, "not-a-uuid\r\nInjected: true").build());

        filter.filter(exchange, ignored -> reactor.core.publisher.Mono.empty()).block();

        String returned = exchange.getResponse().getHeaders().getFirst(GatewayBoundaryFilter.CORRELATION_ID_HEADER);
        assertNotNull(returned);
        assertTrue(isUuid(returned));
    }

    private String token() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(UUID.randomUUID().toString()).claim("roles", List.of("MANAGER"))
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(60))).signWith(key).compact();
    }

    private JsonNode json(String body) {
        try {
            return new ObjectMapper().readTree(body);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}