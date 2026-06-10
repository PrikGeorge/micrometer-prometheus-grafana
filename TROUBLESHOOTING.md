# Решение проблем с запуском демо-проекта

## Проблема: URL не загружаются

Если ни один из URL не открывается:
- http://localhost:8080/actuator/prometheus
- http://localhost:9090 (Prometheus UI)
- http://localhost:3000 (Grafana)

## Диагностика

### Шаг 1: Проверка Docker

**В Windows (PowerShell или CMD):**
```powershell
docker --version
docker compose version
```

Если команды не работают, установите [Docker Desktop](https://www.docker.com/products/docker-desktop/).

### Шаг 2: Проверка, что Docker Desktop запущен

1. Откройте Docker Desktop
2. Убедитесь, что статус показывает "Running" (зелёный индикатор)
3. В настройках Docker Desktop → Settings → Resources → WSL Integration:
   - Включите "Enable integration with my default WSL distro"
   - Включите интеграцию для вашего дистрибутива WSL

### Шаг 3: Проверка запущенных контейнеров

**В Windows (PowerShell):**
```powershell
docker ps
```

**В WSL (после настройки интеграции):**
```bash
docker ps
```

Если контейнеры не запущены, перейдите к шагу 4.

### Шаг 4: Запуск проекта

**Из корня проекта `todo-monitoring-demo/`:**
```bash
docker compose up -d
```

### Шаг 5: Проверка логов

Если контейнеры не запускаются, проверьте логи:

```bash
# Все сервисы
docker compose logs

# Конкретный сервис
docker compose logs app
docker compose logs prometheus
docker compose logs grafana
```

### Шаг 6: Проверка портов

Убедитесь, что порты не заняты:

**В Windows (PowerShell):**
```powershell
netstat -ano | findstr :8080
netstat -ano | findstr :9090
netstat -ano | findstr :3000
```

**В WSL:**
```bash
sudo netstat -tulpn | grep :8080
sudo netstat -tulpn | grep :9090
sudo netstat -tulpn | grep :3000
```

Если порты заняты, либо остановите процессы, либо измените порты в `docker-compose.yml`.

## Быстрое решение

### Вариант 1: Запуск через Docker Desktop

1. Откройте Docker Desktop
2. Убедитесь, что он запущен (зелёный индикатор)
3. Из корня проекта выполните:
```powershell
docker compose up -d
```

4. Подождите 1-2 минуты для полного запуска
5. Проверьте статус:
```powershell
docker compose ps
```

Все сервисы должны быть в статусе "Up" или "healthy".

### Вариант 2: Запуск только Spring Boot приложения (без Docker)

Если Docker не работает, можно запустить только Spring Boot приложение:

**В WSL или Windows (из корня проекта):**
```bash
./mvnw spring-boot:run          # Linux/WSL
.\mvnw.cmd spring-boot:run      # Windows PowerShell
```

Приложение будет доступно на http://localhost:8080

Метрики будут на http://localhost:8080/actuator/prometheus

**Но Prometheus и Grafana нужно будет запускать отдельно или использовать альтернативные решения.**

## Типичные ошибки

### Ошибка: "port is already allocated"

**Решение:** Измените порты в `docker-compose.yml`:
```yaml
ports:
  - "8081:8080"  # Вместо 8080:8080
  - "9091:9090"  # Вместо 9090:9090
  - "3001:3000"  # Вместо 3000:3000
```

### Ошибка: "Cannot connect to the Docker daemon"

**Решение:**
1. Убедитесь, что Docker Desktop запущен
2. Включите WSL интеграцию в настройках Docker Desktop
3. Перезапустите WSL: `wsl --shutdown` (в PowerShell), затем откройте WSL снова

### Ошибка: "build failed"

**Решение:**
```bash
# Очистите кэш и пересоберите
docker compose down
docker compose build --no-cache
docker compose up -d
```

### Приложение не запускается (app контейнер падает)

**Решение:**
```bash
# Проверьте логи
docker compose logs app

# Проверьте, что база данных доступна (если используется)
# Проверьте application.yml на наличие ошибок
```

## Проверка работоспособности

После успешного запуска:

1. **Spring Boot приложение:**
   ```bash
   curl http://localhost:8080/actuator/health
   ```
   Должен вернуть: `{"status":"UP"}`

2. **Prometheus:**
   ```bash
   curl http://localhost:9090/-/healthy
   ```
   Должен вернуть: `Prometheus is Healthy.`

3. **Grafana:**
   Откройте http://localhost:3000 в браузере
   Логин: `admin`, Пароль: `admin`

4. **Метрики:**
   ```bash
   curl http://localhost:8080/actuator/prometheus | head -20
   ```
   Должны показаться метрики в формате Prometheus

## Дополнительная помощь

Если проблема не решена:

1. Проверьте версию Docker: `docker --version` (должна быть 20.10+)
2. Проверьте версию Docker Compose: `docker compose version` (должна быть 2.0+)
3. Убедитесь, что в Docker Desktop включена опция "Use the WSL 2 based engine"
4. Перезапустите Docker Desktop
5. Перезапустите WSL: `wsl --shutdown` в PowerShell, затем откройте WSL снова

## Альтернативный запуск без Docker

Если Docker не работает, можно запустить компоненты отдельно:

### 1. Spring Boot приложение
```bash
cd todo-monitoring-demo
./mvnw spring-boot:run
```

### 2. Prometheus (скачайте бинарник)
```bash
# Скачайте с https://prometheus.io/download/
# Распакуйте и запустите:
./prometheus --config.file=prometheus/prometheus.yml
```

### 3. Grafana (скачайте бинарник)
```bash
# Скачайте с https://grafana.com/grafana/download
# Установите и запустите
```

Но проще всего настроить Docker Desktop с WSL интеграцией.
