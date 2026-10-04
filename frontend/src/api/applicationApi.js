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

/** GET /api/v1/applications/my -> ApplicationResponse[] */
export function getMyApplications() {
  return api.get('/api/v1/applications/my').then((r) => r.data)
}

/** GET /api/v1/applications/job/{jobId} -> ApplicationResponse[] (recruiter/admin) */
export function getApplicationsForJob(jobId) {
  return api.get(`/api/v1/applications/job/${jobId}`).then((r) => r.data)
}

/** PATCH /api/v1/applications/{id}/status?status=APPLIED|SHORTLISTED|REJECTED|OFFERED */
export function updateApplicationStatus(id, status) {
  return api
    .patch(`/api/v1/applications/${id}/status`, null, { params: { status } })
    .then((r) => r.data)
}
