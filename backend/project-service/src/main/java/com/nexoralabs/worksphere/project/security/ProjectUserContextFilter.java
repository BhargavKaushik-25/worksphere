package com.nexoralabs.worksphere.project.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.shared.api.ApiErrorResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

public class ProjectUserContextFilter extends OncePerRequestFilter {
    private static final String PROFILE_PATH = "/api/v1/employees/me";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String userServiceUrl;

    public ProjectUserContextFilter(RestTemplate restTemplate, ObjectMapper objectMapper, String userServiceUrl) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.userServiceUrl = userServiceUrl.endsWith("/")
                ? userServiceUrl.substring(0, userServiceUrl.length() - 1)
                : userServiceUrl;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return request.getRequestURI().equals("/actuator/health")
                || request.getRequestURI().startsWith("/actuator/health/")
                || authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UUID);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
            return;
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
            ResponseEntity<JsonNode> profileResponse = restTemplate.exchange(
                    userServiceUrl + PROFILE_PATH,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    JsonNode.class);
            UUID organizationId = verifiedOrganization(profileResponse.getBody(), (UUID) authentication.getPrincipal());
            if (organizationId == null || !(authentication instanceof AbstractAuthenticationToken token)) {
                writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
                return;
            }
            token.setDetails(organizationId);
        } catch (HttpClientErrorException exception) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
            return;
        } catch (HttpStatusCodeException exception) {
            writeError(request, response, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "User profile service is unavailable");
            return;
        } catch (ResourceAccessException exception) {
            writeError(request, response, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "User profile service is unavailable");
            return;
        } catch (RestClientException exception) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
            return;
        }

        chain.doFilter(request, response);
    }

    private UUID verifiedOrganization(JsonNode envelope, UUID principal) {
        if (envelope == null || !envelope.path("success").asBoolean(false)) return null;
        JsonNode profile = envelope.path("data");
        UUID authUserId = parseUuid(profile.path("authUserId").asText(null));
        UUID organizationId = parseUuid(profile.path("organizationId").asText(null));
        if (!principal.equals(authUserId) || !"ACTIVE".equals(profile.path("status").asText())
                || organizationId == null) return null;
        return organizationId;
    }

    private UUID parseUuid(String value) {
        if (value == null) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
            String errorCode, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiErrorResponse(
                false, errorCode, message, Instant.now(), status.value(), request.getRequestURI(), List.of()));
    }
}