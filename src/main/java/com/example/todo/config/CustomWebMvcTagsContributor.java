package com.example.todo.config;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.server.observation.DefaultServerRequestObservationConvention;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;

/**
 * Добавляет бизнес-теги (api.version, operation.type) к HTTP-метрикам.
 *
 * В Spring Boot 3.x используется ServerRequestObservationConvention
 * вместо устаревшего WebMvcTagsContributor.
 *
 * ВАЖНО: наследуемся от DefaultServerRequestObservationConvention, а НЕ просто
 * реализуем интерфейс ServerRequestObservationConvention. Дефолтный метод
 * интерфейса возвращает ПУСТОЙ набор тегов - стандартные method/uri/status/outcome
 * добавляет именно конкретный класс. Если реализовать интерфейс напрямую и звать
 * super у интерфейса, стандартные теги пропадут, и status исчезнет из метрик
 * (тогда error rate, RED-метрики по статусу и SLI по 5xx перестанут работать).
 */
@Component
public class CustomWebMvcTagsContributor extends DefaultServerRequestObservationConvention {

    @Override
    public KeyValues getLowCardinalityKeyValues(ServerRequestObservationContext context) {
        // Стандартные теги (method, uri, status, outcome, exception) от базового класса
        KeyValues keyValues = super.getLowCardinalityKeyValues(context);
        
        HttpServletRequest request = context.getCarrier();
        
        // Добавляем версию API из URL (/api/v1/... -> v1)
        String apiVersion = extractApiVersion(request.getRequestURI());
        keyValues = keyValues.and(KeyValue.of("api.version", apiVersion));
        
        // Добавляем тип операции на основе HTTP метода и пути
        String operationType = determineOperationType(request.getMethod(), request.getRequestURI());
        keyValues = keyValues.and(KeyValue.of("operation.type", operationType));
        
        return keyValues;
    }

    /**
     * Извлекает версию API из URI.
     * /api/v1/tasks -> v1
     * /api/v2/tasks -> v2
     * /api/tasks -> v0 (нет версии)
     */
    private String extractApiVersion(String uri) {
        if (uri == null) {
            return "unknown";
        }
        
        // Ищем паттерн /v{number}/
        int vIndex = uri.indexOf("/v");
        if (vIndex >= 0 && vIndex + 2 < uri.length()) {
            int endIndex = uri.indexOf('/', vIndex + 1);
            if (endIndex < 0) {
                endIndex = uri.length();
            }
            String version = uri.substring(vIndex + 1, endIndex);
            // Проверяем, что это действительно версия (v1, v2, etc.)
            if (version.matches("v\\d+")) {
                return version;
            }
        }
        
        // Если версии нет в URL, возвращаем v0
        return "v0";
    }

    /**
     * Определяет тип бизнес-операции на основе HTTP метода и пути.
     * 
     * ВАЖНО: Используйте только low-cardinality значения!
     * Не добавляйте сюда ID, имена пользователей и т.д.
     */
    private String determineOperationType(String method, String uri) {
        if (uri == null || method == null) {
            return "unknown";
        }
        
        // Actuator endpoints
        if (uri.startsWith("/actuator")) {
            return "monitoring";
        }
        
        // Tasks API
        if (uri.contains("/tasks")) {
            return switch (method.toUpperCase()) {
                case "GET" -> uri.matches(".*/tasks/\\d+$") ? "task_read" : "task_list";
                case "POST" -> uri.endsWith("/complete") ? "task_complete" : "task_create";
                case "PUT" -> "task_update";
                case "DELETE" -> "task_delete";
                default -> "task_other";
            };
        }
        
        // Другие endpoints
        return "other";
    }

    @Override
    public String getName() {
        return "http.server.requests";
    }
}
