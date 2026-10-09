import { useState, useEffect, useRef } from 'react'
import { Link, useNavigate, useLocation } from 'react-router-dom'
import { Eye, EyeOff, Info } from 'lucide-react'
import Input from '../components/ui/Input'
import Button from '../components/ui/Button'
import ErrorMessage from '../components/ui/ErrorMessage'
import Logo from '../components/Logo'
import { useAuth } from '../context/AuthContext'

/** Client-side validation — mirrors what the backend requires. */
function validate({ email, password }) {
  const errors = {}
  if (!email.trim()) errors.email = 'Email is required'
  else if (!/^\S+@\S+\.\S+$/.test(email.trim()))
    errors.email = 'Enter a valid email address'
  if (!password) errors.password = 'Password is required'
  return errors
}

export default function Login() {
  const { login, isAuthenticated, user, sessionExpired } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const emailRef = useRef(null)

  const [form, setForm] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
  }

  // Already logged in? Go straight to the right dashboard.
  useEffect(() => {
    if (!isAuthenticated) return
    navigate(
      user?.role === 'RECRUITER' ? '/recruiter/dashboard' : '/candidate/dashboard',
      { replace: true },
    )
  }, [isAuthenticated, user, navigate])

  async function handleSubmit(e) {
    e.preventDefault()
    setServerError(null)

    const validation = validate(form)
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      const firstKey = Object.keys(validation)[0]
      if (firstKey === 'email') emailRef.current?.focus()
      return
    }

    setLoading(true)
    try {
      const data = await login(form.email.trim(), form.password)
      const from = location.state?.from
      if (from) {
        navigate(from, { replace: true })
      } else {
        navigate(
          data.role === 'RECRUITER' ? '/recruiter/dashboard' : '/candidate/dashboard',
          { replace: true },
        )
      }
    } catch (err) {
      // 401 comes back as "Bad credentials" — present it clearly.
      setServerError(err)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-md flex-col
      justify-center px-4 py-12 sm:px-6">
      <div className="text-center">
        <Link to="/" className="inline-flex items-center justify-center" aria-label="SmartHire home">
          <Logo />
        </Link>
      </div>

      <div className="mt-6 overflow-hidden rounded-2xl border border-white/80
        bg-surface shadow-raised">
        {/* Accent strip — ties the card to the landing page's gradient */}
        <div
          className="h-1.5"
          style={{ backgroundImage: 'linear-gradient(90deg, #4f46e5, #9333ea)' }}
          aria-hidden="true"
        />

        <div className="p-6 sm:p-8">
          <div className="text-center">
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-700">
              Sign in
            </p>
            <h1 className="mt-2 text-2xl font-semibold tracking-tight text-slate-900">
              Welcome back
            </h1>
            <p className="mt-1.5 text-sm text-slate-500">
              Sign in to continue your job journey.
            </p>
          </div>

          {/* Friendly session-expiry notice instead of a raw 401 */}
          {sessionExpired && !serverError && (
            <div className="mt-5 flex items-start gap-2.5 rounded-lg border
              border-amber-200 bg-amber-50 px-4 py-3" role="status">
              <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
              <div>
                <p className="text-sm font-medium text-amber-800">
                  Your session has expired
                </p>
                <p className="mt-0.5 text-sm text-amber-700">
                  Please sign in again to continue.
                </p>
              </div>
            </div>
          )}

          {serverError && (
            <div className="mt-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
            <Input
              ref={emailRef}
              label="Email"
              type="email"
              autoComplete="email"
              autoFocus
              placeholder="you@example.com"
              required
              value={form.email}
              onChange={update('email')}
              error={errors.email}
            />

            <Input
              label="Password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="Enter your password"
              required
              value={form.password}
              onChange={update('password')}
              error={errors.password}
              trailing={
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  aria-pressed={showPassword}
                  className="grid h-8 w-8 place-items-center rounded-md text-slate-400
                    transition-colors hover:bg-slate-100 hover:text-slate-600"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" aria-hidden="true" />
                  ) : (
                    <Eye className="h-4 w-4" aria-hidden="true" />
                  )}
                </button>
              }
            />

            <Button type="submit" loading={loading} className="w-full" size="lg">
              {loading ? 'Signing in…' : 'Sign In'}
            </Button>
          </form>

          <div className="mt-6 flex items-center gap-3" aria-hidden="true">
            <span className="h-px flex-1 bg-line" />
            <span className="text-xs text-slate-400">or</span>
            <span className="h-px flex-1 bg-line" />
          </div>

          <p className="mt-6 text-center text-sm text-slate-500">
            Don&apos;t have an account?{' '}
            <Link
              to="/register"
              className="font-medium text-brand-700 transition-colors hover:text-brand-800"
            >
              Create one
            </Link>
          </p>
        </div>
      </div>

      <p className="mt-4 text-center text-xs text-slate-400">
        Use the email and password you registered with.
      </p>
    </div>
  )
}
