#!/usr/bin/env bash
# BuzzerX AWS EC2 Deployment Script (Ubuntu 22.04 / 24.04)
set -euo pipefail

APP_DIR="/opt/buzzerx"
echo "==> Deploying BuzzerX in ${APP_DIR}"

if ! command -v docker &>/dev/null; then
  echo "Installing Docker & Compose plugin..."
  curl -fsSL https://get.docker.com | sh
  sudo usermod -aG docker "$USER"
fi

if [ ! -f "${APP_DIR}/.env" ]; then
  echo "ERROR: ${APP_DIR}/.env missing. Copy .env.example to .env and configure RDS, Redis, JWT_SECRET, and ADMIN_PASSWORD."
  exit 1
fi

cd "${APP_DIR}"
mkdir -p deploy/nginx/certs

docker compose pull mysql redis nginx || true
docker compose build --no-cache backend frontend
docker compose up -d

echo "==> Waiting for backend health check..."
sleep 15
curl -sf http://localhost/actuator/health && echo -e "\n==> BuzzerX is UP and healthy!"
