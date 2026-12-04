import { useEffect, useState } from 'react'
import Input from '../../../components/ui/Input'
import Select from '../../../components/ui/Select'
import ErrorMessage from '../../../components/ui/ErrorMessage'
import { updateCandidateProfile } from '../../../api/profileApi'
import { useCandidateProfile } from '../../../hooks/useCandidateProfile'
import StepFooter from './StepFooter'

const WORK_MODES = [
  { value: '', label: 'No preference' },
  { value: 'ON_SITE', label: 'On-site' },
  { value: 'HYBRID', label: 'Hybrid' },
  { value: 'REMOTE', label: 'Remote' },
  { value: 'ANY', label: 'Anything goes' },
]

/**
 * Step 1 — the basics the matching engine actually reads.
 *
 * <p>Personal details and skills share a step because the profile endpoint
 * requires both: they are one form on the profile page too, and splitting
 * them here would mean either two saves of the same payload or a validation
 * error the candidate cannot get past. Location, work mode and expected
 * salary are all optional — a blank field removes that component from the
 * match score rather than penalising it, which is the behaviour the backend
 * already implements.</p>
 */
export default function AboutStep({ onNext, onSkip, onBack }) {
  const { profile, loading, error } = useCandidateProfile()

  const [form, setForm] = useState({
    fullName: '',
    skills: '',
    location: '',
    experienceYears: '',
    preferredWorkMode: '',
    expectedSalaryMin: '',
    expectedSalaryMax: '',
  })
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!profile) return
    setForm({
      fullName: profile.fullName || '',
      skills: profile.skills || '',
      location: profile.location || '',
      experienceYears:
        profile.experienceYears != null ? String(profile.experienceYears) : '',
      preferredWorkMode: profile.preferredWorkMode || '',
      expectedSalaryMin:
        profile.expectedSalaryMin != null ? String(profile.expectedSalaryMin) : '',
      expectedSalaryMax:
        profile.expectedSalaryMax != null ? String(profile.expectedSalaryMax) : '',
    })
  }, [profile])

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
  }

  function validate() {
    const next = {}
    if (!form.fullName.trim()) next.fullName = 'Full name is required'
    if (!form.skills.trim()) next.skills = 'Add at least one skill'

    for (const key of ['experienceYears', 'expectedSalaryMin', 'expectedSalaryMax']) {
      if (form[key] === '') continue
      const n = Number(form[key])
      if (Number.isNaN(n)) next[key] = 'Enter a number'
    }
    if (!next.experienceYears && form.experienceYears !== '') {
      const n = Number(form.experienceYears)
      if (n < 0 || n > 60) next.experienceYears = 'Enter a number between 0 and 60'
    }
    if (
      !next.expectedSalaryMin &&
      !next.expectedSalaryMax &&
      form.expectedSalaryMin !== '' &&
      form.expectedSalaryMax !== '' &&
      Number(form.expectedSalaryMax) < Number(form.expectedSalaryMin)
    ) {
      next.expectedSalaryMax = 'Must be at least your minimum'
    }
    return next
  }

  async function handleSave() {
    const validation = validate()
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      return
    }

    setSaving(true)
    setServerError(null)
    try {
      await updateCandidateProfile({
        fullName: form.fullName.trim(),
        skills: form.skills.trim(),
        location: form.location.trim() || null,
        experienceYears: form.experienceYears === '' ? null : Number(form.experienceYears),
        preferredWorkMode: form.preferredWorkMode || null,
        expectedSalaryMin:
          form.expectedSalaryMin === '' ? null : Number(form.expectedSalaryMin),
        expectedSalaryMax:
          form.expectedSalaryMax === '' ? null : Number(form.expectedSalaryMax),
      })
      await onNext()
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  if (loading) {
    return <p className="py-8 text-center text-sm text-slate-500">Loading your details…</p>
  }

  return (
    <div>
      <p className="text-sm text-slate-500">
        This is what recruiters and the matching engine see first. Only your
        name and skills are required — everything else sharpens your matches.
      </p>

      {error && (
        <div className="mt-4">
          <ErrorMessage error={error} />
        </div>
      )}
      {serverError && (
        <div className="mt-4">
          <ErrorMessage error={serverError} />
        </div>
      )}

      <div className="mt-5 grid gap-4 sm:grid-cols-2">
        <Input
          label="Full name"
          required
          value={form.fullName}
          onChange={update('fullName')}
          error={errors.fullName}
          placeholder="Asha Patel"
          className="sm:col-span-2"
        />
        <Input
          label="Skills"
          required
          value={form.skills}
          onChange={update('skills')}
          error={errors.skills}
          placeholder="java, spring boot, sql"
          hint="Comma separated. These decide which roles match you."
          className="sm:col-span-2"
        />
        <Input
          label="Location"
          value={form.location}
          onChange={update('location')}
          error={errors.location}
          placeholder="Pune, India"
        />
        <Input
          label="Years of experience"
          type="number"
          min="0"
          max="60"
          value={form.experienceYears}
          onChange={update('experienceYears')}
          error={errors.experienceYears}
          placeholder="0"
        />
        <Select
          label="Preferred work mode"
          value={form.preferredWorkMode}
          onChange={update('preferredWorkMode')}
          error={errors.preferredWorkMode}
        >
          {WORK_MODES.map((m) => (
            <option key={m.value} value={m.value}>
              {m.label}
            </option>
          ))}
        </Select>
        <div />
        <Input
          label="Expected salary — from (₹ lakhs/yr)"
          type="number"
          min="0"
          value={form.expectedSalaryMin}
          onChange={update('expectedSalaryMin')}
          error={errors.expectedSalaryMin}
          placeholder="4"
        />
        <Input
          label="Expected salary — to (₹ lakhs/yr)"
          type="number"
          min="0"
          value={form.expectedSalaryMax}
          onChange={update('expectedSalaryMax')}
          error={errors.expectedSalaryMax}
          placeholder="12"
        />
      </div>

      <StepFooter onBack={onBack} onSkip={onSkip} onNext={handleSave} loading={saving} />
    </div>
  )
}
