# TODO Monitoring Demo

Демо-проект для статьи "Дело о молчаливой JVM: мониторинг Spring Boot с Prometheus и Grafana. Production-нуар" (Micrometer + Prometheus + Grafana + Alertmanager).

## Быстрый старт

### Предварительные требования

1. **Docker Desktop** (обязательно!)
   - Скачайте с https://www.docker.com/products/docker-desktop/
   - Установите и запустите Docker Desktop
   - Включите WSL интеграцию: Settings → Resources → WSL Integration → Enable

2. **Docker Compose** (входит в Docker Desktop)

### Запуск проекта

Из корня проекта (`todo-monitoring-demo/`):

```bash
docker compose up -d
```

> В Docker-профиле автоматически включён генератор демонстрационной нагрузки
> (`demo.traffic.enabled=true`): он создаёт/завершает задачи и дёргает
> `/api/demo/work` с переменной задержкой и редкими ошибками. Благодаря этому
> графики, перцентили, error rate и burn rate оживают сразу после запуска.
> Отключить: `demo.traffic.enabled=false` (или переменная окружения
> `DEMO_TRAFFIC_ENABLED=false`).

### Запуск без Docker (локально)

Maven Wrapper уже в репозитории, отдельный Maven не нужен:

```bash
# Linux/WSL
./mvnw spring-boot:run

# Windows (PowerShell)
.\mvnw.cmd spring-boot:run
```

Чтобы при локальном запуске тоже шла нагрузка, включите профиль или свойство:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--demo.traffic.enabled=true
```

### Проверка статуса

**Windows:**
```powershell
.\check-status.ps1
```

**WSL/Linux:**
```bash
./check-status.sh
```

Или вручную:
```bash
docker compose ps
```

### Доступ к сервисам

После запуска (подождите 1-2 минуты) откройте в браузере:

- **Spring Boot приложение:** http://localhost:8080
- **Метрики Prometheus:** http://localhost:8080/actuator/prometheus
- **Prometheus UI:** http://localhost:9090
- **Grafana:** http://localhost:3000 (admin/admin)

### Остановка проекта

```bash
docker compose down
```

### Очистка (удаление всех данных)

```bash
docker compose down -v
```

## Решение проблем

Если URL не загружаются, см. [TROUBLESHOOTING.md](./TROUBLESHOOTING.md)

### Быстрая диагностика

1. Проверьте, что Docker Desktop запущен (зелёный индикатор)
2. Проверьте статус контейнеров: `docker compose ps`
3. Проверьте логи: `docker compose logs`
4. Убедитесь, что порты не заняты

## Структура проекта

```
todo-monitoring-demo/
├── src/                    # Spring Boot приложение
├── prometheus/             # Конфигурация Prometheus
├── grafana/                # Конфигурация Grafana
├── docker-compose.yml      # Docker Compose конфигурация
├── Dockerfile             # Docker образ для приложения
└── pom.xml                # Maven зависимости
```

## Использование

> API защищён Basic Auth (роль USER): `user/user`. Метрики - роль METRICS: `prometheus/prometheus`.

### Создание задачи

```bash
curl -u user:user -X POST http://localhost:8080/api/tasks \
  -H "Content-Type: application/json" \
  -d '{"title": "Test task", "description": "Test", "priority": "MEDIUM"}'
```

### Получение всех задач

```bash
curl -u user:user http://localhost:8080/api/tasks
```

### Просмотр метрик

```bash
curl -u prometheus:prometheus http://localhost:8080/actuator/prometheus | grep tasks
```

## Дополнительная информация

- [TROUBLESHOOTING.md](./TROUBLESHOOTING.md) - решение проблем
- [check-status.sh](./check-status.sh) - скрипт проверки статуса (Linux/WSL)
- [check-status.ps1](./check-status.ps1) - скрипт проверки статуса (Windows)
