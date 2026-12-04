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

/* ------------------------------- Resume file ------------------------------ */

/**
 * Uploads a resume file.
 *
 * <p>Multipart, so this cannot go through the shared JSON interceptor path —
 * the body must be left as-is for the browser to encode. The size and type
 * rules live on the server; this only mirrors them for instant feedback.</p>
 */
export function uploadResume(file) {
  const body = new FormData()
  body.append('file', file)
  return api
    .post('/api/v1/profile/candidate/resume', body, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    .then((r) => r.data)
}

export function deleteResume() {
  return api.delete('/api/v1/profile/candidate/resume').then((r) => r.data)
}

/**
 * Downloads the resume as a Blob.
 *
 * <p>Not a plain {@code <a href>}: the download endpoint is authenticated and
 * the token travels in an Authorization header, which a navigation request
 * cannot carry. Fetching the bytes and handing them to an object URL is the
 * way to keep the file behind the same auth as everything else.</p>
 *
 * @returns {Promise<{url: string, name: string}>} an object URL the caller
 *          must revoke when it is done with it.
 */
export async function downloadResume() {
  const res = await api.get('/api/v1/profile/candidate/resume', {
    responseType: 'blob',
  })
  const disposition = res.headers?.['content-disposition'] || ''
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(disposition)?.[1]
  const plain = /filename="?([^";]+)"?/i.exec(disposition)?.[1]
  const name = encoded ? decodeURIComponent(encoded) : plain || 'resume'

  return { url: URL.createObjectURL(res.data), name }
}
