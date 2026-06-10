package com.example.todo.event;

import com.example.todo.model.Task;

/**
 * Событие создания задачи. Используется для event-driven сбора метрик.
 */
public record TaskCreatedEvent(Task task) {
}
