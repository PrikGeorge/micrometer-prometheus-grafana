package com.example.todo.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Демонстрационный контроллер для генерации реалистичных HTTP-метрик.
 *
 * Создаёт переменную латентность и периодические ошибки 5xx, чтобы на дашбордах
 * было видно RED-метрики, перцентили, error rate, SLO/SLI и burn rate.
 * Эндпоинты намеренно открыты (permitAll): это демо, в production так не делают.
 */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private static final Logger log = LoggerFactory.getLogger(DemoController.class);

    /**
     * Имитация полезной работы с tail latency.
     * ~90% запросов быстрые (< 150 мс), ~10% - медленные хвосты (до ~2.8 с),
     * ~4% завершаются ошибкой 5xx.
     */
    @GetMapping("/work")
    public Map<String, Object> work() throws InterruptedException {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        long delayMs = rnd.nextInt(100) < 90
                ? rnd.nextInt(150)
                : 300 + rnd.nextInt(2500);
        Thread.sleep(delayMs);

        if (rnd.nextInt(100) < 4) {
            log.debug("Demo: simulated 5xx error");
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Simulated downstream failure");
        }

        return Map.of("status", "ok", "delayMs", delayMs);
    }
}
