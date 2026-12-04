# Solaris

Solaris is a full-stack solar energy monitoring application for managing installations and viewing energy production, consumption, storage, and operational alerts. It combines an Angular dashboard with a Spring Boot API, PostgreSQL persistence, and Redis-backed refresh-token rotation.

## Problem and objectives

Solar installations produce operational data across sites, field devices, meters, and batteries. Solaris brings that information into one role-aware application so administrators can maintain the system inventory and homeowners can inspect only their own energy data. The project focuses on clear monitoring workflows, durable telemetry history, constrained administrative changes, and authentication that remains stateless at the API layer.

## Topic 34 requirements

The project addresses the Smart Solar Energy Monitoring System requirements through the following implemented workflows.

| Requirement | Solaris implementation |
| --- | --- |
| Manage solar installations | Administrators manage homeowner accounts, sites, devices and batteries. |
| Monitor production and consumption | Homeowners view stored interval readings and compare their 24-hour energy totals in kWh. |
| Track storage and operational conditions | Battery status, storage history and in-app alerts show the latest persisted state. |
| Analyze energy over time | Filtered readings and daily per-site reports show production, consumption, grid imports and exports. |
| Protect household data | Role checks protect API groups. Owner-scoped queries protect sites, readings, batteries, reports and alerts. |

## Implemented features

- Account registration, login, logout, JWT access tokens, and single-use refresh-token rotation.
- Separate administrator and homeowner routes in both the API and Angular application.
- Administrator management of users, solar sites, devices, batteries, system thresholds, and alerts.
- Homeowner profile and password management, owned-site views, 24-hour summaries, raw energy readings, storage history, alerts, and daily reports.
- Ownership checks that prevent one homeowner from reading another homeowner's sites, storage, telemetry, or alerts.
- Scheduled monitoring for offline devices, low batteries, high consumption, and low production, with duplicate-alert cooldowns.
- Flyway-managed PostgreSQL schema and JDBC-based daily energy aggregation.
- Responsive Angular UI with light/dark themes, route guards, automatic access-token refresh, and nested-route fallback.
- A Docker Compose deployment with health checks, private service networking, graceful shutdown, and persistent PostgreSQL data.

### Administrator workspace

The overview links to Users, Solar Sites, Devices and Batteries. Administrators use those lists to maintain inventory, monitor unread alerts and configure alert thresholds. The service layer rejects changes that would remove the final enabled administrator or break references to historical data.

### Homeowner workspace

Homeowners can review their assigned sites, compare production against consumption, explore paginated energy readings, view battery charge and history, read and acknowledge alerts, and generate daily reports. They can also update their profile and change their password.

## Technology stack

| Layer | Technology |
| --- | --- |
| Frontend | Angular 22.2, TypeScript 6, Angular Material/CDK, RxJS 7.8 |
| Frontend build/runtime | Node.js 26.5 build stage, Nginx 1.28 runtime |
| Backend | Java 25, Spring Boot 4.1.1, Spring MVC, Spring Security, Spring Data JPA/JDBC |
| Build | Gradle Wrapper 9.7.1, npm 12.0.2 with `package-lock.json` |
| Data | PostgreSQL 17, Flyway, Hibernate |
| Session support | Redis 7 for expiring refresh-token records |
| Authentication | Signed JWT access/refresh tokens, BCrypt passwords, role-based authorization |

## Architecture

The browser talks to a single origin. Nginx serves Angular routes and forwards `/api` requests to the backend over the private Compose network. Spring Boot validates access tokens, applies role and ownership rules, runs Flyway migrations, persists domain data in PostgreSQL, and atomically consumes refresh tokens in Redis.

```mermaid
flowchart LR
    B[Browser] -->|HTTP :80| N[Nginx + Angular]
    N -->|/api on private network| A[Spring Boot API]
    A -->|JPA, JDBC, Flyway| P[(PostgreSQL 17)]
    X[External data acquisition] -->|Persists interval readings| P
    A -->|Refresh-token hashes + TTL| R[(Redis 7)]
    A -->|Scheduled evaluation| M[Alert monitoring]
    M --> P
```

Only Nginx is published to the host in the normal Compose deployment. PostgreSQL, Redis, and Spring Boot communicate using the `postgres`, `redis`, and `backend` service names on the dedicated `solaris` network.
The default production file publishes HTTP port 80 and no database or Redis host port. Database tools such as DBeaver can connect only when `compose.dev.yaml` is included explicitly; those development bindings are limited to `127.0.0.1`.

Angular owns navigation, form interaction, charts and displaying API errors. Spring MVC validates requests and the service layer applies business rules. Spring Security and repository predicates enforce access independently of the Angular routes.

### Layer boundaries

| Layer | Responsibility |
| --- | --- |
| Angular features | Render views, handle forms and call the API clients in `core/services`. |
| REST controllers, JWT filter and CLI | Adapt HTTP or console input, delegate to a service and format the response. The filter also sets Spring Security's request context. |
| Application services | Check the current account for access tokens, manage users and alert rules, enforce ownership and control transactions. The CLI administrator bootstrap uses the same account creation flow as the Admin API. |
| Data access | JPA repositories manage entities and reads and writes. JDBC groups daily reports. Redis stores refresh-token records. |

`LayerBoundariesTest` scans compiled production classes. It blocks persistence dependencies in REST controllers, the JWT filter, security configuration, the CLI and the alert scheduler. It also blocks HTTP and command-adapter dependencies in services. Authentication and administrator creation have isolated unit tests, and MockMvc tests exercise the integrated path.

## Repository structure

```text
Solaris/
├── backend/                 Spring Boot source, tests, Gradle wrapper, and Dockerfile
│   └── src/main/resources/db/migration/
├── frontend/                Angular source, tests, Nginx config, and Dockerfile
├── docs/                    Team contribution workflow and review screenshots
├── submission/              Local review deck and reports, ignored by Git
├── output/api/              Postman collection and a reference live API report
├── output/pdf/              API/architecture guide
├── compose.yaml             Production-style full-stack Compose definition
├── compose.dev.yaml         Optional database ports for local IDE development
└── .env.example             Required configuration template
```

## Docker setup

### Prerequisites

- Docker Desktop or Docker Engine with Docker Compose v2.
- At least 2 GB of free memory for the first Java, Angular, and container image builds.
- Free host port `80` for the production-style web entry point.

Java, Gradle, Node.js, npm, PostgreSQL, and Redis do not need to be installed for the Docker workflow.

### Environment configuration

Create a local configuration without overwriting an existing `.env`:

```bash
test -f .env || cp .env.example .env
```

Edit `.env` and replace at least `DB_PASSWORD` and `JWT_SECRET`. The JWT secret must contain at least 32 random bytes. A suitable value can be generated with `openssl rand -base64 48`.

| Variable | Purpose | Example/default in template |
| --- | --- | --- |
| `DEVELOPMENT` | Explicit mode flag; keep `false` for production and set `true` only for local debugging | `false` |
| `POSTGRES_VOLUME_NAME` | Stable PostgreSQL volume name | `solaris_postgres_data` |
| `REDIS_VOLUME_NAME` | Stable Redis refresh-token volume name | `solaris_redis_data` |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile label | `production` |
| `DB_HOST`, `DB_PORT` | Host/port for a locally run backend; Compose overrides these with `postgres:5432` | `localhost`, `5432` |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | PostgreSQL database and credentials | local values |
| `REDIS_HOST`, `REDIS_PORT` | Host/port for a locally run backend; Compose overrides these with `redis:6379` | `localhost`, `6379` |
| `REDIS_PASSWORD` | Optional Redis password; leave empty only for trusted local development | empty |
| `JWT_SECRET` | HMAC signing secret used only by the backend | no usable default |
| `JWT_ACCESS_TOKEN_TTL` | Access-token lifetime | `15m` |
| `JWT_REFRESH_TOKEN_TTL` | Refresh-token and Redis-record lifetime | `7d` |
| `MONITORING_FIXED_DELAY` | Delay between alert scans, in milliseconds | `60000` |

No database, Redis, or JWT secret is embedded in the frontend. Angular uses the same-origin `/api` base path in both development and production.

### Start the complete application

```bash
docker compose up --build --wait
```

Compose waits for the services to become healthy. The first build downloads the pinned Gradle distribution, Java dependencies, npm packages, and base images. Follow startup and migration logs with:

```bash
docker compose logs -f backend frontend
```

### Access URLs and ports

| Resource | URL | Published port |
| --- | --- | --- |
| Solaris web application | <http://localhost> | `80` |
| REST API through Nginx | <http://localhost/api> | `80` |
| Frontend health check | <http://localhost/health> | `80` |
| PostgreSQL | private `postgres:5432` | none |
| Redis | private `redis:6379` | none |
| Spring Boot | private `backend:8080` | none |

## Service behavior

- `frontend` builds Angular with `npm ci`, serves the production bundle as an unprivileged Nginx user, falls back to `index.html` for client routes, and proxies `/api` to `backend`.
- `backend` builds the executable JAR with the repository's Gradle wrapper and runs it as an unprivileged user. Its health check includes database and Redis connectivity.
- `postgres` stores application data in the named `solaris_postgres_data` volume by default.
- `redis` stores expiring refresh-token hashes in an append-only data volume. Refresh tokens are consumed atomically during rotation and logout.

Compose waits for PostgreSQL and Redis health before starting the API, and waits for API health before starting Nginx. Each application still reports dependency failures through health and logs rather than treating ordering as permanent availability.

## Database persistence and migrations

Flyway runs the migrations in `backend/src/main/resources/db/migration` during backend startup. Hibernate uses `ddl-auto: validate`; it verifies the mapped schema but does not recreate it.

The Compose volume name is deliberately stable:

```text
solaris_postgres_data
```

This matches the repository's existing Docker database volume. Redis uses the separate `solaris_redis_data` volume so valid refresh-token records survive routine container replacement. Normal rebuilds, restarts, `docker compose stop`, and `docker compose down` do not delete either volume. Do **not** run `docker compose down -v` unless permanent database and session-state deletion is explicitly intended and a verified database backup exists.

Changing `DB_NAME`, `DB_USER`, or `DB_PASSWORD` does not rewrite credentials inside an already initialized PostgreSQL volume. If those values change, update the existing database role safely or select the correct existing volume instead of deleting it.

### Database relationships

```mermaid
erDiagram
    USERS ||--o{ SOLAR_SITES : owns
    USERS ||--o{ ALERTS : receives
    SOLAR_SITES ||--o{ DEVICES : contains
    SOLAR_SITES ||--o{ BATTERIES : contains
    SOLAR_SITES ||--o{ ENERGY_READINGS : records
    DEVICES ||--o{ ENERGY_READINGS : supplies
    SOLAR_SITES ||--o{ STORAGE_READINGS : records
    BATTERIES ||--o{ STORAGE_READINGS : supplies
    SOLAR_SITES o|--o{ ALERTS : contextualizes
    DEVICES o|--o{ ALERTS : contextualizes
    BATTERIES o|--o{ ALERTS : contextualizes
    SYSTEM_SETTINGS {
        bigint id PK
        numeric low_battery_threshold
        numeric high_consumption_threshold_kwh
        numeric low_production_threshold_kwh
    }
```

Energy readings are unique per device and recording timestamp. Storage readings are unique per battery and recording timestamp. Alert references to a site, device or battery are optional. One system settings row stores alert rules. Redis holds expiring refresh-token records separately from these tables.

### JPA and JDBC

Spring Data JPA handles inventory, profile and alert persistence, paginated readings, battery history and the energy summary. The daily report uses parameterized JDBC SQL to sum interval values by UTC date and site. The owner predicate is part of the same query, and the inclusive date filter maps to a half-open UTC timestamp interval.

## Energy, telemetry and alerts

- **External inverter boundary.** Inverter acquisition is outside Solaris scope. An external system may insert validated readings into PostgreSQL using the Flyway schema. Each energy row must link to its registered device and matching site, and each storage row to its registered battery and matching site. The source supplies accurate UTC timestamps and non-overlapping interval energy values. Current device last-seen and battery status fields are maintained separately from reading history.
- **Energy totals.** The dashboard sums stored production, consumption, grid import and grid export in kWh for the previous 24 hours. The comparison shows production minus consumption, the number of source rows and the UTC window. The difference describes the period's energy balance. Grid exchange and battery behavior have separate measurements.
- **Reading detail.** The Energy page filters by UTC calendar dates and site. Its trend uses elapsed time and shows the readings on the current table page. Daily reports summarize all rows in the selected range on the backend.
- **Refresh and monitoring.** Dashboards fetch current persisted data when opened or refreshed. The scheduled job evaluates thresholds every 60 seconds by default. The UI has no live data stream or background dashboard polling.
- **Alert rules.** The job checks stale device heartbeat timestamps, online batteries below the configured charge %, and the latest reading from the preceding hour for each active site. A one-hour cooldown suppresses duplicates for the same condition and asset. New energy alerts record the observed kWh, threshold, source device, reading ID and timestamp. A low-production alert identifies a threshold breach. Weather, daylight and equipment diagnosis require additional context.

## Authentication and authorization

Public registration creates a `HOMEOWNER`. Login returns a short-lived access token and a longer-lived refresh token. Only a SHA-256 digest and ownership metadata for each refresh token are kept in Redis. Refresh and logout atomically consume that record, so a token cannot be reused after rotation or revocation.

Spring Security restricts `/api/admin/**` to `ADMIN` and `/api/homeowner/**` to `HOMEOWNER`. The backend also reloads the user for each access token so disabling an account or changing a role takes effect before token expiry. Homeowner queries include owner IDs at the repository/SQL boundary; resources owned by someone else are returned as not found.

The Angular guards and menus provide role-appropriate navigation, but they are not the security boundary. The backend enforces every protected API call. Tokens are currently held in browser local storage, so production deployment requires a strong Content Security Policy, careful dependency review, HTTPS, and protection against script injection.

### Token lifecycle

1. Registration validates the payload and hashes the password with BCrypt. The password must fit BCrypt's 72 UTF-8 byte limit.
2. Login returns signed access and refresh JWTs. The access JWT normally lasts 15 minutes and accompanies protected requests as an `Authorization: Bearer` header.
3. On a protected 401, the Angular interceptor shares one rotation request across concurrent failures. The backend consumes the old Redis record and issues a fresh pair. The browser stores the new pair and retries the request.
4. Logout consumes the refresh record and clears the browser session. Issued access tokens can remain valid until expiry while the account is still enabled and its token claims remain current.

## API overview

| Base path | Key operations |
| --- | --- |
| `/api/auth` | POST `/register`, `/login`, `/refresh` and `/logout` |
| `/api/admin` | CRUD for `/users`, `/sites`, `/devices` and `/batteries`. GET and PUT `/settings`. GET `/alerts`. |
| `/api/homeowner` | GET `/sites`, `/energy/summary`, `/energy/readings`, `/storage/status`, `/storage/history`, `/reports/energy` and `/alerts`. GET or PUT `/profile`. PUT `/profile/password` and `/alerts/{id}/read`. |

Lists with pagination return `content`, a zero-based page index and total counts. REST validation and security errors return JSON with a status, message and path. Validation failures may also include field errors.

The importable [Postman collection](output/api/Solaris.postman_collection.json) contains the concrete requests and payloads. The [API guide](output/pdf/Solaris_API_Guide_for_Django_Developers.pdf) provides a longer endpoint and architecture reference. Interactive OpenAPI/Swagger UI is not currently included.

## Useful Compose commands

```bash
# Validate interpolation and the merged model without printing secrets.
docker compose config --quiet

# Show container and health status.
docker compose ps

# Follow all service logs, or one service only.
docker compose logs -f
docker compose logs -f backend

# Rebuild and replace one service after a source change.
docker compose up --build -d backend
docker compose up --build -d frontend

# Stop containers but keep them and all data.
docker compose stop

# Remove containers/network while retaining the PostgreSQL volume.
docker compose down
```

`docker compose down -v` is destructive and is intentionally not part of the normal workflow.

## Local development and debugging

Install JDK 25 and Node.js 26.5 with npm 12.0.2 for this workflow. Compose can run PostgreSQL and Redis while Java and Angular run on the host.

For IDE debugging or Angular's development server, set `DEVELOPMENT=true` and
`SPRING_PROFILES_ACTIVE=development` in your local `.env`. Then publish PostgreSQL and Redis on
loopback with the development-only override:

```bash
docker compose -f compose.yaml -f compose.dev.yaml up -d postgres redis
```

Run the backend on the workstation:

```bash
cd backend
set -a
source ../.env
set +a
./gradlew bootRun
```

In another terminal, run Angular with its checked-in proxy configuration:

```bash
cd frontend
npm ci
npm start
```

The development UI is then available at <http://localhost:4200>; `/api` is proxied to the local backend at `http://localhost:8080`. Stop the development data services with the same file set:

```bash
docker compose -f compose.yaml -f compose.dev.yaml stop postgres redis
```

### First administrator

For a running Compose deployment, use the interactive bootstrap once with a local terminal. It stays up after the prompt because it runs through Spring Boot. Stop the one-off process after it confirms the user was created.

```bash
docker compose run --rm backend create-admin
```

Public registration creates homeowners. Keep credentials in your local environment or password manager.

## Testing and build verification

Run the commands below from the repository root. The backend uses JUnit 6. Service tests exercise the business rules, the architecture test checks layer dependencies, and MockMvc verifies HTTP behavior against H2 in PostgreSQL mode. Gradle also generates JaCoCo coverage.

```bash
(cd backend && ./gradlew clean test compileJava)
```

Frontend checks use the committed lockfile:

```bash
(cd frontend && npm ci && npm test -- --watch=false && npm run build)
(cd frontend && npm audit --omit=dev && npm audit)
```

### Live HTTP verification

Run the live suite against a disposable stack. Set a dedicated `COMPOSE_PROJECT_NAME`, `POSTGRES_VOLUME_NAME`, and `REDIS_VOLUME_NAME` in your local `.env` to keep the test stack separate from existing application data. Prepare the other values as described in [Docker setup](#docker-setup).

```bash
docker compose config --quiet
docker compose -f compose.yaml -f compose.dev.yaml config --quiet
docker compose up --build --wait
curl --fail http://localhost/health
curl --fail http://localhost/login >/dev/null
curl --fail http://localhost/admin/users >/dev/null
python3 backend/scripts/live_api_e2e.py
```

The URL checks verify static serving and Angular deep-link fallback. The HTTP suite uses the running PostgreSQL and Redis services to test registration, login, role restrictions, refresh and logout, resource management, telemetry and reports. It creates and removes its test fixtures.

The default URL is `http://localhost`, and the report is written to the ignored path `submission/live-api-test-report.json`. Use `SOLARIS_BASE_URL` for a different published port or `SOLARIS_REPORT_PATH` for a different report location. If you used extra Compose files, set `COMPOSE_FILE` to the same files before running the script so its database commands reach the test stack.

### Review 2 verification results

Rechecked on 5 December 2026 from a fresh GitHub clone. Nginx served the application on port 80 with disposable PostgreSQL and Redis volumes.

| Check | Actual result |
| --- | --- |
| Backend compilation and JUnit 6 | 61 passed, 0 failed, 0 skipped across 17 test classes. |
| Angular and Vitest | 16 passed, 0 failed across 7 spec files. The Angular production build passed. |
| Docker Compose | Both Compose configurations validated. All four services reported healthy. |
| Live HTTP suite | 127 of 127 passed against PostgreSQL and Redis. |
| Browser smoke checks | 10 passed, including invalid login, both role redirects, responsive tables, reports, a scheduled alert and sign-out. |
| Administrator bootstrap | Created an administrator and verified login through port 80. |
| npm audits | Zero known vulnerabilities in the production and full dependency scans. |
| Backend coverage | JaCoCo measured 578/922 (62.7%) lines and 114/272 (41.9%) branches. |

Gradle writes its HTML test report to `backend/build/reports/tests/test/index.html` and JaCoCo coverage to `backend/build/reports/jacoco/test/html/index.html`. To reproduce the frontend's JUnit XML, create `submission/` from the repository root and run this command from `frontend/`.

```bash
npm test -- --watch=false --reporters=default --reporters=junit --output-file=../submission/angular-tests.xml
```

The local review run saved the live HTTP and browser smoke reports in `submission/`. That directory also holds the Review 2 presentation.

## Screenshots

These captures show the running application with disposable demonstration records in PostgreSQL. The figures are sample readings.

| Administrator | Homeowner |
| --- | --- |
| ![Administrator overview with inventory totals and alert settings](docs/screenshots/admin-dashboard.png) | ![Homeowner dashboard with the 24-hour production and consumption comparison](docs/screenshots/homeowner-dashboard.png) |

## Team contributions

Each teammate should implement or review their assigned changes on their own branch and use their own GitHub account for pull requests and reviews. See [the contribution workflow](docs/CONTRIBUTING.md) for suggested ownership and review evidence.

## Troubleshooting

### Port 80 is already in use

Stop the conflicting web server or change the host-side `80` mapping in `compose.yaml` deliberately.
PostgreSQL and Redis should remain unpublished in the production file.

### PostgreSQL or Redis is unhealthy

Inspect the specific logs and health state:

```bash
docker compose logs postgres redis
docker compose ps
```

Confirm `.env` has non-empty database credentials. If Redis has a password, the same `REDIS_PASSWORD` is used for the Redis server, backend, and health check.

### Backend does not become healthy

Run `docker compose logs backend`. Common causes are a JWT secret shorter than 32 bytes, credentials that do not match an already initialized PostgreSQL volume, a failed Flyway migration, or unavailable Redis. Fix the configuration or migration problem; do not reset the database volume to hide it.

### Existing database appears empty

Stop before writing data and check `POSTGRES_VOLUME_NAME`. The expected default is `solaris_postgres_data`. Point Compose at the correct existing volume rather than creating or deleting volumes.

### A nested frontend route returns 404

Use the Nginx-served Compose URL, not a directory listing or raw build output. `frontend/nginx.conf` routes unknown non-API paths back to Angular's `index.html`. Rebuild `frontend` if the configuration changed.

### Browser API calls return 502

Nginx could not reach a healthy backend. Check `docker compose ps` and `docker compose logs backend`; the browser should always call `/api`, never a Docker hostname or `localhost:8080` hardcoded in the bundle.

## Security and production notes

- Keep `.env` out of version control and use a secret manager or orchestrator secrets in production.
- Terminate TLS before the frontend and send only HTTPS traffic to users.
- The production Compose file binds HTTP port 80 on the host. Apply the appropriate firewall and reverse-proxy rules before exposing it publicly.
- Rotate the JWT secret with an explicit session invalidation plan because changing it invalidates all signed tokens.
- Back up PostgreSQL before schema changes and verify Flyway migrations against a copy of production data.
- Redis is part of the authentication path. Monitor it and choose an appropriate persistence/high-availability policy for a production environment.
- Review the local-storage token model and add a restrictive Content Security Policy before an internet-facing deployment.

## Known limitations

- External acquisition, meter calibration and device provisioning are outside the application boundary. Repeated or cumulative source values can distort interval totals.
- The alert job uses configured thresholds and persisted readings. Scheduled checks can lag ingestion, and a quiet or nighttime system can fall below a low-production threshold.
- Email notification settings are stored. Alert delivery is currently in-app.
- The comparison provides energy balance in kWh. Monetary savings require tariff data and an agreed calculation for import, export and battery use.

## Viva preparation

| Question | Implementation decision to explain |
| --- | --- |
| Where do readings come from? | An external producer writes PostgreSQL rows. Solaris reads those rows, calculates totals and evaluates alerts. |
| How do you test without a servlet? | Call the application service directly with repository doubles. The authentication filter has separate tests for HTTP status and security context behavior. |
| Where is homeowner isolation enforced? | Spring Security checks role. Repository and JDBC statements bind the authenticated owner ID. An unowned resource ID returns 404. |
| Why use both JPA and JDBC? | JPA manages entities and pagination. JDBC makes the owner filter, UTC day grouping and database aggregation explicit in one query. |
| How does refresh rotation work? | Redis atomically consumes the stored digest and owner record. A successful refresh issues a new token pair. Logout consumes the current refresh record. |
| What does the comparison tell the user? | It explains the difference between stored production and consumption totals and gives the time range and number of readings used. |
| How do you verify alert behavior? | The test persists a qualifying reading, runs the job twice, checks the reading details in the alert, and checks that another owner sees zero alerts. |

## Future improvements

- Add OpenAPI generation and an interactive API explorer.
- Add a non-interactive, secret-safe administrator bootstrap workflow for fresh deployments.
- Add browser end-to-end tests covering login, refresh rotation, role navigation, and responsive layouts.
- Add production TLS, centralized secret management, database backups, and monitoring/metrics dashboards.

## License

Solaris is currently maintained as a personal/academic project; no separate license file is included.
