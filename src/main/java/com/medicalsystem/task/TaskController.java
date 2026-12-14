package com.medicalsystem.task;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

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

    // Pobieranie listy widocznych zadań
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

    // Edycja zadania
    @PutMapping("/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editTask(
            @PathVariable Long hospitalId,
            @PathVariable Long taskId,
            @Valid @RequestBody EditTaskRequest request,
            Authentication authentication
    ) {
        taskService.editTask(
                authentication.getName(),
                hospitalId,
                taskId,
                request.targetWardId(),
                request.title(),
                request.description()
        );
    }

    // Przyjęcie zadania
    @PostMapping("/{taskId}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acceptTask(
            @PathVariable Long hospitalId,
            @PathVariable Long taskId,
            Authentication authentication
    ) {
        taskService.acceptTask(
                authentication.getName(),
                hospitalId,
                taskId
        );
    }

    // Anulowanie zadania
    @PostMapping("/{taskId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelTask(
            @PathVariable Long hospitalId,
            @PathVariable Long taskId,
            Authentication authentication
    ) {
        taskService.cancelTask(
                authentication.getName(),
                hospitalId,
                taskId
        );
    }

    // Zakończenie zadania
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

    // Historia zmian zadania
    @GetMapping("/{taskId}/history")
    public List<TaskService.TaskHistoryEntry> history(
            @PathVariable Long hospitalId,
            @PathVariable Long taskId,
            Authentication authentication
    ) {
        return taskService.getHistory(
                authentication.getName(),
                hospitalId,
                taskId
        );
    }

    // Dane potrzebne do utworzenia zadania
    public record CreateTaskRequest(
            @NotNull @Positive Long targetWardId,
            @Positive Long hospitalStayId,
            @NotBlank @Size(max = 100) String title,
            String description,
            @NotEmpty List<@NotBlank String> targetRoles
    ) {}

    // Dane potrzebne do edycji zadania
    public record EditTaskRequest(
            @NotNull @Positive Long targetWardId,
            @NotBlank @Size(max = 100) String title,
            String description
    ) {}

    public record CreateTaskResponse(Long taskId) {}
}