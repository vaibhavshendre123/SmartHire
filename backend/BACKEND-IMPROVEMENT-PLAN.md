# SmartHire backend improvement plan

Working notes for the "production-ready backend" pass. Ordered by priority;
nothing here is done until `mvnw verify` + the frontend smoke test are green.

## Inspection summary (before changes)

* Stack: Spring Boot 3.2.2 / Java 17 / Spring Security + JWT (jjwt 0.11.5) /
  Spring Data JPA / MySQL / Lombok / springdoc. Maven wrapper, no Flyway
  (`ddl-auto=update` locally). 47 main classes, ~2.3k LOC, 7 test classes.
  *(Phase 3 replaced this with Flyway + `ddl-auto=validate`; see the change
  log at the bottom of this file.)*
* Frontend contract: 15 endpoints across `src/api/*.js`. Reads Spring `Page`
  (`data.content`, `totalElements`), `AuthResponse {token,email,role}`,
  `ApplicationResponse.matchScore`, and error `data.message` only.
* Already solid (keep): bcrypt, role-gated `SecurityConfig`, ownership checks,
  registration role restriction, password policy, email normalisation,
  RFC 7807 errors with `message`, LIKE-wildcard escaping, application status
  state machine, duplicate-application check, unique `(job_id, candidate_id)`.

## Gaps found

### P0
1. No rate limiting anywhere (login/register/apply/search) — no 429 handler.
2. Error envelope has no machine-readable `code` (frontend-friendly messages only).
3. `JobStatus` transitions are unchecked: `CLOSED -> PUBLISHED`, any -> any.
4. Duplicate apply: pre-check exists, but the unique-constraint race surfaces
   as the generic "record already exists" 409 instead of "already applied".
5. `/api/v1/auth/**` is `permitAll()` — every *future* auth endpoint would be public.
6. No `/health`.
7. No `GET /auth/me`.
8. JWT expiry hardcoded to 10h, ignoring `jwt.expiration-ms`; secret length not
   validated at startup; deprecated jjwt 0.9-style API.
9. Missing indexes for status/location/created_at/candidate/job lookups.
10. N+1: job lists resolve `recruiter.companyName` with one query per row.
11. No structured request logging (method/path/status/duration).

### P1
12. Job search: only `skill` + `location`; no keyword, no experience filter, no sort.
13. Matching: naive skill-intersection only, computed at apply time, unexplainable.
14. No recommended-jobs endpoint; no dashboard aggregation endpoints.

### Deferred (reported, not built)
password reset (needs mail infra), notifications, saved jobs (no UI),
resume file upload (UI stores a link), audit log, caching, refresh tokens,
Flyway migrations, admin endpoints.

## Status — done

Everything in P0 and P1 above is implemented, plus one gap that only live testing
exposed:

* **11.5 (found while testing).** `jobs.status` was still a native MySQL
  `ENUM('DRAFT','PUBLISHED','CLOSED')` after `PAUSED` was added, so
  `PATCH /jobs/{id}/status?status=PAUSED` failed with *Data truncated* → 500.
  `EnumColumnGuard` widens the five enum-typed columns to `VARCHAR(64)` at
  startup (idempotent, logged, `SCHEMA_ENUM_WIDENING_ENABLED=false` to opt out).
  *(Phase 3 retired the guard — see change log 13.)*
* **Also added:** applicant-summary fields on `ApplicationResponse`, DTO fields
  for `workMode` / candidate location / salary preferences (all optional and
  additive), and the `InvalidTransitionException` → 409 mapping.

### Verification actually run

| Gate | Command | Result |
|---|---|---|
| Backend build + tests | `.\mvnw.cmd clean verify` (in `backend/`) | **148 tests, 0 failures, 0 errors** *(Phase 3: **143** — see change log 13)* |
| Frontend lint | `cmd /c "npm run lint"` (in `frontend/`) | exit 0 (15 pre-existing warnings) |
| Frontend build | `cmd /c "npm run build"` (in `frontend/`) | exit 0 |
| End-to-end | `node scripts/smoke.mjs` (both servers up) | **97/97 checks passed** |
| New endpoints, live | 30-check script against the running API on MySQL | **30/30 passed** (health, 401/403 shapes, CORS allow-list, register/login/`/auth/me`, new profile fields, salary validation, search + `sort`, match with weights summing to 100, recommendations, apply, duplicate → 409 `ALREADY_APPLIED`, both dashboards, full job lifecycle incl. `PAUSED`, illegal transition → 409, role denials, 429 + `Retry-After`) |

Not verified / not built: anything in "Deferred" above. No coverage percentage is
claimed — no coverage tool is configured.

## Change log — Phase 3

13. **Flyway owns the schema; `EnumColumnGuard` deleted.**
    `spring.jpa.hibernate.ddl-auto` now defaults to `validate` in every profile, so a
    schema mismatch fails startup instead of silently `ALTER`ing live tables. All DDL
    lives in `backend/src/main/resources/db/migration/`, currently
    `V1__baseline_schema.sql`, which matches the pre-Flyway database exactly.

    Two changes make this possible, and both are required:

    * `spring.flyway.baseline-on-migrate=true` adopts a database that already has the
      tables but no `flyway_schema_history`: Flyway records a baseline at version 1 and
      skips `V1`, so existing development data is never dropped. A fresh database runs
      `V1` in full.
    * The five `@Enumerated(EnumType.STRING)` fields are pinned with
      `@JdbcTypeCode(SqlTypes.VARCHAR)`. Without this, Hibernate maps them to a native
      MySQL `ENUM` and `validate` rejects the schema outright. This is the same defect
      behind the `PAUSED` → *Data truncated* → 500 in 11.5; the guard used to paper over
      it at runtime, whereas now the entities and the DDL both say `VARCHAR(64)` and
      neither can drift.

    `EnumColumnGuard` and `EnumColumnGuardTest` were deleted, since a runtime widening
    guard still left Hibernate free to retype the columns on the next `update`. Also
    fixed `@Column(length = 20)` on `Job.workMode` and
    `CandidateProfile.preferredWorkMode` to `64` to match the column, so `update`
    could never shrink them.

    **Net test count: 143** (was 148; the 5 removed are the deleted guard's tests).

    Still open — see `docs/API-CONTRACT.md` remaining gap 7: `V1` was written to match
    the live database rather than reconciled against it, and migrations still run at
    application startup, which is wrong for a multi-instance deployment (two instances
    racing to migrate). Production should run `mvn -pl backend flyway:migrate` as a
    separate deploy step.
