package com.nexoralabs.worksphere.task.service;

import com.nexoralabs.worksphere.shared.exception.ApiException;
import com.nexoralabs.worksphere.task.api.TaskDtos;
import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.domain.TaskHistory;
import com.nexoralabs.worksphere.task.repository.TaskHistoryRepository;
import com.nexoralabs.worksphere.task.repository.TaskRepository;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final TaskHistoryRepository history;
    private final ProjectDirectory projects;
    private final EmployeeDirectory employees;

    public TaskService(TaskRepository tasks, TaskHistoryRepository history,
            ProjectDirectory projects, EmployeeDirectory employees) {
        this.tasks = tasks;
        this.history = history;
        this.projects = projects;
        this.employees = employees;
    }

    @Transactional
    public TaskDtos.TaskResponse create(TaskDtos.CreateTaskRequest request, Authentication caller,
            String authorizationHeader) {
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        ProjectDirectory.ProjectInfo project = project(request.projectId(), authorizationHeader);
        requireSameOrganization(actor, project.organizationId());
        requireProjectManager(project, actor, caller);
        validateDates(request.startDate(), request.dueDate());

        Task task = new Task();
        task.setOrganizationId(project.organizationId());
        task.setProjectId(project.id());
        task.setReporterId(actor.id());
        task.setCreatedBy(callerId(caller));
        task.setUpdatedBy(callerId(caller));
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setPriority(request.priority() == null ? Task.Priority.MEDIUM : request.priority());
        task.setStartDate(request.startDate());
        task.setDueDate(request.dueDate());
        if (request.assigneeId() != null) {
            task.setAssigneeId(activeAssignee(request.assigneeId(), project.organizationId(), authorizationHeader).id());
        }
        Task saved = tasks.save(task);
        record(saved, callerId(caller), TaskHistory.Action.CREATED, null, taskValues(saved));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public TaskDtos.TaskResponse get(UUID taskId, Authentication caller, String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireCanView(task, actor, caller, authorizationHeader);
        return response(task);
    }

    @Transactional(readOnly = true)
    public Page<TaskDtos.TaskResponse> search(UUID projectId, UUID assigneeId, Task.Priority priority,
            Task.Status status, String search, Pageable pageable, Authentication caller,
            String authorizationHeader) {
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        UUID effectiveAssignee = assigneeId;
        boolean projectManager = false;
        if (projectId != null) {
            ProjectDirectory.ProjectInfo project = project(projectId, authorizationHeader);
            requireSameOrganization(actor, project.organizationId());
            projectManager = actor.id().equals(project.projectManagerId());
        }
        if (!isManagerRole(caller) && !projectManager) {
            if (assigneeId != null && !assigneeId.equals(actor.id())) {
                throw forbidden();
            }
            effectiveAssignee = actor.id();
        }
        return tasks.search(actor.organizationId(), projectId, effectiveAssignee, priority, status,
                search == null ? "" : search.trim(), pageable).map(this::response);
    }

    @Transactional
    public TaskDtos.TaskResponse update(UUID taskId, TaskDtos.UpdateTaskRequest request,
            Authentication caller, String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireTaskManager(task, actor, caller, authorizationHeader);
        requireNotCompleted(task);
        validateDates(request.startDate(), request.dueDate());

        Map<String, Object> oldValue = taskValues(task);
        Task.Priority previousPriority = task.getPriority();
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setPriority(request.priority());
        task.setStartDate(request.startDate());
        task.setDueDate(request.dueDate());
        task.setUpdatedBy(callerId(caller));
        Task saved = tasks.save(task);
        record(saved, callerId(caller), previousPriority == request.priority()
                ? TaskHistory.Action.UPDATED : TaskHistory.Action.PRIORITY_CHANGED, oldValue, taskValues(saved));
        return response(saved);
    }

    @Transactional
    public TaskDtos.TaskResponse assign(UUID taskId, TaskDtos.AssignTaskRequest request,
            Authentication caller, String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireTaskManager(task, actor, caller, authorizationHeader);
        requireNotCompleted(task);
        EmployeeDirectory.EmployeeInfo assignee = activeAssignee(request.assigneeId(), task.getOrganizationId(), authorizationHeader);
        Map<String, Object> oldValue = values("assigneeId", task.getAssigneeId());
        task.setAssigneeId(assignee.id());
        task.setUpdatedBy(callerId(caller));
        Task saved = tasks.save(task);
        record(saved, callerId(caller), TaskHistory.Action.ASSIGNED, oldValue, values("assigneeId", assignee.id()));
        return response(saved);
    }

    @Transactional
    public TaskDtos.TaskResponse updateStatus(UUID taskId, TaskDtos.UpdateStatusRequest request,
            Authentication caller, String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireCanUpdateProgress(task, actor, caller, authorizationHeader);
        if (request.status() == Task.Status.COMPLETED && task.getProgress() != 100) {
            throw new ApiException("COMPLETION_REQUIREMENTS_NOT_MET",
                    "Task progress must be 100 before completion", HttpStatus.CONFLICT);
        }
        if (task.getStatus() != request.status()) {
            Task.Status previous = task.getStatus();
            task.setStatus(request.status());
            task.setUpdatedBy(callerId(caller));
            Task saved = tasks.save(task);
            TaskHistory.Action action = request.status() == Task.Status.COMPLETED
                    ? TaskHistory.Action.COMPLETED : TaskHistory.Action.STATUS_CHANGED;
            record(saved, callerId(caller), action, values("status", previous.name()),
                    values("status", request.status().name()));
            return response(saved);
        }
        return response(task);
    }

    @Transactional
    public TaskDtos.TaskResponse updateProgress(UUID taskId, TaskDtos.UpdateProgressRequest request,
            Authentication caller, String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireCanUpdateProgress(task, actor, caller, authorizationHeader);
        if (task.getStatus() == Task.Status.COMPLETED) {
            throw new ApiException("TASK_COMPLETED", "Reopen the task before changing its progress", HttpStatus.CONFLICT);
        }
        int previous = task.getProgress();
        if (previous != request.progress()) {
            task.setProgress(request.progress());
            task.setUpdatedBy(callerId(caller));
            Task saved = tasks.save(task);
            record(saved, callerId(caller), TaskHistory.Action.UPDATED, values("progress", previous),
                    values("progress", request.progress()));
            return response(saved);
        }
        return response(task);
    }

    @Transactional(readOnly = true)
    public List<TaskDtos.TaskHistoryResponse> getHistory(UUID taskId, Authentication caller,
            String authorizationHeader) {
        Task task = task(taskId);
        EmployeeDirectory.EmployeeInfo actor = currentEmployee(caller, authorizationHeader);
        requireCanView(task, actor, caller, authorizationHeader);
        return history.findByTaskIdAndDeletedFalseOrderByCreatedAtDesc(taskId).stream()
                .map(this::historyResponse).toList();
    }

    private EmployeeDirectory.EmployeeInfo currentEmployee(Authentication caller, String authorizationHeader) {
        UUID authUserId = callerId(caller);
        EmployeeDirectory.EmployeeInfo actor = employees.getCurrentEmployee(authorizationHeader);
        if (actor.authUserId() == null || !actor.authUserId().equals(authUserId)
                || !"ACTIVE".equals(actor.status())) {
            throw forbidden();
        }
        return actor;
    }

    private EmployeeDirectory.EmployeeInfo activeAssignee(UUID assigneeId, UUID organizationId,
            String authorizationHeader) {
        EmployeeDirectory.EmployeeInfo assignee = employees.getEmployee(assigneeId, organizationId, authorizationHeader);
        if (!"ACTIVE".equals(assignee.status())) {
            throw new ApiException("ASSIGNEE_INACTIVE", "Tasks can only be assigned to active employees", HttpStatus.CONFLICT);
        }
        if (!organizationId.equals(assignee.organizationId())) {
            throw forbidden();
        }
        return assignee;
    }

    private void requireTaskManager(Task task, EmployeeDirectory.EmployeeInfo actor, Authentication caller,
            String authorizationHeader) {
        ProjectDirectory.ProjectInfo project = project(task.getProjectId(), authorizationHeader);
        requireSameOrganization(actor, task.getOrganizationId());
        if (!task.getOrganizationId().equals(project.organizationId()) || !canManageProject(project, actor, caller)) {
            throw forbidden();
        }
    }

    private void requireProjectManager(ProjectDirectory.ProjectInfo project,
            EmployeeDirectory.EmployeeInfo actor, Authentication caller) {
        if (!canManageProject(project, actor, caller)) {
            throw forbidden();
        }
    }

    private boolean canManageProject(ProjectDirectory.ProjectInfo project,
            EmployeeDirectory.EmployeeInfo actor, Authentication caller) {
        return actor.organizationId().equals(project.organizationId())
                && (isManagerRole(caller) || actor.id().equals(project.projectManagerId()));
    }

    private void requireCanView(Task task, EmployeeDirectory.EmployeeInfo actor, Authentication caller,
            String authorizationHeader) {
        requireSameOrganization(actor, task.getOrganizationId());
        if (isManagerRole(caller)) {
            return;
        }
        if (task.getAssigneeId() != null && task.getAssigneeId().equals(actor.id())) {
            return;
        }
        ProjectDirectory.ProjectInfo project = project(task.getProjectId(), authorizationHeader);
        if (actor.id().equals(project.projectManagerId())) {
            return;
        }
        throw forbidden();
    }

    private void requireCanUpdateProgress(Task task, EmployeeDirectory.EmployeeInfo actor,
            Authentication caller, String authorizationHeader) {
        requireSameOrganization(actor, task.getOrganizationId());
        if (task.getAssigneeId() != null && task.getAssigneeId().equals(actor.id())) {
            return;
        }
        if (isManagerRole(caller)) {
            return;
        }
        ProjectDirectory.ProjectInfo project = project(task.getProjectId(), authorizationHeader);
        if (actor.id().equals(project.projectManagerId())) {
            return;
        }
        throw forbidden();
    }

    private boolean isManagerRole(Authentication caller) {
        return hasRole(caller, "ADMIN") || hasRole(caller, "ORGANIZATION_ADMIN") || hasRole(caller, "MANAGER");
    }

    private boolean hasRole(Authentication caller, String role) {
        return caller != null && caller.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch(value -> value.equals(role) || value.equals("ROLE_" + role));
    }

    private UUID callerId(Authentication caller) {
        if (caller == null || !(caller.getPrincipal() instanceof UUID id)) {
            throw new ApiException("UNAUTHORIZED", "Authentication is required", HttpStatus.UNAUTHORIZED);
        }
        return id;
    }

    private Task task(UUID id) {
        return tasks.findByIdAndDeletedFalse(id).orElseThrow(() -> notFound("Task not found"));
    }

    private ProjectDirectory.ProjectInfo project(UUID id, String authorizationHeader) {
        ProjectDirectory.ProjectInfo project = projects.getProject(id, authorizationHeader);
        if (project.id() == null || project.organizationId() == null) {
            throw new ApiException("INVALID_PROJECT_RESPONSE", "Project information could not be verified",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
        return project;
    }

    private void requireSameOrganization(EmployeeDirectory.EmployeeInfo actor, UUID organizationId) {
        if (actor.organizationId() == null || !actor.organizationId().equals(organizationId)) {
            throw forbidden();
        }
    }

    private void requireNotCompleted(Task task) {
        if (task.getStatus() == Task.Status.COMPLETED) {
            throw new ApiException("TASK_COMPLETED", "Reopen the task before editing it", HttpStatus.CONFLICT);
        }
    }

    private void validateDates(LocalDate startDate, LocalDate dueDate) {
        if (startDate != null && dueDate != null && dueDate.isBefore(startDate)) {
            throw new ApiException("INVALID_DATES", "Task due date must not precede its start date", HttpStatus.BAD_REQUEST);
        }
    }

    private void record(Task task, UUID changedBy, TaskHistory.Action action,
            Map<String, Object> oldValue, Map<String, Object> newValue) {
        TaskHistory entry = new TaskHistory();
        entry.setTask(task);
        entry.setChangedBy(changedBy);
        entry.setAction(action);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        history.save(entry);
    }

    private Map<String, Object> taskValues(Task task) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("projectId", task.getProjectId());
        values.put("assigneeId", task.getAssigneeId());
        values.put("title", task.getTitle());
        values.put("description", task.getDescription());
        values.put("status", task.getStatus().name());
        values.put("priority", task.getPriority().name());
        values.put("progress", task.getProgress());
        values.put("startDate", task.getStartDate());
        values.put("dueDate", task.getDueDate());
        return values;
    }

    private Map<String, Object> values(String key, Object value) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(key, value);
        return values;
    }

    private TaskDtos.TaskResponse response(Task task) {
        return new TaskDtos.TaskResponse(task.getId(), task.getOrganizationId(), task.getProjectId(),
                task.getAssigneeId(), task.getReporterId(), task.getTitle(), task.getDescription(),
                task.getStatus(), task.getPriority(), task.getProgress(), task.getStartDate(), task.getDueDate(),
                task.getCreatedAt(), task.getUpdatedAt());
    }

    private TaskDtos.TaskHistoryResponse historyResponse(TaskHistory entry) {
        return new TaskDtos.TaskHistoryResponse(entry.getId(), entry.getTask().getId(), entry.getChangedBy(),
                entry.getAction(), entry.getOldValue(), entry.getNewValue(), entry.getCreatedAt());
    }

    private ApiException forbidden() {
        return new ApiException("FORBIDDEN", "Access denied", HttpStatus.FORBIDDEN);
    }

    private ApiException notFound(String message) {
        return new ApiException("NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }
}