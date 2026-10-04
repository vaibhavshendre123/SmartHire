import { api } from './axios'

/**
 * Job endpoints — mapped 1:1 from JobController.
 * JobResponse = { id, title, description, requiredSkills, experienceRequired,
 *                 location, salaryRange, status, companyName, createdAt }
 */

/**
 * GET /api/v1/jobs?page=&size= -> Spring Page<JobResponse>
 * The backend now returns PUBLISHED postings only.
 */
export function getJobs({ page = 0, size = 10 } = {}) {
  return api.get('/api/v1/jobs', { params: { page, size } }).then((r) => r.data)
}

/** GET /api/v1/jobs/search?skill=&location=&page=&size= (PUBLISHED only) */
export function searchJobs({ skill = '', location = '', page = 0, size = 10 } = {}) {
  return api
    .get('/api/v1/jobs/search', { params: { skill, location, page, size } })
    .then((r) => r.data)
}

/** GET /api/v1/jobs/{id} -> JobResponse | 404 */
export function getJob(id) {
  return api.get(`/api/v1/jobs/${id}`).then((r) => r.data)
}

/** GET /api/v1/jobs/recruiter/{recruiterId} -> JobResponse[] (raw array) */
export function getJobsByRecruiter(recruiterId) {
  return api.get(`/api/v1/jobs/recruiter/${recruiterId}`).then((r) => r.data)
}

/**
 * POST /api/v1/jobs  (RECRUITER/ADMIN)
 *
 * The backend resolves the owning recruiter from the JWT, so no recruiterId
 * needs to be sent. One is accepted only for ADMIN callers posting on behalf
 * of another recruiter.
 */
export function createJob(data, recruiterId) {
  return api
    .post('/api/v1/jobs', data, { params: recruiterId ? { recruiterId } : {} })
    .then((r) => r.data)
}

/** PATCH /api/v1/jobs/{id}/status?status=DRAFT|PUBLISHED|CLOSED */
export function updateJobStatus(id, status) {
  return api
    .patch(`/api/v1/jobs/${id}/status`, null, { params: { status } })
    .then((r) => r.data)
}
