package com.nexoralabs.worksphere.task.api;

import com.nexoralabs.worksphere.shared.api.ApiResponse;
import com.nexoralabs.worksphere.task.domain.Task;
import com.nexoralabs.worksphere.task.service.TaskService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {
    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TaskDtos.TaskResponse> create(@Valid @RequestBody TaskDtos.CreateTaskRequest request,
            Authentication caller, HttpServletRequest httpRequest) {
        return ApiResponse.success("Task created", service.create(request, caller, authorization(httpRequest)));
    }

    @GetMapping
    public ApiResponse<Page<TaskDtos.TaskResponse>> search(@RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) Task.Priority priority,
            @RequestParam(required = false) Task.Status status,
            @RequestParam(defaultValue = "") String search,
            @PageableDefault(size = 20) Pageable pageable, Authentication caller, HttpServletRequest request) {
        return ApiResponse.success("Tasks retrieved", service.search(projectId, assigneeId, priority, status,
                search, pageable, caller, authorization(request)));
    }

    @GetMapping("/{taskId}")
    public ApiResponse<TaskDtos.TaskResponse> get(@PathVariable UUID taskId, Authentication caller,
            HttpServletRequest request) {
        return ApiResponse.success("Task retrieved", service.get(taskId, caller, authorization(request)));
    }

    @PutMapping("/{taskId}")
    public ApiResponse<TaskDtos.TaskResponse> update(@PathVariable UUID taskId,
            @Valid @RequestBody TaskDtos.UpdateTaskRequest update, Authentication caller,
            HttpServletRequest request) {
        return ApiResponse.success("Task updated", service.update(taskId, update, caller, authorization(request)));
    }

    @PutMapping("/{taskId}/assign")
    public ApiResponse<TaskDtos.TaskResponse> assign(@PathVariable UUID taskId,
            @Valid @RequestBody TaskDtos.AssignTaskRequest assignment, Authentication caller,
            HttpServletRequest request) {
        return ApiResponse.success("Task assigned", service.assign(taskId, assignment, caller, authorization(request)));
    }

    @PatchMapping("/{taskId}/status")
    public ApiResponse<TaskDtos.TaskResponse> updateStatus(@PathVariable UUID taskId,
            @Valid @RequestBody TaskDtos.UpdateStatusRequest update, Authentication caller,
            HttpServletRequest request) {
        return ApiResponse.success("Task status updated", service.updateStatus(taskId, update, caller, authorization(request)));
    }

    @PatchMapping("/{taskId}/progress")
    public ApiResponse<TaskDtos.TaskResponse> updateProgress(@PathVariable UUID taskId,
            @Valid @RequestBody TaskDtos.UpdateProgressRequest update, Authentication caller,
            HttpServletRequest request) {
        return ApiResponse.success("Task progress updated", service.updateProgress(taskId, update, caller, authorization(request)));
    }

    @GetMapping("/{taskId}/history")
    public ApiResponse<List<TaskDtos.TaskHistoryResponse>> history(@PathVariable UUID taskId,
            Authentication caller, HttpServletRequest request) {
        return ApiResponse.success("Task history retrieved", service.getHistory(taskId, caller, authorization(request)));
    }

    private String authorization(HttpServletRequest request) {
        return request.getHeader(HttpHeaders.AUTHORIZATION);
    }
}