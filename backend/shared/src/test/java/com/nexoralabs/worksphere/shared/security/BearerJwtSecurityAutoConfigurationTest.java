package com.nexoralabs.worksphere.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.shared.api.ApiErrorResponse;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(
        classes = BearerJwtSecurityAutoConfigurationTest.TestApplication.class,
        properties = {
                "worksphere.security.jwt.enabled=true",
                "auth.jwt.secret=shared-test-secret-that-is-at-least-32-characters"
        })
@AutoConfigureMockMvc
class BearerJwtSecurityAutoConfigurationTest {

    private static final String SECRET = "shared-test-secret-that-is-at-least-32-characters";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessDeniedHandler accessDeniedHandler;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void unauthenticatedRequestReturnsApiErrorResponse() throws Exception {
        mockMvc.perform(get("/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication is required"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/probe"))
                .andExpect(jsonPath("$.violations").isEmpty());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isNotFound());
    }

    @Test
    void validJwtProvidesUuidPrincipalAndRoleAuthority() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(get("/probe").header("Authorization", "Bearer " + token(userId, List.of("USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principal").value(userId.toString()))
                .andExpect(jsonPath("$.authorities[0]").value("ROLE_USER"));
    }

    @Test
    void invalidJwtIsUnauthorized() throws Exception {
        mockMvc.perform(get("/probe").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void forbiddenHandlerReturnsSafeApiErrorResponse() throws Exception {
        org.springframework.mock.web.MockHttpServletRequest request =
            new org.springframework.mock.web.MockHttpServletRequest();
        request.setRequestURI("/probe");
        org.springframework.mock.web.MockHttpServletResponse response =
                new org.springframework.mock.web.MockHttpServletResponse();

        accessDeniedHandler.handle(request, response, new AccessDeniedException("internal details"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
        ApiErrorResponse error = objectMapper.readValue(response.getContentAsByteArray(), ApiErrorResponse.class);
        assertThat(error.success()).isFalse();
        assertThat(error.errorCode()).isEqualTo("FORBIDDEN");
        assertThat(error.message()).isEqualTo("Access is denied");
        assertThat(error.status()).isEqualTo(403);
        assertThat(error.path()).isEqualTo("/probe");
        assertThat(error.violations()).isEmpty();
        assertThat(error.timestamp()).isNotNull();
    }

    private String token(UUID userId, List<String> roles) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("roles", roles)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(60))).signWith(key).compact();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import(ProbeController.class)
    static class TestApplication {
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe")
        Map<String, Object> probe(org.springframework.security.core.Authentication authentication) {
            return Map.of(
                    "principal", authentication.getPrincipal().toString(),
                    "authorities", authentication.getAuthorities().stream().map(Object::toString).toList());
        }
    }
}