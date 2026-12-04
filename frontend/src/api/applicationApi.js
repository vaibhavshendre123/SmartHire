import { api } from './axios'

/**
 * Application endpoints, mapped 1:1 from ApplicationController.
 *
 * ApplicationResponse = { id, jobId, jobTitle, status, matchScore, appliedAt }
 *
 * Identity is taken from the JWT on the server — no `candidateEmail` query
 * parameter is sent. (The legacy parameter is still accepted by the API, but it
 * must match the token, so there is no reason to include it.)
 */

/**
 * POST /api/v1/applications/apply/{jobId}   (CANDIDATE only)
 * 200 -> ApplicationResponse
 * 409 -> "You have already applied for this job"
 * 404 -> job or candidate profile missing
 * 403 -> recruiter token, or a mismatched legacy candidateEmail
 */
export function applyToJob(jobId) {
  return api.post(`/api/v1/applications/apply/${jobId}`).then((r) => r.data)
}

/**
 * GET /api/v1/applications/my -> Spring `Page<ApplicationResponse>`
 *
 * Returns `{ content, totalElements, totalPages, number, size, ... }` rather
 * than a bare array. Callers must read `.content`.
 */
export function getMyApplications({ page = 0, size = 20 } = {}) {
  return api
    .get('/api/v1/applications/my', { params: { page, size } })
    .then((r) => r.data)
}

/**
 * GET /api/v1/applications/my/check?jobId= -> { applied: boolean }
 *
 * One indexed lookup, for "have I already applied?". Prefer this over paging
 * through your own applications to answer the same question: the paged
 * version can only see one page at a time, so it silently gets the answer
 * wrong once you have more applications than fit on it.
 */
export function hasApplied(jobId) {
  return api.get('/api/v1/applications/my/check', { params: { jobId } }).then((r) => r.data)
}

/**
 * GET /api/v1/applications/job/{jobId} -> `Page<ApplicationResponse>`
 * (recruiter/admin, own jobs only)
 *
 * `status` is optional and applied in the database, so a filtered view is
 * paginated across the whole matching set instead of one page of the raw list.
 */
export function getApplicationsForJob(jobId, { page = 0, size = 20, status } = {}) {
  return api
    .get(`/api/v1/applications/job/${jobId}`, {
      params: { page, size, ...(status ? { status } : {}) },
    })
    .then((r) => r.data)
}

/**
 * GET /api/v1/applications/recruiter -> `Page<ApplicationResponse>`
 *
 * Every application to every job the caller owns, in one paginated list. This
 * is what the recruiter pipeline screen uses: it replaces a per-job fan-out
 * that was O(jobs) requests and could not be paginated, because its only
 * possible order was "all of job 1, then all of job 2".
 *
 * Both filters are optional and server-side.
 */
export function getMyRecruiterApplications({ page = 0, size = 20, status, jobId } = {}) {
  return api
    .get('/api/v1/applications/recruiter', {
      params: { page, size, ...(status ? { status } : {}), ...(jobId ? { jobId } : {}) },
    })
    .then((r) => r.data)
}

/** PATCH /api/v1/applications/{id}/status?status=APPLIED|SHORTLISTED|REJECTED|OFFERED */
export function updateApplicationStatus(id, status) {
  return api
    .patch(`/api/v1/applications/${id}/status`, null, { params: { status } })
    .then((r) => r.data)
}
