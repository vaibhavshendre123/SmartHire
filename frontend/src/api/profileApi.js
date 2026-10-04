import { api } from './axios'

/**
 * Profile endpoints — mapped 1:1 from ProfileController.
 *
 * GET    /profile/candidate  -> 200 profile | 404 when none exists yet
 * POST   /profile/candidate  -> 200 (409 when one already exists)
 * PUT    /profile/candidate  -> 200 (upsert: create when absent, update otherwise)
 * ...and the same trio for /profile/recruiter.
 */

/** @returns {Promise<object|null>} null when the server has no profile yet */
export async function getCandidateProfile() {
  try {
    const res = await api.get('/api/v1/profile/candidate')
    return res.data
  } catch (err) {
    if (err.response?.status === 404) return null
    throw err
  }
}

export function createCandidateProfile(data) {
  return api.post('/api/v1/profile/candidate', data).then((r) => r.data)
}

export function updateCandidateProfile(data) {
  return api.put('/api/v1/profile/candidate', data).then((r) => r.data)
}

/** @returns {Promise<object|null>} null when the server has no profile yet */
export async function getRecruiterProfile() {
  try {
    const res = await api.get('/api/v1/profile/recruiter')
    return res.data
  } catch (err) {
    if (err.response?.status === 404) return null
    throw err
  }
}

export function createRecruiterProfile(data) {
  return api.post('/api/v1/profile/recruiter', data).then((r) => r.data)
}

export function updateRecruiterProfile(data) {
  return api.put('/api/v1/profile/recruiter', data).then((r) => r.data)
}
