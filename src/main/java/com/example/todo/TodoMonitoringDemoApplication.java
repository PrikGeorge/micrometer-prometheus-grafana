package com.example.todo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Точка входа в приложение TODO Monitoring Demo.
 *
 * Доступные endpoints:
 *   - API: http://localhost:8080/api/tasks
 *   - Метрики: http://localhost:8080/actuator/prometheus
 *   - Health: http://localhost:8080/actuator/health
 *   - H2 Console: http://localhost:8080/h2-console
 */
@SpringBootApplication
@EnableScheduling
public class TodoMonitoringDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(TodoMonitoringDemoApplication.class, args);
    }
}
