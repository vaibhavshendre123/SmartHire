import { api } from './axios'

/**
 * Company endpoints — mapped 1:1 from CompanyController.
 *
 * GET    /company                  -> 200 | 204 when not set up yet
 * PUT    /company                  -> upsert (creates on first save)
 * POST   /company/certificate      -> multipart registration document
 * DELETE /company/certificate
 * POST   /company/verify/request   -> emails a 6-digit code
 * POST   /company/verify/confirm   -> spends it, moving to DOMAIN_VERIFIED
 *
 * 204 rather than 404 for "no company yet": that is the state every new
 * recruiter starts in, so the client treats it as an empty form rather than
 * an error.
 *
 * @returns {Promise<object|null>} null when there is no company yet
 */
export async function getCompany() {
  try {
    const res = await api.get('/api/v1/company')
    return res.data
  } catch (err) {
    if (err.response?.status === 204 || err.response?.status === 404) return null
    throw err
  }
}

export function saveCompany(data) {
  return api.put('/api/v1/company', data).then((r) => r.data)
}

export function uploadCertificate(file) {
  const body = new FormData()
  body.append('file', file)
  return api
    .post('/api/v1/company/certificate', body, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    .then((r) => r.data)
}

export function deleteCertificate() {
  return api.delete('/api/v1/company/certificate').then((r) => r.data)
}

/** Sends a code to the company's verification address. */
export function requestVerificationCode() {
  return api.post('/api/v1/company/verify/request').then((r) => r.data)
}

/** Spends a code. Resolves with the updated verification state. */
export function confirmVerificationCode(code) {
  return api
    .post('/api/v1/company/verify/confirm', { code })
    .then((r) => r.data)
}
