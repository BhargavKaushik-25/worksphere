package com.nexoralabs.worksphere.task.api;

import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.domain.TaskHistory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public final class TaskDtos {
    private TaskDtos() { }

    public record CreateTaskRequest(@NotNull UUID projectId, @NotBlank @Size(max = 200) String title,
            @Size(max = 10000) String description, Task.Priority priority, UUID assigneeId,
            LocalDate startDate, LocalDate dueDate) { }
    public record UpdateTaskRequest(@NotBlank @Size(max = 200) String title,
            @Size(max = 10000) String description, @NotNull Task.Priority priority,
            LocalDate startDate, LocalDate dueDate) { }
    public record AssignTaskRequest(@NotNull UUID assigneeId) { }
    public record UpdateStatusRequest(@NotNull Task.Status status) { }
    public record UpdateProgressRequest(@NotNull @Min(0) @Max(100) Integer progress) { }
    public record TaskResponse(UUID id, UUID organizationId, UUID projectId, UUID assigneeId, UUID reporterId,
            String title, String description, Task.Status status, Task.Priority priority, int progress,
            LocalDate startDate, LocalDate dueDate, Instant createdAt, Instant updatedAt) { }
    public record TaskHistoryResponse(UUID id, UUID taskId, UUID changedBy, TaskHistory.Action action,
            Map<String, Object> oldValue, Map<String, Object> newValue, Instant createdAt) { }
}