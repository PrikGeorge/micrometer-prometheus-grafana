package com.example.todo.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Аспект для автоматического измерения времени выполнения repository-методов.
 * Создаёт метрики для всех методов Repository, не трогая код самих репозиториев.
 */
@Aspect
@Component
public class RepositoryMetricsAspect {

    private static final Logger log = LoggerFactory.getLogger(RepositoryMetricsAspect.class);

    private final MeterRegistry meterRegistry;

    public RepositoryMetricsAspect(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * Pointcut для всех методов в классах, заканчивающихся на Repository.
     * 
     * Перехватывает:
     * - TaskRepository.findById()
     * - TaskRepository.save()
     * - TaskRepository.findByStatus()
     * - и все другие методы репозиториев
     */
    @Around("execution(* com.example.todo.repository.*Repository.*(..))")
    public Object measureRepositoryCall(ProceedingJoinPoint joinPoint) throws Throwable {
        // Извлекаем информацию о методе
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String repositoryName = signature.getDeclaringType().getSimpleName();
        String methodName = signature.getName();

        // Определяем тип операции (read/write)
        String operationType = determineOperationType(methodName);

        // Создаём sample для измерения времени
        Timer.Sample sample = Timer.start(meterRegistry);

        String outcome = "success";
        try {
            // Выполняем оригинальный метод
            return joinPoint.proceed();
        } catch (Throwable ex) {
            outcome = "error";
            // Записываем метрику ошибок
            meterRegistry.counter("repository.errors.total",
                    "repository", repositoryName,
                    "method", methodName,
                    "exception", ex.getClass().getSimpleName()
            ).increment();
            throw ex;
        } finally {
            // Останавливаем таймер и записываем метрику.
            // Публикуем ТОЛЬКО гистограмму (publishPercentileHistogram):
            // перцентили по бакетам считает Prometheus (histogram_quantile),
            // и их можно агрегировать между инстансами. Клиентские
            // publishPercentiles рядом с гистограммой - лишние серии без новой
            // информации: предвычисленные на клиенте перцентили агрегировать нельзя.
            sample.stop(Timer.builder("repository.method.duration")
                    .description("Время выполнения методов репозитория")
                    .tag("repository", repositoryName)
                    .tag("method", methodName)
                    .tag("operation", operationType)
                    .tag("outcome", outcome)
                    .publishPercentileHistogram()
                    .register(meterRegistry));

            log.trace("Repository call: {}.{}() - {}", repositoryName, methodName, outcome);
        }
    }

    /**
     * Определяет тип операции по имени метода.
     * 
     * Spring Data JPA использует соглашения об именовании:
     * - find*, get*, read*, query*, search*, stream* -> read
     * - count*, exists* -> read
     * - save*, persist*, merge* -> write
     * - delete*, remove* -> delete
     */
    private String determineOperationType(String methodName) {
        String lowerName = methodName.toLowerCase();

        if (lowerName.startsWith("find") ||
            lowerName.startsWith("get") ||
            lowerName.startsWith("read") ||
            lowerName.startsWith("query") ||
            lowerName.startsWith("search") ||
            lowerName.startsWith("stream") ||
            lowerName.startsWith("count") ||
            lowerName.startsWith("exists")) {
            return "read";
        }

        if (lowerName.startsWith("save") ||
            lowerName.startsWith("persist") ||
            lowerName.startsWith("merge") ||
            lowerName.startsWith("update") ||
            lowerName.startsWith("insert")) {
            return "write";
        }

        if (lowerName.startsWith("delete") ||
            lowerName.startsWith("remove")) {
            return "delete";
        }

        return "other";
    }
}
