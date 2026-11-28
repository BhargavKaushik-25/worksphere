package com.nexoralabs.worksphere.task.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.nexoralabs.worksphere.task.api.TaskDtos;
import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.domain.TaskHistory;
import com.nexoralabs.worksphere.task.repository.TaskHistoryRepository;
import com.nexoralabs.worksphere.task.repository.TaskRepository;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.main.web-application-type=none")
@Transactional
@EnabledIfEnvironmentVariable(named = "TASK_DB_URL", matches = "jdbc:postgresql:.*")
class TaskServicePostgresIntegrationTest {
    private static final String AUTHORIZATION = "Bearer task-integration-token";

    @Autowired TaskService service;
    @Autowired TaskRepository tasks;
    @Autowired TaskHistoryRepository history;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @PersistenceContext EntityManager entityManager;
    @MockitoBean ProjectDirectory projects;
    @MockitoBean EmployeeDirectory employees;

    private UUID organizationId;
    private UUID callerAuthId;
    private UUID callerEmployeeId;
    private UUID projectId;

    @BeforeEach
    void setUp() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertTrue(connection.getMetaData().getDatabaseProductName().contains("PostgreSQL"));
        }
        organizationId = UUID.randomUUID();
        callerAuthId = UUID.randomUUID();
        callerEmployeeId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        when(employees.getCurrentEmployee(AUTHORIZATION)).thenReturn(employee(callerEmployeeId, callerAuthId, "ACTIVE"));
        when(projects.getProject(projectId, AUTHORIZATION))
                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, callerEmployeeId, "ACTIVE"));
    }

    @Test
    void createsTaskAndPersistsCreationHistory() {
        TaskDtos.TaskResponse created = service.create(createRequest(null), manager(), AUTHORIZATION);
        entityManager.flush();
        entityManager.clear();

        assertNotNull(created.id());
        assertEquals(organizationId, created.organizationId());
        assertEquals(Task.Status.TO_DO, created.status());
        assertEquals(Task.Priority.MEDIUM, created.priority());

        Task persisted = tasks.findByIdAndDeletedFalse(created.id()).orElseThrow();
        assertEquals("Prepare release", persisted.getTitle());
        assertEquals(callerEmployeeId, persisted.getReporterId());
        List<TaskHistory> entries = history.findByTaskIdAndDeletedFalseOrderByCreatedAtDesc(created.id());
        assertEquals(1, entries.size());
        assertEquals(TaskHistory.Action.CREATED, entries.getFirst().getAction());
        assertEquals("Prepare release", entries.getFirst().getNewValue().get("title"));
    }

    @Test
    void updatesTaskAndPersistsBeforeAndAfterValues() {
        UUID taskId = createTask();

        service.update(taskId, new TaskDtos.UpdateTaskRequest("Release candidate", "Ready for QA",
                Task.Priority.HIGH, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
                manager(), AUTHORIZATION);
        entityManager.flush();
        entityManager.clear();

        Task persisted = tasks.findByIdAndDeletedFalse(taskId).orElseThrow();
        assertEquals("Release candidate", persisted.getTitle());
        assertEquals(Task.Priority.HIGH, persisted.getPriority());
        assertEquals("Ready for QA", persisted.getDescription());
        List<TaskHistory> entries = history.findByTaskIdAndDeletedFalseOrderByCreatedAtDesc(taskId);
        assertEquals(2, entries.size());
        TaskHistory update = entries.stream().filter(entry -> entry.getAction() == TaskHistory.Action.PRIORITY_CHANGED)
                .findFirst().orElseThrow();
        assertEquals("Prepare release", update.getOldValue().get("title"));
        assertEquals("Release candidate", update.getNewValue().get("title"));
        assertEquals("MEDIUM", update.getOldValue().get("priority"));
        assertEquals("HIGH", update.getNewValue().get("priority"));
    }

    @Test
    void assignmentPersistsAndRecordsHistory() {
        UUID taskId = createTask();
        UUID assigneeId = UUID.randomUUID();
        when(employees.getEmployee(assigneeId, organizationId, AUTHORIZATION))
                .thenReturn(employee(assigneeId, UUID.randomUUID(), "ACTIVE"));

        service.assign(taskId, new TaskDtos.AssignTaskRequest(assigneeId), manager(), AUTHORIZATION);
        entityManager.flush();
        entityManager.clear();

        assertEquals(assigneeId, tasks.findByIdAndDeletedFalse(taskId).orElseThrow().getAssigneeId());
        TaskHistory assigned = history.findByTaskIdAndDeletedFalseOrderByCreatedAtDesc(taskId).stream()
                .filter(entry -> entry.getAction() == TaskHistory.Action.ASSIGNED)
                .findFirst().orElseThrow();
        assertEquals(assigneeId.toString(), assigned.getNewValue().get("assigneeId"));
    }

    @Test
    void postgresRejectsProgressOutsideTheSupportedRange() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into task (organization_id, project_id, reporter_id, title, progress) values (?, ?, ?, ?, ?)",
                organizationId, projectId, callerEmployeeId, "Invalid progress", 101));
    }

    @Test
    void postgresRejectsDueDateBeforeStartDate() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into task (organization_id, project_id, reporter_id, title, start_date, due_date) values (?, ?, ?, ?, ?, ?)",
                organizationId, projectId, callerEmployeeId, "Invalid schedule",
                LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 1)));
    }

    @Test
    void postgresRejectsHistoryForMissingTask() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "insert into task_history (task_id, changed_by, action) values (?, ?, ?)",
                UUID.randomUUID(), callerAuthId, TaskHistory.Action.CREATED.name()));
    }

    private UUID createTask() {
        return service.create(createRequest(null), manager(), AUTHORIZATION).id();
    }

    private TaskDtos.CreateTaskRequest createRequest(UUID assigneeId) {
        return new TaskDtos.CreateTaskRequest(projectId, "Prepare release", "Release checklist",
                null, assigneeId, null, null);
    }

    private EmployeeDirectory.EmployeeInfo employee(UUID employeeId, UUID authUserId, String status) {
        return new EmployeeDirectory.EmployeeInfo(employeeId, organizationId, authUserId, status);
    }

    private Authentication manager() {
        return new UsernamePasswordAuthenticationToken(callerAuthId, null,
                List.of(new SimpleGrantedAuthority("ROLE_MANAGER")));
    }
}