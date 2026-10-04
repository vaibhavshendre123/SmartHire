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
| `email` | required, valid format, ≤160 chars |
| `password` | required, 6–72 chars |
| `role` | required enum |
| `fullName`, `skills`, `companyName`, `designation`, `title`, `description`, `requiredSkills`, `location` | required, bounded length |
| `experienceYears` | 0–60 |
| `experienceRequired` | 0–50 |
| `resumeLink`, `salaryRange` | optional, bounded length |

## Error body (`GlobalExceptionHandler`)

```json
{ "timestamp": "...", "status": 404, "error": "Not Found", "message": "Job not found with id: 999999" }
```

| Condition | Status |
|-----------|--------|
| `@Valid` failure | 400, `message` = `"field: reason, field: reason"` |
| Bad path/query type (e.g. `status=BOGUS`) | 400 |
| Malformed / unreadable JSON body | 400 |
| Unknown unhandled exception | 500 with a generic message (logged server-side) |
| Unauthenticated (no/invalid token) | 401 |
| Wrong credentials | 401 `Bad credentials` |
| Not the owner of the resource | 403 |
| Spring Security denial | 403 `{timestamp,status,error,path}` (no `message`) |
| Duplicate email / duplicate profile / duplicate application | 409 |
| Unique-key violation surfaced by the DB | 409 with a generic message |
| Missing record | 404 |

`401` from the auth filter has no body (`HttpStatusEntryPoint`) → `{}`.

## Configuration (environment variables)

| Variable | Default | Purpose |
|----------|---------|---------|
| `DB_URL` | local MySQL `SMARTHIRE` | JDBC URL |
| `DB_USERNAME` | `root` | DB user |
| `DB_PASSWORD` | `viru` | DB password |
| `DB_DDL_AUTO` | `update` | Set to `validate` in production |
| `JWT_SECRET` | dev value | **Must** be set in production (`openssl rand -hex 64`) |
| `JWT_EXPIRATION_MS` | `36000000` (10 h) | Token lifetime |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:3000` | Comma-separated allow-list |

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

9. **Hardcoded secrets.** DB credentials and the JWT secret moved to environment variables with
   development defaults.

10. **CORS wildcard.** `allowedOrigins = ["*"]` (incompatible with credentials and permitting
    any site to call the API as a logged-in user) replaced with a configurable origin allow-list.

11. **Missing DTO fields.** Added `companyName` to `JobResponse` and `jobId` to
    `ApplicationResponse` — additive, so existing clients are unaffected.

12. **Repeating mapper code.** `JobService` had six near-identical entity→DTO blocks; collapsed
    into one `toResponse`. `ApplicationService` likewise.

## Remaining gaps

These are documented rather than faked — the frontend renders a clearly-labelled
explanation instead of inventing data.

1. **No candidate identity in `ApplicationResponse`.** No name, email or avatar, so the
   Recruiter Applications page shows job title, status, match score and date only.
2. **No `employmentType` field** anywhere in `JobRequest`/`JobResponse` — not rendered.
3. **No aggregate stats endpoint.** Recruiter dashboard totals are summed client-side from
   `GET /applications/job/{id}` across the caller's jobs (real data, N+1 requests).
4. **`GET /jobs/{id}` still returns a `DRAFT` job to anonymous callers.** Listing is filtered,
   but direct-by-id access was left as-is to avoid breaking any existing consumer.
5. **No pagination on `GET /applications/my` or `/applications/job/{id}`.**
6. **No refresh tokens.** Tokens last 10 h; expiry ends the session.
7. **`ddl-auto=update`** in the default profile — no Flyway/Liquibase migration history.
8. **Token in `localStorage`**, not an `httpOnly` cookie. Reasonable for a pure API + SPA, but
   `httpOnly` + `SameSite` would be stronger if the API and frontend shared an origin.
