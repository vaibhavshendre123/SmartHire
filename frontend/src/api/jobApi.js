import { api } from './axios'

/**
 * Job endpoints — mapped 1:1 from JobController.
 * JobResponse = { id, title, description, requiredSkills, experienceRequired,
 *                 location, salaryRange, status, companyName, createdAt }
 */

/**
 * GET /api/v1/jobs — PUBLISHED postings only, filtered and sorted in the
 * database. All filters are optional.
 *
 *   keyword     title / description / skills text match
 *   skill       a single required skill
 *   location    city text match
 *   experience  the candidate's years of experience: returns roles that ask
 *               for this many years or fewer
 *   sort        NEWEST (default) | OLDEST | RELEVANT
 */
export function searchJobs({
  keyword = '',
  skill = '',
  location = '',
  experience = '',
  sort = 'NEWEST',
  page = 0,
  size = 10,
} = {}) {
  const params = { sort, page, size }
  if (keyword) params.keyword = keyword
  if (skill) params.skill = skill
  if (location) params.location = location
  if (experience !== '' && experience != null) params.experience = experience
  return api.get('/api/v1/jobs', { params }).then((r) => r.data)
}

/** Latest published jobs (no filters). */
export function getJobs(options = {}) {
  return searchJobs(options)
}

/**
 * GET /api/v1/jobs/{id}/match (CANDIDATE) -> MatchResult
 * { score, matchedSkills[], missingSkills[], skillsScore, experienceScore,
 *   locationScore, salaryScore, workModeScore, ... }
 * Resolves to null when the caller has no profile yet (404) so the UI can
 * simply hide the panel.
 */
export async function getJobMatch(id) {
  try {
    const res = await api.get(`/api/v1/jobs/${id}/match`)
    return res.data
  } catch (err) {
    if (err.response?.status === 404 || err.response?.status === 403) return null
    throw err
  }
}

/**
 * GET /api/v1/jobs/recommended?limit= (CANDIDATE)
 * -> [{ matchScore, matchedSkills[], missingSkills[], job }]
 */
export function getRecommendedJobs(limit = 6) {
  return api
    .get('/api/v1/jobs/recommended', { params: { limit } })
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
