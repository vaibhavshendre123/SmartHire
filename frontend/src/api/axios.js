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

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const friendly = toFriendly(error)
    error.friendlyMessage = friendly

    // An expired/invalid token means the session is over — clear it and notify
    // the app so AuthContext can drop the user state and the router can show a
    // friendly "session expired" screen instead of a raw API error.
    if (error.response?.status === 401 && tokenStore.get()) {
      tokenStore.clear()
      userStore.clear()
      window.dispatchEvent(new Event('smarthire:session-expired'))
    }

    return Promise.reject(error)
  },
)

/** Normalises an error into a plain user-facing string. */
export function errorMessage(error) {
  return error?.friendlyMessage || 'Something went wrong. Please try again.'
}
