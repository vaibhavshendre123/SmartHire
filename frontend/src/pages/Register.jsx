import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Check, UserRound, Briefcase, Eye, EyeOff } from 'lucide-react'
import Input from '../components/ui/Input'
import Button from '../components/ui/Button'
import ErrorMessage from '../components/ui/ErrorMessage'
import Logo from '../components/Logo'
import { useAuth } from '../context/AuthContext'

const ROLES = [
  {
    value: 'CANDIDATE',
    label: 'I’m looking for work',
    sub: 'Candidate',
    text: 'Search jobs, apply in one click and track your applications.',
    icon: UserRound,
  },
  {
    value: 'RECRUITER',
    label: 'I’m hiring',
    sub: 'Recruiter',
    text: 'Post jobs, review applications and shortlist the best fit.',
    icon: Briefcase,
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
  const [showPassword, setShowPassword] = useState(false)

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
      setTimeout(() => navigate('/login', { replace: true }), 1600)
    } catch (err) {
      // 409 "Email already registered" surfaces here via friendlyMessage.
      setServerError(err)
    } finally {
      setLoading(false)
    }
  }

  if (done) {
    return (
      <div className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-md items-center
        justify-center px-4 py-12 sm:px-6">
        <div className="w-full overflow-hidden rounded-2xl border border-white/80
          bg-surface p-8 text-center shadow-raised">
          <div
            className="-mx-8 -mt-8 mb-6 h-1.5"
            style={{ backgroundImage: 'linear-gradient(90deg, #4f46e5, #9333ea)' }}
            aria-hidden="true"
          />
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full
            bg-green-100 text-green-700">
            <Check className="h-6 w-6" aria-hidden="true" />
          </div>
          <h1 className="mt-4 text-xl font-semibold text-slate-900">
            Account created
          </h1>
          <p className="mt-2 text-sm text-slate-500">
            Your SmartHire account is ready. Taking you to the sign in page…
          </p>
        </div>
      </div>
    )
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
        bg-surface p-6 shadow-raised sm:p-8">
        {/* Accent strip — bleeds to the card edges via negative margins */}
        <div
          className="-mx-6 -mt-6 mb-6 h-1.5 sm:-mx-8 sm:-mt-8"
          style={{ backgroundImage: 'linear-gradient(90deg, #4f46e5, #9333ea)' }}
          aria-hidden="true"
        />

        <div className="text-center">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-700">
            Get started
          </p>
          <h1 className="mt-2 text-2xl font-semibold tracking-tight text-slate-900">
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
              Choose your account type <span className="text-red-500">*</span>
            </legend>

            <div className="grid gap-2.5">
              {ROLES.map((r) => {
                const active = form.role === r.value
                return (
                  <label
                    key={r.value}
                    className={`relative flex cursor-pointer items-start gap-3.5
                      rounded-xl border p-4 transition-colors
                      has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2
                      has-[:focus-visible]:outline-brand-600 ${
                        active
                          ? 'border-brand-500 bg-brand-50/60 ring-1 ring-brand-500'
                          : 'border-slate-300 hover:border-slate-400'
                      }`}
                  >
                    <input
                      type="radio"
                      name="role"
                      value={r.value}
                      checked={active}
                      onChange={update('role')}
                      className="sr-only"
                      aria-describedby={`role-${r.value}-desc`}
                    />

                    <span
                      className={`grid h-10 w-10 shrink-0 place-items-center rounded-lg
                        transition-colors ${
                          active ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-500'
                        }`}
                      aria-hidden="true"
                    >
                      <r.icon className="h-5 w-5" strokeWidth={1.75} />
                    </span>

                    <span className="min-w-0 flex-1">
                      <span className="flex items-center gap-2">
                        <span className="text-sm font-semibold text-slate-900">
                          {r.label}
                        </span>
                        <span className={`rounded-full px-2 py-0.5 text-[11px] font-medium
                          ${active ? 'bg-brand-100 text-brand-700' : 'bg-slate-100 text-slate-500'}`}>
                          {r.sub}
                        </span>
                      </span>
                      <span
                        id={`role-${r.value}-desc`}
                        className="mt-0.5 block text-xs leading-relaxed text-slate-500"
                      >
                        {r.text}
                      </span>
                    </span>

                    {/* Selected check — hidden from screen readers (radio carries it) */}
                    <span
                      className={`absolute right-3.5 top-3.5 grid h-5 w-5 place-items-center
                        rounded-full transition-colors ${
                          active ? 'bg-brand-600 text-white' : 'bg-slate-200 text-transparent'
                        }`}
                      aria-hidden="true"
                    >
                      <Check className="h-3 w-3" strokeWidth={3} />
                    </span>
                  </label>
                )
              })}
            </div>

            {errors.role && (
              <p className="mt-1.5 text-xs font-medium text-red-600">{errors.role}</p>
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
            type={showPassword ? 'text' : 'password'}
            autoComplete="new-password"
            placeholder="At least 6 characters"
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

        <div className="mt-6 flex items-center gap-3" aria-hidden="true">
          <span className="h-px flex-1 bg-line" />
          <span className="text-xs text-slate-400">or</span>
          <span className="h-px flex-1 bg-line" />
        </div>

        <p className="mt-6 text-center text-sm text-slate-500">
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-brand-700 transition-colors hover:text-brand-800">
            Sign in
          </Link>
        </p>
      </div>

      <p className="mt-4 text-center text-xs text-slate-400">
        Your role decides which dashboard you can access.
      </p>
    </div>
  )
}
