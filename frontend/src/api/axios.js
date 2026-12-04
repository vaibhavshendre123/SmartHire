import axios from 'axios'

const BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'

/**
 * Single Axios instance used by every API module.
 * All backend calls in the app go through here so that base URL,
 * auth headers and error handling live in exactly one place.
 */
export const api = axios.create({
  baseURL: BASE_URL,
  headers: { 'Content-Type': 'application/json' },
  timeout: 15000,
})

/* ---------------------------------- storage --------------------------------- */

const TOKEN_KEY = 'smarthire.token'
const USER_KEY = 'smarthire.user'

export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (t) => localStorage.setItem(TOKEN_KEY, t),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

export const userStore = {
  get: () => {
    try {
      const raw = localStorage.getItem(USER_KEY)
      return raw ? JSON.parse(raw) : null
    } catch {
      return null
    }
  },
  set: (u) => localStorage.setItem(USER_KEY, JSON.stringify(u)),
  clear: () => localStorage.removeItem(USER_KEY),
}

/**
 * Cached recruiter profile id.
 *
 * The server is the source of truth — `GET /api/v1/profile/recruiter` returns
 * it via `useRecruiterProfile`. This copy only seeds `AuthContext` so a
 * freshly restored session can render recruiter pages before that request
 * resolves, and is cleared on logout.
 */
export const RECRUITER_ID_KEY = 'smarthire.recruiterId'
export const recruiterIdStore = {
  get: () => localStorage.getItem(RECRUITER_ID_KEY),
  set: (id) => localStorage.setItem(RECRUITER_ID_KEY, String(id)),
  clear: () => localStorage.removeItem(RECRUITER_ID_KEY),
}

/** Legacy profile cache keys — cleared on logout to drop stale data. */
export const RECRUITER_PROFILE_KEY = 'smarthire.recruiterProfile'

const REFRESH_KEY = 'smarthire.refresh'

/**
 * The refresh token — the half of the session that CAN be revoked.
 *
 * Kept separate from the access token on purpose: the access token is sent on
 * every request and is readable by any script on the page, whereas this is
 * only ever sent to `/auth/refresh`. Rotation means the value here becomes
 * stale on every successful refresh, so it must be written together with the
 * new access token — never left alone.
 */
export const refreshTokenStore = {
  get: () => localStorage.getItem(REFRESH_KEY),
  set: (t) => localStorage.setItem(REFRESH_KEY, t),
  clear: () => localStorage.removeItem(REFRESH_KEY),
}

/* -------------------------------- interceptors ------------------------------- */

api.interceptors.request.use((config) => {
  const token = tokenStore.get()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

/**
 * Turns every Axios failure into an Error with a friendly `.friendlyMessage`
 * so components never have to interpret HTTP status codes themselves.
 */

/**
 * True when the backend leaked a raw Hibernate/SQL error rather than a
 * human-readable message (e.g. "could not execute statement [Duplicate
 * entry ... for key ...]"). Those must never be shown to end users.
 */
function isTechnicalMessage(msg) {
  if (typeof msg !== 'string') return false
  return /could not execute|SQL \[|constraint \[|Duplicate entry|Exception|insert into|Caused by/i.test(
    msg,
  )
}

/**
 * Maps an Axios failure to a human-readable sentence so components never have
 * to interpret HTTP status codes themselves.
 */
function toFriendly(error) {
  const status = error.response?.status
  const raw = error.response?.data?.message || error.response?.data || null

  // Never surface a raw ORM/SQL error to the user.
  const serverMessage = isTechnicalMessage(raw) ? null : raw

  if (error.code === 'ECONNABORTED') {
    return 'The request took too long. Please check your connection and try again.'
  }
  if (!error.response) {
    return 'Cannot reach the server. Make sure the backend is running on port 8080.'
  }

  switch (status) {
    case 400:
      return typeof serverMessage === 'string'
        ? serverMessage
        : 'Please check the information you entered and try again.'
    case 401:
      return 'Your session has expired or the credentials are invalid. Please log in again.'
    case 403:
      return 'You do not have permission to perform this action.'
    case 404:
      return typeof serverMessage === 'string'
        ? serverMessage
        : 'The requested resource was not found.'
    case 409:
      return typeof serverMessage === 'string'
        ? serverMessage
        : 'This record already exists.'
    case 500:
      return 'Something went wrong on the server. Please try again shortly.'
    default:
      return typeof serverMessage === 'string'
        ? serverMessage
        : `Unexpected error (${status}). Please try again.`
  }
}

/**
 * Exchanges the stored refresh token for a new access + refresh pair.
 *
 * <p>Uses a bare Axios instance rather than {@code api}: going through
 * {@code api} would run this request through the very interceptor that
 * triggers it, so a failed refresh would ask for another refresh, forever.
 * It also attaches no {@code Authorization} header — the refresh token is the
 * credential here, and an expired access token proves nothing.</p>
 *
 * <p><b>Single-flight.</b> Concurrent 401s (a page firing three requests at
 * once) share one in-flight promise instead of each rotating: rotation is
 * single-use, so three parallel refreshes would mean two of them look like
 * replays and the server would tear the session down. Sharing the promise is
 * not an optimisation, it is what keeps rotation safe.</p>
 *
 * @returns {Promise<boolean>} whether a new pair was obtained
 */
let inFlightRefresh = null
function refreshSession() {
  if (inFlightRefresh) return inFlightRefresh

  const refreshToken = refreshTokenStore.get()
  if (!refreshToken) return Promise.resolve(false)

  inFlightRefresh = axios
    .post(
      `${BASE_URL}/api/v1/auth/refresh`,
      { refreshToken },
      { headers: { 'Content-Type': 'application/json' }, timeout: 15000 },
    )
    .then((res) => {
      const data = res.data || {}
      // Both halves are replaced together. Storing the new access token while
      // keeping the old refresh token would leave a token that the server has
      // already rotated away, and the next refresh would be rejected as a
      // replay.
      if (data.token) tokenStore.set(data.token)
      if (data.refreshToken) refreshTokenStore.set(data.refreshToken)
      return Boolean(data.token)
    })
    .catch(() => false)
    .finally(() => {
      inFlightRefresh = null
    })

  return inFlightRefresh
}

/**
 * Ends the session locally and tells the app why.
 *
 * <p>Idempotent by construction: the stores are cleared first, and the event
 * is only dispatched when something was actually there to clear. A refresh
 * that fails and a 401 that follows it therefore produce one event, not two
 * — AuthContext would otherwise flag expiry twice on a single logout.</p>
 */
function endSession() {
  const hadSession = Boolean(tokenStore.get() || refreshTokenStore.get())
  tokenStore.clear()
  userStore.clear()
  refreshTokenStore.clear()
  if (hadSession) {
    window.dispatchEvent(new Event('smarthire:session-expired'))
  }
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status
    const config = error.config || {}
    const url = config.url || ''

    // Refresh endpoints are excluded: /auth/refresh failing is already the
    // end of the session, and retrying it is exactly the loop this guard
    // exists to prevent. Login/register 401s are bad credentials, not an
    // expired session, so retrying them would mask the real error.
    const isAuthUrl =
      url.includes('/auth/refresh') ||
      url.includes('/auth/login') ||
      url.includes('/auth/register')

    // `skipAuthRefresh` is set by logout, which already holds both tokens and
    // manages the rotation itself — letting the interceptor refresh too would
    // have two callers spending the same single-use token, which the server
    // reads as a replay and answers by revoking the session.
    if (status === 401 && !config._retriedAfterRefresh && !isAuthUrl && !config.skipAuthRefresh) {
      config._retriedAfterRefresh = true

      const ok = await refreshSession()
      if (ok) {
        // Retry the original request with the fresh access token. The caller
        // never sees the 401, so a token that expired mid-session is invisible
        // to them.
        config.headers = { ...config.headers }
        config.headers.Authorization = `Bearer ${tokenStore.get()}`
        return api(config)
      }
      // No refresh token, or the server rejected it: the session is over.
      endSession()
    }

    const friendly = toFriendly(error)
    error.friendlyMessage = friendly

    return Promise.reject(error)
  },
)

/** Normalises an error into a plain user-facing string. */
export function errorMessage(error) {
  return error?.friendlyMessage || 'Something went wrong. Please try again.'
}
