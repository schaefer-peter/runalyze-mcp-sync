# syntax=docker/dockerfile:1

# ---------- Build stage ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Cache Gradle wrapper and dependencies independently of the application sources
COPY gradlew ./
COPY gradle ./gradle
COPY settings.gradle build.gradle gradle.properties ./
COPY config ./config
RUN chmod +x gradlew \
    && ./gradlew --no-daemon dependencies

# Build the Quarkus fast-jar (unit and Quarkus tests included)
COPY src ./src
# Configuration consistency tests read these repository files
COPY README.md docker-compose.yml .env.example ./
RUN ./gradlew --no-daemon build

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre
WORKDIR /deployments

# curl is used by the Docker health check
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Quarkus fast-jar layout
COPY --from=build --chown=1001:0 /workspace/build/quarkus-app/lib/ /deployments/lib/
COPY --from=build --chown=1001:0 /workspace/build/quarkus-app/*.jar /deployments/
COPY --from=build --chown=1001:0 /workspace/build/quarkus-app/app/ /deployments/app/
COPY --from=build --chown=1001:0 /workspace/build/quarkus-app/quarkus/ /deployments/quarkus/

EXPOSE 8080
USER 1001

ENTRYPOINT ["java", "-jar", "/deployments/quarkus-run.jar"]
