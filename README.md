# runalyze-mcp-sync

A holistic, adaptive training coach packaged as a Docker service for a NAS. The service acts as a
client for the official Runalyze MCP server, retrieves fitness and health data (sleep quality, HRV,
training load, recent activities), and derives daily, cross-sport training recommendations for
running, kettlebell, bodyweight and yoga.

> **Status:** Single-athlete, API-only v1. It uses the official MCP Java SDK against the Runalyze
> MCP server, maps verified tool responses into the domain, persists the latest recommendation and
> schedule exceptions as atomic JSON on a mounted data volume, protects coach endpoints with a
> static bearer token and returns sanitised errors. Training guidance is not medical advice.

## Tech stack

| Component      | Choice                                                        |
|----------------|---------------------------------------------------------------|
| Framework      | Quarkus 4.0.2.1 (current stable release)                      |
| Java           | Java 21 (minimum requirement of Quarkus 4)                    |
| Build tool     | Gradle 9.9.4 via Gradle Wrapper (Groovy DSL)                  |
| HTTP / REST    | Quarkus REST                                                  |
| JSON           | Jackson 3 (via Quarkus Jackson)                               |
| MCP client     | Official MCP Java SDK (`io.modelcontextprotocol.sdk:mcp`, Streamable HTTP) |
| Scheduling     | Quarkus Scheduler (Quartz cron syntax)                        |
| Testing        | JUnit 5, Quarkus Test, Rest Assured                           |
| Static analysis| Checkstyle 14.6.0, SpotBugs 4.10.5                            |
| Automation     | GitHub Actions (CI + AI code review), Dependabot              |
| Packaging      | Quarkus fast-jar, multi-stage Dockerfile, Docker Compose      |

## Architecture

```text
+--------------------------+   MCP Streamable HTTP (official SDK)   +-----------------------------------+
|  Runalyze MCP server     | <------------------------------------> |  mcp                              |
|  https://runalyze.com/mcp|   POST /mcp, Authorization: Bearer     |  RunalyzeMcpClient                |
+--------------------------+                                        |  RunalyzeMetricsProvider          |
                                                                    +-----------------+-----------------+
                                                                                      |
                                                                                      v
+--------------------------+   bearer-protected API        +-------------------------------------------+
|  api                     | ----------------------------> |  coach                                    |
|  GET  /api/health (open) |                               |  TrainingCoach (publication ordering)     |
|  GET  /api/coach/latest  |                               |  RecommendationEngine (readiness/doses)   |
|  GET  /api/coach/status  | <---------------------------- |  ScheduleExceptionService/Resolver        |
|  POST /api/coach/trigger |                               |  TrainingScheduler (retries/deadline)     |
|  /api/coach/exceptions*  |                               +-----------------+-------------------------+
+--------------------------+                                                 |
                                                                             v
                                                    +-------------------------------------------+
                                                    |  storage                                  |
                                                    |  LatestRecommendationStore                |
                                                    |  JsonScheduleExceptionStore               |
                                                    |  COACH_DATA_DIR/*.json (atomic writes)    |
                                                    +-------------------------------------------+
```

### Packages

| Package                                  | Purpose                                                                                     |
|------------------------------------------|---------------------------------------------------------------------------------------------|
| `dev.schaefer.runalyze.mcp.mcp`          | Official SDK MCP client, verified Runalyze tool mapping into domain metrics                 |
| `dev.schaefer.runalyze.mcp.domain`       | Domain records/enums for metrics, readiness, trends, structured doses, schedule exceptions  |
| `dev.schaefer.runalyze.mcp.coach`        | Orchestration, readiness formula/trends, weekly rhythm, dose adjustment, scheduler, messages |
| `dev.schaefer.runalyze.mcp.config`       | Validated configuration producers and defaults                                              |
| `dev.schaefer.runalyze.mcp.storage`      | Atomic JSON persistence for the latest recommendation and schedule exceptions              |
| `dev.schaefer.runalyze.mcp.api`          | REST endpoints, bearer auth, sanitised error mapping                                        |

### Request flow

1. `TrainingScheduler` runs `TrainingCoach.generateDailyRecommendation()` on the configured cron
   schedule in `COACH_TIMEZONE` (default daily at 06:00). The same operation is exposed manually via
   `POST /api/coach/trigger`.
2. `RunalyzeMetricsProvider` calls the verified Runalyze MCP tools (`get_sleep_summary`,
   `get_hrv_trend`, `get_calculations`, `get_activities`, `get_health_diseases`) through the
   official MCP SDK, mapping today's metrics, the seven completed trend days (`D-7`..`D-1`), recent
   activities and health disease/injury entries overlapping today.
3. `RecommendationEngine` combines sleep, HRV, Runalyze load values, seven-day sleep/HRV trends and
   a configurable hard-session penalty into a readiness score (or prefers a verified Runalyze
   provided readiness value when present). It exposes component assessments, rationale, missing
   metric groups, a localized not-medical-advice disclaimer, the configured weekly-rhythm session,
   structured baseline/recommended doses and adjustment reasons. Active health entries force a rest
   day (overriding rhythm and schedule exceptions) while readiness remains biometrically computed;
   active entries are exposed as `activeHealthIssues`.
4. Rest days, active-health rest days and skip/move-out schedule-exception days produce a
   recommendation with no primary session and do not require required metric groups. Other days
   require the configured metric groups; missing required data raises HTTP 409 on manual trigger
   and leaves the previous recommendation untouched.
5. If required data is missing on a scheduled run, the scheduler retries at configured retry times
   until the deadline; after the deadline the previous recommendation remains visible. Publication
   is ordered by generation start time plus a monotonic sequence so late older runs cannot overwrite
   newer results.
6. Successful recommendations are persisted atomically to
   `${COACH_DATA_DIR}/latest-recommendation.json`; schedule exceptions are persisted atomically to
   `${COACH_DATA_DIR}/schedule-exceptions.json`.

### Domain decisions

- A recommendation contains at most one primary session; optional sessions are modelled but never
  emitted automatically in v1.
- The weekly rhythm is a hard constraint: the coach never silently replaces the configured sport.
- Recommendations may contain health information (`activeHealthIssues`, health rest-day rationale);
  all `/api/coach/**` endpoints require the configured bearer token.
- Date-specific schedule exceptions support `SKIP`, `MOVE` and `SUBSTITUTE` without automatic
  catch-up or cascade rescheduling. A `MOVE` target must be a configured rest day; moving onto a
  configured training weekday is rejected as a contradictory schedule exception (HTTP 409).
- The latest recommendation and schedule exceptions are stored durably as JSON in the mounted data
  directory; no database or recommendation history is used in v1.
- Future methodology and block boundary decisions are recorded in
  [docs/adr/0001-methodology-and-block-boundary.md](docs/adr/0001-methodology-and-block-boundary.md);
  v1 does not implement configurable methodologies or blocks.
- Recommendations are training guidance, not medical advice. German is the default text language;
  unsupported or missing locale values fall back to English while API field names and enums remain
  English.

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
├── docs
│   ├── adr/0001-methodology-and-block-boundary.md
│   └── agents/
├── scripts
├── .github
├── Dockerfile
├── docker-compose.yml
├── .env.example
└── src
    ├── main
    │   ├── java/dev/schaefer/runalyze/mcp
    │   │   ├── api/       # Health/Coach/ScheduleException resources, auth filter, error mapping
    │   │   ├── coach/     # TrainingCoach, RecommendationEngine, dose adjuster, scheduler, messages
    │   │   ├── config/    # validated config records and producers, clock seam
    │   │   ├── domain/    # metrics, readiness, trends, doses, exceptions, recommendation
    │   │   ├── mcp/       # official MCP SDK client and verified Runalyze metrics provider
    │   │   └── storage/   # atomic JSON stores for recommendation and schedule exceptions
    │   └── resources/
    │       ├── application.properties
    │       └── messages/  # English base bundle + German bundle
    └── test/java/dev/schaefer/runalyze/mcp
        ├── api/           # Quarkus HTTP tests (auth, persistence, errors, status, localization)
        ├── coach/         # recommendation engine, scheduler and publication unit tests
        ├── config/        # deploy/env consistency tests
        ├── mcp/           # provider mapping tests and local fake MCP server tests
        └── storage/       # atomic JSON store tests
```

## Requirements

- JDK 21 (for local builds; the Gradle wrapper downloads Gradle 9.9.4 automatically)
- Docker with Docker Compose (for the NAS deployment; not needed for local development)

## Build and test

```bash
# Compile, run all tests (no live credentials/network required), Checkstyle, SpotBugs and fast-jar
./gradlew build --no-daemon

# Run tests only
./gradlew test --no-daemon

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

Checkstyle enforces formatting, imports, naming and common coding rules. SpotBugs analyzes production
code only (`spotbugsTest` is disabled) and narrowly excludes Jackson DTO exposure warnings for the
`mcp` package in `config/spotbugs/exclude.xml`.

## CI, Dependabot and AI code review

Branch protection is active on `main`:

- Direct pushes are not allowed (also for administrators); all changes must go through a pull request
- The `JUnit tests`, `Checkstyle`, `SpotBugs` and aggregate `build` status checks from the CI
  workflow must pass and the branch must be up to date
- Force pushes and branch deletions are disabled
- No approving review is required, so you can merge your own PRs and Dependabot PRs

The configuration can be re-applied or reproduced with `./scripts/setup-branch-protection.sh`.

- **CI** (`.github/workflows/ci.yml`): runs on every pull request targeting `main` and reports
  three separate status checks (Java 21, Gradle cache via `gradle/actions/setup-gradle`):
  - **JUnit tests**: `./gradlew test --no-daemon`
  - **Checkstyle**: `./gradlew checkstyleMain checkstyleTest --no-daemon`
  - **SpotBugs**: `./gradlew spotbugsMain --no-daemon`

  Each job uploads its reports as a workflow artifact and a final aggregate **build** job fails if
  any of the checks did not succeed.
- **Docker publish** (`.github/workflows/docker-publish.yml`): on `v*` tags or a manual dispatch
  from `main`, runs `./gradlew build --no-daemon`, then builds the root `Dockerfile` for
  `linux/amd64` and pushes `ghcr.io/schaefer-peter/runalyze-mcp-sync` tagged with the git tag,
  `sha-<commit>`, and `latest` for `main` or stable `v*` tags. Manual dispatches from other branches
  only run the verification build.
- **Dependabot** (`.github/dependabot.yml`): checks Gradle dependencies, GitHub Actions and Docker
  base images weekly (Mondays) and groups minor/patch updates.
- **AI code review** (`.github/workflows/ai-review.yml` and `.github/scripts/ai_review.py`): on
  non-draft pull requests from this repository (excluding Dependabot) the diff is sent to an
  OpenRouter model and posted as a single pull request comment. Configure with
  `gh secret set OPENROUTER_API_KEY` and optionally `gh variable set OPENROUTER_MODEL`.

## REST API

### `GET /api/health`

Open for container health checks; no bearer token required.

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

### Coach endpoints (bearer token required)

All `/api/coach/**` endpoints require `Authorization: Bearer <COACH_API_TOKEN>`. Unauthenticated
requests receive HTTP 401. Error responses use the sanitised shape
`{ "code": "...", "correlationId": "...", "timestamp": "..." }` plus an `X-Correlation-ID` header;
they never include upstream tool text, tokens, health payloads or stack traces.

- `GET /api/coach/latest` — returns the latest persisted valid recommendation (404
  `RECOMMENDATION_NOT_FOUND` if none exists); does not regenerate.
- `GET /api/coach/status` — returns sanitised observability data: today, latest recommendation date
  and staleness, scheduler state (`IDLE`, `PUBLISHED`, `PENDING_RETRY`, `DEADLINE_EXCEEDED`,
  `FAILED`), pending retry date/time, deadline-exceeded date, last attempt instant, safe failure
  code (`MISSING_REQUIRED_METRICS`, `GENERATION_FAILED`) and missing required metric groups.
- `POST /api/coach/trigger` — regenerates and replaces the latest recommendation under the same
  required-data rules as the scheduler. Missing required metrics return HTTP 409
  `MISSING_REQUIRED_METRICS` and keep the previous recommendation; MCP integration failures return
  HTTP 503 `MCP_UNAVAILABLE` and keep the previous recommendation.
- `GET /api/coach/exceptions` and `GET /api/coach/exceptions/{date}` — list/retrieve stored
  date-specific schedule exceptions.
- `PUT /api/coach/exceptions/{date}` — set/replace a `SKIP`, `MOVE` or `SUBSTITUTE` exception.
  Invalid dates, unknown sports, malformed requests and contradictory exceptions (including moving
  onto a configured training weekday) return sanitised 400/409 errors.
- `DELETE /api/coach/exceptions/{date}` — clears the exception (404 `SCHEDULE_EXCEPTION_NOT_FOUND`
  if none exists).

Example trigger:

```bash
curl -X POST \
  -H "Authorization: Bearer $COACH_API_TOKEN" \
  http://localhost:8080/api/coach/trigger
```

Recommendation responses contain `date`, `readiness`, `readinessScore`, `readinessSource`,
`restDay`, localized `summary`, `rationale` (including component assessments, trend coverage,
missing optional groups, provisional baseline notice and the localized not-medical-advice
disclaimer), `components`, `trends`, `missingMetrics`, `primarySession` (with typed `dose`,
`baselineDose` and `adjustmentReasons`), `omittedSession`, `scheduleDeviation`, `optionalSessions`,
`generatedAt` and `activeHealthIssues`.

## Configuration

Runtime `coach.*` and `runalyze.*` settings use MicroProfile Config environment variable mapping
(for example `COACH_TIMEZONE` → `coach.timezone`). Default values live in the validated
configuration types; `COACH_REQUIRED_METRICS` is also mapped explicitly for historical
compatibility. Invalid values prevent application startup.

| Environment variable | Default | Description |
|----------------------|---------|-------------|
| `APP_PORT` | `8080` (compose only) | Host port mapped to container port 8080. |
| `RUNALYZE_MCP_URL` | `https://runalyze.com/mcp` | Official Runalyze MCP Streamable HTTP endpoint. |
| `RUNALYZE_MCP_API_KEY` | _(empty)_ | Runalyze personal API token sent as `Authorization: Bearer <token>`. |
| `RUNALYZE_MCP_CONNECT_TIMEOUT_MS` | `5000` | MCP connection timeout in milliseconds. |
| `RUNALYZE_MCP_REQUEST_TIMEOUT_MS` | `15000` | MCP request timeout in milliseconds. |
| `COACH_API_TOKEN` | _(required secret)_ | Static bearer token for all `/api/coach/**` endpoints; startup fails if blank. |
| `COACH_DATA_DIR` | `./data` (`/data` in compose) | Persistent data directory for `latest-recommendation.json` and `schedule-exceptions.json`. |
| `COACH_TIMEZONE` | `Europe/Berlin` | IANA timezone for logical dates, scheduler, trend windows and MCP date arguments. |
| `COACH_LOCALE` | `de` | Recommendation text language: `de` or `en`; unsupported/missing falls back to English. |
| `COACH_SCHEDULE_CRON` | `0 0 6 * * ?` | Quartz cron expression for daily generation in `COACH_TIMEZONE`. |
| `COACH_SCHEDULE_RETRY_TIMES` | `06:30,07:00,07:30` | Comma-separated local retry times (`HH:mm`). |
| `COACH_SCHEDULE_DEADLINE` | `08:00` | Local time after which no retry is attempted. |
| `COACH_WEEKLY_RHYTHM_MONDAY` | `kettlebell` | Hard weekly rhythm sport for Monday (`running`, `kettlebell`, `bodyweight`, `yoga`, `rest`). |
| `COACH_WEEKLY_RHYTHM_TUESDAY` | `running` | Hard weekly rhythm sport for Tuesday. |
| `COACH_WEEKLY_RHYTHM_WEDNESDAY` | `kettlebell` | Hard weekly rhythm sport for Wednesday. |
| `COACH_WEEKLY_RHYTHM_THURSDAY` | `running` | Hard weekly rhythm sport for Thursday. |
| `COACH_WEEKLY_RHYTHM_FRIDAY` | `kettlebell` | Hard weekly rhythm sport for Friday. |
| `COACH_WEEKLY_RHYTHM_SATURDAY` | `running` | Hard weekly rhythm sport for Saturday. |
| `COACH_WEEKLY_RHYTHM_SUNDAY` | `running` | Hard weekly rhythm sport for Sunday. |
| `COACH_READINESS_WEIGHT_SLEEP` | `0.30` | Weight of today's sleep component. |
| `COACH_READINESS_WEIGHT_HRV` | `0.35` | Weight of today's HRV component. |
| `COACH_READINESS_WEIGHT_LOAD` | `0.35` | Weight of Runalyze training load component. |
| `COACH_READINESS_WEIGHT_SLEEP_TREND` | `0.10` | Weight of the seven-day sleep trend component. |
| `COACH_READINESS_WEIGHT_HRV_TREND` | `0.10` | Weight of the seven-day HRV trend component. |
| `COACH_READINESS_THRESHOLD_HIGH` | `80` | Minimum score for `HIGH` readiness. |
| `COACH_READINESS_THRESHOLD_MODERATE` | `55` | Minimum score for `MODERATE` readiness. |
| `COACH_READINESS_HARD_SESSION_PENALTY` | `10` | Readiness penalty for a hard session within 24 hours. |
| `COACH_READINESS_HARD_SESSION_DURATION_MINUTES` | `90` | Duration threshold marking a recent activity as hard. |
| `COACH_READINESS_HARD_SESSION_LOAD` | `100` | Training load threshold marking a recent activity as hard. |
| `COACH_READINESS_TREND_MIN_VALID_DAYS` | `4` | Minimum valid days in the seven-day window for a trend component. |
| `COACH_REQUIRED_METRICS` | `sleep,hrv` | Comma-separated required metric groups (`sleep`, `hrv`, `training-load`, `activities`) before publication. |
| `COACH_DOSE_ADJUSTMENT_LOW_READINESS_ACTION` | `reduce` | `reduce` or `omit` for low/unknown readiness; moderate/high never exceed baseline. |
| `TZ` | `Europe/Berlin` (compose only) | Container timezone mirroring `COACH_TIMEZONE`. |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=75.0` (compose) | Optional JVM options, e.g. memory tuning on a NAS. |

The scheduler can be disabled with `QUARKUS_SCHEDULER_ENABLED=false` (it is disabled in the test
profile).

## Docker / NAS deployment

```bash
cp .env.example .env
# Edit .env: set RUNALYZE_MCP_URL, RUNALYZE_MCP_API_KEY and a long random COACH_API_TOKEN
# If the GHCR package is private, log in with a token that has read:packages:
# echo "$GHCR_TOKEN" | docker login ghcr.io -u <github-user> --password-stdin
docker compose pull
docker compose up -d

# Follow logs
docker compose logs -f runalyze-mcp-sync

# Check health
curl http://localhost:8080/api/health

# Stop and remove the container
docker compose down
```

Notes:

- `docker-compose.yml` uses the published image
  `ghcr.io/schaefer-peter/runalyze-mcp-sync:latest` (or a pinned version tag). Run
  `docker compose pull && docker compose up -d` to upgrade.
- The multi-stage `Dockerfile` builds the Quarkus fast-jar with JDK 21 (including tests) and runs it
  on a JRE 21 image as non-root user `1001`.
- The runtime image contains `curl`, used by the Compose health check against `/api/health`.
- The Compose file forwards the full coach and Runalyze configuration surface from `.env`; invalid
  configuration or a blank `COACH_API_TOKEN` prevents startup.
- `${COACH_DATA_DIR:-./data}` on the host is bind-mounted to `/data` in the container and holds
  `latest-recommendation.json` and `schedule-exceptions.json`. Ensure the directory is writable by
  UID `1001`; data survives container restarts and upgrades.
- `host.docker.internal` is mapped to the Docker host via `extra_hosts`, so a local MCP server can
  be reached if needed. If the MCP server runs as another Compose service, use its service name in
  `RUNALYZE_MCP_URL`.
- Coach endpoints are authenticated; expose them only on trusted networks or behind a TLS reverse
  proxy. `/api/health` remains open for health checks.
