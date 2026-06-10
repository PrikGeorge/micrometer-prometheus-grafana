# PowerShell скрипт для проверки статуса

Write-Host "=== Проверка статуса демо-проекта ===" -ForegroundColor Cyan
Write-Host ""

# Проверка Docker
Write-Host "1. Проверка Docker..." -ForegroundColor Yellow
try {
    $dockerVersion = docker --version 2>&1
    Write-Host "   ✓ Docker установлен: $dockerVersion" -ForegroundColor Green
} catch {
    Write-Host "   ✗ Docker не найден. Установите Docker Desktop." -ForegroundColor Red
    exit 1
}

# Проверка Docker Compose
Write-Host ""
Write-Host "2. Проверка Docker Compose..." -ForegroundColor Yellow
try {
    $composeVersion = docker compose version 2>&1
    Write-Host "   ✓ Docker Compose доступен" -ForegroundColor Green
} catch {
    Write-Host "   ✗ Docker Compose не найден" -ForegroundColor Red
    exit 1
}

# Проверка запущенных контейнеров
Write-Host ""
Write-Host "3. Проверка контейнеров..." -ForegroundColor Yellow
$scriptPath = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $scriptPath

$containers = docker compose ps --format json 2>&1

if ($containers -eq "" -or $containers -eq "[]") {
    Write-Host "   ✗ Контейнеры не запущены" -ForegroundColor Red
    Write-Host ""
    Write-Host "   Запустите проект командой:" -ForegroundColor Yellow
    Write-Host "   docker compose up -d" -ForegroundColor White
    exit 1
} else {
    Write-Host "   ✓ Контейнеры запущены:" -ForegroundColor Green
    docker compose ps
}

# Проверка доступности сервисов
Write-Host ""
Write-Host "4. Проверка доступности сервисов..." -ForegroundColor Yellow

# Spring Boot
try {
    $response = Invoke-WebRequest -Uri "http://localhost:8080/actuator/health" -TimeoutSec 2 -UseBasicParsing -ErrorAction Stop
    Write-Host "   ✓ Spring Boot (http://localhost:8080) - доступен" -ForegroundColor Green
} catch {
    Write-Host "   ✗ Spring Boot (http://localhost:8080) - недоступен" -ForegroundColor Red
}

# Prometheus
try {
    $response = Invoke-WebRequest -Uri "http://localhost:9090/-/healthy" -TimeoutSec 2 -UseBasicParsing -ErrorAction Stop
    Write-Host "   ✓ Prometheus (http://localhost:9090) - доступен" -ForegroundColor Green
} catch {
    Write-Host "   ✗ Prometheus (http://localhost:9090) - недоступен" -ForegroundColor Red
}

# Grafana
try {
    $response = Invoke-WebRequest -Uri "http://localhost:3000/api/health" -TimeoutSec 2 -UseBasicParsing -ErrorAction Stop
    Write-Host "   ✓ Grafana (http://localhost:3000) - доступен" -ForegroundColor Green
} catch {
    Write-Host "   ✗ Grafana (http://localhost:3000) - недоступен" -ForegroundColor Red
}

Write-Host ""
Write-Host "=== Проверка завершена ===" -ForegroundColor Cyan
Write-Host ""
Write-Host "Если сервисы недоступны, проверьте логи:" -ForegroundColor Yellow
Write-Host "  docker compose logs app" -ForegroundColor White
Write-Host "  docker compose logs prometheus" -ForegroundColor White
Write-Host "  docker compose logs grafana" -ForegroundColor White
