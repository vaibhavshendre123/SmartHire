import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Send,
  MapPin,
  IndianRupee,
  Briefcase,
  Check,
} from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import Card from '../../components/ui/Card'
import Input from '../../components/ui/Input'
import Textarea from '../../components/ui/Textarea'
import Button from '../../components/ui/Button'
import Avatar from '../../components/ui/Avatar'
import ErrorMessage from '../../components/ui/ErrorMessage'
import { createJob } from '../../api/jobApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { splitSkills, formatSalary } from '../../utils/format'

const EMPTY = {
  title: '',
  description: '',
  requiredSkills: '',
  experienceRequired: '',
  location: '',
  salaryRange: '',
}

/**
 * POST /api/v1/jobs
 * body = JobRequest { title, description, requiredSkills,
 *                     experienceRequired, location, salaryRange }
 *
 * Two steps: Details -> Review. The review step renders a live preview of the
 * posting using the same data the candidate page will show, then submits the
 * unchanged payload. The backend resolves the recruiter from the JWT and
 * always creates the job as DRAFT.
 */
export default function PostJob() {
  const navigate = useNavigate()
  const {
    recruiterId,
    profile,
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()

  const [step, setStep] = useState(1) // 1 = details, 2 = review
  const [form, setForm] = useState(EMPTY)
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [done, setDone] = useState(null)

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
  }

  function validate(f) {
    const errs = {}
    if (!f.title.trim()) errs.title = 'Job title is required'
    if (!f.description.trim()) errs.description = 'Description is required'
    if (!f.requiredSkills.trim())
      errs.requiredSkills = 'Add the skills required for this role'
    if (!f.location.trim()) errs.location = 'Location is required'
    if (f.experienceRequired !== '') {
      const n = Number(f.experienceRequired)
      if (Number.isNaN(n) || n < 0 || n > 50)
        errs.experienceRequired = 'Enter a number between 0 and 50'
    }
    return errs
  }

  function goToReview(e) {
    e.preventDefault()
    setServerError(null)
    const validation = validate(form)
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      // Focus the first invalid field for keyboard users.
      const firstKey = Object.keys(validation)[0]
      document.getElementById(`post-${firstKey}`)?.focus()
      return
    }
    setStep(2)
    window.scrollTo({ top: 0, behavior: 'instant' })
  }

  async function handleSubmit() {
    setServerError(null)
    setSubmitting(true)
    try {
      const payload = {
        title: form.title.trim(),
        description: form.description.trim(),
        requiredSkills: form.requiredSkills.trim(),
        experienceRequired:
          form.experienceRequired === '' ? null : Number(form.experienceRequired),
        location: form.location.trim(),
        salaryRange: form.salaryRange.trim() || null,
      }
      const job = await createJob(payload)
      setDone(job)
    } catch (err) {
      // Stay on the review step so the user keeps their context.
      setServerError(err)
    } finally {
      setSubmitting(false)
    }
  }

  /* --------------------------- Profile loading ---------------------------- */
  if (profileLoading) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Post a Job" />
        <Card>
          <p className="text-sm text-slate-500">Loading your company profile…</p>
        </Card>
      </div>
    )
  }

  if (profileError) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Post a Job" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  /* ------------------------- Missing recruiterId -------------------------- */
  if (!profileExists || !recruiterId) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Post a Job" />
        <EmptyCompanyProfile />
      </div>
    )
  }

  /* ------------------------------ Success view ------------------------------ */
  if (done) {
    return (
      <div className="container-page py-8">
        <div className="mx-auto max-w-2xl rounded-xl border border-line bg-surface
          p-8 text-center shadow-card">
          <div className="mx-auto flex h-12 w-12 items-center justify-center
            rounded-full bg-green-100 text-green-700">
            <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
          </div>
          <h1 className="mt-4 text-xl font-semibold text-slate-900">
            Job created
          </h1>
          <p className="mx-auto mt-2 max-w-md text-sm leading-relaxed text-slate-500">
            “{done.title}” was saved as a{' '}
            <strong className="font-medium">Draft</strong>. Publish it from My
            Jobs to make it visible to candidates.
          </p>
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <Button onClick={() => navigate('/recruiter/jobs')}>
              Go to My Jobs
            </Button>
            <Button
              variant="secondary"
              onClick={() => {
                setDone(null)
                setForm(EMPTY)
                setStep(1)
              }}
            >
              Post another job
            </Button>
          </div>
        </div>
      </div>
    )
  }

  const previewSkills = splitSkills(form.requiredSkills)
  const previewSalary = formatSalary(form.salaryRange)

  return (
    <div className="container-page py-8">
      <Link
        to="/recruiter/jobs"
        className="inline-flex items-center gap-1.5 text-sm font-medium
          text-slate-500 transition-colors hover:text-slate-900"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Back to my jobs
      </Link>

      <div className="mt-5">
        <PageHeader
          title="Post a Job"
          description="Fill in the details, review the posting, then publish it as a draft."
        />
      </div>

      {/* ----------------------------- Stepper ----------------------------- */}
      <ol className="mb-6 flex items-center gap-3" aria-label="Progress">
        {['Details', 'Review'].map((label, i) => {
          const n = i + 1
          const active = step === n
          const complete = step > n
          return (
            <li key={label} className="flex items-center gap-3">
              <span
                className={`flex h-7 w-7 shrink-0 items-center justify-center
                  rounded-full text-xs font-semibold transition-colors ${
                    active
                      ? 'bg-brand-600 text-white'
                      : complete
                        ? 'bg-brand-100 text-brand-700'
                        : 'bg-slate-100 text-slate-500'
                  }`}
                aria-hidden="true"
              >
                {complete ? <Check className="h-3.5 w-3.5" strokeWidth={3} /> : n}
              </span>
              <span
                className={`text-sm font-medium ${
                  active ? 'text-slate-900' : 'text-slate-500'
                }`}
              >
                {label}
              </span>
              {i === 0 && <span className="h-px w-8 bg-line sm:w-16" aria-hidden="true" />}
              <span className="sr-only">
                Step {n} of 2
                {complete ? ', completed' : active ? ', current step' : ''}
              </span>
            </li>
          )
        })}
      </ol>

      {/* ------------------------------- Step 1 ------------------------------ */}
      {step === 1 && (
        <Card>
          {serverError && (
            <div className="mb-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          <form onSubmit={goToReview} noValidate className="space-y-5">
            <Input
              id="post-title"
              label="Job title"
              placeholder="e.g. Backend Engineer"
              required
              value={form.title}
              onChange={update('title')}
              error={errors.title}
            />

            <Textarea
              id="post-description"
              label="Job description"
              hint="Describe the role, responsibilities and requirements."
              placeholder="We are looking for a developer who…"
              rows={7}
              required
              value={form.description}
              onChange={update('description')}
              error={errors.description}
            />

            <Input
              id="post-requiredSkills"
              label="Required skills"
              hint="Separate with commas — candidates are match-scored against this list."
              placeholder="e.g. java, spring, sql"
              required
              value={form.requiredSkills}
              onChange={update('requiredSkills')}
              error={errors.requiredSkills}
            />

            <div className="grid gap-5 sm:grid-cols-2">
              <Input
                id="post-location"
                label="Location"
                placeholder="e.g. Pune"
                required
                value={form.location}
                onChange={update('location')}
                error={errors.location}
              />
              <Input
                id="post-experienceRequired"
                label="Experience required (years)"
                type="number"
                min="0"
                max="50"
                placeholder="e.g. 3"
                value={form.experienceRequired}
                onChange={update('experienceRequired')}
                error={errors.experienceRequired}
                hint="Optional"
              />
            </div>

            <Input
              id="post-salaryRange"
              label="Salary range"
              placeholder="e.g. 20-30 LPA"
              value={form.salaryRange}
              onChange={update('salaryRange')}
              error={errors.salaryRange}
              hint="Optional — shown to candidates on the job page."
            />

            <div className="flex flex-wrap items-center gap-3 border-t
              border-line pt-5">
              <Button type="submit" size="lg">
                Review posting
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Button>
              <Button variant="ghost" onClick={() => navigate('/recruiter/jobs')}>
                Cancel
              </Button>
            </div>
          </form>
        </Card>
      )}

      {/* ------------------------------- Step 2 ------------------------------ */}
      {step === 2 && (
        <>
          <div className="rounded-xl border border-line bg-surface p-6 shadow-card">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-400">
              Preview job posting
            </p>

            <div className="mt-4 flex items-start gap-4">
              <Avatar name={form.title} size="lg" className="mt-0.5" />
              <div className="min-w-0">
                <h2 className="text-xl font-semibold tracking-tight text-slate-900">
                  {form.title}
                </h2>
                <p className="mt-1 text-sm font-medium text-slate-600">
                  {profile?.companyName || 'Your company'}
                </p>

                <div className="mt-3 flex flex-wrap items-center gap-x-5
                  gap-y-2 text-sm text-slate-600">
                  <span className="inline-flex items-center gap-1.5">
                    <MapPin className="h-4 w-4 text-slate-400" aria-hidden="true" />
                    {form.location}
                  </span>
                  {previewSalary && (
                    <span className="inline-flex items-center gap-1.5">
                      <IndianRupee className="h-4 w-4 text-slate-400" aria-hidden="true" />
                      {previewSalary}
                    </span>
                  )}
                  {form.experienceRequired !== '' && (
                    <span className="inline-flex items-center gap-1.5">
                      <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
                      {form.experienceRequired}+ years
                    </span>
                  )}
                </div>
              </div>
            </div>

            <div className="mt-5 border-t border-line pt-4">
              <h3 className="text-sm font-semibold text-slate-900">
                About this role
              </h3>
              <p className="mt-2 whitespace-pre-line text-sm leading-relaxed
                text-slate-600">
                {form.description}
              </p>
            </div>

            {previewSkills.length > 0 && (
              <div className="mt-5 border-t border-line pt-4">
                <h3 className="text-sm font-semibold text-slate-900">
                  Required skills
                </h3>
                <ul className="mt-3 flex flex-wrap gap-2">
                  {previewSkills.map((s) => (
                    <li
                      key={s}
                      className="rounded-md bg-slate-100 px-2.5 py-1.5 text-sm
                        font-medium text-slate-700"
                    >
                      {s}
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {serverError && (
            <div className="mt-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          <div className="mt-5 flex flex-wrap items-center gap-3">
            <Button variant="secondary" size="lg" onClick={() => setStep(1)}
              disabled={submitting}>
              <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Back
            </Button>
            <Button size="lg" onClick={handleSubmit} loading={submitting}>
              <Send className="h-4 w-4" aria-hidden="true" />
              {submitting ? 'Creating…' : 'Create Job'}
            </Button>
            <span className="text-xs text-slate-400">
              Starts as <strong className="font-medium text-slate-500">Draft</strong>
            </span>
          </div>
        </>
      )}
    </div>
  )
}

function EmptyCompanyProfile() {
  return (
    <div className="rounded-xl border border-dashed border-line bg-surface px-6
      py-14 text-center">
      <div className="mx-auto flex h-12 w-12 items-center justify-center
        rounded-full bg-slate-100 text-slate-400">
        <Briefcase className="h-6 w-6" strokeWidth={1.75} aria-hidden="true" />
      </div>
      <h2 className="mt-4 text-base font-semibold text-slate-900">
        Set up your company profile first
      </h2>
      <p className="mx-auto mt-1.5 max-w-md text-sm leading-relaxed text-slate-500">
        A company profile provides the recruiter record your posting is attached
        to — it only takes a moment to create.
      </p>
      <div className="mt-5 flex justify-center">
        <Link to="/recruiter/profile">
          <Button>Create company profile</Button>
        </Link>
      </div>
    </div>
  )
}
