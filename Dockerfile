# Multi-stage build для Spring Boot приложения
FROM eclipse-temurin:17-jdk-alpine AS builder

# Устанавливаем Maven
RUN apk add --no-cache maven

WORKDIR /app

# Копируем pom.xml для кэширования зависимостей
COPY pom.xml .

# Загружаем зависимости (кэшируется, если pom.xml не изменился)
RUN mvn dependency:go-offline -B

# Копируем исходный код
COPY src src

# Собираем приложение
RUN mvn package -DskipTests -B

# Runtime stage
FROM eclipse-temurin:17-jre-alpine

# Устанавливаем wget для healthcheck
RUN apk add --no-cache wget

WORKDIR /app

# Создаём пользователя для безопасности
RUN addgroup -g 1001 appgroup && adduser -u 1001 -G appgroup -D appuser

# Копируем JAR из builder stage
COPY --from=builder /app/target/*.jar app.jar

# Переключаемся на непривилегированного пользователя
USER appuser

# JVM флаги для production + мониторинг.
# MaxRAMPercentage привязывает heap к лимиту памяти КОНТЕЙНЕРА (см. mem_limit
# в docker-compose.yml). Без него JVM возьмёт 25% RAM хоста, и алерты на heap
# будут считаться от непредсказуемого максимума.
ENV JAVA_OPTS="-XX:+UseG1GC \
    -XX:MaxGCPauseMillis=100 \
    -XX:MaxRAMPercentage=75.0 \
    -XX:+HeapDumpOnOutOfMemoryError \
    -XX:HeapDumpPath=/tmp/heapdump.hprof \
    -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=10s --start-period=40s --retries=3 \
    CMD wget -q --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
