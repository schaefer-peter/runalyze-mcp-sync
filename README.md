# runalyze-mcp-sync

A holistic, adaptive training coach packaged as a Docker service for a NAS. The service acts as a
client for a Runalyze MCP server, retrieves fitness and health data (sleep quality, HRV, training
load, recent activities) and derives daily, cross-sport training recommendations for running,
kettlebell, bodyweight and yoga.

> **Status:** Initial project scaffold. The Quarkus application, REST API, scheduler, MCP transport
> and recommendation engine are implemented and covered by tests. Mapping the actual Runalyze MCP
> tool responses into domain metrics is still a placeholder (see [Current state](#current-state)).

## Tech stack

| Component      | Choice                                                        |
|----------------|---------------------------------------------------------------|
| Framework      | Quarkus 4.0.2.1 (current stable release)                      |
| Java           | Java 21 (minimum requirement of Quarkus 4)                    |
| Build tool     | Gradle 9.9.4 via Gradle Wrapper (Groovy DSL)                  |
| HTTP / REST    | Quarkus REST, Quarkus REST Client (MicroProfile REST Client)  |
| JSON           | Jackson 3 (via Quarkus Jackson / REST Client Jackson)         |
| Scheduling     | Quarkus Scheduler (Quartz cron syntax)                        |
| Testing        | JUnit 5, Quarkus Test, Rest Assured                           |
| Packaging      | Quarkus fast-jar, multi-stage Dockerfile, Docker Compose      |

## Architecture

```text
+--------------------------+        JSON-RPC 2.0 / HTTP         +-----------------------------------+
|  Runalyze MCP server     | <---------------------------------> |  mcp                              |
|  (external, e.g. on NAS) |        POST <base-url>/mcp        |  RunalyzeMcpTransport (REST client)|
+--------------------------+        Bearer token               |  RunalyzeMcpClient                 |
                                                                |  RunalyzeMetricsProvider           |
                                                                +-----------------+-----------------+
                                                                                  |
                                                                                  v
+--------------------------+        manual trigger        +-------------------------------------------+
|  api                     | --------------------------> |  coach                                    |
|  GET  /api/health        |                             |  TrainingCoach                            |
|  POST /api/coach/trigger | <-------------------------- |  RecommendationEngine                     |
+--------------------------+        recommendation       |  TrainingScheduler (@Scheduled cron)      |
                                                          +-------------------------------------------+
                                                                                  ^
                                                                                  |
                                                          +-------------------------------------------+
                                                          |  domain                                   |
                                                          |  SleepMetrics, HrvMetrics,                |
                                                          |  TrainingLoadMetrics, ActivitySummary,    |
                                                          |  TrainingMetrics, TrainingRecommendation, |
                                                          |  SessionSuggestion, Sport, Intensity, ... |
                                                          +-------------------------------------------+
```

### Packages

| Package                                  | Purpose                                                                                     |
|------------------------------------------|---------------------------------------------------------------------------------------------|
| `dev.schaefer.runalyze.mcp.mcp`          | MCP client: REST transport, JSON-RPC 2.0 `tools/call` calls, auth header, error handling, metrics provider placeholder |
| `dev.schaefer.runalyze.mcp.domain`       | Domain records and enums for sleep, HRV, training load, activities, sessions and recommendations |
| `dev.schaefer.runalyze.mcp.coach`        | Orchestration (`TrainingCoach`), readiness scoring and session selection (`RecommendationEngine`), scheduled trigger (`TrainingScheduler`) |
| `dev.schaefer.runalyze.mcp.api`          | REST endpoints (`/api/health`, `/api/coach/trigger`) and error mapping                       |

### Request flow

1. `TrainingScheduler` runs `TrainingCoach.generateDailyRecommendation()` on the configured cron
   schedule (default: daily at 06:00). The same flow can be triggered manually via
   `POST /api/coach/trigger`.
2. `TrainingCoach` loads a `TrainingMetrics` snapshot from the `MetricsProvider`.
3. `RecommendationEngine` combines sleep, HRV and training load into a weighted readiness score
   (0-100), penalizes hard sessions within the last 24 hours, classifies readiness as `LOW`,
   `MODERATE`, `HIGH` or `UNKNOWN` and selects cross-sport sessions.
4. The scheduler logs the result and the trigger endpoint returns it as JSON.

### Current state

Implemented:

- Quarkus/Gradle project scaffold with Java 21 toolchain.
- MCP transport (`RunalyzeMcpTransport` + `RunalyzeMcpClient`): sends JSON-RPC 2.0 `tools/call`
  requests to `<RUNALYZE_MCP_URL>/mcp`, adds `Authorization: Bearer <RUNALYZE_MCP_API_KEY>` when
  configured, joins text content blocks and wraps transport/JSON-RPC/tool errors in
  `McpClientException` (mapped to HTTP 503).
- Heuristic recommendation engine with tests for low, moderate, high and unknown readiness.
- REST API, daily scheduler, Dockerfile and Docker Compose setup for NAS deployment.

Placeholder / next step:

- `RunalyzeMetricsProvider` currently returns `TrainingMetrics.empty(date)`. The Runalyze MCP tool
  names and payload schemas still need to be mapped to `SleepMetrics`, `HrvMetrics`,
  `TrainingLoadMetrics` and `ActivitySummary` via `McpClient`. Until then, every recommendation is
  classified as `UNKNOWN` and contains a conservative default plan.

## Project structure

```text
.
├── build.gradle
├── settings.gradle
├── gradle.properties
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── .gitignore
├── .dockerignore
└── src
    ├── main
    │   ├── java/dev/schaefer/runalyze/mcp
    │   │   ├── api/       # HealthResource, CoachResource, ApiError, McpClientExceptionMapper
    │   │   ├── coach/     # TrainingCoach, RecommendationEngine, TrainingScheduler, MetricsProvider
    │   │   ├── domain/    # Metric models, session suggestions, enums
    │   │   └── mcp/       # MCP REST client, JSON-RPC records, RunalyzeMetricsProvider
    │   └── resources/application.properties
    └── test/java/dev/schaefer/runalyze/mcp
        ├── api/           # Quarkus tests for the REST endpoints
        ├── coach/         # RecommendationEngine and TrainingCoach unit tests
        └── mcp/           # MCP client unit tests and mock-server transport test
```

## Requirements

- JDK 21 (for local builds; the Gradle wrapper downloads Gradle 9.9.4 automatically)
- Docker with Docker Compose (for the NAS deployment; not needed for local development)

## Build and test

```bash
# Compile, run all tests and build the Quarkus fast-jar
./gradlew build

# Run tests only
./gradlew test

# Start Quarkus dev mode with live reload (http://localhost:8080)
./gradlew quarkusDev
```

Run the built application:

```bash
java -jar build/quarkus-app/quarkus-run.jar
```

## REST API

### `GET /api/health`

```bash
curl http://localhost:8080/api/health
```

```json
{
  "status": "UP",
  "service": "runalyze-mcp-sync",
  "version": "0.1.0-SNAPSHOT",
  "timestamp": "2026-12-29T20:00:30.184439399Z"
}
```

### `POST /api/coach/trigger`

Generates a fresh recommendation on demand (same logic as the scheduled job).

```bash
curl -X POST http://localhost:8080/api/coach/trigger
```

```json
{
  "date": "2026-12-29",
  "readiness": "UNKNOWN",
  "readinessScore": 50,
  "summary": "Limited data available: start conservatively and adjust based on how you feel.",
  "rationale": [
    "No sleep, HRV or training load data available; using a conservative default plan."
  ],
  "sessions": [
    {
      "sport": "RUNNING",
      "intensity": "EASY",
      "title": "Easy aerobic run",
      "description": "Comfortable zone 2 run at a conversational pace.",
      "durationMinutes": 35
    },
    {
      "sport": "KETTLEBELL",
      "intensity": "EASY",
      "title": "Kettlebell technique session",
      "description": "Light swings, Turkish get-up progressions and carries with a focus on form.",
      "durationMinutes": 20
    },
    {
      "sport": "YOGA",
      "intensity": "RECOVERY",
      "title": "Yoga and mobility",
      "description": "Gentle full-body mobility and breathing exercises.",
      "durationMinutes": 20
    }
  ],
  "generatedAt": "2026-12-29T20:00:30.193663114Z"
}
```

If the MCP call fails with an `McpClientException`, the API responds with HTTP 503 and an
`ApiError` body (`code`, `message`, `timestamp`).

## Configuration

| Environment variable    | Default                              | Description                                                                                 |
|-------------------------|--------------------------------------|---------------------------------------------------------------------------------------------|
| `RUNALYZE_MCP_URL`      | `http://localhost:8081`              | Base URL of the Runalyze MCP server. Requests are sent to `<url>/mcp`.                      |
| `RUNALYZE_MCP_API_KEY`  | _(empty)_                            | API key / personal access token sent as `Authorization: Bearer <token>`. Optional.          |
| `COACH_SCHEDULE_CRON`   | `0 0 6 * * ?`                        | Quartz cron expression (seconds minutes hours day-of-month month day-of-week) for the daily job. |
| `TZ`                    | `Europe/Berlin` (compose only)       | Time zone used by the scheduler inside the container.                                       |
| `APP_PORT`              | `8080` (compose only)                | Host port mapped to container port 8080.                                                    |
| `JAVA_TOOL_OPTIONS`     | `-XX:MaxRAMPercentage=75.0` (compose) | Optional JVM options, e.g. to tune memory on a NAS.                                         |

`src/main/resources/application.properties` maps these variables to Quarkus configuration
(`quarkus.rest-client.runalyze-mcp.url`, `runalyze.mcp.api-key`, `coach.schedule.cron`). The
scheduler can be disabled completely with `QUARKUS_SCHEDULER_ENABLED=false` (it is disabled in the
test profile).

## Docker / NAS deployment

```bash
cp .env.example .env
# Edit .env and set RUNALYZE_MCP_URL and RUNALYZE_MCP_API_KEY
docker compose up -d --build

# Follow logs
docker compose logs -f runalyze-mcp-sync

# Check health
curl http://localhost:8080/api/health

# Stop and remove the container
docker compose down
```

Notes:

- The multi-stage `Dockerfile` builds the Quarkus fast-jar with JDK 21 (including tests) and runs it
  on a JRE 21 image as non-root user `1001`.
- The runtime image contains `curl`, which is used by the Compose health check against
  `/api/health`.
- `host.docker.internal` is mapped to the Docker host via `extra_hosts`, so an MCP server running on
  the NAS host can be reached with the default `RUNALYZE_MCP_URL`. If the MCP server runs as another
  container in the same Compose network, use its service name instead.
- The Compose file has no external dependencies; state is kept in memory only, so no volumes are
  required at this stage.

## Next steps

- Implement `RunalyzeMetricsProvider`: call the Runalyze MCP tools (e.g. sleep, HRV, training load,
  recent activities) through `McpClient` and map their JSON responses to the domain models. Tool
  names and parameters may be externalized into configuration.
- Persist the latest recommendation and expose it via `GET /api/coach/recommendation` (optional).
- Add authentication/network restrictions if the API is exposed beyond the local NAS network.
