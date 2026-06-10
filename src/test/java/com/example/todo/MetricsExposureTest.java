package com.example.todo;

import com.example.todo.model.TaskPriority;
import com.example.todo.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверяет, что метрики экспортируются под ожидаемыми именами.
 *
 * Главное назначение - регрессионная защита от бага двойного суффикса:
 * счётчик с именем "tasks.created" должен давать tasks_created_total,
 * а НЕ tasks_created_total_total. На эти имена опираются recording rules,
 * алерты и дашборд Grafana.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MetricsExposureTest {

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    TaskService taskService;

    @Test
    void prometheusEndpointExposesExpectedMetricNames() {
        // Генерируем немного бизнес-активности
        taskService.createTask("test", "desc", TaskPriority.HIGH);

        ResponseEntity<String> response = restTemplate
                .withBasicAuth("prometheus", "prometheus")
                .getForEntity(url("/actuator/prometheus"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String body = response.getBody();
        assertThat(body).isNotNull();

        // Бизнес-счётчики имеют единый суффикс _total
        assertThat(body).contains("tasks_created_total");
        assertThat(body).contains("tasks_completed_total");
        assertThat(body).contains("tasks_deleted_total");

        // И НЕ задвоенный суффикс
        assertThat(body).doesNotContain("tasks_created_total_total");
        assertThat(body).doesNotContain("tasks_completed_total_total");

        // Gauge активных задач
        assertThat(body).contains("tasks_active_count");

        // Common tag application применён единообразно
        assertThat(body).contains("application=\"todo-monitoring-demo\"");
        // Старого "раздвоенного" значения тега быть не должно
        assertThat(body).doesNotContain("application=\"todo-app\"");
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
