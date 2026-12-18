package com.peoplepilot.tasks;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.tasks.dto.CompleteTaskRequest;
import com.peoplepilot.tasks.dto.CreateTaskRequest;
import com.peoplepilot.tasks.dto.TaskDto;
import com.peoplepilot.tasks.dto.UpdateTaskRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
@Tag(name = "Tasks", description = "HR, IT, and Manager workflow tasks with SLA and completion tracking")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    @Operation(summary = "List workflow tasks visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<TaskDto>>> list(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam(required = false) WorkflowType workflowType,
            @RequestParam(required = false) UUID workflowId,
            @RequestParam(required = false) TaskStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.listTasks(caller, workflowType, workflowId, status)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Create a workflow task")
    public ResponseEntity<ApiResponse<TaskDto>> create(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateTaskRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(taskService.createTask(caller, request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Update a workflow task with optimistic locking")
    public ResponseEntity<ApiResponse<TaskDto>> update(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.updateTask(caller, id, request)));
    }

    @PostMapping("/{id}/complete")
    @Operation(summary = "Mark a workflow task as completed")
    public ResponseEntity<ApiResponse<TaskDto>> complete(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody CompleteTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.completeTask(caller, id, request)));
    }
}
