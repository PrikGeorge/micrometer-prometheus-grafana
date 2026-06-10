package com.example.todo.event;

import com.example.todo.model.Task;
import com.example.todo.model.TaskStatus;

/**
 * Событие изменения статуса задачи. Используется для отслеживания переходов между статусами.
 */
public record TaskStatusChangedEvent(
        Task task,
        TaskStatus previousStatus,
        TaskStatus newStatus
) {
}
