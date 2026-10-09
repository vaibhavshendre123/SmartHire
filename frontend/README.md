# SmartHire — Frontend

A professional job portal frontend built with **React + Vite**, connected to the
SmartHire Spring Boot backend in [`../backend`](../backend).

> The backend has since been **hardened** (bug fixes and authorization/validation
> work) — see [`../docs/API-CONTRACT.md`](../docs/API-CONTRACT.md) for the
> contract and the list of changes.

---

## 1. Prerequisites

| Requirement | Notes |
|---|---|
| Node.js 18+ | Installed: v26.10.0 |
| JDK 17 | `JAVA_HOME = C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot` |
| MySQL running | `MySQL80` service on port `3306` |
| Spring Boot app | Running on `http://localhost:8080` |

The frontend will **not** work without the backend — it has no mock data by design.

---

## 2. How to run

```powershell
# 1. Configure local secrets (once) - both files are gitignored templates
Copy-Item backend\src\main\resources\application-local.properties.example `
          backend\src\main\resources\application-local.properties
Copy-Item frontend\.env.example frontend\.env

# 2. Backend (from the repository root) - API on :8080
cd backend
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot"
.\mvnw.cmd spring-boot:run

# 3. Frontend - SPA on :5173
cd frontend
npm install
npm run dev
```

Then open **http://localhost:5173**. API docs: **http://localhost:8080/swagger-ui.html**

> **Note:** on this machine PowerShell blocks `npm.ps1` (execution policy), so use
> `cmd /c "npm run dev"` if `npm` fails with a script-loading error.

### Other commands

```powershell
npm run build      # production build → dist/ (route-level code splitting)
npm run preview    # serve the production build
npm run lint       # oxlint (0 errors)
npm run smoke      # headless-browser UI smoke test (dev + backend running)
```

### Verify the integration

With both servers running:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\integration-test.ps1
```

**103 assertions** covering every API the frontend calls — auth and validation,
profile create/read/update, job CRUD and search, applications, plus the
authorization rules (IDOR), error-envelope shape, SQL-leak suppression and CORS.

There is also `../backend/scripts/smoke-test.ps1` (17 checks) for the backend on its own.

### Verify the UI in a real browser

```powershell
npm run smoke
```

`scripts/smoke.mjs` drives Edge against the running app: it walks every route,
signs in through the form as a freshly registered candidate and recruiter,
exercises the profile menu (open / Escape / click-outside), the post-job wizard,
apply → shortlist, session expiry and the 404 page — and fails on uncaught page
errors, console errors or horizontal overflow at 320 / 768 / 1920 px. Screenshots
are written to the system temp folder.

---

## 3. Configuration

`frontend/.env`:

```
VITE_API_BASE_URL=http://localhost:8080
```

The base URL is read in exactly one place (`src/api/axios.js`) and is never
hardcoded elsewhere.

---

## 4. Project structure

```
src/
├── api/                     # Central API layer — no Axios calls in components
│   ├── axios.js             #   instance, auth header, 401/403/404/409/500 handling
│   ├── authApi.js           #   register, login
│   ├── jobApi.js            #   list, search, get, create, status, by-recruiter
│   ├── profileApi.js        #   get/create/update for both profile types
│   └── applicationApi.js    #   apply, my applications, by job, status
│
├── context/
│   └── AuthContext.jsx      # JWT + user role + recruiterId (Context, no Redux)
│
├── hooks/
│   ├── useCandidateProfile.js   # loads GET /profile/candidate (null when absent)
│   └── useRecruiterProfile.js   # loads GET /profile/recruiter (source of recruiterId)
│
├── components/
│   ├── Layout.jsx           # app shell, route → document title, skip link, Suspense
│   ├── ErrorBoundary.jsx    # top-level render-crash recovery
│   ├── RouteFallback.jsx    # skeleton shown while a route chunk downloads
│   ├── Navbar.jsx           # role-aware + responsive hamburger menu
│   ├── Footer.jsx
│   ├── JobCard.jsx
│   ├── ProtectedRoute.jsx   # real route guarding (not just hidden links)
│   └── ui/                  # reusable primitives
│       Button, Input, Select, Textarea, Modal, Card, PageHeader, StatCard,
│       StatusBadge (+ JobStatusBadge alias), LoadingSkeleton, EmptyState,
│       ErrorMessage
│
├── pages/
│   ├── Landing.jsx          # hero + product mock, trust bar, skill browse,
│   │                        # why, steps toggle, latest jobs, recruiter band, CTA
│   ├── Login.jsx
│   ├── Register.jsx         # candidate / recruiter role picker
│   ├── FindJobs.jsx         # search + filters + pagination + all states
│   ├── JobDetails.jsx       # apply flow, already-applied state, 404 handling
│   ├── NotFound.jsx         # 404 → Back to Home
│   ├── candidate/           # Dashboard, MyApplications, Profile
│   └── recruiter/           # Dashboard, MyJobs, PostJob, Applications, Profile
│
├── utils/format.js          # dates, relative "posted" labels, skill splitting
├── index.css                # Tailwind v4 theme tokens (design system)
├── App.jsx                  # lazy-loaded routes
└── main.jsx                 # ErrorBoundary → Router → AuthProvider → App
```

---

## 5. Routing

**Public:** `/` · `/login` · `/register` · `/jobs` · `/jobs/:id`

**Candidate** (`ProtectedRoute allow={['CANDIDATE']}`):
`/candidate/dashboard` · `/candidate/applications` · `/candidate/profile`

**Recruiter** (`ProtectedRoute allow={['RECRUITER','ADMIN']}`):
`/recruiter/dashboard` · `/recruiter/jobs` · `/recruiter/jobs/new` ·
`/recruiter/applications` · `/recruiter/profile`

Guard behaviour: no token → `/login` (returning to the original path); wrong role
→ that role's own dashboard. A 401 anywhere clears the session and redirects.

Role separation is enforced **twice**: in the router (the candidate never sees
recruiter routes) and by the backend (`@PreAuthorize` + ownership checks), so
hiding a link is not the security boundary.

---

## 6. Design system

Restrained and professional — one accent colour on a neutral slate base.

- **Accent:** indigo `brand-600 #4f46e5`, used only for primary actions and links
- **Surfaces:** white cards on `slate-50` canvas, `slate-200` borders
- **Status colours:** mapped 1:1 to the backend enums in `index.css`
- **Gradients:** a limited accent only — landing hero, dark recruiter band,
  closing CTA and the thin strips that top feature cards
- **Auth pages** (`/login`, `/register`) sit on a tinted canvas via
  `.auth-canvas`, applied by `Layout` for those two routes only
- No glassmorphism, no oversized type; eyebrow labels (`BROWSE`, `HOW IT WORKS`)
  carry the hierarchy between sections

Fully responsive: desktop → laptop → tablet → mobile, with an intentionally
designed mobile menu and card layouts (tables convert to cards on small screens).

Accessibility: labelled inputs, `aria-describedby` error linking, visible focus
rings, `aria-expanded` menu toggle, skip-to-content link, focus-trapping modal
with `Esc` and focus restoration, `prefers-reduced-motion` honoured.

---

## 7. Performance

- **Route-level code splitting** — every page is a `React.lazy` chunk; the entry
  bundle is the shell (React + router + auth) at ~334 KB (108 KB gzip) and each
  page arrives only when visited (2–10 KB).
- **`Suspense` sits inside `Layout`**, so the navbar and footer stay mounted while
  a chunk downloads and only the content area shows the skeleton.
- **`ErrorBoundary` sits above the router**, so a render crash produces a
  recovery screen instead of a blank page.

---

## 8. Backend API contract

Full inspected contract: **[`../docs/API-CONTRACT.md`](../docs/API-CONTRACT.md)**

18 endpoints, all DTO shapes, enums, validation rules and error statuses,
documented from the actual controller and DTO source files.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/register`, `POST /auth/login` |
| Profile | `GET/POST/PUT /profile/candidate`, `GET/POST/PUT /profile/recruiter` |
| Jobs | `GET /jobs`, `POST /jobs`, `GET /jobs/{id}`, `GET /jobs/search`, `GET /jobs/recruiter/{id}`, `PATCH /jobs/{id}/status` |
| Applications | `POST /applications/apply/{jobId}`, `GET /applications/my`, `GET /applications/job/{jobId}`, `PATCH /applications/{id}/status` |

---

## 9. Known backend gaps (handled honestly, not faked)

| # | Gap | Frontend handling |
|---|---|---|
| 1 | **No candidate identity** in `ApplicationResponse` | Recruiter Applications shows job, status, match score and date only, with a note |
| 2 | **No aggregate stats endpoint** | Recruiter stats summed client-side from real per-job application lists |
| 3 | **No `employmentType` field** | Not rendered |
| 4 | **No pagination** on application lists | Full list fetched; the UI filters client-side |
| 5 | **Drafts still reachable by direct id** | Listing and search are filtered server-side; by-id access was left unchanged to avoid breaking consumers |

Everything else that was previously listed as a gap (broken profile update, no
`GET /profile/*`, missing `companyName`/`jobId`, `GET /jobs` exposing drafts,
missing validation, leaked SQL errors, hardcoded secrets, wildcard CORS) has been
fixed on the backend — details in
[`../docs/API-CONTRACT.md`](../docs/API-CONTRACT.md#security-fixes-applied).
