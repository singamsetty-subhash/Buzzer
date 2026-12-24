# BuzzerX — Real-Time Smart Buzzer Management System

BuzzerX is a standalone, production-ready, cloud-based real-time buzzer management platform built with **React + TypeScript + Tailwind CSS**, **Java 17 + Spring Boot 3 + Spring Security + Spring WebSocket**, **MySQL 8**, **Redis**, **Docker**, and **Nginx**.

It is completely separate from ExamGuard with its own frontend, backend, database, and deployment configuration.

## Project Structure

```
Buzzer/
├── backend/              # Spring Boot 3 + Maven + JPA + Flyway + WebSocket + Redis
│   ├── src/main/java/com/buzzerx/
│   ├── src/main/resources/db/migration/
│   ├── src/test/java/com/buzzerx/
│   └── Dockerfile
├── frontend/             # React 18 + TypeScript + Vite + Tailwind CSS + STOMP
│   ├── src/pages/
│   ├── src/components/
│   └── Dockerfile
├── deploy/
│   ├── nginx/nginx.conf  # Reverse proxy, WebSocket upgrade, rate limiting, TLS template
│   └── aws/              # EC2 deploy script, RDS/S3 backup script, AWS guide
├── docs/ARCHITECTURE.md  # System design, channels, timestamp accuracy note, scaling
├── load-test/            # 500-participant simultaneous press load test script
├── docker-compose.yml    # Full stack: MySQL 8 + Redis 7 + Backend + Frontend + Nginx
└── .env.example          # Environment variable template
```

## Quick Start with Docker Compose

1. Copy `.env.example` to `.env` and update secrets (`JWT_SECRET`, `ADMIN_PASSWORD`, `DB_PASSWORD`).
2. Start the entire stack:
   ```bash
   docker compose up --build -d
   ```
3. Open:
   - **Frontend**: `http://localhost`
   - **Swagger / OpenAPI**: `http://localhost/swagger-ui.html`
   - **Health Check**: `http://localhost/actuator/health`
4. Sign in as the bootstrapped admin account (`ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`).
5. Participants register themselves at `http://localhost/register` — no fake/demo participants are seeded.

## Local Development

### Backend
```bash
cd backend
mvn spring-boot:run
```
Requires MySQL 8 running locally (or adjust `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`). Flyway runs migrations automatically on startup.

### Frontend
```bash
cd frontend
npm install
npm run dev
```
Runs at `http://localhost:5173` and proxies `/api` and `/ws` to `http://localhost:8080`.

## Running Tests & 500-Participant Concurrency Verification

```bash
cd backend
mvn test
```

To load-test a running server with 500 concurrent participants:
```bash
BASE_URL=http://localhost:8080 ADMIN_EMAIL=admin@buzzerx.local ADMIN_PASSWORD=Admin@12345! node load-test/buzzerx-load-test.mjs
```

## High-Precision Timestamp Disclaimer

BuzzerX stores every press using `java.time.Instant` split into `server_epoch_seconds` (`BIGINT`) and `server_nanos` (`INT`), displayed to nine fractional digits (e.g. `2026-12-24 14:32:18.483921765`). This preserves the exact **server-received instant**. It does **not** imply physical nanosecond clock synchronization across separate participant devices or network paths. Official competition order is strictly assigned by the server's atomic event ordering mechanism.

## AWS Deployment

See [AWS_RDS_EC2_GUIDE.md](deploy/aws/AWS_RDS_EC2_GUIDE.md) and [deploy-ec2.sh](deploy/aws/deploy-ec2.sh).
