package com.example.todo.repository;

import com.example.todo.model.Task;
import com.example.todo.model.TaskPriority;
import com.example.todo.model.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Репозиторий для работы с задачами.
 * Стандартный Spring Data JPA с дополнительными методами под метрики.
 */
@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {

    /**
     * Поиск задач по статусу.
     * Используется для Gauge метрики активных задач.
     */
    List<Task> findByStatus(TaskStatus status);

    /**
     * Поиск задач по приоритету.
     * Используется для Distribution Summary метрик.
     */
    List<Task> findByPriority(TaskPriority priority);

    /**
     * Подсчёт задач по статусу.
     * Эффективнее для метрик, чем загрузка всех сущностей.
     */
    long countByStatus(TaskStatus status);

    /**
     * Подсчёт задач по приоритету.
     */
    long countByPriority(TaskPriority priority);

    /**
     * Подсчёт активных задач (не завершённых и не отменённых).
     * Используется для Gauge метрики.
     */
    @Query("SELECT COUNT(t) FROM Task t WHERE t.status IN ('PENDING', 'IN_PROGRESS')")
    long countActiveTasks();

    /**
     * Поиск задач по статусу и приоритету.
     */
    List<Task> findByStatusAndPriority(TaskStatus status, TaskPriority priority);
}
