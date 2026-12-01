# syntax=docker/dockerfile:1
# Imagem única: frontend React (servido em /app) + backend Spring Boot. Banco: PostgreSQL (DB_URL) ou H2 em /app/data.

# ── Frontend ──
FROM node:22-alpine AS frontend
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ── Backend ──
FROM maven:3.10.0-eclipse-temurin-27 AS backend
WORKDIR /src/backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN mvn -B -q -DskipTests package && cp target/job-hunter-*.jar /src/app.jar

# ── Execução ──
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S -G app app && mkdir -p /app/data /app/frontend && chown -R app:app /app
WORKDIR /app
COPY --from=backend --chown=app:app /src/app.jar /app/app.jar
COPY --from=frontend --chown=app:app /src/frontend/dist/ /app/frontend/
USER app

ENV FRONTEND_DIST=file:/app/frontend/ \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
VOLUME /app/data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/actuator/health | grep -q '"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
