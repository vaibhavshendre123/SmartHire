import { useEffect, useState } from 'react'
import { Save, User, AlertCircle, CheckCircle2 } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import Card from '../../components/ui/Card'
import Input from '../../components/ui/Input'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { Skeleton } from '../../components/ui/LoadingSkeleton'
import {
  createCandidateProfile,
  updateCandidateProfile,
} from '../../api/profileApi'
import { useCandidateProfile } from '../../hooks/useCandidateProfile'

const EMPTY = { fullName: '', skills: '', experienceYears: '', resumeLink: '' }

function validate(form) {
  const errors = {}
  if (!form.fullName.trim()) errors.fullName = 'Full name is required'
  if (!form.skills.trim()) errors.skills = 'Add at least one skill'
  if (form.experienceYears !== '') {
    const n = Number(form.experienceYears)
    if (Number.isNaN(n) || n < 0 || n > 60)
      errors.experienceYears = 'Enter a number between 0 and 60'
  }
  if (form.resumeLink.trim() && !/^https?:\/\//i.test(form.resumeLink.trim()))
    errors.resumeLink = 'Link must start with http:// or https://'
  return errors
}

/**
 * Candidate profile — reads from GET /api/v1/profile/candidate, so the form is
 * populated from the server rather than a local cache.
 *
 * No profile yet (404)  -> POST
 * Profile exists        -> PUT (backend performs an upsert)
 */
export default function CandidateProfile() {
  const { profile, loading, error, exists, refresh } = useCandidateProfile()

  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [saved, setSaved] = useState(false)

  // Populate the form from the server response.
  useEffect(() => {
    if (!profile) return
    setForm({
      fullName: profile.fullName || '',
      skills: profile.skills || '',
      experienceYears:
        profile.experienceYears != null ? String(profile.experienceYears) : '',
      resumeLink: profile.resumeLink || '',
    })
  }, [profile])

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
      fullName: form.fullName.trim(),
      skills: form.skills.trim(),
      experienceYears:
        form.experienceYears === '' ? null : Number(form.experienceYears),
      resumeLink: form.resumeLink.trim() || null,
    }

    setSaving(true)
    try {
      if (exists) {
        await updateCandidateProfile(payload)
      } else {
        await createCandidateProfile(payload)
      }
      setSaved(true)
      refresh()
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6 lg:px-8">
      <PageHeader
        title="My Profile"
        description="Add your skills and experience so recruiters can evaluate your fit."
      />

      {loading && (
        <div className="rounded-xl border border-line bg-surface p-6">
          <Skeleton className="h-4 w-24" />
          <Skeleton className="mt-3 h-11 w-full" />
          <Skeleton className="mt-5 h-4 w-24" />
          <Skeleton className="mt-3 h-11 w-full" />
          <Skeleton className="mt-5 h-4 w-24" />
          <Skeleton className="mt-3 h-28 w-full" />
        </div>
      )}

      {error && <ErrorMessage error={error} onRetry={refresh} />}

      {!loading && !error && !exists && (
        <div className="mb-5">
          <EmptyState
            icon={User}
            title="No profile yet"
            description="Create your profile below — recruiters search candidates by the skills you list here."
          />
        </div>
      )}

      {!loading && !error && (
        <Card>
          {serverError && (
            <div className="mb-5">
              <ErrorMessage error={serverError} />
            </div>
          )}

          {saved && (
            <div className="mb-5 flex items-start gap-2.5 rounded-lg border
              border-green-200 bg-green-50 px-4 py-3">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-green-600"
                aria-hidden="true" />
              <p className="text-sm text-green-800">
                Profile saved successfully.
              </p>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="space-y-5">
            <div className="flex items-center gap-2 text-sm font-medium
              text-slate-700">
              <User className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Personal details
            </div>

            <Input
              label="Full name"
              placeholder="e.g. Jane Doe"
              required
              value={form.fullName}
              onChange={update('fullName')}
              error={errors.fullName}
            />

            <Input
              label="Skills"
              hint="Separate skills with commas — this is used to calculate your match score."
              placeholder="e.g. java, spring, sql"
              required
              value={form.skills}
              onChange={update('skills')}
              error={errors.skills}
            />

            <div className="grid gap-5 sm:grid-cols-2">
              <Input
                label="Years of experience"
                type="number"
                min="0"
                max="60"
                placeholder="e.g. 4"
                value={form.experienceYears}
                onChange={update('experienceYears')}
                error={errors.experienceYears}
                hint="Optional"
              />
              <Input
                label="Resume link"
                type="url"
                placeholder="https://…"
                value={form.resumeLink}
                onChange={update('resumeLink')}
                error={errors.resumeLink}
                hint="Optional"
              />
            </div>

            <div className="flex flex-wrap items-center gap-3 border-t border-line pt-5">
              <Button type="submit" loading={saving}>
                <Save className="h-4 w-4" aria-hidden="true" />
                {saving ? 'Saving…' : exists ? 'Update profile' : 'Create profile'}
              </Button>
              {form.skills && !form.skills.includes(',') && (
                <span className="flex items-center gap-1.5 text-xs text-slate-400">
                  <AlertCircle className="h-3.5 w-3.5" aria-hidden="true" />
                  Add comma-separated skills for an accurate match score
                </span>
              )}
            </div>
          </form>
        </Card>
      )}
    </div>
  )
}
