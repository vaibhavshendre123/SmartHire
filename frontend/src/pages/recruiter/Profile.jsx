import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import { Save, Building2, CheckCircle2, Info, ArrowRight } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import Card from '../../components/ui/Card'
import Input from '../../components/ui/Input'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import { Skeleton } from '../../components/ui/LoadingSkeleton'
import {
  createRecruiterProfile,
  updateRecruiterProfile,
} from '../../api/profileApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { useAuth } from '../../context/AuthContext'
import CompanySetup from '../../components/company/CompanySetup'
import { nameFromEmail } from '../../utils/format'

const EMPTY = { companyName: '', designation: '' }

function validate(form) {
  const errors = {}
  if (!form.companyName.trim()) errors.companyName = 'Company name is required'
  if (!form.designation.trim()) errors.designation = 'Designation is required'
  return errors
}

/**
 * Company profile — read from GET /api/v1/profile/recruiter, so the form is
 * populated from the server rather than a local copy.
 *
 * No profile yet (404)  -> POST
 * Profile exists        -> PUT (backend performs an upsert)
 *
 * The returned `id` is the recruiterId used by the job endpoints. It is kept in
 * AuthContext so a freshly signed-in session is usable immediately, but the
 * backend now resolves it from the JWT too — localStorage is no longer involved.
 */
export default function RecruiterProfile() {
  const { recruiterId, setRecruiterId, user } = useAuth()
  const { profile, loading, error, exists, refresh } = useRecruiterProfile()

  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [saved, setSaved] = useState(false)

  // Populate the form from the server response.
  useEffect(() => {
    if (!profile) return
    setForm({
      companyName: profile.companyName || '',
      designation: profile.designation || '',
    })
    if (profile.id != null) setRecruiterId(profile.id)
  }, [profile, setRecruiterId])

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
    setSaved(false)
  }

  async function handleSubmit(e) {
    e.preventDefault()
    setServerError(null)
    setSaved(false)

    const validation = validate(form)
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      return
    }

    const payload = {
      companyName: form.companyName.trim(),
      designation: form.designation.trim(),
    }

    setSaving(true)
    try {
      const result = exists
        ? await updateRecruiterProfile(payload)
        : await createRecruiterProfile(payload)

      // Persist the recruiterId — required by job endpoints.
      if (result.id != null) setRecruiterId(result.id)

      setSaved(true)
      setForm({
        companyName: result.companyName ?? payload.companyName,
        designation: result.designation ?? payload.designation,
      })
      refresh()
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  const signedInAs = nameFromEmail(user?.email) || user?.email || null

  return (
    <div className="container-page py-8">
      <div className="mx-auto max-w-3xl">
        <PageHeader
          title="Company Profile"
          description="Your company details are shown across your job postings."
        />

        {exists && recruiterId && (
          <div
            className="mb-5 flex items-start gap-2.5 rounded-lg border
              border-slate-200 bg-slate-50 px-4 py-3"
          >
            <Info
              className="mt-0.5 h-4 w-4 shrink-0 text-slate-500"
              aria-hidden="true"
            />
            <p className="text-xs leading-relaxed text-slate-600">
              Your recruiter ID is{' '}
              <strong className="font-medium text-slate-900">
                #{recruiterId}
              </strong>
              . It identifies your company profile when you post and manage jobs.
            </p>
          </div>
        )}

        {loading ? (
          <div className="rounded-xl border border-line bg-surface p-6">
            <Skeleton className="h-4 w-24" />
            <Skeleton className="mt-3 h-11 w-full" />
            <Skeleton className="mt-5 h-4 w-24" />
            <Skeleton className="mt-3 h-11 w-full" />
          </div>
        ) : error ? (
          <ErrorMessage error={error} onRetry={refresh} />
        ) : (
          <Card>
            {serverError && (
              <div className="mb-5">
                <ErrorMessage error={serverError} />
              </div>
            )}

            {saved && (
              <div
                className="mb-5 flex items-start gap-2.5 rounded-lg border
                  border-green-200 bg-green-50 px-4 py-3"
                role="status"
              >
                <CheckCircle2
                  className="mt-0.5 h-4 w-4 shrink-0 text-green-600"
                  aria-hidden="true"
                />
                <p className="text-sm text-green-800">
                  Company profile saved.
                  {recruiterId && <> Your recruiter ID is #{recruiterId}.</>}
                </p>
              </div>
            )}

            {!exists && (
              <div
                className="mb-5 flex items-start gap-2.5 rounded-lg border
                  border-slate-200 bg-slate-50 px-4 py-3"
              >
                <Info
                  className="mt-0.5 h-4 w-4 shrink-0 text-slate-500"
                  aria-hidden="true"
                />
                <p className="text-sm leading-relaxed text-slate-600">
                  Create a company profile to start posting jobs.
                </p>
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate className="space-y-5">
              <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
                <Building2 className="h-4 w-4 text-slate-400" aria-hidden="true" />
                Company details
              </div>

              <Input
                label="Company name"
                placeholder="e.g. Acme Corporation"
                required
                value={form.companyName}
                onChange={update('companyName')}
                error={errors.companyName}
                autoComplete="organization"
              />

              <Input
                label="Designation"
                placeholder="e.g. Hiring Manager"
                required
                value={form.designation}
                onChange={update('designation')}
                error={errors.designation}
                hint="Your role within the company."
              />

              <div
                className="flex flex-wrap items-center gap-3 border-t
                  border-line pt-5"
              >
                <Button type="submit" loading={saving}>
                  <Save className="h-4 w-4" aria-hidden="true" />
                  {saving ? 'Saving…' : exists ? 'Update profile' : 'Create profile'}
                </Button>
                {signedInAs && (
                  <span className="text-xs text-slate-400">
                    Signed in as {signedInAs}
                  </span>
                )}
              </div>
            </form>
          </Card>
        )}

        {/* Structured company details + domain verification. Separate from the
            recruiter form above: that one says who *you* are inside the
            company, this one says what the company is and what it has proved. */}
        <CompanySetup />

        {/* Helpful next step */}
        {exists && (
          <div className="mt-5 rounded-xl border border-line bg-surface p-5">
            <h2 className="text-sm font-semibold text-slate-900">
              What&apos;s next?
            </h2>
            <ul className="mt-3 space-y-3">
              <li>
                <Link
                  to="/recruiter/jobs/new"
                  className="group inline-flex items-center gap-1.5 text-sm
                    font-medium text-brand-700 transition-colors
                    hover:text-brand-800"
                >
                  Post a role
                  <ArrowRight
                    className="h-4 w-4 transition-transform
                      group-hover:translate-x-0.5"
                    aria-hidden="true"
                  />
                </Link>
                <p className="text-xs text-slate-500">
                  Describe the role, skills and salary range.
                </p>
              </li>
              <li>
                <Link
                  to="/recruiter/jobs"
                  className="group inline-flex items-center gap-1.5 text-sm
                    font-medium text-brand-700 transition-colors
                    hover:text-brand-800"
                >
                  Manage your jobs
                  <ArrowRight
                    className="h-4 w-4 transition-transform
                      group-hover:translate-x-0.5"
                    aria-hidden="true"
                  />
                </Link>
                <p className="text-xs text-slate-500">
                  Close applications or review what you&apos;ve published.
                </p>
              </li>
            </ul>
          </div>
        )}
      </div>
    </div>
  )
}
