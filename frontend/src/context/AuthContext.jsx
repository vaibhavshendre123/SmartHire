import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import {
  login as apiLogin,
  register as apiRegister,
  logout as apiLogout,
} from '../api/authApi'
import {
  tokenStore,
  userStore,
  refreshTokenStore,
  recruiterIdStore,
  RECRUITER_PROFILE_KEY,
} from '../api/axios'

const AuthContext = createContext(null)

/**
 * Holds the authenticated user (email + role), the JWT, and the recruiterId.
 *
 * Persisted in localStorage so a page refresh keeps the session — this is the
 * project's chosen storage strategy (stateless JWT).
 *
 * recruiterId is React state rather than a memoised localStorage read: it is
 * issued only when a recruiter saves their company profile, so it must update
 * live without requiring a re-login.
 */
export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => tokenStore.get())
  const [user, setUser] = useState(() => userStore.get())
  const [recruiterId, setRecruiterIdState] = useState(() =>
    recruiterIdStore.get(),
  )
  const [sessionExpired, setSessionExpired] = useState(false)

  const initializing = false

  /**
   * The Axios interceptor fires this when a request comes back 401 with a
   * token attached. React state is dropped here so every guarded route
   * redirects to /login, where the friendly expiry notice is shown.
   */
  useEffect(() => {
    function onExpired() {
      setToken(null)
      setUser(null)
      setSessionExpired(true)
    }
    window.addEventListener('smarthire:session-expired', onExpired)
    return () => window.removeEventListener('smarthire:session-expired', onExpired)
  }, [])

  /** Writes the recruiterId to localStorage and to context state. */
  const setRecruiterId = useCallback((id) => {
    if (id == null || id === '') {
      recruiterIdStore.clear()
      setRecruiterIdState(null)
    } else {
      recruiterIdStore.set(id)
      setRecruiterIdState(String(id))
    }
  }, [])

  async function login(email, password) {
    const data = await apiLogin({ email, password })
    tokenStore.set(data.token)
    // Stored alongside the access token so the interceptor can rotate the
    // pair. Absent on an older response, this is simply skipped and the
    // session behaves exactly as it did before refresh tokens existed.
    if (data.refreshToken) refreshTokenStore.set(data.refreshToken)
    userStore.set({ email: data.email, role: data.role })
    setToken(data.token)
    setUser({ email: data.email, role: data.role })
    setSessionExpired(false)
    return data
  }

  async function register(payload) {
    const res = await apiRegister(payload)
    return res.data
  }

  /**
   * Signs out.
   *
   * <p>Local state is cleared <b>first and synchronously</b>, so the UI never
   * waits on a network round-trip to appear signed out. The server-side
   * revoke is then fired in the background using the access token captured
   * before the stores were cleared — the interceptor reads the header from
   * storage, so calling it afterwards would send an anonymous request.</p>
   *
   * <p>Revoking matters: clearing localStorage alone only hides the session
   * from this browser. The refresh token exists server-side as a hash, so
   * anything that copied it would keep working until it expired. Firing it
   * best-effort is deliberate — a logout that fails offline must still log
   * the user out of their own machine.</p>
   */
  function logout() {
    const tokenAtLogout = tokenStore.get()
    const refreshTokenAtLogout = refreshTokenStore.get()

    tokenStore.clear()
    userStore.clear()
    refreshTokenStore.clear()
    setRecruiterId(null)
    localStorage.removeItem(RECRUITER_PROFILE_KEY)
    localStorage.removeItem('smarthire.candidateProfile')
    setToken(null)
    setUser(null)
    setSessionExpired(false)

    if (tokenAtLogout) {
      apiLogout(tokenAtLogout, refreshTokenAtLogout).catch(() => {
        // Best effort: the session is already gone from this browser, and a
        // leaked refresh token still dies on its own expiry.
      })
    }
  }

  const value = useMemo(
    () => ({
      token,
      user,
      initializing,
      isAuthenticated: Boolean(token),
      isCandidate: user?.role === 'CANDIDATE',
      isRecruiter: user?.role === 'RECRUITER',
      isAdmin: user?.role === 'ADMIN',
      sessionExpired,
      login,
      register,
      logout,
      recruiterId,
      setRecruiterId,
    }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [token, user, initializing, recruiterId, setRecruiterId, sessionExpired],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>')
  return ctx
}
