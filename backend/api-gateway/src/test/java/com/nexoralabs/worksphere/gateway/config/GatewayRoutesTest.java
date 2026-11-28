package com.nexoralabs.worksphere.gateway.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "auth.jwt.secret=worksphere-test-jwt-secret-key-at-least-32-characters")
class GatewayRoutesTest {
    @Autowired RouteLocator routes;
    @Autowired WebTestClient webTestClient;

    @Test
    void routesOnlyVerifiedControllerPathsAndMethods() {
        List<Route> configuredRoutes = routes.getRoutes().collectList().block(Duration.ofSeconds(5));
        assertNotNull(configuredRoutes);
        assertEquals(4, configuredRoutes.size());
        assertEquals(URI.create("http://localhost:8081"), route(configuredRoutes, "auth-service").getUri());
        assertEquals(URI.create("http://localhost:8082"), route(configuredRoutes, "user-service").getUri());
        assertEquals(URI.create("http://localhost:8083"), route(configuredRoutes, "project-service").getUri());
        assertEquals(URI.create("http://localhost:8084"), route(configuredRoutes, "task-service").getUri());

        assertRouted(configuredRoutes, "auth-service", HttpMethod.POST, "/api/v1/auth/login");
        assertRouted(configuredRoutes, "auth-service", HttpMethod.GET, "/api/v1/auth/me");
        assertRouted(configuredRoutes, "user-service", HttpMethod.POST, "/api/v1/organizations/" + UUID.randomUUID() + "/employees");
        assertRouted(configuredRoutes, "user-service", HttpMethod.PATCH, "/api/v1/employees/me");
        assertRouted(configuredRoutes, "project-service", HttpMethod.PATCH,
            "/api/v1/projects/" + UUID.randomUUID() + "/status");
        assertRouted(configuredRoutes, "task-service", HttpMethod.PUT,
            "/api/v1/tasks/" + UUID.randomUUID() + "/assign");
        assertNotRouted(configuredRoutes, HttpMethod.POST,
            "/api/v1/tasks/" + UUID.randomUUID() + "/comments");
        assertNotRouted(configuredRoutes, HttpMethod.DELETE,
            "/api/v1/tasks/" + UUID.randomUUID());
    }

    @Test
    void allowsCorsPreflightFromConfiguredFrontendOrigin() {
        webTestClient.options().uri("/api/v1/tasks")
                .header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type,x-correlation-id")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:4200");
    }

    private void assertRouted(List<Route> routes, String routeId, HttpMethod method, String path) {
        Route route = route(routes, routeId);
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.method(method, path).build());
        assertTrue(Boolean.TRUE.equals(Mono.from(route.getPredicate().apply(exchange)).block(Duration.ofSeconds(1))),
            routeId + " should match " + method + " " + path);
    }

    private Route route(List<Route> routes, String routeId) {
        return routes.stream().filter(candidate -> candidate.getId().equals(routeId)).findFirst().orElseThrow();
    }

    private void assertNotRouted(List<Route> routes, HttpMethod method, String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.method(method, path).build());
        assertFalse(routes.stream().anyMatch(route -> Boolean.TRUE.equals(
                        Mono.from(route.getPredicate().apply(exchange)).block(Duration.ofSeconds(1)))),
                "No route should match " + method + " " + path);
    }
}