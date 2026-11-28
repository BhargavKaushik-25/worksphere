package com.nexoralabs.worksphere.task.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nexoralabs.worksphere.shared.exception.ApiException;
import com.nexoralabs.worksphere.task.api.TaskDtos;
import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.domain.TaskHistory;
import com.nexoralabs.worksphere.task.repository.TaskHistoryRepository;
import com.nexoralabs.worksphere.task.repository.TaskRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {
    @Mock TaskRepository tasks;
    @Mock TaskHistoryRepository history;
    @Mock ProjectDirectory projects;
    @Mock EmployeeDirectory employees;
    private TaskService service;
    private UUID organizationId;
    private UUID callerAuthId;
    private UUID callerEmployeeId;
    private UUID projectId;

    @BeforeEach
    void setUp() {
        service = new TaskService(tasks, history, projects, employees);
        organizationId = UUID.randomUUID();
        callerAuthId = UUID.randomUUID();
        callerEmployeeId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        when(employees.getCurrentEmployee("Bearer test-token"))
                .thenReturn(new EmployeeDirectory.EmployeeInfo(callerEmployeeId, organizationId, callerAuthId, "ACTIVE"));
    }

    @Test
    void managerCreatesTaskAndRecordsCreationHistory() {
        UUID assigneeId = UUID.randomUUID();
        when(projects.getProject(projectId, "Bearer test-token"))
                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, UUID.randomUUID(), "ACTIVE"));
        when(employees.getEmployee(assigneeId, organizationId, "Bearer test-token"))
                .thenReturn(new EmployeeDirectory.EmployeeInfo(assigneeId, organizationId, UUID.randomUUID(), "ACTIVE"));
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TaskDtos.TaskResponse response = service.create(new TaskDtos.CreateTaskRequest(projectId, "Prepare release",
                "", Task.Priority.HIGH, assigneeId, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)),
                auth("ROLE_MANAGER"), "Bearer test-token");

        assertEquals(Task.Status.TO_DO, response.status());
        assertEquals(Task.Priority.HIGH, response.priority());
        assertEquals(assigneeId, response.assigneeId());
        verify(history).save(any(TaskHistory.class));
    }

    @Test
    void rejectsAssigneeFromAnotherOrganization() {
        UUID assigneeId = UUID.randomUUID();
        when(projects.getProject(projectId, "Bearer test-token"))
                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, null, "ACTIVE"));
        when(employees.getEmployee(assigneeId, organizationId, "Bearer test-token"))
                .thenReturn(new EmployeeDirectory.EmployeeInfo(assigneeId, UUID.randomUUID(), UUID.randomUUID(), "ACTIVE"));

        ApiException exception = assertThrows(ApiException.class, () -> service.create(
                new TaskDtos.CreateTaskRequest(projectId, "Prepare release", null, null, assigneeId, null, null),
                auth("ROLE_MANAGER"), "Bearer test-token"));

        assertEquals("FORBIDDEN", exception.getErrorCode());
    }

    @Test
    void rejectsInactiveAssignee() {
        UUID assigneeId = UUID.randomUUID();
        when(projects.getProject(projectId, "Bearer test-token"))
                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, null, "ACTIVE"));
        when(employees.getEmployee(assigneeId, organizationId, "Bearer test-token"))
                .thenReturn(new EmployeeDirectory.EmployeeInfo(assigneeId, organizationId, UUID.randomUUID(), "INACTIVE"));

        ApiException exception = assertThrows(ApiException.class, () -> service.create(
                new TaskDtos.CreateTaskRequest(projectId, "Prepare release", null, null, assigneeId, null, null),
                auth("ROLE_MANAGER"), "Bearer test-token"));

        assertEquals("ASSIGNEE_INACTIVE", exception.getErrorCode());
        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
    }

    @Test
    void assignedEmployeeCanUpdateProgressAndHistoryIsRecorded() {
        Task task = task(40, Task.Status.IN_PROGRESS);
        task.setAssigneeId(callerEmployeeId);
        when(tasks.findByIdAndDeletedFalse(task.getId())).thenReturn(Optional.of(task));
        when(tasks.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TaskDtos.TaskResponse response = service.updateProgress(task.getId(),
                new TaskDtos.UpdateProgressRequest(70), auth("ROLE_EMPLOYEE"), "Bearer test-token");

        assertEquals(70, response.progress());
        verify(history).save(any(TaskHistory.class));
    }

    @Test
    void taskCannotBeCompletedBeforeProgressReachesOneHundred() {
        Task task = task(80, Task.Status.IN_PROGRESS);
        task.setAssigneeId(callerEmployeeId);
        when(tasks.findByIdAndDeletedFalse(task.getId())).thenReturn(Optional.of(task));

        ApiException exception = assertThrows(ApiException.class, () -> service.updateStatus(task.getId(),
                new TaskDtos.UpdateStatusRequest(Task.Status.COMPLETED), auth("ROLE_EMPLOYEE"), "Bearer test-token"));

        assertEquals("COMPLETION_REQUIREMENTS_NOT_MET", exception.getErrorCode());
    }

    @Test
    void employeeCannotChangeAnotherEmployeesTask() {
        Task task = task(40, Task.Status.IN_PROGRESS);
        task.setAssigneeId(UUID.randomUUID());
        when(tasks.findByIdAndDeletedFalse(task.getId())).thenReturn(Optional.of(task));
        when(projects.getProject(projectId, "Bearer test-token"))
                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, UUID.randomUUID(), "ACTIVE"));

        ApiException exception = assertThrows(ApiException.class, () -> service.updateProgress(task.getId(),
                new TaskDtos.UpdateProgressRequest(70), auth("ROLE_EMPLOYEE"), "Bearer test-token"));

        assertEquals("FORBIDDEN", exception.getErrorCode());
    }

        @Test
        void projectManagerCanSearchAllTasksInTheirProject() {
                when(projects.getProject(projectId, "Bearer test-token"))
                                .thenReturn(new ProjectDirectory.ProjectInfo(projectId, organizationId, callerEmployeeId, "ACTIVE"));
                when(tasks.search(eq(organizationId), eq(projectId), isNull(), isNull(), isNull(), eq(""), any(Pageable.class)))
                                .thenReturn(Page.empty());

                service.search(projectId, null, null, null, "", Pageable.unpaged(), auth("ROLE_EMPLOYEE"), "Bearer test-token");

                verify(tasks).search(eq(organizationId), eq(projectId), isNull(), isNull(), isNull(), eq(""), any(Pageable.class));
        }

    private Authentication auth(String role) {
        return new UsernamePasswordAuthenticationToken(callerAuthId, null,
                List.of(new SimpleGrantedAuthority(role)));
    }

    private Task task(int progress, Task.Status status) {
        Task task = new Task();
        setId(task, UUID.randomUUID());
        task.setOrganizationId(organizationId);
        task.setProjectId(projectId);
        task.setReporterId(callerEmployeeId);
        task.setTitle("Prepare release");
        task.setStatus(status);
        task.setPriority(Task.Priority.MEDIUM);
        task.setProgress(progress);
        return task;
    }

    private void setId(Task task, UUID id) {
        try {
            var field = Task.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(task, id);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}