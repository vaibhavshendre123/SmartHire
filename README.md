# SmartHire

The platform aims to simplify the recruitment process by bringing job seekers and employers
together in one centralized system. Recruiters post roles and manage a candidate pipeline,
candidates browse and apply with a match score. Built as a **Spring Boot REST API** and a
**React SPA**, each independently runnable.

**Candidates** register, walk through a four-step setup (details, education, work history,
resume — every step skippable, finishable later), search and apply with an explainable
match score. **Recruiters** set up a structured company profile — legal name, registration
number, branches, services, certificate — and prove control of a company email address
before they can publish anything. **Administrators**, provisioned from the environment,
review certificates for full verification.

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
        MW["MailHog / SMTP<br/>(transactional outbox + relay)"]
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
| Security | Spring Security + JWT (jjwt), rotating refresh tokens | Stateless API auth with a revocable session |
| Persistence | Spring Data JPA, MySQL 8, Flyway | Relational fit for jobs/applications; migrations are versioned and validated |
| Caching | Caffeine (published jobs, search pages) | Short TTLs; the write path evicts, so nothing stale outlives an edit |
| Email | Transactional outbox + scheduled relay, SMTP via MailHog locally | At-least-once delivery that never blocks a request on a mail server |
| API docs | springdoc-openapi | Generated from code, cannot drift |
| Frontend | React 19, Vite, Tailwind 4, React Router 7, Axios | Fast DX, small output |
| Tests (backend) | JUnit 5, Mockito, Testcontainers | The integration suite runs against a real MySQL container |
| Tests (frontend) | oxlint, Vite build, puppeteer-core scripts in `frontend/scripts/` | No JS test framework is installed — the browser scripts drive the real SPA |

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

### Option A — Docker (one command)

Everything the platform needs, including MySQL, a mail catcher and both applications:

```powershell
docker compose up --build
```

| Service | URL |
|---|---|
| App | <http://localhost:5173> |
| API | <http://localhost:8080> |
| Swagger | <http://localhost:8080/swagger-ui.html> |
| MailHog (outbox inbox) | <http://localhost:8025> |

Application emails — new-application alerts for recruiters, status changes for
candidates, company verification codes — are delivered to MailHog rather than a real
mailbox, so the whole notification path can be clicked through without sending anything.

To create an administrator account (see the environment table), pass `ADMIN_EMAIL` and
`ADMIN_PASSWORD` to the backend service:

```powershell
$env:ADMIN_EMAIL = "admin@example.com"
$env:ADMIN_PASSWORD = "<something strong>"
docker compose up --build
```

Leave both unset and the platform boots with no administrator, which is the safe default —
`VERIFIED` companies then need an API call from an operator who has been given one.

### Option B — run it yourself

Prerequisites: JDK 17 (`JAVA_HOME` set), Node.js 18+, MySQL 8 on `3306`.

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
| `JWT_ACCESS_EXPIRATION_MS` | any | no (`600000`) | Access-token lifetime. Short because a signed JWT cannot be revoked — this value *is* the blast radius of a stolen token |
| `JWT_REFRESH_EXPIRATION_MS` | any | no (`604800000`) | Refresh-token lifetime. These are revocable server-side, so this is the effective session length |
| `REFRESH_TOKEN_RETENTION_DAYS` | any | no (`7`) | How long an expired refresh-token row is kept for audit before the startup sweep deletes it |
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
| `SPRING_MAIL_HOST` | any | no | SMTP host. **Absent by default**, so an unset environment gets no mail sender at all rather than one that fails at send time. `docker compose` sets it to `mailhog` |
| `SPRING_MAIL_PORT` | any | no (`1025` with MailHog) | SMTP port |
| `NOTIFY_ENABLED` | any | no (`false`) | Turns notifications on. Off means nothing is written to the outbox at all — not that it is queued and never sent |
| `NOTIFY_MAX_ATTEMPTS` | any | no (`5`) | Delivery attempts before an outbox row is marked FAILED |
| `NOTIFY_BATCH_SIZE` | any | no (`25`) | Rows the relay claims per tick |
| `RESUME_UPLOAD_DIR` | any | no (`uploads`) | Where resume and certificate files are written. Files are stored on disk; only metadata reaches the database |
| `RESUME_MAX_BYTES` | any | no (`5242880`) | Upload size ceiling, enforced server-side and mirrored in the UI |
| `ADMIN_EMAIL` | any | no | Email of the administrator account created at startup |
| `ADMIN_PASSWORD` | any | no | Its password. Required alongside `ADMIN_EMAIL`; neither is committed anywhere, and an existing administrator's password is never overwritten |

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
| Auth | `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout` (public), `GET /auth/me` (authenticated) |
| Candidate profile | `GET/POST/PUT /profile/candidate`, `POST/GET/DELETE /profile/candidate/resume` (candidate only) |
| Recruiter profile | `GET/POST/PUT /profile/recruiter` |
| Onboarding | `GET /onboarding/status`, `PUT /onboarding/education`, `PUT /onboarding/experience`, `POST /onboarding/complete`, `POST /onboarding/skip` |
| Company | `GET/PUT /company`, `POST/DELETE /company/certificate`, `POST /company/verify/request`, `POST /company/verify/confirm` (recruiter only) |
| Jobs | `GET /jobs`, `POST /jobs`, `GET /jobs/{id}`, `GET /jobs/search`, `GET /jobs/recruiter/{id}`, `PATCH /jobs/{id}/status` |
| Matching | `GET /jobs/recommended` (candidate), `GET /jobs/{id}/match` (candidate) — explainable score with matched/missing skills and per-component weights |
| Applications | `POST /applications/apply/{jobId}`, `GET /applications/my`, `GET /applications/my/check`, `GET /applications/job/{jobId}`, `GET /applications/recruiter`, `PATCH /applications/{id}/status` |
| Dashboards | `GET /dashboard/candidate`, `GET /dashboard/recruiter` — grouped counts, no client-side summing |
| Administration | `GET /admin/companies/pending`, `POST /admin/companies/{id}/approve`, `POST /admin/companies/{id}/reject` (admin only) |

The application lists (`/applications/my`, `/job/{jobId}`, `/recruiter`) are paginated —
`?page=&size=&sort=` — and return a `Page` envelope.

Every error body carries `code` (a stable machine-readable identifier) alongside the
RFC 7807 fields, and login/register/apply/search answer `429` with `Retry-After` when a
client goes too fast. Full list, filters, states and error codes:
[`docs/API-CONTRACT.md`](docs/API-CONTRACT.md).

## Tests

```powershell
# Backend — unit + integration (250 tests)
cd backend
.\mvnw.cmd test

# Backend — API smoke checks (backend must be running)
powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1

# Frontend — lint and build (22 warnings, 0 errors; all react(set-state-in-effect))
cd frontend
cmd /c "npm run lint"
cmd /c "npm run build"

# Frontend — API contract checks (both servers running)
powershell -ExecutionPolicy Bypass -File .\scripts\integration-test.ps1

# End-to-end: drives the real SPA against the real API through puppeteer-core.
# Both servers running; browser path via SMOKE_BROWSER (defaults to Edge/Chrome).
node scripts\smoke.mjs
node scripts\recruiter.test.mjs
node scripts\newfeatures.test.mjs
```

The integration suite (`SmarthireApplicationTests`) boots the full application context
against a real MySQL container via **Testcontainers**, so it needs a Docker daemon.
Where there is none, it skips rather than failing — which is why the local summary
usually shows one skipped test. CI has Docker, so nothing skips there.

There is **no JavaScript test framework** in `frontend/`: the browser scripts above are
the frontend's test suite, driven by `puppeteer-core` against running servers.

## Screenshots

<!-- TODO: add Landing, Find Jobs, Job Details, Candidate Dashboard,
     Recruiter Pipeline GIFs under docs/images/ -->

## Roadmap

Progress is tracked here as well as in the commits.

- **Phase 1** — Security. **Done:** registration role restriction, password policy, email
  normalisation, job visibility, fail-closed ownership, status state machine, authorization
  single source of truth, RFC 7807 errors + machine-readable `code`, input safety, typed
  CORS, security headers, rate limiting on credential/apply/search endpoints, `/health`,
  `GET /auth/me`, JWT key validation at startup, refresh-token rotation with a revocable
  session. **Remaining:** account email verification, password reset (the outbox makes this
  a small addition), dependency scanning.
- **Phase 2** — Architecture. **Done:** N+1 fixes, database-side search with escaped LIKE
  filters and an allow-listed sort, explainable matching engine (50/20/10/10/10),
  recommendations, dashboard aggregates, applicant detail fields, indexes, **pagination on
  the application lists**, **normalised skills** (`skills`/`job_skills`/`candidate_skills`
  join tables backfilled from the original comma-separated columns, with the display source
  unchanged), **Caffeine caching** of published jobs and search pages with eviction on every
  write. **Remaining:** nothing outstanding in this phase.
- **Phase 3** — Testing + schema management. **Done:** Flyway migrations with
  `ddl-auto=validate`; Testcontainers so the full-context integration test runs on a fresh
  clone with no local configuration; CI runs the backend suite and both frontend gates.
  **Remaining:** coverage gate, security matrix tests, moving migrations to a pre-deploy
  step rather than application startup (they currently run on boot, which is unsafe with
  more than one instance).
- **Phase 4** — Product. **Done:** candidate **onboarding wizard** (personal details,
  skills, education, work history, resume — every step skippable, progress persisted, login
  redirect until finished or skipped), **resume upload** (stored on disk with generated
  names, allow-listed types, download and delete), **email notifications** via a
  transactional outbox and a scheduled relay (at-least-once, attempt budget, FAILED after
  exhaustion), **companies** as first-class records with structured details, branches and
  services, **domain verification** by emailed code (hashed at rest, attempt budget,
  expiry), and a **publishing gate** — an unverified company may draft jobs but not publish
  them. **Remaining:** an admin review *UI* (the API for approving/rejecting companies
  exists), saved-jobs persistence.
- **Phase 5** — Frontend: TypeScript, TanStack Query, in-memory tokens, a11y, i18n. Also
  clear the 22 pre-existing `oxlint` `react(set-state-in-effect)` warnings (non-blocking —
  lint exits 0).
- **Phase 6** — DevOps: Actuator/Micrometer, resilience, GDPR hooks. Docker Compose is
  already the primary path and CI runs on GitHub Actions.
- **Phase 7** — Docs: OpenAPI in CI, ADRs, ER/sequence diagrams, seeded demo data.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Commits follow the Conventional Commits spec.

## License

MIT - see [LICENSE](LICENSE).
