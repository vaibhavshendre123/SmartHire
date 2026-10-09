import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { login as apiLogin, register as apiRegister } from '../api/authApi'
import {
  tokenStore,
  userStore,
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

  function logout() {
    tokenStore.clear()
    userStore.clear()
    setRecruiterId(null)
    localStorage.removeItem(RECRUITER_PROFILE_KEY)
    localStorage.removeItem('smarthire.candidateProfile')
    setToken(null)
    setUser(null)
    setSessionExpired(false)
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
