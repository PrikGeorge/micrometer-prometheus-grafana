package com.example.todo.config;

import com.example.todo.event.TaskCompletedEvent;
import com.example.todo.event.TaskCreatedEvent;
import com.example.todo.event.TaskStatusChangedEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.TimeUnit;

/**
 * Слушатель доменных событий для сбора метрик через Spring Events.
 *
 * Event-driven подход даёт loose coupling между бизнес-логикой и мониторингом:
 * - Separation of Concerns: бизнес-логика не знает о метриках
 * - тестируемость: события легко мокать
 * - гибкость: новых слушателей можно добавлять без изменения сервиса
 *
 * ВАЖНО: используем @TransactionalEventListener(AFTER_COMMIT), а не @EventListener.
 * События публикуются ВНУТРИ @Transactional-методов сервиса. Обычный
 * @EventListener сработал бы немедленно - и при откате транзакции счётчик
 * остался бы увеличенным, хотя задача в БД так и не появилась. Метрики начали
 * бы медленно "уезжать" от реальности. AFTER_COMMIT гарантирует: считаем
 * только то, что реально зафиксировано в базе.
 * fallbackExecution = true позволяет слушателю работать и вне транзакции.
 */
@Component
public class MetricsEventListener {

    private static final Logger log = LoggerFactory.getLogger(MetricsEventListener.class);

    private final MeterRegistry meterRegistry;

    // Метрики, создаваемые на основе событий
    private Counter eventTasksCreated;
    private Counter eventTasksCompleted;
    private Timer eventProcessingTimer;
    private DistributionSummary processingDurationSummary;

    public MetricsEventListener(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @PostConstruct
    public void initMetrics() {
        // Counter созданных задач (event-driven)
        eventTasksCreated = Counter.builder("events.tasks.created")
                .description("Количество созданных задач (через события)")
                .tag("source", "event")
                .register(meterRegistry);

        // Counter завершённых задач (event-driven)
        eventTasksCompleted = Counter.builder("events.tasks.completed")
                .description("Количество завершённых задач (через события)")
                .tag("source", "event")
                .register(meterRegistry);

        // Timer обработки событий
        eventProcessingTimer = Timer.builder("events.processing.time")
                .description("Время обработки событий задач")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(meterRegistry);

        // Distribution summary для времени выполнения задач
        processingDurationSummary = DistributionSummary.builder("tasks.duration.seconds")
                .description("Распределение времени выполнения задач в секундах")
                .baseUnit("seconds")
                .publishPercentiles(0.5, 0.75, 0.95, 0.99)
                .register(meterRegistry);
    }

    /**
     * Обработка события создания задачи.
     * Срабатывает только после успешного коммита транзакции.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleTaskCreated(TaskCreatedEvent event) {
        Timer.Sample sample = Timer.start(meterRegistry);

        try {
            // Увеличиваем счётчик
            eventTasksCreated.increment();

            // Метрика с тегом приоритета
            meterRegistry.counter("events.tasks.created.by.priority",
                    "priority", event.task().getPriority().name().toLowerCase(),
                    "source", "event"
            ).increment();

            log.debug("Event: Task created - {} with priority {}",
                    event.task().getId(), event.task().getPriority());

        } finally {
            sample.stop(eventProcessingTimer);
        }
    }

    /**
     * Обработка события завершения задачи.
     * Срабатывает только после успешного коммита транзакции.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleTaskCompleted(TaskCompletedEvent event) {
        Timer.Sample sample = Timer.start(meterRegistry);

        try {
            // Увеличиваем счётчик
            eventTasksCompleted.increment();

            // Записываем время выполнения в секундах
            long durationSeconds = event.processingTime().toSeconds();
            processingDurationSummary.record(durationSeconds);

            // Метрика по приоритету с временем
            meterRegistry.timer("events.tasks.completed.duration",
                    "priority", event.task().getPriority().name().toLowerCase()
            ).record(event.processingTime().toMillis(), TimeUnit.MILLISECONDS);

            // Гистограмма для bucket analysis
            String durationBucket = categorizeDuration(durationSeconds);
            meterRegistry.counter("events.tasks.completed.by.duration",
                    "bucket", durationBucket
            ).increment();

            log.debug("Event: Task completed - {} in {} seconds",
                    event.task().getId(), durationSeconds);

        } finally {
            sample.stop(eventProcessingTimer);
        }
    }

    /**
     * Обработка события изменения статуса.
     * Срабатывает только после успешного коммита транзакции.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleStatusChanged(TaskStatusChangedEvent event) {
        // Метрика переходов между статусами
        meterRegistry.counter("events.tasks.status.changed",
                "from", event.previousStatus().name().toLowerCase(),
                "to", event.newStatus().name().toLowerCase(),
                "priority", event.task().getPriority().name().toLowerCase()
        ).increment();

        log.debug("Event: Task status changed - {} from {} to {}",
                event.task().getId(), event.previousStatus(), event.newStatus());
    }

    /**
     * Категоризация времени выполнения для bucket analysis.
     * 
     * Buckets позволяют анализировать распределение времени:
     * - Сколько задач выполнено быстро (< 1 час)
     * - Сколько за рабочий день (1-8 часов)
     * - Сколько затянулось (> 1 день)
     */
    private String categorizeDuration(long seconds) {
        if (seconds < 60) {
            return "under_1_min";
        } else if (seconds < 3600) {
            return "under_1_hour";
        } else if (seconds < 28800) { // 8 часов
            return "under_8_hours";
        } else if (seconds < 86400) { // 24 часа
            return "under_1_day";
        } else {
            return "over_1_day";
        }
    }
}
