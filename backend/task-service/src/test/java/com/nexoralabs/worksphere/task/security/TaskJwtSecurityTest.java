package com.nexoralabs.worksphere.task.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexoralabs.worksphere.shared.security.BearerJwtAutoConfiguration;
import com.nexoralabs.worksphere.task.api.TaskController;
import com.nexoralabs.worksphere.task.api.TaskDtos;
import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.service.TaskService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = TaskController.class, properties = {
        "worksphere.security.jwt.enabled=true",
        "auth.jwt.secret=task-service-test-secret-key-at-least-32-bytes"
})
@Import(BearerJwtAutoConfiguration.class)
class TaskJwtSecurityTest {
    private static final String JWT_SECRET = "task-service-test-secret-key-at-least-32-bytes";

    @Autowired MockMvc mockMvc;
    @MockitoBean TaskService taskService;

    @Test
    void missingBearerTokenReturnsSharedJsonUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/tasks/{taskId}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(taskService);
    }

    @Test
    void invalidBearerTokenReturnsSharedJsonUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/tasks/{taskId}", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(taskService);
    }

    @Test
    void authServiceJwtReachesTaskControllerWithUuidPrincipalAndRole() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        String authorization = "Bearer " + token(userId, organizationId);
        when(taskService.get(eq(taskId), any(Authentication.class), eq(authorization)))
                .thenReturn(new TaskDtos.TaskResponse(taskId, organizationId, UUID.randomUUID(), null,
                        UUID.randomUUID(), "Prepare release", null, Task.Status.TO_DO, Task.Priority.MEDIUM,
                        0, null, null, Instant.now(), Instant.now()));

        mockMvc.perform(get("/api/v1/tasks/{taskId}", taskId)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk());

        var authentication = org.mockito.ArgumentCaptor.forClass(Authentication.class);
        verify(taskService).get(eq(taskId), authentication.capture(), eq(authorization));
        assertEquals(userId, authentication.getValue().getPrincipal());
        assertTrue(authentication.getValue().getAuthorities()
                .contains(new SimpleGrantedAuthority("ROLE_MANAGER")));
    }

    private String token(UUID userId, UUID organizationId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString())
                .claim("userId", userId.toString())
                .claim("organizationId", organizationId.toString())
                .claim("email", "manager@example.test")
                .claim("roles", List.of("MANAGER"))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key)
                .compact();
    }
}