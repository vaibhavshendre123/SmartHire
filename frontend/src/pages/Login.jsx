import { useState, useEffect } from 'react'
import { Link, useNavigate, useLocation } from 'react-router-dom'
import { LogIn } from 'lucide-react'
import Input from '../components/ui/Input'
import Button from '../components/ui/Button'
import ErrorMessage from '../components/ui/ErrorMessage'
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
  const { login, isAuthenticated, user } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const [form, setForm] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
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
    <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-7xl items-center
      justify-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="w-full max-w-md">
        <div className="rounded-xl border border-line bg-surface p-6 shadow-sm sm:p-8">
          <div className="text-center">
            <div className="mx-auto flex h-11 w-11 items-center justify-center
              rounded-lg bg-brand-600 text-white">
              <LogIn className="h-5 w-5" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-semibold tracking-tight text-slate-900">
              Welcome back
            </h1>
            <p className="mt-1.5 text-sm text-slate-500">
              Sign in to continue to SmartHire.
            </p>
          </div>

          {serverError && (
            <div className="mt-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
            <div className="relative">
              <Input
                label="Email"
                type="email"
                autoComplete="email"
                placeholder="you@example.com"
                required
                value={form.email}
                onChange={update('email')}
                error={errors.email}
              />
            </div>

            <Input
              label="Password"
              type="password"
              autoComplete="current-password"
              placeholder="••••••••"
              required
              value={form.password}
              onChange={update('password')}
              error={errors.password}
            />

            <Button type="submit" loading={loading} className="w-full" size="lg">
              {loading ? 'Signing in…' : 'Login'}
            </Button>
          </form>

          <p className="mt-6 text-center text-sm text-slate-500">
            Don't have an account?{' '}
            <Link
              to="/register"
              className="font-medium text-brand-700 hover:text-brand-800"
            >
              Register
            </Link>
          </p>
        </div>

        <p className="mt-4 text-center text-xs text-slate-400">
          Use the email and password you registered with.
        </p>
      </div>
    </div>
  )
}
