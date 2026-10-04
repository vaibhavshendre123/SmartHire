# Contributing to SmartHire

## Ground rules

1. **Never commit secrets.** No credentials, JWT signing keys, `.env` files with real
   values, or private keys. If you leak one, rotate it immediately and assume it is burned.
   Committed configuration must have no working defaults outside `application-local.*`
   (which is gitignored).
2. **Do not break the API casually.** All routes live under `/api/v1`. Any breaking
   response change requires a changelog entry in [`docs/API-CONTRACT.md`](docs/API-CONTRACT.md).
3. **Prefer boring libraries.** Every new dependency needs a one-line justification in the
   pull request description.
4. **Small, reviewable commits.** One logical change per commit; a PR should be reviewable
   in one sitting.
5. **Tests with every change.** A bug fix ships with a test that fails without the fix.

## Commits

This repository uses [Conventional Commits](https://www.conventionalcommits.org/):

```
<type>(<scope>): <short imperative summary>

type    feat | fix | docs | style | refactor | perf | test | build | ci | chore
scope   backend | frontend | docs | ci | deps   (optional)
```

Examples:

```
fix(backend): reject ADMIN role at self-registration
feat(frontend): add saved-jobs list
docs: add ADR for JWT refresh strategy
chore(ci): run Testcontainers integration tests on PRs
```

A `BREAKING CHANGE:` footer marks an intentional breaking change.

## Repository layout

| Path | Contents |
|---|---|
| `backend/` | Maven project; run tests with `.\mvnw.cmd clean verify` |
| `frontend/` | Vite SPA; `npm run lint`, `npm run build` |
| `docs/` | API contract, ADRs, diagrams |
| `docker/` | Dockerfiles and compose assets |
| `.github/workflows/` | CI pipelines |

## Making a change

1. Branch from `main`: `git switch -c fix/short-description`
2. Make the change with tests
3. Verify locally (see the **Tests** section of [`README.md`](README.md))
4. Open a PR using the template checklist

## Configuration

Create your local config once (both are gitignored):

```powershell
Copy-Item backend\src\main\resources\application-local.properties.example `
          backend\src\main\resources\application-local.properties
Copy-Item frontend\.env.example frontend\.env
```

## Code style

- **Java:** 4-space indent, final fields, constructor injection, formatter runs in CI
- **JS/JSX:** 2-space indent, ES modules, oxlint must report 0 errors
- **Markdown:** wrap prose at a sensible width; `.editorconfig` is authoritative
