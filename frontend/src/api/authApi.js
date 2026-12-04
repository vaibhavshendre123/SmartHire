import { api } from './axios'

/**
 * POST /api/v1/auth/register
 * body: { email, password, role }   role: "CANDIDATE" | "RECRUITER"
 * 201 -> plain string "User registered successfully"
 * 409 -> "Email already registered"
 * 400 -> "email, password and role are required"
 */
export function register(data) {
  return api.post('/api/v1/auth/register', data)
}

/**
 * POST /api/v1/auth/login
 * body: { email, password }
 * 200 -> { token, refreshToken, expiresInMs, email, role }
 */
export async function login(data) {
  const res = await api.post('/api/v1/auth/login', data)
  return res.data
}

/**
 * POST /api/v1/auth/refresh
 * body: { refreshToken }
 * 200 -> { token, refreshToken, expiresInMs, email, role }
 * 401 -> session is over; sign in from scratch
 *
 * Normally called by the interceptor in axios.js rather than directly — the
 * access token it exchanges expires on its own schedule, and rotation makes
 * each refresh token single-use, so two callers racing would look like a
 * replay and the server would revoke the session.
 */
export async function refresh(refreshToken) {
  const res = await api.post('/api/v1/auth/refresh', { refreshToken })
  return res.data
}

/**
 * POST /api/v1/auth/logout
 * 204 -> every live session for this account is revoked
 *
 * Takes both tokens as arguments rather than reading them from storage,
 * because the caller clears storage first — the UI must not wait on this
 * round-trip, and the interceptor would otherwise attach nothing.
 *
 * <p>The 401 path matters. Logout is often the first request a user makes
 * after sitting idle for longer than the access token's 10-minute life, so
 * the access token is frequently already expired at exactly this moment —
 * and a rejected revoke would silently leave the server-side session alive,
 * which is the one thing logout exists to prevent. The refresh token is
 * therefore retried once against the server before giving up. Rotation makes
 * that refresh single-use, so doing it here is safe: nothing else is
 * refreshing concurrently while the user is signing out.</p>
 */
export async function logout(token, refreshToken) {
  const attempt = (accessToken) =>
    api.post('/api/v1/auth/logout', null, {
      headers: { Authorization: `Bearer ${accessToken}` },
      // Without this the interceptor would try to refresh and retry on its
      // own, racing the rotation below for the same single-use token.
      skipAuthRefresh: true,
    })

  try {
    await attempt(token)
    return
  } catch (error) {
    if (error.response?.status !== 401 || !refreshToken) throw error
  }

  // The access token expired; spend the refresh token to get a live one.
  const rotated = await refresh(refreshToken).catch(() => null)
  if (!rotated?.token) return

  // The rotation just revoked this refresh token, so the store must not keep
  // the spent value — it would be rejected as a replay on the next attempt.
  await attempt(rotated.token).catch(() => {
    // Best effort: the session is already gone from this browser.
  })
}
