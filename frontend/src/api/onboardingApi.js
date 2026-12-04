import { api, userStore } from './axios'

/**
 * Onboarding endpoints — mapped 1:1 from OnboardingController.
 *
 * GET    /onboarding/status     -> the wizard's single source of truth
 * PUT    /onboarding/education  -> replaces the whole list
 * PUT    /onboarding/experience -> replaces the whole list
 * POST   /onboarding/complete   -> marks setup finished
 * POST   /onboarding/skip       -> marks setup deliberately declined
 *
 * Personal details and skills deliberately have no endpoint here: they belong
 * to the existing profile API, which already validates and normalises them.
 */

/**
 * Brief memo of the last status, to avoid two guards in the same navigation
 * both fetching it.
 *
 * <p>Keyed by email rather than cleared on route change, because the failure
 * this guards against is a *different person* on the same browser seeing the
 * previous user's wizard state — which would either bounce them into a wizard
 * they have already finished, or skip one they have not.</p>
 */
const TTL_MS = 5000
let memo = null

export async function getOnboardingStatus({ force = false } = {}) {
  const now = Date.now()
  if (!force && memo && memo.email === currentEmail() && now - memo.at < TTL_MS) {
    return memo.data
  }
  const res = await api.get('/api/v1/onboarding/status')
  memo = { email: currentEmail(), at: now, data: res.data }
  return res.data
}

/** Called after complete/skip so the next guard read sees the new state. */
export function resetOnboardingStatus() {
  memo = null
}

function currentEmail() {
  return userStore.get()?.email || null
}

export function saveEducation(entries) {
  return api.put('/api/v1/onboarding/education', entries).then((r) => r.data)
}

export function saveExperience(entries) {
  return api.put('/api/v1/onboarding/experience', entries).then((r) => r.data)
}

export function completeOnboarding() {
  return api.post('/api/v1/onboarding/complete').then((r) => r.data)
}

export function skipOnboarding() {
  return api.post('/api/v1/onboarding/skip').then((r) => r.data)
}
