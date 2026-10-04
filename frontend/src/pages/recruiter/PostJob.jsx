import { useState } from 'react'
import { useNavigate, Link } from 'react-router-dom'
import { ArrowLeft, CheckCircle2, Send } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import Card from '../../components/ui/Card'
import Input from '../../components/ui/Input'
import Textarea from '../../components/ui/Textarea'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import { createJob } from '../../api/jobApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'

/**
 * POST /api/v1/jobs
 * body = JobRequest { title, description, requiredSkills,
 *                     experienceRequired, location, salaryRange }
 *
 * The backend resolves the owning recruiter from the JWT, so no recruiterId is
 * sent from the client. A company profile must exist on the server first.
 *
 * There is NO employmentType field in the backend DTO, so none is rendered.
 * The server always creates the job as DRAFT.
 */
export default function PostJob() {
  const navigate = useNavigate()
  const {
    recruiterId,
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()

  const EMPTY = {
    title: '',
    description: '',
    requiredSkills: '',
    experienceRequired: '',
    location: '',
    salaryRange: '',
  }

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

  async function handleSubmit(e) {
    e.preventDefault()
    setServerError(null)

    const validation = validate(form)
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      return
    }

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
      setServerError(err)
    } finally {
      setSubmitting(false)
    }
  }

  /* --------------------------- Profile loading ---------------------------- */
  if (profileLoading) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="Post a Job" />
        <Card>
          <p className="text-sm text-slate-500">Loading your company profile…</p>
        </Card>
      </div>
    )
  }

  if (profileError) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="Post a Job" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  /* ------------------------- Missing recruiterId -------------------------- */
  if (!profileExists || !recruiterId) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="Post a Job" />
        <Card>
          <p className="text-sm text-slate-600">
            A company profile is required before posting jobs — it provides the
            recruiter record your posting is attached to.
          </p>
          <div className="mt-4">
            <Link to="/recruiter/profile">
              <Button>Create company profile</Button>
            </Link>
          </div>
        </Card>
      </div>
    )
  }

  /* ------------------------------ Success view ------------------------------ */
  if (done) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
        <div className="rounded-xl border border-line bg-surface p-8 text-center
          shadow-sm">
          <div className="mx-auto flex h-12 w-12 items-center justify-center
            rounded-full bg-green-100 text-green-700">
            <CheckCircle2 className="h-6 w-6" aria-hidden="true" />
          </div>
          <h1 className="mt-4 text-xl font-semibold text-slate-900">
            Job created
          </h1>
          <p className="mx-auto mt-2 max-w-md text-sm leading-relaxed text-slate-500">
            “{done.title}” was saved as a <strong className="font-medium">Draft</strong>.
            Publish it from My Jobs to make it visible to candidates.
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
              }}
            >
              Post another job
            </Button>
          </div>
        </div>
      </div>
    )
  }

  /* -------------------------------- Form ---------------------------------- */
  return (
    <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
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
          description="Fill in the details below. Your job will be saved as a draft — publish it when you're ready."
        />
      </div>

      <Card>
        {serverError && (
          <div className="mb-5">
            <ErrorMessage error={serverError} />
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate className="space-y-5">
          <Input
            label="Job title"
            placeholder="e.g. Backend Engineer"
            required
            value={form.title}
            onChange={update('title')}
            error={errors.title}
          />

          <Textarea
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
              label="Location"
              placeholder="e.g. Pune"
              required
              value={form.location}
              onChange={update('location')}
              error={errors.location}
            />
            <Input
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
            label="Salary range"
            placeholder="e.g. 20-30 LPA"
            value={form.salaryRange}
            onChange={update('salaryRange')}
            hint="Optional — shown to candidates on the job page."
          />

          <div className="flex flex-wrap items-center gap-3 border-t border-line pt-5">
            <Button type="submit" loading={submitting}>
              <Send className="h-4 w-4" aria-hidden="true" />
              {submitting ? 'Publishing…' : 'Create Job'}
            </Button>
            <Button variant="secondary" onClick={() => navigate('/recruiter/jobs')}>
              Cancel
            </Button>
            <span className="text-xs text-slate-400">
              Starts as <strong className="font-medium text-slate-500">Draft</strong>
            </span>
          </div>
        </form>
      </Card>
    </div>
  )
}
