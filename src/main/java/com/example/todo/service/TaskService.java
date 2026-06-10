package com.example.todo.service;

import com.example.todo.event.TaskCompletedEvent;
import com.example.todo.event.TaskCreatedEvent;
import com.example.todo.event.TaskStatusChangedEvent;
import com.example.todo.model.Task;
import com.example.todo.model.TaskPriority;
import com.example.todo.model.TaskStatus;
import com.example.todo.repository.TaskRepository;
import io.micrometer.core.instrument.*;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Сервис для работы с задачами.
 *
 * Демонстрирует все четыре типа метрик Micrometer:
 *   - Counter: подсчёт созданных/завершённых/удалённых задач
 *   - Gauge: текущее количество активных задач
 *   - Timer: время выполнения бизнес-операций
 *   - Distribution Summary: распределение значений (приоритетов задач)
 *
 * Два честных предупреждения о прямых инкрементах в @Transactional-методах:
 *
 * 1. Откаты. Counter.increment() здесь выполняется ДО коммита транзакции.
 *    Если транзакция откатится, счётчик уже увеличен - метрика дрейфует от БД.
 *    Для демо это приемлемо; точный вариант - события + слушатель с
 *    @TransactionalEventListener(AFTER_COMMIT), см. MetricsEventListener.
 *
 * 2. Несколько инстансов. activeTasksGauge - значение в памяти ОДНОГО инстанса
 *    при общей БД. При горизонтальном масштабировании каждая реплика видит
 *    только свои операции, а после рестарта переинициализируется полным числом
 *    из БД - сумма по инстансам теряет смысл. Для нескольких реплик gauge нужно
 *    читать из БД (с кэшем) или агрегировать иначе.
 */
@Service
@Transactional
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository taskRepository;
    private final MeterRegistry meterRegistry;
    private final ApplicationEventPublisher eventPublisher;

    // === COUNTERS: считают события ===
    private Counter tasksCreatedCounter;
    private Counter tasksCompletedCounter;
    private Counter tasksDeletedCounter;

    // === GAUGE: текущее состояние ===
    // AtomicInteger для thread-safe обновления Gauge
    private final AtomicInteger activeTasksGauge = new AtomicInteger(0);

    // === TIMER: время выполнения операций ===
    private Timer taskProcessingTimer;

    // === DISTRIBUTION SUMMARY: распределение значений ===
    private DistributionSummary taskPrioritySummary;

    public TaskService(TaskRepository taskRepository,
                       MeterRegistry meterRegistry,
                       ApplicationEventPublisher eventPublisher) {
        this.taskRepository = taskRepository;
        this.meterRegistry = meterRegistry;
        this.eventPublisher = eventPublisher;
    }

    @PostConstruct
    public void initMetrics() {
        // ВАЖНО: имя счётчика НЕ должно заканчиваться на ".total".
        // Micrometer сам добавляет суффикс _total для Prometheus, поэтому
        // имя "tasks.created" превращается в метрику tasks_created_total.
        // Если назвать "tasks.created.total" - получится tasks_created_total_total.
        //
        // Тег application здесь НЕ задаётся: его проставляют common tags
        // (см. MeterRegistryConfig), иначе у бизнес-метрик и у JVM/HTTP-метрик
        // окажутся разные значения тега application.
        tasksCreatedCounter = Counter.builder("tasks.created")
                .description("Общее количество созданных задач")
                .register(meterRegistry);

        // Counter для завершённых задач
        tasksCompletedCounter = Counter.builder("tasks.completed")
                .description("Общее количество завершённых задач")
                .register(meterRegistry);

        // Counter для удалённых задач
        tasksDeletedCounter = Counter.builder("tasks.deleted")
                .description("Общее количество удалённых задач")
                .register(meterRegistry);

        // Gauge для активных задач (PENDING + IN_PROGRESS).
        // Читаем кэшированное значение из AtomicInteger - без запросов к БД на каждый scrape.
        Gauge.builder("tasks.active.count", activeTasksGauge, AtomicInteger::get)
                .description("Текущее количество активных задач")
                .register(meterRegistry);

        // Timer для измерения времени обработки задачи
        taskProcessingTimer = Timer.builder("tasks.processing.time")
                .description("Время обработки задачи от создания до завершения")
                .publishPercentiles(0.5, 0.75, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(meterRegistry);

        // Distribution Summary для распределения приоритетов
        taskPrioritySummary = DistributionSummary.builder("tasks.priority.distribution")
                .description("Распределение приоритетов создаваемых задач")
                .publishPercentiles(0.5, 0.75, 0.95)
                .register(meterRegistry);

        // Инициализируем счётчик активных задач из БД (однократно, при старте)
        updateActiveTasksGauge();
    }

    /**
     * Создание новой задачи.
     * Демонстрирует: Counter.increment(), DistributionSummary.record()
     */
    public Task createTask(String title, String description, TaskPriority priority) {
        Task task = new Task(title, description, priority);
        Task savedTask = taskRepository.save(task);

        // Увеличиваем counter созданных задач
        tasksCreatedCounter.increment();

        // Записываем приоритет в distribution summary
        taskPrioritySummary.record(priority.getWeight());

        // Counter с динамическим тегом приоритета
        meterRegistry.counter("tasks.created.by.priority",
                "priority", priority.name().toLowerCase()
        ).increment();

        // Обновляем gauge активных задач
        activeTasksGauge.incrementAndGet();

        // Публикуем событие для event-driven метрик
        eventPublisher.publishEvent(new TaskCreatedEvent(savedTask));

        log.info("Created task: {}", savedTask);
        return savedTask;
    }

    /**
     * Получение задачи по ID.
     */
    @Transactional(readOnly = true)
    public Task getTask(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
    }

    /**
     * Получение всех задач.
     */
    @Transactional(readOnly = true)
    public List<Task> getAllTasks() {
        return taskRepository.findAll();
    }

    /**
     * Получение задач по статусу.
     */
    @Transactional(readOnly = true)
    public List<Task> getTasksByStatus(TaskStatus status) {
        return taskRepository.findByStatus(status);
    }

    /**
     * Обновление задачи.
     * Демонстрирует: отслеживание изменения статуса
     */
    public Task updateTask(Long id, String title, String description,
                           TaskStatus status, TaskPriority priority) {
        Task task = getTask(id);
        TaskStatus previousStatus = task.getStatus();

        task.setTitle(title);
        task.setDescription(description);
        task.setPriority(priority);

        // Если статус изменился
        if (previousStatus != status) {
            task.setStatus(status);
            handleStatusChange(task, previousStatus, status);
        }

        Task updatedTask = taskRepository.save(task);
        log.info("Updated task: {}", updatedTask);
        return updatedTask;
    }

    /**
     * Завершение задачи.
     * Демонстрирует: Timer.record(), Counter.increment()
     */
    public Task completeTask(Long id) {
        Task task = getTask(id);
        TaskStatus previousStatus = task.getStatus();

        if (task.getStatus() == TaskStatus.DONE) {
            throw new IllegalStateException("Задача уже завершена");
        }

        task.setStatus(TaskStatus.DONE);
        task.setCompletedAt(LocalDateTime.now());

        // Считаем время от создания до завершения
        Duration processingTime = Duration.between(task.getCreatedAt(), task.getCompletedAt());

        // Записываем в Timer
        taskProcessingTimer.record(processingTime);

        // Увеличиваем counter завершённых задач
        tasksCompletedCounter.increment();

        // Counter с тегом приоритета для анализа
        meterRegistry.counter("tasks.completed.by.priority",
                "priority", task.getPriority().name().toLowerCase()
        ).increment();

        // Уменьшаем gauge активных задач
        activeTasksGauge.decrementAndGet();

        Task completedTask = taskRepository.save(task);

        // Публикуем событие завершения
        eventPublisher.publishEvent(new TaskCompletedEvent(completedTask, processingTime));
        eventPublisher.publishEvent(new TaskStatusChangedEvent(task, previousStatus, TaskStatus.DONE));

        log.info("Completed task: {} in {}", completedTask, processingTime);
        return completedTask;
    }

    /**
     * Удаление задачи.
     */
    public void deleteTask(Long id) {
        Task task = getTask(id);

        // Если задача была активной, уменьшаем gauge
        if (task.getStatus() == TaskStatus.PENDING ||
            task.getStatus() == TaskStatus.IN_PROGRESS) {
            activeTasksGauge.decrementAndGet();
        }

        taskRepository.delete(task);

        // Увеличиваем counter удалённых задач
        tasksDeletedCounter.increment();

        log.info("Deleted task: {}", id);
    }

    /**
     * Обработка изменения статуса задачи.
     */
    private void handleStatusChange(Task task, TaskStatus from, TaskStatus to) {
        // Counter переходов между статусами
        meterRegistry.counter("tasks.status.transitions",
                "from", from.name().toLowerCase(),
                "to", to.name().toLowerCase()
        ).increment();

        // Обновляем gauge активных задач
        boolean wasActive = (from == TaskStatus.PENDING || from == TaskStatus.IN_PROGRESS);
        boolean isActive = (to == TaskStatus.PENDING || to == TaskStatus.IN_PROGRESS);

        if (wasActive && !isActive) {
            activeTasksGauge.decrementAndGet();
        } else if (!wasActive && isActive) {
            activeTasksGauge.incrementAndGet();
        }

        // Публикуем событие
        eventPublisher.publishEvent(new TaskStatusChangedEvent(task, from, to));
    }

    /**
     * Обновление gauge из БД (для синхронизации при старте).
     */
    private void updateActiveTasksGauge() {
        long activeTasks = taskRepository.countActiveTasks();
        activeTasksGauge.set((int) activeTasks);
    }

    /**
     * Исключение для несуществующей задачи.
     */
    public static class TaskNotFoundException extends RuntimeException {
        public TaskNotFoundException(Long id) {
            super("Задача не найдена: " + id);
        }
    }
}
