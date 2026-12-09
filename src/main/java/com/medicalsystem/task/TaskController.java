
package com.medicalsystem.task;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    // Tworzenie nowego zadania
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateTaskResponse createTask(
            @PathVariable Long hospitalId,
            @Valid @RequestBody CreateTaskRequest request,
            Authentication authentication
    ) {

        Long taskId = taskService.createTask(
                authentication.getName(),
                hospitalId,
                request.targetWardId(),
                request.hospitalStayId(),
                request.title(),
                request.description(),
                request.targetRoles()
        );

        return new CreateTaskResponse(taskId);
    }

    // Oznaczenie zadania jako wykonanego
    @PostMapping("/{taskId}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void completeTask(
            @PathVariable Long hospitalId,
            @PathVariable Long taskId,
            Authentication authentication
    ) {

        taskService.completeTask(
                authentication.getName(),
                hospitalId,
                taskId
        );
    }

    public record CreateTaskRequest(
            @NotNull @Positive Long targetWardId,
            @Positive Long hospitalStayId,

            @NotBlank @Size(max = 100)
            String title,

            String description,

            @NotEmpty
            List<@NotBlank String> targetRoles
    ) {
    }
    @GetMapping
    public List<TaskService.TaskSummary> getTasks(
            @PathVariable Long hospitalId,
            Authentication authentication
    ) {
        return taskService.getVisibleTasks(
                authentication.getName(),
                hospitalId
        );
    }

    public record CreateTaskResponse(Long taskId) {
    }
}
