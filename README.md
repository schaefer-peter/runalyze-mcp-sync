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
| Static analysis| Checkstyle 14.6.0, SpotBugs 4.10.5                            |
| Automation     | GitHub Actions (CI + AI code review), Dependabot              |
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
├── config
│   ├── checkstyle/checkstyle.xml
│   └── spotbugs/exclude.xml
├── scripts
│   ├── setup-actions-policy.sh
│   └── setup-branch-protection.sh
├── .github
│   ├── dependabot.yml
│   ├── pull_request_template.md
│   ├── scripts/ai_review.py
│   └── workflows
│       ├── ci.yml
│       └── ai-review.yml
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

## Code quality and static analysis

`./gradlew build` runs the JUnit tests, Checkstyle and SpotBugs as part of the `check` task.

| Tool                      | Version              | Configuration                        | Reports                        |
|---------------------------|----------------------|--------------------------------------|--------------------------------|
| Checkstyle                | 14.6.0               | `config/checkstyle/checkstyle.xml`   | `build/reports/checkstyle/`    |
| SpotBugs                  | 4.10.5 (plugin 6.5.15) | `config/spotbugs/exclude.xml`      | `build/reports/spotbugs/`      |
| JUnit 5 / Quarkus Test    | Quarkus BOM          | `src/test/java`                      | `build/reports/tests/test/`    |

Run the analyses individually:

```bash
./gradlew checkstyleMain checkstyleTest
./gradlew spotbugsMain
```

Why SpotBugs instead of FindBugs or Error Prone?

- **FindBugs** is no longer maintained; SpotBugs is its actively maintained successor and has a
  stable Gradle plugin that works with Java 21 and Gradle 9.
- **Error Prone** is a powerful compile-time checker, but integrating it into a Gradle build
  requires patching compiler arguments and JVM exports, which is more invasive and can conflict
  with annotation processors. It can be added later as a complementary check; SpotBugs already
  covers the common bug patterns at bytecode level without touching the Quarkus build.

Checkstyle enforces formatting, imports, naming and common coding rules; method Javadoc
completeness is intentionally not enforced. SpotBugs analyzes production code only (`spotbugsTest`
is disabled) and excludes Jackson DTO exposure warnings for the `mcp` package in
`config/spotbugs/exclude.xml`.

## CI, Dependabot and AI code review

Branch protection is active on `main`:

- Direct pushes are not allowed (also for administrators); all changes must go through a pull request
- The `JUnit tests`, `Checkstyle`, `SpotBugs` and aggregate `build` status checks from the CI
  workflow must pass and the branch must be up to date
- Force pushes and branch deletions are disabled
- No approving review is required (0 approvals), so you can merge your own PRs and Dependabot PRs

The configuration can be re-applied or reproduced with `./scripts/setup-branch-protection.sh`
(branch protection for private repositories would require GitHub Pro; this repository is public).

- **CI** (`.github/workflows/ci.yml`): runs on every pull request targeting `main` and reports
  three separate status checks (Java 21, Gradle cache via `gradle/actions/setup-gradle`):
  - **JUnit tests**: `./gradlew test --no-daemon`
  - **Checkstyle**: `./gradlew checkstyleMain checkstyleTest --no-daemon`
  - **SpotBugs**: `./gradlew spotbugsMain --no-daemon`

  Each job uploads its reports as a workflow artifact (`junit-reports`, `checkstyle-reports`,
  `spotbugs-reports`). A final aggregate **build** job fails if any of the three checks did not
  succeed, and all four checks are required by branch protection.
- **Dependabot** (`.github/dependabot.yml`): checks Gradle dependencies, GitHub Actions and Docker
  base images weekly (Mondays) and groups minor/patch updates. Dependabot alerts and security
  updates are enabled for the repository. Note that the Quarkus platform version in
  `gradle.properties` is updated manually (or with `./gradlew quarkusUpdate`).
- **AI code review** (`.github/workflows/ai-review.yml` and `.github/scripts/ai_review.py`): on
  every non-draft pull request from this repository that was not opened by Dependabot (opened,
  synchronized, reopened, ready for review) the diff is sent to an OpenRouter model and the result
  is posted as a single pull request comment. On subsequent pushes the existing comment is updated
  instead of creating a new one.

To enable the AI review, add the OpenRouter API key as a repository secret:

```bash
gh secret set OPENROUTER_API_KEY
```

The model is configurable through a repository variable (optional; defaults to
`anthropic/claude-haiku-5.5`):

```bash
gh variable set OPENROUTER_MODEL --body "anthropic/claude-haiku-5.5"
```

Other possible models on OpenRouter include `deepseek/deepseek-v4.1-flash-1214` (very cheap),
`openai/gpt-5.2` or `anthropic/claude-sonnet-5` (stronger, more expensive). If the secret is not
configured, the review job finishes successfully with a notice in the job summary. Dependabot
pull requests are explicitly excluded from the AI review (CI still runs for them). To review them
as well, remove the `dependabot[bot]` checks from the job condition in `ai-review.yml` and add the
key as a Dependabot secret: `gh secret set OPENROUTER_API_KEY --app dependabot`.

The workflow uses `pull_request_target` and checks out only the review script from the base commit
(`github.event.pull_request.base.sha`), so no code from the pull request is executed. The review
job is limited to pull requests whose head branch lives in this repository
(`github.event.pull_request.head.repo.full_name == github.repository`); draft, fork and Dependabot
pull requests are skipped.

Since December 2026, GitHub blocks `pull_request_target` by default in public repositories unless
an Actions event policy explicitly allows it. This repository has an active Actions policy
(`Allow AI code review pull_request_target`) that permits the event only for
`.github/workflows/ai-review.yml`. The policy can be created or updated with:

```bash
./scripts/setup-actions-policy.sh
```

The review script only uses the Python standard library, filters binary/generated files, truncates
very large diffs (default 60,000 characters, configurable via `MAX_DIFF_CHARS`) and treats the diff
as untrusted input.

Note: because the workflow file must exist on the base branch for `pull_request_target`, it only
starts reviewing pull requests after this initial setup has been merged into `main`.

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
