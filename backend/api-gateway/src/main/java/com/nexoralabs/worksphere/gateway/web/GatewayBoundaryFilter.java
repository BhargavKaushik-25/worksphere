package com.nexoralabs.worksphere.gateway.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.gateway.security.JwtTokenValidator;
import com.nexoralabs.worksphere.gateway.security.JwtTokenValidator.InvalidAccessTokenException;
import java.net.ConnectException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayBoundaryFilter implements WebFilter {
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    private final JwtTokenValidator tokenValidator;
    private final ObjectMapper objectMapper;

    public GatewayBoundaryFilter(JwtTokenValidator tokenValidator, ObjectMapper objectMapper) {
        this.tokenValidator = tokenValidator;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = correlationId(exchange.getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER));
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(CORRELATION_ID_HEADER, correlationId))
                .build();
        ServerWebExchange correlatedExchange = exchange.mutate().request(request).build();
        correlatedExchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId);
        correlatedExchange.getResponse().beforeCommit(() -> {
            correlatedExchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId);
            return Mono.empty();
        });

        if (request.getMethod() == HttpMethod.OPTIONS || isPublicPath(request)) {
            return forward(correlatedExchange, chain, correlationId);
        }

        try {
            tokenValidator.validateBearerToken(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        } catch (InvalidAccessTokenException exception) {
            return writeError(correlatedExchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "A valid access token is required", correlationId);
        }
        return forward(correlatedExchange, chain, correlationId);
    }

    private Mono<Void> forward(ServerWebExchange exchange, WebFilterChain chain, String correlationId) {
        return chain.filter(exchange).onErrorResume(exception -> {
            HttpStatus status = transportStatus(exception);
            String code = status == HttpStatus.GATEWAY_TIMEOUT ? "GATEWAY_TIMEOUT"
                    : status == HttpStatus.SERVICE_UNAVAILABLE ? "SERVICE_UNAVAILABLE" : "BAD_GATEWAY";
            String message = status == HttpStatus.GATEWAY_TIMEOUT ? "A backend service timed out"
                    : status == HttpStatus.SERVICE_UNAVAILABLE ? "A backend service is unavailable"
                    : "A backend service request failed";
            return writeError(exchange, status, code, message, correlationId);
        });
    }

    private HttpStatus transportStatus(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException
                    || cause instanceof io.netty.handler.timeout.ReadTimeoutException
                    || cause instanceof io.netty.handler.timeout.WriteTimeoutException) {
                return HttpStatus.GATEWAY_TIMEOUT;
            }
            if (cause instanceof ConnectException
                    || cause instanceof io.netty.channel.ConnectTimeoutException) {
                return HttpStatus.SERVICE_UNAVAILABLE;
            }
        }
        return HttpStatus.BAD_GATEWAY;
    }

    private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String errorCode,
            String message, String correlationId) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.empty();
        }
        GatewayErrorResponse body = new GatewayErrorResponse(false, errorCode, message, Instant.now(),
                status.value(), exchange.getRequest().getPath().value(), List.of());
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException exception) {
            bytes = ("{\"success\":false,\"errorCode\":\"" + errorCode
                    + "\",\"message\":\"" + message + "\"}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        exchange.getResponse().getHeaders().setContentLength(bytes.length);
        exchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private boolean isPublicPath(ServerHttpRequest request) {
        String path = request.getPath().value();
        if (request.getMethod() == HttpMethod.GET && (path.equals("/actuator/health")
            || path.startsWith("/actuator/health/"))) {
            return true;
        }
        if (request.getMethod() != HttpMethod.POST) {
            return false;
        }
        return path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/refresh-token")
                || path.equals("/api/v1/auth/logout");
    }

    private String correlationId(String candidate) {
        if (candidate != null) {
            try {
                return UUID.fromString(candidate).toString();
            } catch (IllegalArgumentException ignored) {
                // Replace untrusted values so response headers and logs remain safe.
            }
        }
        return UUID.randomUUID().toString();
    }

    public record GatewayErrorResponse(boolean success, String errorCode, String message,
            Instant timestamp, int status, String path, List<Object> violations) { }
}