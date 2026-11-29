package com.nexoralabs.worksphere.project.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.project.api.ProjectApiExceptionHandler;
import com.nexoralabs.worksphere.project.domain.Project;
import com.nexoralabs.worksphere.project.repository.ProjectMemberRepository;
import com.nexoralabs.worksphere.project.repository.ProjectRepository;
import com.nexoralabs.worksphere.project.service.ProjectService;
import com.nexoralabs.worksphere.shared.security.BearerJwtAutoConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

@WebMvcTest(controllers = com.nexoralabs.worksphere.project.api.ProjectController.class, properties = {
        "worksphere.security.jwt.enabled=true",
        "auth.jwt.secret=project-service-test-secret-key-at-least-32-bytes",
        "user-service.url=http://user-service.test",
        "user-service.connect-timeout=250ms",
        "user-service.read-timeout=750ms"
})
@Import({ ProjectService.class, ProjectSecurityConfiguration.class, BearerJwtAutoConfiguration.class,
    ProjectApiExceptionHandler.class, ProjectSecurityIntegrationTest.MockUserServiceConfiguration.class })
class ProjectSecurityIntegrationTest {
    private static final String JWT_SECRET = "project-service-test-secret-key-at-least-32-bytes";
    private static final String USER_SERVICE_PROFILE_URL = "http://user-service.test/api/v1/employees/me";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired RestTemplate restTemplate;
    @Autowired MockRestServiceServer userService;
    @MockitoBean ProjectRepository projects;
    @MockitoBean ProjectMemberRepository members;

    private UUID managerId;
    private UUID organizationId;
    private String token;

    @BeforeEach
    void setUp() {
        userService.reset();
        managerId = UUID.randomUUID();
        organizationId = UUID.randomUUID();
        token = token(managerId);
    }

    @Test
    void missingBearerTokenIsRejectedBySharedSecurity() throws Exception {
        mockMvc.perform(get("/api/v1/projects").param("organizationId", organizationId.toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
        verifyNoInteractions(projects, members);
    }

    @Test
    void userServiceRestTemplateUsesConfiguredFiniteTimeouts() {
        RestTemplate configuredTemplate = new ProjectSecurityConfiguration()
            .projectUserServiceRestTemplate(Duration.ofMillis(250), Duration.ofMillis(750));
        SimpleClientHttpRequestFactory requestFactory =
            (SimpleClientHttpRequestFactory) configuredTemplate.getRequestFactory();

        assertEquals(250, ReflectionTestUtils.getField(requestFactory, "connectTimeout"));
        assertEquals(750, ReflectionTestUtils.getField(requestFactory, "readTimeout"));
        assertThrows(IllegalArgumentException.class, () -> new ProjectSecurityConfiguration()
            .projectUserServiceRestTemplate(Duration.ofNanos(1), Duration.ofMillis(750)));
    }

    @Test
    void activeMatchingManagerCanCreateAndListProjects() throws Exception {
        expectProfile(token, managerId, "ACTIVE", organizationId);
        expectProfile(token, managerId, "ACTIVE", organizationId);
        when(projects.existsByOrganizationIdAndKeyIgnoreCaseAndDeletedFalse(organizationId, "ROAD")).thenReturn(false);
        when(projects.save(any(Project.class))).thenAnswer(invocation -> {
            Project project = invocation.getArgument(0);
            setId(project, UUID.randomUUID());
            return project;
        });
        when(projects.filter(organizationId, null, "")).thenReturn(List.of(project(organizationId)));
        UUID spoofedOrganizationId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header("X-User-Id", managerId.toString())
                .header("X-Organization-Id", spoofedOrganizationId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(organizationId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.key").value("ROAD"));

        mockMvc.perform(get("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .param("organizationId", organizationId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].organizationId").value(organizationId.toString()));

        verify(projects).filter(organizationId, null, "");
    }

    @ParameterizedTest
    @ValueSource(strings = { "mismatched-user", "inactive", "missing-organization" })
    void invalidProfileIsRejectedBeforeProjectWork(String invalidProfile) throws Exception {
        UUID responseUserId = invalidProfile.equals("mismatched-user") ? UUID.randomUUID() : managerId;
        String responseStatus = invalidProfile.equals("inactive") ? "INACTIVE" : "ACTIVE";
        UUID responseOrganizationId = invalidProfile.equals("missing-organization") ? null : organizationId;
        expectProfile(token, responseUserId, responseStatus, responseOrganizationId);

        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(organizationId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
        verifyNoInteractions(projects, members);
    }

    @Test
    void managerCannotCreateProjectForAnotherOrganization() throws Exception {
        UUID otherOrganizationId = UUID.randomUUID();
        expectProfile(token, managerId, "ACTIVE", organizationId);

        mockMvc.perform(post("/api/v1/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Organization-Id", otherOrganizationId.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequest(otherOrganizationId)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
        verifyNoInteractions(projects, members);
    }

    @Test
    void unavailableUserServiceFailsClosedWithJson503() throws Exception {
        userService.expect(requestTo(USER_SERVICE_PROFILE_URL))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andRespond(withException(new IOException("connection refused")));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequest(organizationId)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("SERVICE_UNAVAILABLE"));
        verifyNoInteractions(projects, members);
    }

    private void expectProfile(String authorizationToken, UUID authUserId, String profileStatus,
            UUID profileOrganizationId) throws Exception {
        Map<String, Object> profile = new HashMap<>();
        profile.put("authUserId", authUserId);
        profile.put("organizationId", profileOrganizationId);
        profile.put("status", profileStatus);
        Map<String, Object> envelope = Map.of("success", true, "data", profile);
        userService.expect(ExpectedCount.once(), requestTo(USER_SERVICE_PROFILE_URL))
                .andExpect(method(org.springframework.http.HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + authorizationToken))
                .andRespond(withSuccess(objectMapper.writeValueAsString(envelope), MediaType.APPLICATION_JSON));
    }

    private String createRequest(UUID requestedOrganizationId) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "organizationId", requestedOrganizationId,
                "name", "Roadmap",
                "key", "ROAD",
                "projectManagerId", managerId,
                "startDate", "2026-01-01"));
    }

    private String token(UUID principalId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(principalId.toString())
                .claim("roles", List.of("MANAGER"))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key)
                .compact();
    }

    private Project project(UUID projectOrganizationId) {
        Project project = new Project();
        setId(project, UUID.randomUUID());
        project.setOrganizationId(projectOrganizationId);
        project.setName("Roadmap");
        project.setKey("ROAD");
        project.setProjectManagerId(managerId);
        project.setStartDate(LocalDate.of(2026, 1, 1));
        return project;
    }

    private void setId(Object entity, UUID id) {
        try {
            var field = entity.getClass().getSuperclass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class MockUserServiceConfiguration {
        @Bean
        MockRestServiceServer mockUserService(RestTemplate restTemplate) {
            return MockRestServiceServer.bindTo(restTemplate).build();
        }
    }
}