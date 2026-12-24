# =============================================================================
# BuzzerX Joint (All-in-One) Production Dockerfile
# Builds React + TypeScript frontend and Spring Boot 3 backend into one image.
# Suitable for Render, Railway, Fly.io, AWS App Runner, or standalone Docker.
# =============================================================================

# --- Stage 1: Build React + Vite Frontend ---
FROM node:22-alpine AS frontend-build
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json* ./
RUN npm install --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# --- Stage 2: Build Spring Boot 3 Backend (with embedded SPA static assets) ---
FROM maven:3.9.9-eclipse-temurin-17-alpine AS backend-build
WORKDIR /build/backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
# Embed built React SPA into Spring Boot static resources
COPY --from=frontend-build /build/frontend/dist ./src/main/resources/static
RUN mvn -B -DskipTests clean package

# --- Stage 3: Lightweight Non-Root Runtime Image ---
FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S buzzerx && adduser -S buzzerx -G buzzerx
COPY --from=backend-build /build/backend/target/buzzerx-backend.jar /app/app.jar
RUN mkdir -p /app/data && chown -R buzzerx:buzzerx /app
USER buzzerx

# Respect platform-injected PORT (Render/Railway/Fly) with fallback to 8080
ENV SERVER_PORT=8080
ENV PORT=8080
ENV JAVA_OPTS="-XX:+UseG1GC -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- "http://localhost:${PORT}/actuator/health" | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-${SERVER_PORT}} -jar /app/app.jar"]
