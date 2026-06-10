package com.example.todo.event;

import com.example.todo.model.Task;
import java.time.Duration;

/**
 * Событие завершения задачи. Содержит время выполнения для Timer-метрики.
 */
public record TaskCompletedEvent(Task task, Duration processingTime) {
}
