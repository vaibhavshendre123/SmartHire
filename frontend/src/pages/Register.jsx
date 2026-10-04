import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { UserPlus, Check } from 'lucide-react'
import Input from '../components/ui/Input'
import Button from '../components/ui/Button'
import ErrorMessage from '../components/ui/ErrorMessage'
import { useAuth } from '../context/AuthContext'

const ROLES = [
  {
    value: 'CANDIDATE',
    label: 'Candidate',
    text: 'I want to find and apply for jobs',
  },
  {
    value: 'RECRUITER',
    label: 'Recruiter',
    text: 'I want to post jobs and hire',
  },
]

function validate(form) {
  const errors = {}
  if (!form.email.trim()) errors.email = 'Email is required'
  else if (!/^\S+@\S+\.\S+$/.test(form.email.trim()))
    errors.email = 'Enter a valid email address'

  if (!form.password) errors.password = 'Password is required'
  else if (form.password.length < 6)
    errors.password = 'Password must be at least 6 characters'

  if (!form.confirm) errors.confirm = 'Please confirm your password'
  else if (form.confirm !== form.password)
    errors.confirm = 'Passwords do not match'

  if (!form.role) errors.role = 'Please choose an account type'
  return errors
}

export default function Register() {
  const { register } = useAuth()
  const navigate = useNavigate()

  const [form, setForm] = useState({
    email: '',
    password: '',
    confirm: '',
    role: 'CANDIDATE',
  })
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [loading, setLoading] = useState(false)
  const [done, setDone] = useState(false)

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
  }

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
      // Backend accepts { email, password, role } and returns 201.
      await register({
        email: form.email.trim(),
        password: form.password,
        role: form.role,
      })
      setDone(true)
      // Auto-forward to login after a short, readable confirmation.
      setTimeout(() => navigate('/login', { replace: true }), 1400)
    } catch (err) {
      // 409 "Email already registered" surfaces here via friendlyMessage.
      setServerError(err)
    } finally {
      setLoading(false)
    }
  }

  if (done) {
    return (
      <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-7xl items-center
        justify-center px-4 py-12 sm:px-6 lg:px-8">
        <div className="w-full max-w-md rounded-xl border border-line bg-surface p-8
          text-center shadow-sm">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full
            bg-green-100 text-green-700">
            <Check className="h-6 w-6" aria-hidden="true" />
          </div>
          <h1 className="mt-4 text-xl font-semibold text-slate-900">
            Account created
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Your SmartHire account is ready. Taking you to the login page…
          </p>
        </div>
      </div>
    )
  }

  return (
    <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-7xl items-center
      justify-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="w-full max-w-md">
        <div className="rounded-xl border border-line bg-surface p-6 shadow-sm sm:p-8">
          <div className="text-center">
            <div className="mx-auto flex h-11 w-11 items-center justify-center
              rounded-lg bg-brand-600 text-white">
              <UserPlus className="h-5 w-5" aria-hidden="true" />
            </div>
            <h1 className="mt-4 text-2xl font-semibold tracking-tight text-slate-900">
              Create your account
            </h1>
            <p className="mt-1.5 text-sm text-slate-500">
              Join SmartHire as a candidate or recruiter.
            </p>
          </div>

          {serverError && (
            <div className="mt-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
            {/* Role picker — matches backend Role enum exactly. */}
            <fieldset>
              <legend className="mb-2 block text-sm font-medium text-slate-700">
                I am a <span className="text-red-500">*</span>
              </legend>
              <div className="grid gap-2.5">
                {ROLES.map((r) => (
                  <label
                    key={r.value}
                    className={`flex cursor-pointer items-start gap-3 rounded-lg border
                      p-3.5 transition-colors ${
                        form.role === r.value
                          ? 'border-brand-500 bg-brand-50/60 ring-1 ring-brand-500'
                          : 'border-slate-300 hover:border-slate-400'
                      }`}
                  >
                    <input
                      type="radio"
                      name="role"
                      value={r.value}
                      checked={form.role === r.value}
                      onChange={update('role')}
                      className="mt-1 h-4 w-4 shrink-0 accent-brand-600"
                    />
                    <span className="min-w-0">
                      <span className="block text-sm font-semibold text-slate-900">
                        {r.label}
                      </span>
                      <span className="mt-0.5 block text-xs text-slate-500">
                        {r.text}
                      </span>
                    </span>
                  </label>
                ))}
              </div>
              {errors.role && (
                <p className="mt-1.5 text-xs font-medium text-red-600">
                  {errors.role}
                </p>
              )}
            </fieldset>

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

            <Input
              label="Password"
              type="password"
              autoComplete="new-password"
              placeholder="At least 6 characters"
              required
              value={form.password}
              onChange={update('password')}
              error={errors.password}
            />

            <Input
              label="Confirm Password"
              type="password"
              autoComplete="new-password"
              placeholder="Repeat your password"
              required
              value={form.confirm}
              onChange={update('confirm')}
              error={errors.confirm}
            />

            <Button type="submit" loading={loading} className="w-full" size="lg">
              {loading ? 'Creating account…' : 'Create Account'}
            </Button>
          </form>

          <p className="mt-6 text-center text-sm text-slate-500">
            Already have an account?{' '}
            <Link to="/login" className="font-medium text-brand-700 hover:text-brand-800">
              Login
            </Link>
          </p>
        </div>

        <p className="mt-4 text-center text-xs text-slate-400">
          Your role determines which dashboard you can access.
        </p>
      </div>
    </div>
  )
}
