package com.nexoralabs.worksphere.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "auth.jwt.secret=" + GatewayProtectedRouteIntegrationTest.SECRET)
class GatewayProtectedRouteIntegrationTest {
    static final String SECRET = "worksphere-gateway-integration-secret-at-least-32-characters";
    private static final String TASK_RESPONSE = "{\"success\":true,\"message\":\"Task retrieved\","
            + "\"data\":{\"id\":\"gateway-test-task\"}}";
    private static HttpServer taskServiceStub;
    private static final AtomicReference<CapturedRequest> CAPTURED_REQUEST = new AtomicReference<>();

    @Autowired WebTestClient webTestClient;

    @DynamicPropertySource
    static void serviceRoutes(DynamicPropertyRegistry registry) {
        startTaskServiceStub();
        registry.add("worksphere.services.task.uri",
                () -> "http://127.0.0.1:" + taskServiceStub.getAddress().getPort());
    }

    @BeforeEach
    void clearCapturedRequest() {
        CAPTURED_REQUEST.set(null);
    }

    @AfterAll
    static void stopTaskServiceStub() {
        if (taskServiceStub != null) {
            taskServiceStub.stop(0);
        }
    }

    @Test
    void authenticatedProtectedTaskRequestPassesThroughGatewayToTaskService() {
        UUID userId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        String authorization = "Bearer " + token(userId);
        String correlationId = UUID.randomUUID().toString();

        webTestClient.get().uri("/api/v1/tasks/{taskId}", taskId)
                .header("Authorization", authorization)
                .header("X-Correlation-Id", correlationId)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Correlation-Id", correlationId)
                .expectBody().jsonPath("$.success").isEqualTo(true)
                .jsonPath("$.data.id").isEqualTo("gateway-test-task");

        CapturedRequest captured = CAPTURED_REQUEST.get();
        assertNotNull(captured);
        assertEquals("GET", captured.method());
        assertEquals("/api/v1/tasks/" + taskId, captured.path());
        assertEquals(authorization, captured.authorization());
        assertEquals(correlationId, captured.correlationId());
    }

    @Test
    void gatewayRejectsMissingTokenBeforeCallingProtectedTaskService() {
        webTestClient.get().uri("/api/v1/tasks/{taskId}", UUID.randomUUID())
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.errorCode").isEqualTo("UNAUTHORIZED");

        assertNull(CAPTURED_REQUEST.get());
    }

    private static synchronized void startTaskServiceStub() {
        if (taskServiceStub != null) {
            return;
        }
        try {
            taskServiceStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            taskServiceStub.createContext("/api/v1/tasks/", GatewayProtectedRouteIntegrationTest::respondWithTask);
            taskServiceStub.start();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start task-service test stub", exception);
        }
    }

    private static void respondWithTask(HttpExchange exchange) throws IOException {
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        CAPTURED_REQUEST.set(new CapturedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
            authorization,
                exchange.getRequestHeaders().getFirst("X-Correlation-Id")));
        boolean authenticated = authorization != null && authorization.startsWith("Bearer ");
        int status = authenticated ? 200 : 401;
        byte[] response = (authenticated ? TASK_RESPONSE : "{\"success\":false,\"errorCode\":\"UNAUTHORIZED\"}")
            .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (var responseBody = exchange.getResponseBody()) {
            responseBody.write(response);
        }
    }

    private String token(UUID userId) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("roles", List.of("MANAGER"))
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(60))).signWith(key).compact();
    }

    private record CapturedRequest(String method, String path, String authorization, String correlationId) { }
}