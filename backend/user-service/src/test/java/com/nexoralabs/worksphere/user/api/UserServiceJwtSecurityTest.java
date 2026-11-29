package com.nexoralabs.worksphere.user.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nexoralabs.worksphere.shared.security.BearerJwtAutoConfiguration;
import com.nexoralabs.worksphere.user.domain.BaseEntity;
import com.nexoralabs.worksphere.user.domain.Employee;
import com.nexoralabs.worksphere.user.domain.Organization;
import com.nexoralabs.worksphere.user.repository.DepartmentRepository;
import com.nexoralabs.worksphere.user.repository.EmployeeDepartmentRepository;
import com.nexoralabs.worksphere.user.repository.EmployeeRepository;
import com.nexoralabs.worksphere.user.repository.EmployeeTeamRepository;
import com.nexoralabs.worksphere.user.repository.OrganizationRepository;
import com.nexoralabs.worksphere.user.repository.TeamRepository;
import com.nexoralabs.worksphere.user.service.UserOrganizationService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(value = UserOrganizationController.class, properties = {
        "auth.jwt.secret=" + UserServiceJwtSecurityTest.SECRET
})
@AutoConfigureMockMvc
@Import({BearerJwtAutoConfiguration.class, UserOrganizationService.class})
class UserServiceJwtSecurityTest {

    static final String SECRET = "auth-service-test-secret-at-least-32-characters";
    private static final String PROFILE_PATH = "/api/v1/employees/me";

    @Autowired MockMvc mockMvc;
    @MockitoSpyBean UserOrganizationService profileService;
    @MockitoBean EmployeeRepository employees;
    @MockitoBean OrganizationRepository organizations;
    @MockitoBean DepartmentRepository departments;
    @MockitoBean TeamRepository teams;
    @MockitoBean EmployeeDepartmentRepository employeeDepartments;
    @MockitoBean EmployeeTeamRepository employeeTeams;

    @Test
    void unauthenticatedProfileRequestReturnsSharedJson401() throws Exception {
        mockMvc.perform(get(PROFILE_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication is required"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value(PROFILE_PATH))
                .andExpect(jsonPath("$.violations").isEmpty());
    }

    @Test
    void authServiceJwtSuppliesUuidAndRolesAndProfileUsesStoredOrganization() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID storedOrganizationId = UUID.randomUUID();
        UUID tokenOrganizationId = UUID.randomUUID();
        UUID employeeId = UUID.randomUUID();
        Organization organization = new Organization();
        setId(organization, storedOrganizationId);
        organization.setName("Stored organization");
        organization.setCode("STORED");
        Employee employee = new Employee();
        setId(employee, employeeId);
        employee.setOrganization(organization);
        employee.setAuthUserId(userId);
        employee.setEmployeeCode("EMP-1");
        employee.setFirstName("Ada");
        employee.setLastName("Lovelace");
        employee.setEmail("ada@example.com");
        when(employees.findByAuthUserIdAndDeletedFalse(userId)).thenReturn(Optional.of(employee));

        mockMvc.perform(profileRequest(token(userId, tokenOrganizationId))
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-Organization-Id", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(employeeId.toString()))
                .andExpect(jsonPath("$.data.authUserId").value(userId.toString()))
                .andExpect(jsonPath("$.data.organizationId").value(storedOrganizationId.toString()));

        org.mockito.ArgumentCaptor<Authentication> caller = org.mockito.ArgumentCaptor.forClass(Authentication.class);
        verify(profileService).getMyProfile(caller.capture());
        assertThat(caller.getValue().getPrincipal()).isEqualTo(userId);
        assertThat(caller.getValue().getAuthorities())
                .extracting(Object::toString)
                .contains("ROLE_USER");
        verify(employees).findByAuthUserIdAndDeletedFalse(userId);
    }

    @Test
    void invalidBearerTokenIsRejected() throws Exception {
        mockMvc.perform(get(PROFILE_PATH).header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    private MockHttpServletRequestBuilder profileRequest(String jwt) {
        return get(PROFILE_PATH).header("Authorization", "Bearer " + jwt);
    }

    private String token(UUID userId, UUID organizationId) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder().subject(userId.toString())
                .claim("userId", userId.toString())
                .claim("email", "ada@example.com")
                .claim("organizationId", organizationId.toString())
                .claim("roles", List.of("USER"))
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(key)
                .compact();
    }

    private void setId(BaseEntity entity, UUID id) {
        ReflectionTestUtils.setField(entity, "id", id);
    }
}