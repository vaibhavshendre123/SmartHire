# SmartHire — Backend API Contract

> Every endpoint below is derived from the actual controller + DTO source files.
> Nothing here is assumed.
>
> **Status:** the backend has been hardened — see [Security fixes applied](#security-fixes-applied)
> and [Remaining gaps](#remaining-gaps).

## Endpoints (18 total)

| # | Method | Path | Access | Request | Response |
|---|--------|------|--------|---------|----------|
| 1 | POST | `/api/v1/auth/register` | public | `{email,password,role}` role∈`CANDIDATE\|RECRUITER` | `201` plain string; `409` `"Email already registered"`; `400` `@Valid` field errors |
| 2 | POST | `/api/v1/auth/login` | public | `{email,password}` | `200 {token,email,role}`; `401 {"message":"Bad credentials"}` |
| 3 | GET | `/api/v1/profile/candidate` | auth | — | `200 CandidateProfileResponse`; `404` when none exists |
| 4 | POST | `/api/v1/profile/candidate` | auth | `CandidateProfileRequest` | `200 CandidateProfileResponse`; `409` when one already exists |
| 5 | PUT | `/api/v1/profile/candidate` | auth | `CandidateProfileRequest` | `200 CandidateProfileResponse` — **upsert** (create when absent, update otherwise) |
| 6 | GET | `/api/v1/profile/recruiter` | auth | — | `200 RecruiterProfileResponse`; `404` when none exists |
| 7 | POST | `/api/v1/profile/recruiter` | auth | `RecruiterProfileRequest` | `200 RecruiterProfileResponse`; `409` when one already exists |
| 8 | PUT | `/api/v1/profile/recruiter` | auth | `RecruiterProfileRequest` | `200 RecruiterProfileResponse` — **upsert** |
| 9 | GET | `/api/v1/jobs` | public | `?page=0&size=10` | `200 Page<JobResponse>` — **PUBLISHED only** |
| 10 | POST | `/api/v1/jobs` | RECRUITER/ADMIN | `JobRequest` body; `?recruiterId=` optional | `200 JobResponse` (starts `DRAFT`) |
| 11 | GET | `/api/v1/jobs/search` | public | `?skill=&location=&page=&size=` | `200 Page<JobResponse>` (**PUBLISHED only**) |
| 12 | GET | `/api/v1/jobs/recruiter/{recruiterId}` | RECRUITER/ADMIN | path id — **must be caller's own id** | `200 JobResponse[]` (raw array, not paged) |
| 13 | GET | `/api/v1/jobs/{id}` | public | path id | `200 JobResponse`; `404` |
| 14 | PATCH | `/api/v1/jobs/{id}/status` | RECRUITER/ADMIN, owner | `?status=DRAFT\|PUBLISHED\|CLOSED` | `200 JobResponse` |
| 15 | POST | `/api/v1/applications/apply/{jobId}` | CANDIDATE | legacy `?candidateEmail=` optional (must match token) | `200 ApplicationResponse`; `409` duplicate; `404` job/profile missing |
| 16 | GET | `/api/v1/applications/my` | auth | legacy `?candidateEmail=` optional (must match token) | `200 ApplicationResponse[]` sorted matchScore DESC |
| 17 | GET | `/api/v1/applications/job/{jobId}` | RECRUITER/ADMIN, owner | path id | `200 ApplicationResponse[]` sorted matchScore DESC |
| 18 | PATCH | `/api/v1/applications/{id}/status` | RECRUITER/ADMIN, owner | `?status=APPLIED\|SHORTLISTED\|REJECTED\|OFFERED` | `200 ApplicationResponse` |

### Who the caller is

Identity is **always derived from the JWT**, never from a client-supplied field.
`CurrentUser.email()` reads the authenticated principal; `CurrentUser.hasAnyRole(...)`
checks authorities. A legacy `candidateEmail` query parameter is still accepted for
backwards compatibility, but if present it must equal the token's email — otherwise
the request is rejected with `403`.

For `POST /jobs`, `recruiterId` is optional. When omitted it is resolved from the
caller's company profile. When supplied it must match the caller's own profile
(admins may supply another).

## DTO shapes (exact fields)

```js
JobResponse      { id, title, description, requiredSkills, experienceRequired,
                   location, salaryRange, status, companyName, createdAt }
JobRequest       { title, description, requiredSkills, experienceRequired,
                   location, salaryRange }              // NO employmentType field
ApplicationResponse { id, jobId, jobTitle, status, matchScore, appliedAt }  // NO candidate info
CandidateProfileResponse { id, fullName, skills, experienceYears, resumeLink }
RecruiterProfileResponse { id, companyName, designation }
AuthResponse     { token, email, role }
```

`companyName` on `JobResponse` is resolved from the owning recruiter profile, so it
follows profile edits automatically. `jobId` on `ApplicationResponse` is what lets the
UI link a row back to its posting.

## Enums
```
Role             CANDIDATE | RECRUITER | ADMIN
JobStatus        DRAFT | PUBLISHED | CLOSED
ApplicationStatus APPLIED | SHORTLISTED | REJECTED | OFFERED
```

## Validation (`@Valid`, all request DTOs)

| Field | Rule |
|-------|------|
| `email` | required, valid format, ≤160 chars; stored and looked up **trimmed + lowercased** |
| `password` | required, 10–72 chars, plus a common/degenerate-password check (`PasswordPolicy`) |
| `role` on register | `CANDIDATE` or `RECRUITER` only — `ADMIN` returns 400 |
| `fullName`, `skills`, `companyName`, `designation`, `title`, `description`, `requiredSkills`, `location` | required, bounded length |
| `experienceYears` | 0–60 |
| `experienceRequired` | 0–50 |
| `resumeLink` | optional, ≤300 chars, **must parse as a URL and start with `http://` or `https://`** |
| `salaryRange` | optional, bounded length |

## Error body (RFC 7807 `ProblemDetail`)

Content type **`application/problem+json`**. Every error path — controller advice,
`@Valid`, and the security filter chain — emits the same shape.

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Job not found with id: 999999",
  "instance": "/api/v1/jobs/999999",
  "timestamp": "2026-10-04T09:31:51.719Z",
  "error": "Not Found",
  "message": "Job not found with id: 999999"
}
```

`timestamp`, `error` and `message` are **RFC 7807 extensions**, not standard members.
`message` is a duplicate of `detail` and is retained deliberately so existing clients that
read `error.response.data.message` keep working — see [Changelog](#changelog).

| Condition | Status | `detail` |
|-----------|--------|----------|
| `@Valid` failure | 400 | `"field: reason, field: reason"` |
| Bad path/query type (e.g. `status=BOGUS`) | 400 | `"Invalid value 'BOGUS' for parameter 'status'"` |
| Malformed / unreadable JSON body | 400 | `"The request body is missing or malformed"` |
| Illegal application status transition | 400 | `"An application cannot move from APPLIED to OFFERED"` |
| Registration as `ADMIN` | 400 | `"role must be CANDIDATE or RECRUITER…"` |
| Weak/common password | 400 | password policy message |
| Unauthenticated (no/invalid/expired token) | 401 | `"Authentication is required…"` / `"Your session is invalid or has expired…"` |
| Wrong credentials | 401 | `"Invalid email or password"` (never says which half) |
| Not the owner of the resource | 403 | `"This job does not belong to your account"` |
| Wrong role / `AccessDeniedException` | 403 | `"You do not have permission to perform this action"` |
| Duplicate email / profile / application | 409 | specific message |
| Unique-key violation surfaced by the DB | 409 | `"The record already exists or conflicts with existing data"` |
| Missing record **or unpublished job seen by a non-owner** | 404 | `"Job not found with id: N"` |
| Method not allowed / unsupported media type | 405 / 415 | method or content type named |
| Unknown unhandled exception | 500 | generic message (logged server-side) |

Filter-chain rejections come from `SecurityProblemHandlers` and carry an `instance` of the
request path. They used to be a bare `401` with an empty body and a container HTML error page
respectively — both now match the advice output exactly.

### Changelog (breaking response changes)

| When | Change | Migration |
|------|--------|-----------|
| Phase 1 | Error content type `application/json` → `application/problem+json` | Axios parses any `*+json`; `Invoke-RestMethod`/`Invoke-WebRequest` callers using `ConvertFrom-Json` are unaffected. No client change required if you keyed off `message`. |
| Phase 1 | Error body gained `type`, `title`, `detail`, `instance` (RFC 7807) | Additive. Prefer `detail` going forward; `message` remains for compatibility. |
| Phase 1 | `POST /auth/register` success body `text/plain` `"User registered successfully"` → JSON `{message,email,role}` | Read `message` if you displayed the raw body. Status codes unchanged. |
| Phase 1 | `POST /auth/register` duplicate → `409` with `ConflictException` body (was `text/plain` `409`) | Read `message` instead of the raw string. |
| Phase 1 | `password` minimum length 6 → **10** | Existing accounts still authenticate; only new registrations are affected. |
| Phase 1 | `GET /jobs/{id}` no longer returns `DRAFT`/`CLOSED` to non-owners (404, was 200) | Owners/admins are unaffected. Anonymous callers were reading data that was never meant to be public. |
| Phase 1 | `POST /applications/apply/{jobId}` rejects non-`PUBLISHED` jobs (404 for `DRAFT`, 409 for `CLOSED`; was 200) | Publish the job before applying. |
| Phase 1 | `PATCH /applications/{id}/status` enforces a state machine (400 on an illegal jump; was 200) | Follow `APPLIED → SHORTLISTED → OFFERED`, any state → `REJECTED`. Re-setting the current status is still a no-op. |
| Phase 1 | `resumeLink` accepts only `http(s)://` URLs (400 otherwise; was accepted) | Prefix links with `https://`. |

## Configuration (environment variables)

| Variable | Default | Purpose |
|----------|---------|---------|
Tracked `application.properties` declares **every** secret with **no default**. Dev values live
in `application-local.properties`, which is gitignored (template: `application-local.properties.example`).

| Variable | Tracked default | Purpose |
|----------|-----------------|---------|
| `DB_URL` | local MySQL `SMARTHIRE` | JDBC URL (no credentials) |
| `DB_USERNAME` | **none** | DB user |
| `DB_PASSWORD` | **none** | DB password |
| `DB_DDL_AUTO` | `update` | Set to `validate` in production |
| `JWT_SECRET` | **none** | **Must** be set (`openssl rand -hex 64`). Startup fails if absent or under 32 bytes. |
| `JWT_EXPIRATION_MS` | `36000000` (10 h) | Token lifetime |
| `CORS_ALLOWED_ORIGINS` | **none** (validated `@NotEmpty`) | Comma-separated allow-list, bound to typed `CorsProperties` |
| `SPRING_PROFILES_ACTIVE` | `local` | Selects the dev credential file |
| `API_DOCS_ENABLED` | `true` | Set `false` in production to remove Swagger/OpenAPI from the deployment |

The app **refuses to start** when `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` or
`CORS_ALLOWED_ORIGINS` are unset and no `local` profile is active — there is no fallback
secret that would work in production.

`server.error.include-message`, `include-stacktrace` and `include-binding-errors` are
all `never`, so Spring's default error page cannot leak internals either.

---

## Security fixes applied

1. **Profile update broken (critical).** `ProfileService.create*Profile` always inserted a
   new entity while `user_id` carries a `UNIQUE` index, so the second save failed with a raw
   Hibernate `Duplicate entry ...` message. Both services are now true upserts and a second
   `POST` returns `409` with a readable message.

2. **No way to read a profile back.** Added `GET /api/v1/profile/{candidate|recruiter}`.
   The frontend now loads profiles from the server instead of `localStorage`.

3. **IDOR / broken object-level authorization.** `candidateEmail` and `recruiterId` came from
   query parameters, so any authenticated user could act as anyone. Identity is now taken from
   the JWT in `CurrentUser`; mismatched legacy parameters are rejected with `403`.

4. **Cross-tenant job reads.** `GET /jobs/recruiter/{id}`, `GET /applications/job/{id}`,
   `PATCH /applications/{id}/status` and `PATCH /jobs/{id}/status` now verify the resource
   belongs to the caller (admins bypass). Previously any authenticated user could enumerate
   other recruiters' jobs and applicants.

5. **Unpublished jobs leaked publicly.** `GET /jobs` used `findAll`, exposing `DRAFT` postings
   to anonymous visitors. It now filters to `PUBLISHED`.

6. **No input validation.** The `jakarta.validation` dependency was present but unused. All
   request DTOs now carry `@NotNull`/`@NotBlank`/`@Size`/`@Min`/`@Max` and controllers use
   `@Valid`. Blank emails were previously accepted.

7. **Wrong status codes.** Conflicts (duplicate email/profile/application) were reported as
   `400`; they are now `409`. Unknown runtime exceptions were reported as `400`; they are now
   `500`. Enum/path-type mismatches were `500`; they are now `400`.

8. **Internal error text leaked.** ORM messages (`Duplicate entry`, constraint names, statement
   fragments) reached clients. They are now replaced with a generic message and logged
   server-side only; `server.error.include-*` are disabled.

9. **Hardcoded secrets.** DB credentials and the JWT secret moved out of the tracked
   configuration entirely. `application.properties` declares them with **no default**; dev
   values live in gitignored `application-local.properties` (template committed alongside).

10. **CORS wildcard.** `allowedOrigins = ["*"]` (incompatible with credentials and permitting
    any site to call the API as a logged-in user) replaced with a configurable origin allow-list.

11. **Missing DTO fields.** Added `companyName` to `JobResponse` and `jobId` to
    `ApplicationResponse` — additive, so existing clients are unaffected.

12. **Repeating mapper code.** `JobService` had six near-identical entity→DTO blocks; collapsed
    into one `toResponse`. `ApplicationService` likewise.

---

## Phase 1 hardening

Applied on top of the twelve fixes above. The first four are the high-priority items from the
upgrade brief.

13. **Privilege escalation at registration (critical).** `RegisterRequest.role` was persisted
    verbatim, so an unauthenticated caller could POST `{"role":"ADMIN"}` and own the instance.
    Self-registration now accepts `CANDIDATE`/`RECRUITER` only; anything else is 400 before the
    database is touched. Proven by `AuthControllerWebTest.adminSelfRegistrationIsRejected`
    (asserts `userRepository.save` is never called) and by the integration suite.

14. **Password policy.** `6–72` chars → `10–72`, plus `PasswordPolicy`: a curated list of the
    ~85 passwords attackers try first, a trailing-digit strip (`password2024` → `password`) and
    a degenerate-string check (`aaaaaaaaaa`). Deliberately *not* a breach corpus — that would be
    a multi-hundred-MB download per registration for marginal gain at this size.

15. **Email enumeration and casing.** Emails are trimmed and lowercased with `Locale.ROOT`
    before the existence check, the write, and every lookup, so `Ada@Example.COM` and
    `ada@example.com` are one account. Duplicate registration still returns `409` — see the
    deliberate trade-off below.

16. **Authorization gaps closed.**
    - `GET /jobs/{id}` returns `PUBLISHED` to everyone; `DRAFT`/`CLOSED` only to the owning
      recruiter or an admin. Non-owners get **404, not 403**, so the response cannot be used to
      confirm an unpublished posting exists.
    - `POST /applications/apply/{jobId}` rejects non-`PUBLISHED` jobs (404 for `DRAFT`,
      409 for `CLOSED` — it was public earlier, so acknowledging it leaks nothing).
    - `JobService.assertJobOwnership` is **fail-closed**. A missing `recruiter` or
      `recruiter.user` relationship used to `return` *without checking anything*, which granted
      access to everyone; it now denies, because no legitimate owner can be identified.
    - `ApplicationStatus` gained an explicit state machine (`canTransitionTo`).

17. **Single source of truth for authorization.** The role requirements duplicated as
    `@PreAuthorize` annotations on `JobController`/`ApplicationController` were removed;
    `SecurityConfig` is now the only place that decides which method+path each role may reach.
    Two copies of a permission rule only have to disagree once. Data-level checks (does this
    belong to the caller?) stay in the service layer.

18. **Exception handling.** `org.springframework.security.access.AccessDeniedException`
    roots at `RuntimeException`, so it fell through to the catch-all and was reported as a
    **500** — every authorization denial looked like a server fault. It now maps to 403.
    `AuthenticationException` maps to a generic 401 instead of echoing `ex.getMessage()`.
    Added handlers for 404 (unknown path), 405, 415 and `ConstraintViolationException`.

19. **Uniform filter-chain errors.** `SecurityProblemHandlers` implements both
    `AuthenticationEntryPoint` and `AccessDeniedHandler`, emitting the same body as the
    `@RestControllerAdvice`. Previously: empty 401 body, and a container HTML error page for 403.

20. **Input safety.** `resumeLink` gained `@URL` + an `https?://` pattern — the browser was
    the only thing validating it, so a direct API call could store `javascript:…` and have it
    rendered as a link. User-supplied LIKE fragments now escape `%`, `_` and `\` (a search for
    `100%` used to match every row).

21. **Response bounds.** Unpaginated list endpoints are capped at 500 rows and sorted
    deterministically. `GET /jobs/recruiter/{id}` previously returned every row in undefined
    order.

22. **Null match score.** `Comparator.comparingInt(Application::getMatchScore)` unboxed the
    score, so one `null` value threw NPE and surfaced as a 500. Nulls now sort last.

23. **Config hygiene.** CORS moved from `System.getenv` inside a `@Bean` to a typed,
    validated `@ConfigurationProperties` (`@NotEmpty` origin list, no wildcard expressible).
    Swagger/OpenAPI is gated behind `api-docs.enabled`. Security headers added: HSTS
    (1 y, includeSubDomains) — emitted **only on HTTPS responses**, as the spec requires, so it
    becomes live when the reverse proxy terminates TLS in Phase 5; `X-Content-Type-Options:
    nosniff`; `X-Frame-Options: DENY`; `Referrer-Policy: no-referrer`. All four are asserted by
    `AuthControllerWebTest.securityHeadersEmitted`. `Permissions-Policy` omitted deliberately
    (below).

### Deliberate trade-offs

- **Registration still reveals that an address exists (409).** Returning 201 always would be
  the stronger privacy answer, but it cannot be done honestly until email verification exists
  — a real inbox proves ownership without telling the caller. Until then the endpoint is
  rate-limited instead, which caps the probing rate. Revisit when mail is wired up.
- **Content-Security-Policy is deferred to the SPA/nginx (Phase 5).** The API origin serves
  Swagger UI's HTML, which needs inline scripts; a CSP strict enough to be worth having would
  break it, and a loose one is security theatre. `X-Frame-Options: DENY` and `nosniff` are set
  now because they cost nothing.
- **`INTERVIEW` and `WITHDRAWN` statuses are not added yet.** The brief lists them as Phase 2
  item 3, and adding enum values now would change the contract twice. The state machine runs
  over the four existing states.
- **`PATCH …/status` still uses a query parameter.** Moving it to a request body is Phase 2
  item 7; doing both in one step makes the changelog ambiguous.

## Remaining gaps

These are documented rather than faked — the frontend renders a clearly-labelled
explanation instead of inventing data.

1. **No candidate identity in `ApplicationResponse`.** No name, email or avatar, so the
   Recruiter Applications page shows job title, status, match score and date only.
2. **No `employmentType` field** anywhere in `JobRequest`/`JobResponse` — not rendered.
3. **No aggregate stats endpoint.** Recruiter dashboard totals are summed client-side from
   `GET /applications/job/{id}` across the caller's jobs (real data, N+1 requests).
4. ~~**`GET /jobs/{id}` still returns a `DRAFT` job to anonymous callers.**~~ — **fixed in
   Phase 1.** Now 404 for everyone but the owning recruiter and admins.
5. **No pagination on `GET /applications/my` or `/applications/job/{id}`.** Capped at 500 rows
   and deterministically ordered; a real `Pageable` response is still owed.
6. **No refresh tokens.** Tokens last 10 h; expiry ends the session. Access/refresh split is
   Phase 1 item 2 (in progress).
7. **`ddl-auto=update`** in the default profile — no Flyway/Liquibase migration history.
8. **Token in `localStorage`**, not an `httpOnly` cookie. Reasonable for a pure API + SPA, but
   `httpOnly` + `SameSite` would be stronger if the API and frontend shared an origin.
