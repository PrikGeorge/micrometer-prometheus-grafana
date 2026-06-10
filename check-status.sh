#!/bin/bash

echo "=== Проверка статуса демо-проекта ==="
echo ""

# Проверка Docker
echo "1. Проверка Docker..."
if command -v docker &> /dev/null; then
    echo "   ✓ Docker установлен: $(docker --version)"
else
    echo "   ✗ Docker не найден. Установите Docker Desktop."
    exit 1
fi

# Проверка Docker Compose
echo ""
echo "2. Проверка Docker Compose..."
if docker compose version &> /dev/null; then
    echo "   ✓ Docker Compose доступен"
else
    echo "   ✗ Docker Compose не найден"
    exit 1
fi

# Проверка запущенных контейнеров
echo ""
echo "3. Проверка контейнеров..."
cd "$(dirname "$0")"
CONTAINERS=$(docker compose ps --format json 2>/dev/null)

if [ -z "$CONTAINERS" ] || [ "$CONTAINERS" == "[]" ]; then
    echo "   ✗ Контейнеры не запущены"
    echo ""
    echo "   Запустите проект командой:"
    echo "   docker compose up -d"
    exit 1
else
    echo "   ✓ Контейнеры запущены:"
    docker compose ps
fi

# Проверка доступности сервисов
echo ""
echo "4. Проверка доступности сервисов..."

# Spring Boot
if curl -s -f http://localhost:8080/actuator/health > /dev/null 2>&1; then
    echo "   ✓ Spring Boot (http://localhost:8080) - доступен"
else
    echo "   ✗ Spring Boot (http://localhost:8080) - недоступен"
fi

# Prometheus
if curl -s -f http://localhost:9090/-/healthy > /dev/null 2>&1; then
    echo "   ✓ Prometheus (http://localhost:9090) - доступен"
else
    echo "   ✗ Prometheus (http://localhost:9090) - недоступен"
fi

# Grafana
if curl -s -f http://localhost:3000/api/health > /dev/null 2>&1; then
    echo "   ✓ Grafana (http://localhost:3000) - доступен"
else
    echo "   ✗ Grafana (http://localhost:3000) - недоступен"
fi

echo ""
echo "=== Проверка завершена ==="
echo ""
echo "Если сервисы недоступны, проверьте логи:"
echo "  docker compose logs app"
echo "  docker compose logs prometheus"
echo "  docker compose logs grafana"
