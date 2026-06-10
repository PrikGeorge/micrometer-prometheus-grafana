package com.example.todo.controller;

import com.example.todo.model.Task;
import com.example.todo.model.TaskPriority;
import com.example.todo.model.TaskStatus;
import com.example.todo.service.TaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST-контроллер для работы с задачами.
 * Стандартный CRUD; HTTP-метрики собираются автоматически через
 * Spring Boot Actuator + Micrometer.
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * Получить все задачи.
     * GET /api/tasks
     */
    @GetMapping
    public ResponseEntity<List<Task>> getAllTasks() {
        return ResponseEntity.ok(taskService.getAllTasks());
    }

    /**
     * Получить задачу по ID.
     * GET /api/tasks/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<Task> getTask(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.getTask(id));
    }

    /**
     * Получить задачи по статусу.
     * GET /api/tasks?status=PENDING
     */
    @GetMapping(params = "status")
    public ResponseEntity<List<Task>> getTasksByStatus(@RequestParam TaskStatus status) {
        return ResponseEntity.ok(taskService.getTasksByStatus(status));
    }

    /**
     * Создать новую задачу.
     * POST /api/tasks
     */
    @PostMapping
    public ResponseEntity<Task> createTask(@Valid @RequestBody CreateTaskRequest request) {
        Task task = taskService.createTask(
                request.title(),
                request.description(),
                request.priority() != null ? request.priority() : TaskPriority.MEDIUM
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(task);
    }

    /**
     * Обновить задачу.
     * PUT /api/tasks/{id}
     */
    @PutMapping("/{id}")
    public ResponseEntity<Task> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTaskRequest request) {
        Task task = taskService.updateTask(
                id,
                request.title(),
                request.description(),
                request.status(),
                request.priority()
        );
        return ResponseEntity.ok(task);
    }

    /**
     * Завершить задачу.
     * POST /api/tasks/{id}/complete
     */
    @PostMapping("/{id}/complete")
    public ResponseEntity<Task> completeTask(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.completeTask(id));
    }

    /**
     * Удалить задачу.
     * DELETE /api/tasks/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@PathVariable Long id) {
        taskService.deleteTask(id);
        return ResponseEntity.noContent().build();
    }

    // === DTO для запросов ===

    /**
     * DTO для создания задачи.
     */
    public record CreateTaskRequest(
            @NotBlank(message = "Название обязательно")
            @Size(min = 1, max = 255, message = "Название от 1 до 255 символов")
            String title,

            @Size(max = 2000, message = "Описание до 2000 символов")
            String description,

            TaskPriority priority
    ) {}

    /**
     * DTO для обновления задачи.
     */
    public record UpdateTaskRequest(
            @NotBlank(message = "Название обязательно")
            @Size(min = 1, max = 255)
            String title,

            @Size(max = 2000)
            String description,

            TaskStatus status,

            TaskPriority priority
    ) {}

    // === Обработка исключений ===

    @ExceptionHandler(TaskService.TaskNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleTaskNotFound(TaskService.TaskNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorResponse> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("BAD_REQUEST", ex.getMessage()));
    }

    /**
     * DTO для ответа об ошибке.
     */
    public record ErrorResponse(String code, String message) {}
}
