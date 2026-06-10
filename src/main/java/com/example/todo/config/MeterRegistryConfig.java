package com.example.todo.config;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.config.MeterFilterReply;
import io.micrometer.core.instrument.distribution.DistributionStatisticConfig;
import org.springframework.boot.actuate.autoconfigure.metrics.MeterRegistryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Централизованная настройка метрик: common tags, фильтры и distribution statistics.
 */
@Configuration
public class MeterRegistryConfig {

    /**
     * Добавляет общие теги ко всем метрикам.
     * 
     * Common tags - это теги, которые будут автоматически добавлены
     * к каждой метрике, зарегистрированной в MeterRegistry.
     * 
     * Полезно для:
     * - Идентификации приложения в многосервисной среде
     * - Указания среды выполнения (dev/stage/prod)
     * - Версионирования для canary deployments
     *
     * ВАЖНО: тег application здесь НЕ задаём - он уже задан декларативно
     * в application.yml (management.metrics.tags.application). Два источника
     * правды для одного тега - прямой путь к рассинхрону значений.
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> commonTags() {
        return registry -> registry.config()
                .commonTags(
                        "team", "backend",
                        "version", "1.0.0"
                );
    }

    /**
     * Настраивает фильтры для метрик.
     * 
     * MeterFilter позволяет:
     * - Переименовывать метрики
     * - Добавлять/удалять теги
     * - Включать/выключать метрики
     * - Настраивать distribution statistics
     */
    @Bean
    public MeterRegistryCustomizer<MeterRegistry> metricsFilters() {
        return registry -> registry.config()
                // Фильтр для защиты от cardinality explosion
                .meterFilter(MeterFilter.maximumAllowableTags("http.server.requests", "uri", 100, MeterFilter.deny()))

                // ВНИМАНИЕ: НЕ отключайте jvm.gc.pause - на этой метрике построены
                // алерт LongGCPauses, recording rule job:jvm_gc:time_ratio_5m и панель
                // GC Pauses в Grafana. Пример "отключения лишнего" см. ниже (disableUnneeded).

                // ПРИМЕЧАНИЕ: Переименование метрик закомментировано, чтобы сохранить
                // стандартное имя http.server.requests (в Prometheus: http_server_requests_seconds_*).
                // Все PromQL-запросы в prometheus/ и в дашборде используют это стандартное имя.
                // Раскомментируйте, если хотите использовать кастомное имя метрики.
                //
                // .meterFilter(new MeterFilter() {
                //     @Override
                //     public Meter.Id map(Meter.Id id) {
                //         // Пример: переименование метрики
                //         if (id.getName().equals("http.server.requests")) {
                //             return id.withName("http_requests");
                //         }
                //         return id;
                //     }
                // })

                // Настройка distribution statistics - ТОЛЬКО для бизнес-таймеров tasks.*
                //
                // ВАЖНО: не включайте percentilesHistogram для ВСЕХ таймеров подряд.
                // Каждая гистограмма - это ~60-70 серий le="..." на каждую комбинацию
                // тегов. Для repository.method.duration (repository x method x operation
                // x outcome) или для всех таймеров большого приложения это даст тысячи
                // лишних серий - собственноручно устроенный cardinality explosion.
                .meterFilter(new MeterFilter() {
                    @Override
                    public DistributionStatisticConfig configure(Meter.Id id, DistributionStatisticConfig config) {
                        if (id.getType() == Meter.Type.TIMER && id.getName().startsWith("tasks.")) {
                            return DistributionStatisticConfig.builder()
                                    .percentilesHistogram(true)
                                    .minimumExpectedValue(Duration.ofMillis(1).toNanos())
                                    .maximumExpectedValue(Duration.ofSeconds(30).toNanos())
                                    .build()
                                    .merge(config);
                        }
                        return config;
                    }
                });
    }

    /**
     * Фильтр для ограничения кардинальности тегов.
     * 
     * ВАЖНО: Этот фильтр защищает от ошибок в коде,
     * когда кто-то случайно добавляет high-cardinality теги
     * (например, user_id, request_id).
     */
    @Bean
    public MeterFilter cardinalityLimiter() {
        return new MeterFilter() {
            @Override
            public MeterFilterReply accept(Meter.Id id) {
                // Запрещаем опасные теги
                if (id.getTag("user_id") != null ||
                    id.getTag("request_id") != null ||
                    id.getTag("session_id") != null) {
                    return MeterFilterReply.DENY;
                }
                return MeterFilterReply.NEUTRAL;
            }
        };
    }

    /**
     * Пример отключения действительно лишних/шумных метрик.
     *
     * Здесь безопасно отключать метрики, которые НЕ используются в дашбордах,
     * алертах и recording rules. Не отключайте jvm.gc.pause и http.server.requests.
     */
    @Bean
    public MeterFilter disableUnneeded() {
        return MeterFilter.deny(id -> {
            String name = id.getName();
            // logback-метрики обычно не нужны в Prometheus
            return name.startsWith("logback");
        });
    }
}
