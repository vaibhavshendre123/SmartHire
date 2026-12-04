import { useEffect, useState } from 'react'
import { Edit3, Save, User, CheckCircle2, X, MapPin, Briefcase, FileText, GraduationCap } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import Card from '../../components/ui/Card'
import Input from '../../components/ui/Input'
import Button from '../../components/ui/Button'
import Avatar from '../../components/ui/Avatar'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { Skeleton } from '../../components/ui/LoadingSkeleton'
import { useToast } from '../../components/ui/Toast'
import {
  createCandidateProfile,
  updateCandidateProfile,
} from '../../api/profileApi'
import { useCandidateProfile } from '../../hooks/useCandidateProfile'
import ResumeFileUpload from '../../components/ResumeFileUpload'
import { getOnboardingStatus } from '../../api/onboardingApi'
import { splitSkills } from '../../utils/format'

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

function toForm(profile) {
  return {
    fullName: profile?.fullName || '',
    skills: profile?.skills || '',
    experienceYears:
      profile?.experienceYears != null ? String(profile.experienceYears) : '',
    resumeLink: profile?.resumeLink || '',
  }
}

/**
 * Candidate profile — reads from GET /api/v1/profile/candidate, so both the
 * view and the form are populated from the server rather than a local cache.
 *
 * No profile yet (404)  -> edit mode with a create form
 * Profile exists        -> view mode with an Edit action (PUT upserts)
 */
export default function CandidateProfile() {
  const { profile, loading, error, exists, refresh } = useCandidateProfile()
  const toast = useToast()

  const [mode, setMode] = useState('view') // 'view' | 'edit'
  const [form, setForm] = useState(EMPTY)
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  // True once a profile has been saved in this session — lets view mode render
  // immediately after a create, before the refreshed response arrives.
  const [saved, setSaved] = useState(false)
  // Education and experience live behind the onboarding API rather than the
  // profile response, so they are fetched separately and shown read-only here
  // — editing them is the wizard's job, and duplicating that form would give
  // the app two places that can disagree about a date.
  const [history, setHistory] = useState(null)

  useEffect(() => {
    let cancelled = false
    getOnboardingStatus({ force: true })
      .then((data) => {
        if (!cancelled) setHistory(data)
      })
      // The profile is still useful without this section; a failure here
      // should not fail the page.
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [profile])

  // Populate the form from the server response.
  useEffect(() => {
    if (!profile) return
    setForm(toForm(profile))
  }, [profile])

  // No profile yet -> there is nothing to show, so open the create form.
  useEffect(() => {
    if (!loading && !error && !exists) setMode('edit')
  }, [loading, error, exists])

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
  }

  function cancelEdit() {
    setErrors({})
    setServerError(null)
    if (exists) setForm(toForm(profile))
    setMode('view')
  }

  async function handleSubmit(e) {
    e.preventDefault()
    setServerError(null)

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
      setForm(toForm(payload))
      setSaved(true)
      setMode('view')
      toast.success('Profile updated')
      refresh()
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  /* ------------------------------- Loading ------------------------------- */
  if (loading) {
    return (
      <div className="container-page py-8">
        <PageHeader title="My Profile" />
        <div className="rounded-xl border border-line bg-surface p-6">
          <Skeleton className="h-4 w-24" />
          <Skeleton className="mt-3 h-11 w-full" />
          <Skeleton className="mt-5 h-4 w-24" />
          <Skeleton className="mt-3 h-11 w-full" />
          <Skeleton className="mt-5 h-4 w-24" />
          <Skeleton className="mt-3 h-28 w-full" />
        </div>
      </div>
    )
  }

  if (error) {
    return (
      <div className="container-page py-8">
        <PageHeader title="My Profile" />
        <ErrorMessage error={error} onRetry={refresh} />
      </div>
    )
  }

  const skills = splitSkills(form.skills)

  return (
    <div className="container-page py-8">
      <PageHeader
        title="My Profile"
        description="Your skills and experience are how recruiters evaluate your fit."
        actions={
          (exists || saved) && mode === 'view' ? (
            <Button onClick={() => setMode('edit')}>
              <Edit3 className="h-4 w-4" aria-hidden="true" /> Edit Profile
            </Button>
          ) : null
        }
      />

      {!exists && !saved && mode === 'edit' && (
        <div className="mb-5">
          <EmptyState
            icon={User}
            title="Set up your profile"
            description="Recruiters search candidates by the skills you list here — this takes less than a minute."
          />
        </div>
      )}

      {/* ------------------------------- View mode ------------------------------- */}
      {(exists || saved) && mode === 'view' && (
        <Card>
          <div className="flex items-center gap-4">
            <Avatar name={form.fullName} size="lg" />
            <div className="min-w-0">
              <h2 className="text-lg font-semibold text-slate-900">
                {form.fullName}
              </h2>
              <p className="mt-0.5 flex flex-wrap items-center gap-x-4 gap-y-1
                text-sm text-slate-500">
                <span className="inline-flex items-center gap-1.5">
                  <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  {form.experienceYears !== ''
                    ? `${form.experienceYears} years experience`
                    : 'Experience not set'}
                </span>
              </p>
            </div>
          </div>

          <div className="mt-6 border-t border-line pt-5">
            <h3 className="flex items-center gap-2 text-sm font-medium text-slate-700">
              <User className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Skills
            </h3>
            {skills.length > 0 ? (
              <ul className="mt-3 flex flex-wrap gap-2">
                {skills.map((s) => (
                  <li
                    key={s}
                    className="rounded-md bg-slate-100 px-2.5 py-1.5 text-sm
                      font-medium text-slate-700"
                  >
                    {s}
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-2 text-sm italic text-slate-400">No skills listed yet.</p>
            )}
          </div>

          <div className="mt-6 border-t border-line pt-5">
            <h3 className="flex items-center gap-2 text-sm font-medium text-slate-700">
              <FileText className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Resume
            </h3>

            {/* The uploaded file — replaceable here without entering edit mode,
                because swapping a PDF is not editing a profile. */}
            <ResumeFileUpload
              resume={
                profile?.resumeFileName
                  ? { name: profile.resumeFileName, size: profile.resumeSizeBytes }
                  : null
              }
              onChanged={refresh}
            />

            {form.resumeLink ? (
              <a
                href={form.resumeLink}
                target="_blank"
                rel="noreferrer noopener"
                className="mt-3 inline-flex items-center gap-1.5 text-sm font-medium
                  text-brand-700 transition-colors hover:text-brand-800"
              >
                View hosted resume
                <span className="text-slate-400">↗</span>
              </a>
            ) : (
              <p className="mt-3 text-sm italic text-slate-400">
                No hosted resume link — add one while editing if you keep your CV online.
              </p>
            )}
          </div>

          <EducationAndExperience history={history} />

          <div className="mt-6 flex flex-wrap items-center gap-3 border-t
            border-line pt-5">
            <Button variant="secondary" onClick={() => setMode('edit')}>
              <Edit3 className="h-4 w-4" aria-hidden="true" /> Edit profile
            </Button>
            <span className="inline-flex items-center gap-1.5 text-xs text-slate-400">
              <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
              Profile visible to recruiters on SmartHire
            </span>
          </div>
        </Card>
      )}

      {/* ------------------------------- Edit mode ------------------------------- */}
      {mode === 'edit' && (
        <Card>
          {serverError && (
            <div className="mb-5">
              <ErrorMessage error={serverError} />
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

            <div className="flex flex-wrap items-center gap-3 border-t
              border-line pt-5">
              <Button type="submit" loading={saving}>
                <Save className="h-4 w-4" aria-hidden="true" />
                {saving ? 'Saving…' : exists ? 'Save changes' : 'Create profile'}
              </Button>
              {exists || saved ? (
                <Button variant="ghost" onClick={cancelEdit} disabled={saving}>
                  <X className="h-4 w-4" aria-hidden="true" /> Cancel
                </Button>
              ) : (
                <span className="inline-flex items-center gap-1.5 text-xs
                  text-slate-400">
                  <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                  Required before you can apply to jobs
                </span>
              )}
            </div>
          </form>
        </Card>
      )}
    </div>
  )
}

const TYPE_LABELS = {
  INTERNSHIP: 'Internship',
  FULL_TIME: 'Full-time',
  PART_TIME: 'Part-time',
  CONTRACT: 'Contract',
  FREELANCE: 'Freelance',
}

/** "2024-06-01" -> "Jun 2024". The API always writes the first of the month. */
function monthYear(value) {
  if (!value) return null
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleDateString('en-GB', { month: 'short', year: 'numeric' })
}

function period(entry) {
  const start = monthYear(entry.startDate)
  const end = entry.current ? 'Present' : monthYear(entry.endDate)
  if (!start && !end) return ''
  return [start, end].filter(Boolean).join(' – ')
}

/**
 * Education and work history, read-only.
 *
 * <p>Shown here so the data collected during onboarding is not invisible
 * afterwards, but <b>edited only in the wizard</b>. Two forms writing the same
 * list would mean two validation rules and two ways for a date to be wrong;
 * the wizard is where the candidate is walked through it, so that is where it
 * stays editable.</p>
 */
function EducationAndExperience({ history }) {
  const education = history?.educationEntries || []
  const experience = history?.experienceEntries || []

  if (education.length === 0 && experience.length === 0) return null

  return (
    <>
      {education.length > 0 && (
        <div className="mt-6 border-t border-line pt-5">
          <h3 className="flex items-center gap-2 text-sm font-medium text-slate-700">
            <GraduationCap className="h-4 w-4 text-slate-400" aria-hidden="true" />
            Education
          </h3>
          <ul className="mt-3 space-y-3">
            {education.map((entry) => (
              <li key={entry.id} className="text-sm">
                <p className="font-medium text-slate-800">{entry.degree}</p>
                <p className="mt-0.5 text-slate-500">
                  {entry.institution}
                  {entry.fieldOfStudy ? ` · ${entry.fieldOfStudy}` : ''}
                </p>
                <p className="mt-0.5 text-xs text-slate-400">
                  {[entry.startYear, entry.endYear].filter(Boolean).join(' – ')}
                  {entry.grade ? ` · ${entry.grade}` : ''}
                </p>
              </li>
            ))}
          </ul>
        </div>
      )}

      {experience.length > 0 && (
        <div className="mt-6 border-t border-line pt-5">
          <h3 className="flex items-center gap-2 text-sm font-medium text-slate-700">
            <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
            Experience
          </h3>
          <ul className="mt-3 space-y-3">
            {experience.map((entry) => (
              <li key={entry.id} className="text-sm">
                <p className="font-medium text-slate-800">{entry.title}</p>
                <p className="mt-0.5 text-slate-500">
                  {entry.company}
                  {entry.type ? ` · ${TYPE_LABELS[entry.type] || entry.type}` : ''}
                </p>
                <p className="mt-0.5 text-xs text-slate-400">{period(entry)}</p>
                {entry.description && (
                  <p className="mt-1 text-slate-600">{entry.description}</p>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}
    </>
  )
}
