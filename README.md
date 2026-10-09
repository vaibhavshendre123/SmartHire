# SmartHire

A recruitment platform: recruiters post roles and manage a candidate pipeline, candidates
browse and apply with a match score. Built as a **Spring Boot REST API** and a **React SPA**,
each independently runnable.

---

## Architecture

```mermaid
flowchart LR
    subgraph Client["Browser"]
        SPA["React 19 + Vite SPA<br/>React Router / Axios / Tailwind 4"]
    end

    subgraph Server["SmartHire backend - Spring Boot 3"]
        GW["Security filter chain<br/>JWT auth - CORS allow-list"]
        API["REST controllers<br/>/api/v1/..."]
        SVC["Services<br/>matching - ownership - state machine"]
        JPA["Spring Data JPA"]
    end

    subgraph Infra["Infrastructure"]
        DB[("MySQL - SMARTHIRE")]
        MW["MailHog / SMTP<br/>(outbox, Phase 5)"]
    end

    SPA -- "HTTPS + JSON + Bearer access token" --> GW
    GW --> API --> SVC --> JPA --> DB
    SVC -.-> MW
    SPA -. "httpOnly refresh cookie" .-> GW
```

```mermaid
sequenceDiagram
    participant C as SPA
    participant A as API
    participant D as MySQL
    C->>A: POST /auth/login
    A->>D: verify credentials
    A-->>C: 200 {accessToken, role}
    Note over C: access token held in memory only
    C->>A: GET /jobs (Bearer)
    A-->>C: 200 Page&lt;JobResponse&gt;
```

## Tech stack

| Layer | Choice | Why |
|---|---|---|
| API | Java 17, Spring Boot 3 | Standard, boring, well-documented |
| Security | Spring Security + JWT (jjwt) | Stateless API auth |
| Persistence | Spring Data JPA, MySQL 8 | Relational fit for jobs/applications |
| API docs | springdoc-openapi | Generated from code, cannot drift |
| Frontend | React 19, Vite, Tailwind 4, React Router 7, Axios | Fast DX, small output |
| Tests | JUnit 5, Testcontainers, Vitest, Playwright | Real database in CI |

## Repository layout

```
.
├── backend/          Maven project (src/, pom.xml, mvnw, scripts/)
├── frontend/         React + Vite SPA
├── docs/             API contract, ADRs, diagrams
├── docker/           Dockerfiles and compose assets
├── .github/          CI workflows
└── README.md
```

## Quickstart

### Prerequisites

- JDK 17 (`JAVA_HOME` set), Maven wrapper included
- Node.js 18+
- MySQL 8 running on `3306`

### 1. Configure local secrets (once)

Local credentials are **not** in the repository. Create them from the templates:

```powershell
# backend - creates backend/src/main/resources/application-local.properties (gitignored)
Copy-Item backend\src\main\resources\application-local.properties.example `
          backend\src\main\resources\application-local.properties

# frontend - creates frontend/.env (gitignored)
Copy-Item frontend\.env.example frontend\.env
```

Edit both files, then generate a JWT secret:

```bash
openssl rand -hex 64
```

> `docker compose up` will provide these automatically (Phase 5).

### 2. Run

```powershell
# Terminal 1 - API on :8080
cd backend
.\mvnw.cmd spring-boot:run
```

```powershell
# Terminal 2 - SPA on :5173
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173>. API docs: <http://localhost:8080/swagger-ui.html>.

> On machines where PowerShell blocks `npm.ps1`, use `cmd /c "npm run dev"`.

## Environment variables

| Variable | Profile | Required | Purpose |
|---|---|---|---|
| `SPRING_PROFILES_ACTIVE` | all | no (default `local`) | Selects the active profile |
| `DB_URL` | any | no | JDBC URL |
| `DB_USERNAME` | any | **yes outside `local`** | Database user |
| `DB_PASSWORD` | any | **yes outside `local`** | Database password |
| `DB_DDL_AUTO` | any | no (`update` locally) | Set `validate` in production |
| `JWT_SECRET` | any | **yes outside `local`** | HMAC signing key, >= 32 bytes |
| `JWT_EXPIRATION_MS` | any | no (`36000000`) | Access-token lifetime |
| `CORS_ALLOWED_ORIGINS` | any | **yes outside `local`** | Comma-separated browser origins |
| `API_DOCS_ENABLED` | any | no (`true`) | Set `false` in production to remove Swagger/OpenAPI |
| `RATE_LIMIT_ENABLED` | any | no (`true`) | Throttle switch; `false` only for deliberate load tests |
| `RATE_LIMIT_AUTH_PER_MINUTE` | any | no (`10`) | Login + register attempts per client address |
| `RATE_LIMIT_APPLY_PER_MINUTE` | any | no (`30`) | Application submissions per client address |
| `RATE_LIMIT_SEARCH_PER_MINUTE` | any | no (`120`) | Job listing/search requests per client address |
| `RATE_LIMIT_USE_FORWARDED_FOR` | any | no (`false`) | Trust `X-Forwarded-For` only behind a proxy that overwrites it |
| `FLYWAY_ENABLED` | any | no (`true`) | Set `false` to skip migrations at startup (e.g. read-only replica) |
| `FLYWAY_BASELINE_ON_MIGRATE` | any | no (`true`) | Adopt a database that has the tables but no `flyway_schema_history`, instead of failing. Leave `false` on an empty database |
| `DB_DDL_AUTO` | any | no (`validate`) | Hibernate schema check. `validate` fails startup on drift; do **not** use `update`/`create-drop` once data exists |

Committed configuration contains **no working credentials**. See
[`backend/src/main/resources/application-local.properties.example`](backend/src/main/resources/application-local.properties.example).

## API

- Contract: [`docs/API-CONTRACT.md`](docs/API-CONTRACT.md)
- Swagger UI: `http://localhost:8080/swagger-ui.html` (local/dev only)
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

All routes live under `/api/v1`.

| Area | Endpoints |
|---|---|
| Operations | `GET /health` (public, `{"status","database"}` only) |
| Auth | `POST /auth/register`, `POST /auth/login` (public), `GET /auth/me` (authenticated) |
| Profile | `GET/POST/PUT /profile/candidate`, `GET/POST/PUT /profile/recruiter` |
| Jobs | `GET /jobs`, `POST /jobs`, `GET /jobs/{id}`, `GET /jobs/search`, `GET /jobs/recruiter/{id}`, `PATCH /jobs/{id}/status` |
| Matching | `GET /jobs/recommended` (candidate), `GET /jobs/{id}/match` (candidate) — explainable score with matched/missing skills and per-component weights |
| Dashboards | `GET /dashboard/candidate`, `GET /dashboard/recruiter` — grouped counts, no client-side summing |
| Applications | `POST /applications/apply/{jobId}`, `GET /applications/my`, `GET /applications/job/{jobId}`, `PATCH /applications/{id}/status` |

Every error body carries `code` (a stable machine-readable identifier) alongside the
RFC 7807 fields, and login/register/apply/search answer `429` with `Retry-After` when a
client goes too fast. Full list, filters, states and error codes:
[`docs/API-CONTRACT.md`](docs/API-CONTRACT.md).

## Tests

```powershell
# Backend - unit + integration (needs MySQL for the current suite)
cd backend
.\mvnw.cmd clean verify

# Backend - API smoke checks (backend must be running)
powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1

# Frontend
cd frontend
cmd /c "npm run lint"     # exit 0 (15 pre-existing warnings)
cmd /c "npm run build"

# Frontend - API contract checks (both servers running)
powershell -ExecutionPolicy Bypass -File .\scripts\integration-test.ps1

# End-to-end: drives the real SPA against the real API (both servers running)
node scripts\smoke.mjs    # baseline: 97/97
```

## Screenshots

<!-- TODO: add Landing, Find Jobs, Job Details, Candidate Dashboard,
     Recruiter Pipeline GIFs under docs/images/ -->

## Roadmap

Progress is tracked here as well as in the commits.

- **Phase 1** - Security. **Done:** registration role restriction, password policy, email
  normalisation, job visibility, fail-closed ownership, status state machine, authorization
  single source of truth, RFC 7807 errors + machine-readable `code`, input safety, typed
  CORS, security headers, rate limiting on credential/apply/search endpoints, `/health`,
  `GET /auth/me`, JWT key validation at startup. 143 backend tests.
  **Remaining:** JWT refresh rotation + short-lived access tokens, email verification,
  password reset (needs a mail transport), dependency scanning.
- **Phase 2** - Architecture. **Done:** N+1 fixes, database-side search with escaped
  LIKE filters and an allow-listed sort, explainable matching engine (50/20/10/10/10),
  recommendations, dashboard aggregates, applicant detail fields, indexes.
  **Remaining:** normalised skills (skills are still free text), pagination on the
  application lists, resume file upload, notifications/saved jobs (no UI yet).
- **Phase 3** - Testing + schema management. **Done:** Flyway migrations with
  `ddl-auto=validate`, which replaces `ddl-auto=update` and the runtime enum-widening
  guard (the five enum columns are pinned `VARCHAR(64)` at both the DDL and entity
  level, so adding an enum constant cannot trigger a schema change). CI runs the backend
  tests, both frontend gates, and the browser smoke suite.**Remaining:** Testcontainers,
  coverage gate, security matrix tests, Playwright, and moving migrations to a
  pre-deploy step rather than application startup (they currently run on boot, which is
  unsafe with more than one instance).
  **First item:** replace the `@EnabledIf` skip on `SmarthireApplicationTests` — it skips the
  full-context test on a fresh clone (where the gitignored `application-local.properties`
  does not exist) rather than failing the build. Testcontainers makes it run everywhere with
  no local configuration.
- **Phase 4** - Frontend: TypeScript, TanStack Query, in-memory tokens, a11y, i18n. Also
  clear the 15 pre-existing `oxlint` `react(set-state-in-effect)` warnings (non-blocking —
  lint exits 0).
- **Phase 5** - DevOps: Docker, GitHub Actions, Actuator/Micrometer, resilience, GDPR hooks
- **Phase 6** - Docs: OpenAPI in CI, ADRs, ER/sequence diagrams, seeded demo

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Commits follow the Conventional Commits spec.

## License

MIT - see [LICENSE](LICENSE).
