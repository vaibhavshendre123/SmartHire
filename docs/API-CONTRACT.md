# SmartHire — Backend API Contract

> Every endpoint below is derived from the actual controller + DTO source files.
> Nothing here is assumed.
>
> **Status:** the backend has been hardened **and** extended with the product
> surfaces (matching, search, dashboards) — see [Security fixes applied](#security-fixes-applied),
> [Phase 2 — production readiness](#phase-2--production-readiness) and
> [Remaining gaps](#remaining-gaps).

## Endpoints (45 total)

| # | Method | Path | Access | Request | Response |
|---|--------|------|--------|---------|----------|
| 1 | GET | `/health` | public | — | `200 {"status":"UP","database":"UP"}`; `503` when the DB is unreachable |
| 2 | POST | `/api/v1/auth/register` | public | `{email,password,role}` role∈`CANDIDATE\|RECRUITER` | `201` JSON; `409` `"Email already registered"`; `400` `@Valid` field errors; `429` when throttled |
| 3 | POST | `/api/v1/auth/login` | public | `{email,password}` | `200 {token,refreshToken,expiresInMs,email,role}`; `401 {"message":"Invalid email or password"}`; `429` when throttled |
| 4 | POST | `/api/v1/auth/refresh` | public | `{refreshToken}` | `200 {token,refreshToken,expiresInMs,email,role}` — **rotates**: the presented token is consumed. `401 code=SESSION_EXPIRED` when revoked, already used, or aged out |
| 5 | POST | `/api/v1/auth/logout` | auth | — (bearer) | `204` no body — revokes **every** live session for the account. `401` without a valid access token |
| 6 | GET | `/api/v1/auth/me` | auth | — | `200 {email,role}` read from the token's principal |
| 7 | GET | `/api/v1/profile/candidate` | auth | — | `200 CandidateProfileResponse`; `404` when none exists |
| 8 | POST | `/api/v1/profile/candidate` | auth | `CandidateProfileRequest` | `200 CandidateProfileResponse`; `409` when one already exists |
| 9 | PUT | `/api/v1/profile/candidate` | auth | `CandidateProfileRequest` | `200 CandidateProfileResponse` — **upsert** (create when absent, update otherwise) |
| 10 | GET | `/api/v1/profile/recruiter` | auth | — | `200 RecruiterProfileResponse`; `404` when none exists |
| 11 | POST | `/api/v1/profile/recruiter` | auth | `RecruiterProfileRequest` | `200 RecruiterProfileResponse`; `409` when one already exists |
| 12 | PUT | `/api/v1/profile/recruiter` | auth | `RecruiterProfileRequest` | `200 RecruiterProfileResponse` — **upsert** |
| 13 | POST | `/api/v1/profile/candidate/resume` | CANDIDATE | `multipart/form-data` field `file` | `200 CandidateProfileResponse`; `413` over 5 MB; `400` unsupported type |
| 14 | GET | `/api/v1/profile/candidate/resume` | CANDIDATE | — | `200` file bytes with `Content-Disposition`; `404` when none uploaded |
| 15 | DELETE | `/api/v1/profile/candidate/resume` | CANDIDATE | — | `200 CandidateProfileResponse` — removes the file **after** the commit succeeds |
| 16 | GET | `/api/v1/onboarding/status` | auth | — | `200 OnboardingStatusResponse` — per-step flags plus the education/experience entries. Recruiters get `required:false, completed:true` so no client ever redirects them into a wizard |
| 17 | PUT | `/api/v1/onboarding/education` | CANDIDATE | `EducationRequest[]` | `200 EducationResponse[]` — **replaces the whole list** (max 10) |
| 18 | PUT | `/api/v1/onboarding/experience` | CANDIDATE | `ExperienceRequest[]` | `200 ExperienceResponse[]` — **replaces the whole list** (max 20). Internships are entries with `type=INTERNSHIP` |
| 19 | POST | `/api/v1/onboarding/complete` | CANDIDATE | — | `200 OnboardingStatusResponse` |
| 20 | POST | `/api/v1/onboarding/skip` | CANDIDATE | — | `200 OnboardingStatusResponse` — idempotent; never un-completes |
| 21 | GET | `/api/v1/company` | RECRUITER/ADMIN | — | `200 CompanyResponse`; `204` when none exists yet (**not** 404 — no company is a starting state, not an error) |
| 22 | PUT | `/api/v1/company` | RECRUITER/ADMIN | `CompanyRequest` | `200 CompanyResponse` — **upsert**; `409` when another company holds the same registration number |
| 23 | POST | `/api/v1/company/certificate` | RECRUITER/ADMIN | `multipart/form-data` field `file` | `200 CompanyResponse`; `404` when the company is not set up yet |
| 24 | DELETE | `/api/v1/company/certificate` | RECRUITER/ADMIN | — | `200 CompanyResponse` |
| 25 | POST | `/api/v1/company/verify/request` | RECRUITER/ADMIN | — | `200 CompanyVerificationResponse` — queues an email with a 6-digit code. `409` on cooldown (60 s), hourly ceiling, or already verified |
| 26 | POST | `/api/v1/company/verify/confirm` | RECRUITER/ADMIN | `{code}` (6 digits) | `200 CompanyVerificationResponse` — `status=DOMAIN_VERIFIED` on success. `409` for unknown/expired/spent codes (**indistinguishable by design**) and for exhausted attempts |
| 27 | GET | `/api/v1/admin/companies/pending` | ADMIN | — | `200 CompanyResponse[]` — companies with a document and a non-verified status |
| 28 | POST | `/api/v1/admin/companies/{id}/approve` | ADMIN | — | `200 CompanyResponse` — `status=VERIFIED`, clears any earlier rejection |
| 29 | POST | `/api/v1/admin/companies/{id}/reject` | ADMIN | `{reason}` (**required**) | `200 CompanyResponse` — `status=REJECTED`; `400` without a reason |
| 30 | GET | `/api/v1/jobs` | public | `?keyword=&skill=&location=&experience=&sort=&page=&size=` | `200 Page<JobResponse>` — **PUBLISHED only** |
| 31 | GET | `/api/v1/jobs/search` | public | same filters as `/jobs` | `200 Page<JobResponse>` (**PUBLISHED only**), filtered **in the database** |
| 32 | GET | `/api/v1/jobs/recommended` | CANDIDATE | `?limit=1..50` | `200 RecommendedJobResponse[]` — best matches first, applied-to postings excluded |
| 33 | GET | `/api/v1/jobs/{id}/match` | CANDIDATE | path id | `200 MatchResult` — score, matched/missing skills, per-component scores and weights |
| 34 | POST | `/api/v1/jobs` | RECRUITER/ADMIN | `JobRequest` body; `?recruiterId=` optional | `200 JobResponse` — always starts `DRAFT` |
| 35 | GET | `/api/v1/jobs/recruiter/{recruiterId}` | RECRUITER/ADMIN | path id — **must be caller's own id** | `200 JobResponse[]` (raw array, not paged) |
| 36 | GET | `/api/v1/jobs/{id}` | public | path id | `200 JobResponse`; `404` |
| 37 | PATCH | `/api/v1/jobs/{id}/status` | RECRUITER/ADMIN, owner | `?status=DRAFT\|PUBLISHED\|PAUSED\|CLOSED` | `200 JobResponse`; `409` on an illegal transition; **`403` when moving to `PUBLISHED` and the recruiter's company is not `DOMAIN_VERIFIED` or better** (admins bypass) |
| 38 | GET | `/api/v1/dashboard/candidate` | CANDIDATE | — | `200 CandidateDashboardResponse` — counts, completion, recent applications, matches |
| 39 | GET | `/api/v1/dashboard/recruiter` | RECRUITER/ADMIN | — | `200 RecruiterDashboardResponse` — job/pipeline counts + recent rows |
| 40 | POST | `/api/v1/applications/apply/{jobId}` | CANDIDATE | legacy `?candidateEmail=` optional (must match token) | `200 ApplicationResponse`; `409` duplicate / job closed; `404` job/profile missing; `429` when throttled |
| 41 | GET | `/api/v1/applications/my` | CANDIDATE | `?page=0&size=20` (+ legacy `?candidateEmail=`) | `200 Page<ApplicationResponse>` sorted matchScore DESC |
| 42 | GET | `/api/v1/applications/my/check` | CANDIDATE | `?jobId=` | `200 {"applied":true\|false}` |
| 43 | GET | `/api/v1/applications/job/{jobId}` | RECRUITER/ADMIN, owner | `?status=&page=0&size=20` | `200 Page<ApplicationResponse>` sorted matchScore DESC |
| 44 | GET | `/api/v1/applications/recruiter` | RECRUITER/ADMIN | `?jobId=&status=&page=0&size=20` | `200 Page<ApplicationResponse>` — one query across all of the recruiter's jobs, replacing the client-side fan-out |
| 45 | PATCH | `/api/v1/applications/{id}/status` | RECRUITER/ADMIN, owner | `?status=APPLIED\|SHORTLISTED\|REJECTED\|OFFERED` | `200 ApplicationResponse`; `409` on an illegal transition |

### Who the caller is

Identity is **always derived from the JWT**, never from a client-supplied field.
`CurrentUser.email()` reads the authenticated principal; `CurrentUser.hasAnyRole(...)`
checks authorities. A legacy `candidateEmail` query parameter is still accepted for
backwards compatibility, but if present it must equal the token's email — otherwise
the request is rejected with `403`.

For `POST /jobs`, `recruiterId` is optional. When omitted it is resolved from the
caller's company profile. When supplied it must match the caller's own profile
(admins may supply another).

### Job search filters (`/jobs` and `/jobs/search`)

Both routes share one implementation (`JobSpecifications`), so they cannot drift.

| Param | Type | Applied as |
|-------|------|-----------|
| `keyword` | string | `LIKE` over title, description, required skills and company name |
| `skill` | string | `LIKE` over the posting's required skills |
| `location` | string | `LIKE` over the posting's location |
| `experience` | int | postings requiring **at most** this many years; a posting that states no requirement matches everyone |
| `sort` | `NEWEST` \| `OLDEST` \| `RELEVANT` | allow-listed enum — an unknown value is a `400`, never a field name reaching SQL |
| `page` | int ≥ 0 | 0-based |
| `size` | 1–100 | values outside the range are clamped |

`RELEVANT` orders by title match, then required-skill match, then company match,
then recency; without a `keyword` it degrades to `NEWEST`. `%`, `_` and `\` in any
filter are escaped (`LikePatterns`), so a search for `100%` matches postings
containing `100%` — not every row.

Every predicate is composed as a bound parameter in the database; only the
requested page is materialised. Nothing is filtered in Java.

## DTO shapes (exact fields)

```js
JobResponse      { id, title, description, requiredSkills, experienceRequired,
                   location, salaryRange, workMode, status, companyName, createdAt }
JobRequest       { title, description, requiredSkills, experienceRequired,
                   location, salaryRange, workMode? }      // workMode optional, no employmentType
ApplicationResponse { id, jobId, jobTitle, status, matchScore, appliedAt,
                   candidateName, candidateSkills, candidateExperienceYears,
                   candidateLocation, resumeLink }         // applicant summary (see below)
CandidateProfileResponse { id, fullName, skills, experienceYears, resumeLink,
                   location, preferredWorkMode, expectedSalaryMin, expectedSalaryMax }
RecruiterProfileResponse { id, companyName, designation }
AuthResponse     { token, refreshToken, expiresInMs, email, role }

MatchResult      { score, matchedSkills[], missingSkills[],
                   skillsScore, experienceScore, locationScore, salaryScore, workModeScore,
                   experienceMatch, locationMatch, salaryMatch, workModeMatch,
                   weights: { component: percent } }
RecommendedJobResponse { matchScore, matchedSkills[], missingSkills[], job }
CandidateDashboardResponse { applicationsByStatus{}, totalApplications, profileCompletion,
                   recentApplications[], recommendedJobs[] }
RecruiterDashboardResponse { jobsByStatus{}, totalJobs, activeJobs, totalApplications,
                   shortlistedApplications, newApplications, recentJobs[], recentApplications[] }
```

`companyName` on `JobResponse` is resolved from the owning recruiter profile, so it
follows profile edits automatically. `jobId` on `ApplicationResponse` is what lets the
UI link a row back to its posting.

The applicant-summary fields on `ApplicationResponse` are the candidate's own
name/skills/experience/location/CV link. They are only ever returned on rows the
caller is party to: `/applications/my` returns the caller's own rows, and
`/applications/job/{id}` requires ownership of that job. No endpoint widens who can
see them.

`MatchResult.score` is `null`-free 0–100; any `null` *component* means **not
evaluable** (one side never supplied the data) and its weight is re-normalised
across the components that exist — it does not mean "no match".

## Enums
```
Role             CANDIDATE | RECRUITER | ADMIN
JobStatus        DRAFT | PUBLISHED | PAUSED | CLOSED
ApplicationStatus APPLIED | SHORTLISTED | REJECTED | OFFERED
WorkMode         ON_SITE | HYBRID | REMOTE | ANY
JobSort          NEWEST | OLDEST | RELEVANT
```

Job lifecycle (illegal moves are `409` with `code=INVALID_TRANSITION`):

```
DRAFT ──publish──▶ PUBLISHED ──pause──▶ PAUSED ──close──▶ CLOSED
  ▲                   │  ▲                │                 │
  └──unpublish────────┘  └──resume────────┘                 │
  └──revise─────────────────────────────────────────────────┘
                                      reopen ──▶ PUBLISHED
```

| From | Allowed next | Everything else |
|------|--------------|-----------------|
| `DRAFT` | `PUBLISHED`, `CLOSED` (and `DRAFT` — re-submitting the current status is a no-op) | `409` |
| `PUBLISHED` | `PAUSED`, `CLOSED`, `DRAFT` | `409` |
| `PAUSED` | `PUBLISHED`, `CLOSED` | `409` |
| `CLOSED` | `PUBLISHED`, `DRAFT` | `409` |

Only `PUBLISHED` accepts applications. `PAUSED` and `DRAFT` report `404` on apply
(they are not on the public list, so confirming them would leak their existence);
`CLOSED` reports `409` (it was public earlier, so acknowledging it leaks nothing).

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
| `location` (candidate profile) | optional, ≤160 chars — feeds the location component of matching |
| `preferredWorkMode`, `workMode` (job) | optional enum; `null` means "not stated" and removes that component from the score |
| `expectedSalaryMin/Max` | optional, 0–10000 (LPA); `max ≥ min` is asserted server-side (`@AssertTrue`) |
| `sort` / `status` query params | must be valid enum constants, otherwise `400` before any query runs |

Optional profile fields are optional **on purpose**: they refine the match score, and a
candidate who leaves them blank loses those components rather than failing validation.

## Error body (RFC 7807 `ProblemDetail`)

Content type **`application/problem+json`**. Every error path — controller advice,
`@Valid`, the security filter chain, and the rate-limit filter — emits the same shape.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "You have already applied for this job",
  "instance": "/api/v1/applications/apply/7",
  "timestamp": "2026-10-04T09:31:51.719Z",
  "error": "Conflict",
  "message": "You have already applied for this job",
  "success": false,
  "code": "ALREADY_APPLIED"
}
```

`timestamp`, `error` and `message` are **RFC 7807 extensions**, not standard members.
`message` is a duplicate of `detail` and is retained deliberately so existing clients that
read `error.response.data.message` keep working — see [Changelog](#changelog).

`code` is the **stable machine-readable identifier**: branch on it, never on prose. It is
additive, so clients that ignore it are unaffected, and an unknown code must be treated
as "the generic failure for this HTTP status". Codes in use: `VALIDATION_ERROR`,
`UNAUTHORIZED`, `INVALID_CREDENTIALS`, `FORBIDDEN`, `NOT_OWNER`, `NOT_FOUND`,
`JOB_NOT_FOUND`, `PROFILE_NOT_FOUND`, `CONFLICT`, `EMAIL_ALREADY_EXISTS`,
`ALREADY_APPLIED`, `JOB_CLOSED`, `INVALID_TRANSITION`, `RATE_LIMITED`,
`METHOD_NOT_ALLOWED`, `UNSUPPORTED_MEDIA_TYPE`, `INTERNAL_ERROR`.

| Condition | Status | `code` | `detail` |
|-----------|--------|--------|----------|
| `@Valid` failure | 400 | `VALIDATION_ERROR` | `"field: reason, field: reason"` |
| Bad path/query type (e.g. `status=BOGUS`) | 400 | `VALIDATION_ERROR` | `"Invalid value 'BOGUS' for parameter 'status'"` |
| Malformed / unreadable JSON body | 400 | `VALIDATION_ERROR` | `"The request body is missing or malformed"` |
| Registration as `ADMIN` | 400 | `VALIDATION_ERROR` | `"role must be CANDIDATE or RECRUITER…"` |
| Weak/common password | 400 | `VALIDATION_ERROR` | password policy message |
| Unauthenticated (no/invalid/expired token) | 401 | `UNAUTHORIZED` | `"Authentication is required…"` / `"Your session is invalid or has expired…"` |
| Wrong credentials | 401 | `INVALID_CREDENTIALS` | `"Invalid email or password"` (never says which half) |
| Not the owner of the resource | 403 | `NOT_OWNER` | `"This job does not belong to your account"` |
| Wrong role / `AccessDeniedException` | 403 | `FORBIDDEN` | `"You do not have permission to perform this action"` |
| Duplicate email / profile | 409 | `EMAIL_ALREADY_EXISTS` / `CONFLICT` | specific message |
| Duplicate application (also the unique-constraint race) | 409 | `ALREADY_APPLIED` | `"You have already applied for this job"` |
| Applying to a `CLOSED` job | 409 | `JOB_CLOSED` | `"This job is no longer accepting applications"` |
| Illegal job or application transition | 409 | `INVALID_TRANSITION` | `"A job cannot move from CLOSED to PAUSED"` |
| Unique-key violation surfaced by the DB | 409 | `CONFLICT` | `"The record already exists or conflicts with existing data"` |
| Missing record **or unpublished job seen by a non-owner** | 404 | `NOT_FOUND` / `JOB_NOT_FOUND` | `"Job not found with id: N"` |
| Too many login/register/apply/search requests | 429 | `RATE_LIMITED` | `"Too many requests. Please wait a moment and try again."` + `Retry-After` header |
| Method not allowed / unsupported media type | 405 / 415 | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | method or content type named |
| Unknown unhandled exception | 500 | `INTERNAL_ERROR` | generic message (logged server-side) |

An illegal transition is **409, not 400**: the request was well formed, but the record's
current state makes it impossible.

### Rate limiting

One fixed one-minute window per `(bucket, client address)`, held in memory:

| Bucket | Endpoints | Default limit |
|--------|-----------|---------------|
| `auth` | `POST /auth/login`, `POST /auth/register` | 10/min |
| `apply` | `POST /applications/apply/*` | 30/min |
| `search` | `GET /jobs`, `GET /jobs/search` | 120/min |

Over the limit → `429` problem+json with `Retry-After`. Client identity is the source
address; `X-Forwarded-For` is only trusted when `RATE_LIMIT_USE_FORWARDED_FOR=true`, i.e.
when a proxy you control sets the header — otherwise a caller could spoof it and escape
their bucket.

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
| Phase 2 | Error bodies gained `success:false` and `code` (additive) | Read `code` for branching; ignore it if you keyed off `message`. |
| Phase 2 | Illegal job/application transitions are **409** `INVALID_TRANSITION` (were 400) | Any `400` handling of these messages should accept `409` too. |
| Phase 2 | `/api/v1/auth/**` narrowed to `POST /register` + `POST /login` (other auth paths require a token) | Only affects new auth endpoints. |
| Phase 2 | `PATCH /jobs/{id}/status` validates the lifecycle; `PAUSED` added | `CLOSED → PAUSED` and friends are now `409`. The UI's three statuses are unaffected. |
| Phase 2 | `GET /jobs` and `/jobs/search` gained `keyword`, `experience`, `sort`; ordering is `createdAt` DESC | New params are optional; the existing `skill`/`location`/`page`/`size` contract is unchanged. |
| Phase 2 | `ApplicationResponse` gained applicant-summary fields (additive) | Existing readers unaffected. |
| Phase 2 | `JobResponse`/`JobRequest`/profile DTOs gained `workMode` and salary-preference fields (additive) | Optional everywhere; omit them and nothing changes. |
| Phase 2 | `matchScore` is now the weighted engine's score (was skills-only intersection) | Scores change meaning: 5 components, re-normalised. |
| Phase 2 | Login/register/apply/search are rate-limited (429 + `Retry-After`) | Set `RATE_LIMIT_*` per environment; `RATE_LIMIT_ENABLED=false` for load tests. |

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
| `JWT_ACCESS_EXPIRATION_MS` | `600000` (10 min) | Access-token lifetime. Short on purpose: it cannot be revoked, so its lifetime is the blast radius of a stolen token. |
| `JWT_REFRESH_EXPIRATION_MS` | `604800000` (7 days) | Refresh-token lifetime. These *are* revocable, so this is the effective session length. |
| `REFRESH_TOKEN_RETENTION_DAYS` | `7` | How long an expired `refresh_tokens` row is kept for audit before the startup sweep deletes it. |
| `CORS_ALLOWED_ORIGINS` | **none** (validated `@NotEmpty`) | Comma-separated allow-list, bound to typed `CorsProperties` |
| `SPRING_PROFILES_ACTIVE` | `local` | Selects the dev credential file |
| `API_DOCS_ENABLED` | `true` | Set `false` in production to remove Swagger/OpenAPI from the deployment |
| `RATE_LIMIT_ENABLED` | `true` | Master switch; `false` only for deliberate load tests |
| `RATE_LIMIT_AUTH_PER_MINUTE` | `10` | Login + register attempts per client |
| `RATE_LIMIT_APPLY_PER_MINUTE` | `30` | Application submissions per client |
| `RATE_LIMIT_SEARCH_PER_MINUTE` | `120` | Job listing/search requests per client |
| `RATE_LIMIT_USE_FORWARDED_FOR` | `false` | Trust `X-Forwarded-For` **only** behind a proxy that overwrites it |
| `FLYWAY_ENABLED` | `true` | Set `false` to skip migrations at startup (e.g. read-only replica) |
| `FLYWAY_BASELINE_ON_MIGRATE` | `true` | Adopt a database that has the tables but no `flyway_schema_history` instead of failing. Leave `false` on an empty database |
| `DB_DDL_AUTO` | `validate` | Hibernate schema check against the migrations. Fails startup on drift; never use `update`/`create-drop` once data exists |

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

## Phase 2 — production readiness

Applied on top of the phases above. P0 items first (each one is a real defect or a
missing safety net, not a nicety), then the P1 product surfaces.

24. **Rate limiting (P0).** Login, registration, application submission and job search
    now have per-client fixed-window limits and answer `429` with `Retry-After`.
    Previously there was no throttle of any kind and no `429` handler at all —
    credential stuffing ran at line speed. Proven by `RateLimitWebTest` (the 4th
    attempt is a 429 with `code=RATE_LIMITED`, other endpoints stay reachable, a
    second client address has its own bucket) and `FixedWindowRateLimiterTest`.

25. **Machine-readable error codes (P0).** Every error body now carries `code` and
    `success:false`. Callers branch on `ALREADY_APPLIED` instead of parsing English.

26. **Job lifecycle state machine (P0).** `PATCH /jobs/{id}/status` wrote whatever
    value arrived: a `CLOSED` posting could be resurrected, a `DRAFT` jumped straight
    to `CLOSED`. Transitions are declared once in `JobStatus` and enforced
    (`409 INVALID_TRANSITION`); `PAUSED` was added as the missing "temporarily
    offline" state. Proven by `JobStatusTest`.

27. **Duplicate application under concurrency (P0).** The pre-check produced the
    friendly `409`, but two simultaneous applies both passed it and the loser saw a
    generic constraint error. The unique `(job_id, candidate_id)` violation is now
    caught and reported as `409 ALREADY_APPLIED` — so the database stays authoritative
    and the message stays honest.

28. **`/api/v1/auth/**` was `permitAll()` (P0).** Every *future* auth endpoint would
    have been public by default. Narrowed to `POST /register` and `POST /login`.

29. **`GET /health` (P0).** Returns `{"status","database"}` only — two booleans, no
    driver versions, table names or URLs. `503` when the database does not answer.
    Excluded from request logging so a probe every few seconds cannot drown the log.

30. **`GET /api/v1/auth/me` (P0).** Lets a client re-hydrate its session from the
    server instead of trusting whatever role is in `localStorage`.

31. **JWT hardening (P0).** Lifetime comes from configuration — first
    `jwt.expiration-ms`, then split in Phase 3 into `jwt.access-expiration-ms`
    (10 min) and `jwt.refresh-expiration-ms` (7 days) by the refresh-token work;
    the key is derived once and
    **validated at startup** - a secret under 32 bytes fails the boot rather than
    minting brute-forceable HS256 tokens; the deprecated jjwt 0.9-era string-key API
    was replaced with `parserBuilder()` + `SecretKey`. Roles are still read from the
    database per request, so disabling an account takes effect immediately.

32. **Indexes (P0).** `(status, created_at)`, `location`, `recruiter_id` on `jobs`;
    `candidate_id`, `(job_id, status)`, `applied_at` on `applications` — the exact
    columns behind the listing, search, dashboard and "my applications" queries.

33. **N+1 queries (P0).** Job listings resolved `recruiter.companyName` with one
    query per row, and application lists did the same for `job`/`candidate`. Now
    `@EntityGraph` on the derived queries and `@BatchSize(50)` on the associations, so
    a page costs one query plus at most one batched follow-up.

34. **Structured request logging (P0).** One line per request: `method`, `path`,
    `status`, `durationMs`, `requestId` (also returned as `X-Request-Id`). Bodies and
    headers are never logged — the `Authorization` header holds a bearer token and a
    login body holds a password. A client-supplied request id is accepted only when it
    looks like an id, so it cannot be used for log forging.

35. **Job search (P1).** `keyword`, `experience` and an allow-listed `sort`
    (`NEWEST|OLDEST|RELEVANT`) were added, and filtering moved into the database as a
    `Specification` with bound parameters — the old implementation loaded rows and
    filtered them in Java, which does not survive a real catalogue. `LikePatterns`
    centralises wildcard escaping for every filter.

36. **Matching engine (P1).** `MatchingService` scores skills 50 / experience 20 /
    location 10 / salary 10 / work mode 10 and explains the number: matched and
    missing skills, a per-component score, and the weight each contributed. A
    component one side never supplied returns `null` and is **excluded**, re-normalising
    the remaining weights — an empty optional field must not drag the score down. The
    score is computed at apply time (replacing the skills-only intersection) and on
    demand at `GET /jobs/{id}/match`. `SalaryRange` parses the free-text salary column
    so no schema change was needed to score it. Proven by `MatchingServiceTest` and
    `SalaryRangeTest` — including a scaling bug the tests caught (the weighted mean was
    multiplied by 100 although components are already 0–100, which would have clamped
    every non-trivial match to 100).

37. **Recommendations (P1).** `GET /jobs/recommended` scores the 200 most recent
    published postings, drops anything the candidate already applied to, and returns the
    top N with their evidence. The pool is a deliberate bound: scoring is a few string
    comparisons per job, so this stays in microseconds while making the endpoint's cost
    explicit and the replacement point obvious (a precomputed table can slot in behind
    the same DTO later).

38. **Dashboard aggregates (P1).** `GET /dashboard/candidate` and `/dashboard/recruiter`
    answer one screen with grouped queries instead of N round-trips — the recruiter page
    previously fired one request per job. Both are scoped to `CurrentUser`, so there is
    no parameter to change in order to see someone else's numbers. Profile completion is
    computed server-side for the same reason: a client that hardcodes the checklist
    drifts the moment a field is added.

39. **Applicant summary (P1).** `ApplicationResponse` now carries the applicant's name,
    skills, experience, location and CV link — without it a recruiter could see that
    *someone* applied but not *who*, making shortlisting impossible. Returned only on
    rows the caller is party to (own applications, or applications to an owned job).

40. **DTO/validation additions (P1).** `workMode` on jobs; `location`,
    `preferredWorkMode`, `expectedSalaryMin/Max` on candidate profiles — all optional,
    all additive, so the completed frontend's payloads are unaffected. The salary band
    is validated server-side (`max ≥ min`).

41. **Schema drift guard (P0 — found by end-to-end testing, not by unit tests), later
    replaced by migrations in Phase 3.**
    Hibernate creates enums as a native MySQL `ENUM(...)`, and `ddl-auto=update` does not
    reliably keep an existing column in step with a Java enum that has grown. When
    `JobStatus` gained `PAUSED`, the live column still declared
    `ENUM('DRAFT','PUBLISHED','CLOSED')`, so `PATCH /jobs/{id}/status?status=PAUSED`
    failed with *Data truncated for column 'status'* → **500**. No unit test could see
    that (none of them open MySQL); only the live run did.

    Phase 2's fix was `EnumColumnGuard`, which widened the five enum-typed columns at
    startup. **Phase 3 replaced it with versioned migrations and deleted it**, because a
    runtime guard still left Hibernate free to retype the columns on the next `update`.
    The current arrangement is stronger and has no moving parts: `V1__baseline_schema.sql`
    declares all five columns `VARCHAR(64)`, and each entity pins the same with
    `@JdbcTypeCode(SqlTypes.VARCHAR)` so Hibernate validates them as strings instead of
    demanding a native `ENUM`. Both sides are required — drop either and `validate` fails
    at startup, which is now a loud failure rather than a silent 500 at write time.

42. **Tests.** The suite is **143 tests across 18 test classes** (12 files; `MatchingServiceTest`
    uses `@Nested` classes, which Surefire reports individually), all green, and
    none of them needs MySQL except the full-context smoke test. New coverage: the matching
    engine, the job lifecycle, the rate limiter (window arithmetic and the web-layer
    429), salary parsing, LIKE escaping, the search specification, the error envelope
    (including the 401/403 written outside the advice) and the schema guard.
    **Phase 3 removed `EnumColumnGuardTest` (5 tests) along with the guard it covered**,
    which is why the total is 143 and not the 148 reported for Phase 2; the schema
    contract is now enforced by Flyway plus `ddl-auto=validate`.

### What was deliberately not built

Each of these is deferred with a reason rather than half-implemented:

- **Password reset** — needs a mail transport and a token store; without real email
  delivery it would be a button that silently does nothing. Registration/login are
  rate-limited instead.
- **Notifications, saved jobs, saved searches** — the completed frontend has no UI for
  them, so endpoints would be dead surface area. The dashboard/aggregate design is the
  place a notification feed would attach.
- **Resume file upload** — the UI stores a hosted URL and validates it server-side;
  accepting multipart files means virus scanning, size limits and object storage.
- **Refresh tokens / rotating sessions** — ~~deferred~~ **built in Phase 3**: access
  token is now 10 minutes, refresh tokens rotate and are revocable server-side
  (`V2__refresh_tokens.sql`). What is still *not* built is the `httpOnly` cookie
  delivery — see remaining gap 8.
- **Flyway/Liquibase** — ~~deliberately deferred~~ **adopted in Phase 3**; see remaining
  gap 7 for what it does and does not yet cover.
- **Audit log, caching, WebSockets** — P2 in the brief, and P0/P1 came first.

---

## Remaining gaps

These are documented rather than faked — the frontend renders a clearly-labelled
explanation instead of inventing data.

1. ~~**No candidate identity in `ApplicationResponse`.**~~ — **fixed in Phase 2.**
   Name, skills, experience, location and CV link are returned, but only on rows the
   caller is party to.
2. **No `employmentType` field** anywhere in `JobRequest`/`JobResponse` — not rendered.
3. ~~**No aggregate stats endpoint.**~~ — **fixed in Phase 2** (`/api/v1/dashboard/*`),
   and the frontend now reads it: both dashboards call the aggregate rather than summing
   client-side.
4. ~~**`GET /jobs/{id}` still returns a `DRAFT` job to anonymous callers.**~~ — **fixed in
   Phase 1.** Now 404 for everyone but the owning recruiter and admins.
5. ~~**No pagination on `GET /applications/my` or `/applications/job/{id}`.**~~ — **fixed.**
   `/applications/my`, `/applications/job/{id}` and `/applications/recruiter` all take
   `?page=&size=&status=` and return a `Page` envelope. `/applications/my/check?jobId=`
   answers "have I applied?" in one call, replacing a client-side scan of the whole list.
6. ~~**No refresh tokens.** Tokens last `JWT_EXPIRATION_MS`; expiry ends the session.~~
   **Built in Phase 3.** Access tokens now live `JWT_ACCESS_EXPIRATION_MS` (10 min) and
   the long-lived half is a revocable refresh token stored server-side **as a SHA-256
   hash** (`refresh_tokens`, `V2__refresh_tokens.sql`). `/auth/refresh` rotates: the
   presented token is consumed, so a stolen one works at most once, and presenting an
   already-used token revokes every session for that account rather than issuing another.
   `/auth/logout` revokes them all; a password change should do the same (the service
   method exists, no password-change endpoint does). Remaining honest caveats:
   - **Rotation is single-use but the access token is not revocable.** Its 10-minute
     window is the bound; nothing shortens a live access token early.
   - **No proactive refresh.** The client refreshes *reactively* on the first `401`, so
     a request in flight at the 10-minute mark retries once and succeeds — invisible to
     the user, but it costs one extra round-trip at each boundary.
   - **Expired rows are swept only at startup**, not on a schedule.
7. ~~**`ddl-auto=update`** in the default profile - no Flyway/Liquibase migration history.~~
   **Adopted in Phase 3.** Flyway now owns the schema (`V1__baseline_schema.sql`), and
   `spring.jpa.hibernate.ddl-auto` defaults to **`validate`** in every profile, so a schema
   mismatch fails startup instead of silently mutating live tables. `spring.flyway.baseline-on-migrate=true`
   means an existing database that predates Flyway is adopted at version 1 without dropping data.
   Two things remain genuinely open:
   - **The baseline is not yet authoritative.** `V1` was written to match the live database,
     so a pre-Flyway database is adopted rather than reconciled against it. Until a
     `db/diff` run confirms they agree, treat the migration files and the deployed schema
     as two things that happen to match, not one source of truth.
   - **No migration tooling is wired into the build.** Migrations run automatically at
     application startup, which is convenient for one instance and wrong for several — two
     instances racing to migrate is a known failure mode. Production should run
     `mvn -pl backend flyway:migrate` as a separate deploy step before the app starts.
8. **Both tokens in `localStorage`**, not an `httpOnly` cookie. This is now the *main*
   remaining exposure rather than a minor one: the refresh token outlives the access
   token by days, and any script running on the origin can read it. Rotation limits the
   damage (a stolen refresh token is consumed once, and the legitimate client's next
   refresh then looks like a replay and tears the session down), but it does not remove
   it — the correct fix is delivering the refresh token in an `httpOnly` + `SameSite`
   cookie, which requires the API and frontend to share an origin and changes the CSRF
   posture. Deliberately not half-done here.
9. ~~**The new product endpoints are unused by the completed frontend.**~~ — **now wired:**
   `/jobs/recommended` (candidate dashboard), `/jobs/{id}/match` (job details), and
   `/dashboard/*` (both dashboards) are all called by the SPA.
10. **Rate limiting is per instance and in memory.** Correct for the current single-node
    deployment; a multi-instance deployment needs a shared store (Redis) before the limits
    mean what the configuration says they mean.
11. **Recommendations score a bounded recent window**, not the whole catalogue — see
    gap/decision note on `RECOMMENDATION_POOL` in Phase 2 item 37.

### New surfaces, and what is still owed on them

12. **Company verification has no admin UI.** The review API (`/admin/companies/pending`,
    `/approve`, `/reject`) is complete and tested, but a reviewer currently needs an API
    client. The queue is only reachable by an administrator provisioned from
    `ADMIN_EMAIL`/`ADMIN_PASSWORD`.
13. **`VERIFIED` is unreachable without that administrator.** The automated rung is
    `DOMAIN_VERIFIED`, proved by an emailed code; the certificate rung is human-only. A
    deployment with no configured administrator therefore has no way past
    `DOMAIN_VERIFIED` — deliberately, since skipping the human is the failure mode the
    ladder exists to prevent.
14. **No account email verification or password reset.** The transactional outbox makes
    both cheap to add (the company verification flow is the template), but neither exists
    yet, so an account is only as trustworthy as the address it registered with.
15. **Education and experience are replace-all, not per-item.** `PUT /onboarding/education`
    and `/experience` submit the whole list and the server computes the difference. For one
    person's own history entered once, that is the right trade; two tabs editing the same
    profile simultaneously can clobber each other, which is accepted rather than versioned.
16. **Verification codes are single-use and last 15 minutes, with 5 attempts.** The code is
    stored only as a SHA-256 hash, and an expired code is refused with the same message as
    a wrong one so the endpoint confirms nothing about codes the caller does not own.
