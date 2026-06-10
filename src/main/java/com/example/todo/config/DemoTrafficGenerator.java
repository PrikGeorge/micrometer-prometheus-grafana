package com.example.todo.config;

import com.example.todo.model.Task;
import com.example.todo.model.TaskPriority;
import com.example.todo.service.TaskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Генератор демонстрационной нагрузки.
 *
 * Периодически создаёт/завершает/удаляет задачи и дёргает /api/demo/work,
 * чтобы на дашбордах двигались ВСЕ семейства метрик: бизнес-метрики,
 * repository.method.duration (через AOP), HTTP RED, перцентили, SLO.
 *
 * Включается свойством demo.traffic.enabled=true (по умолчанию включено в профиле docker).
 * В production такой генератор не нужен, это инструмент демонстрации.
 */
@Component
@ConditionalOnProperty(name = "demo.traffic.enabled", havingValue = "true")
public class DemoTrafficGenerator {

    private static final Logger log = LoggerFactory.getLogger(DemoTrafficGenerator.class);
    private static final TaskPriority[] PRIORITIES = TaskPriority.values();

    private final TaskService taskService;
    private final RestClient restClient;

    private final Deque<Long> pendingIds = new ArrayDeque<>();
    private final Deque<Long> doneIds = new ArrayDeque<>();

    public DemoTrafficGenerator(TaskService taskService,
                                @Value("${demo.traffic.base-url:http://localhost:8080}") String baseUrl) {
        this.taskService = taskService;
        this.restClient = RestClient.create(baseUrl);
        log.info("DemoTrafficGenerator enabled, base-url={}", baseUrl);
    }

    @Scheduled(fixedDelayString = "${demo.traffic.interval-ms:5000}")
    public void generateBusinessTraffic() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // 1) Создаём 1-3 задачи
        int toCreate = 1 + rnd.nextInt(3);
        for (int i = 0; i < toCreate; i++) {
            try {
                TaskPriority priority = PRIORITIES[rnd.nextInt(PRIORITIES.length)];
                Task task = taskService.createTask(
                        "demo task " + System.nanoTime(),
                        "auto-generated demo task",
                        priority);
                pendingIds.addLast(task.getId());
            } catch (Exception ex) {
                log.debug("Demo create failed: {}", ex.getMessage());
            }
        }

        // 2) Завершаем до 2 задач
        for (int i = 0; i < 2 && !pendingIds.isEmpty(); i++) {
            Long id = pendingIds.pollFirst();
            try {
                taskService.completeTask(id);
                doneIds.addLast(id);
            } catch (Exception ex) {
                log.debug("Demo complete failed for {}: {}", id, ex.getMessage());
            }
        }

        // 3) Иногда удаляем завершённую задачу, чтобы таблица не росла бесконечно
        if (doneIds.size() > 50) {
            Long id = doneIds.pollFirst();
            try {
                taskService.deleteTask(id);
            } catch (Exception ex) {
                log.debug("Demo delete failed for {}: {}", id, ex.getMessage());
            }
        }
    }

    @Scheduled(fixedDelayString = "${demo.traffic.http-interval-ms:2000}")
    public void generateHttpTraffic() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int calls = 3 + rnd.nextInt(5);
        for (int i = 0; i < calls; i++) {
            try {
                restClient.get().uri("/api/demo/work").retrieve().toBodilessEntity();
            } catch (Exception ex) {
                // 5xx и таймауты - ожидаемая часть демо, они и нужны для error rate
                log.trace("Demo HTTP call failed: {}", ex.getMessage());
            }
        }
    }
}
