import { useState } from 'react'
import { Plus, Trash2, GraduationCap } from 'lucide-react'
import Input from '../../../components/ui/Input'
import Button from '../../../components/ui/Button'
import ErrorMessage from '../../../components/ui/ErrorMessage'
import { saveEducation } from '../../../api/onboardingApi'
import StepFooter from './StepFooter'

const EMPTY = {
  degree: '',
  institution: '',
  fieldOfStudy: '',
  startYear: '',
  endYear: '',
  grade: '',
}

/**
 * Step 2 — education.
 *
 * <p>Zero entries is a valid answer, which is why this step can be finished
 * with an empty list as easily as with one: plenty of candidates have nothing
 * to add here and should not be told their profile is incomplete for it.</p>
 */
export default function EducationStep({ initialEntries, onNext, onSkip, onBack }) {
  const [rows, setRows] = useState(() =>
    initialEntries.length > 0
      ? initialEntries.map((e) => ({
          id: e.id,
          degree: e.degree || '',
          institution: e.institution || '',
          fieldOfStudy: e.fieldOfStudy || '',
          startYear: e.startYear != null ? String(e.startYear) : '',
          endYear: e.endYear != null ? String(e.endYear) : '',
          grade: e.grade || '',
        }))
      : [{ ...EMPTY }],
  )
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [saving, setSaving] = useState(false)

  const update = (index, key) => (e) => {
    const value = e.target.value
    setRows((prev) => prev.map((row, i) => (i === index ? { ...row, [key]: value } : row)))
    setErrors((prev) => ({ ...prev, [index]: undefined }))
  }

  function addRow() {
    setRows((prev) => [...prev, { ...EMPTY }])
  }

  function removeRow(index) {
    setRows((prev) => prev.filter((_, i) => i !== index))
  }

  /** A half-filled row is a mistake; a fully empty one is just a spare slot. */
  function validate() {
    const next = {}
    rows.forEach((row, index) => {
      const filled =
        row.degree.trim() ||
        row.institution.trim() ||
        row.fieldOfStudy.trim() ||
        row.startYear ||
        row.endYear ||
        row.grade.trim()
      if (!filled) return

      const rowErrors = {}
      if (!row.degree.trim()) rowErrors.degree = 'Degree is required'
      if (!row.institution.trim()) rowErrors.institution = 'Institution is required'
      if (row.startYear && row.endYear && Number(row.endYear) < Number(row.startYear)) {
        rowErrors.endYear = 'Cannot be earlier than the start year'
      }
      if (Object.keys(rowErrors).length > 0) next[index] = rowErrors
    })
    return next
  }

  async function handleSave() {
    const validation = validate()
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      return
    }

    const entries = rows
      .filter((row) => row.degree.trim() && row.institution.trim())
      .map((row) => ({
        degree: row.degree.trim(),
        institution: row.institution.trim(),
        fieldOfStudy: row.fieldOfStudy.trim() || null,
        startYear: row.startYear === '' ? null : Number(row.startYear),
        endYear: row.endYear === '' ? null : Number(row.endYear),
        grade: row.grade.trim() || null,
      }))

    setSaving(true)
    setServerError(null)
    try {
      await saveEducation(entries)
      await onNext()
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div>
      <p className="text-sm text-slate-500">
        Degrees, diplomas, certifications. Leave it empty if you would rather
        not fill it in now — you can add it later from your profile.
      </p>

      {serverError && (
        <div className="mt-4">
          <ErrorMessage error={serverError} />
        </div>
      )}

      <div className="mt-5 space-y-4">
        {rows.map((row, index) => (
          <div
            key={index}
            className="rounded-xl border border-line bg-slate-50/60 p-4"
          >
            <div className="flex items-start justify-between gap-3">
              <span className="flex items-center gap-2 text-sm font-medium text-slate-700">
                <GraduationCap className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {index === 0 ? 'Most recent' : `Entry ${index + 1}`}
              </span>
              {rows.length > 1 && (
                <button
                  type="button"
                  onClick={() => removeRow(index)}
                  aria-label={`Remove entry ${index + 1}`}
                  className="grid h-8 w-8 place-items-center rounded-md text-slate-400
                    transition-colors hover:bg-red-50 hover:text-red-600"
                >
                  <Trash2 className="h-4 w-4" aria-hidden="true" />
                </button>
              )}
            </div>

            <div className="mt-3 grid gap-3 sm:grid-cols-2">
              <Input
                label="Degree"
                required
                value={row.degree}
                onChange={update(index, 'degree')}
                error={errors[index]?.degree}
                placeholder="B.E. Computer Science"
              />
              <Input
                label="Institution"
                required
                value={row.institution}
                onChange={update(index, 'institution')}
                error={errors[index]?.institution}
                placeholder="COEP Technology"
              />
              <Input
                label="Field of study"
                value={row.fieldOfStudy}
                onChange={update(index, 'fieldOfStudy')}
                error={errors[index]?.fieldOfStudy}
                placeholder="Computer Engineering"
              />
              <Input
                label="Grade / CGPA"
                value={row.grade}
                onChange={update(index, 'grade')}
                error={errors[index]?.grade}
                placeholder="8.6 CGPA"
              />
              <Input
                label="Start year"
                type="number"
                min="1900"
                max="2200"
                value={row.startYear}
                onChange={update(index, 'startYear')}
                error={errors[index]?.startYear}
                placeholder="2019"
              />
              <Input
                label="End year"
                type="number"
                min="1900"
                max="2200"
                value={row.endYear}
                onChange={update(index, 'endYear')}
                error={errors[index]?.endYear}
                hint="Leave blank if you are still studying"
                placeholder="2023"
              />
            </div>
          </div>
        ))}

        <Button variant="secondary" onClick={addRow} disabled={rows.length >= 10}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          Add another
        </Button>
      </div>

      <StepFooter
        onBack={onBack}
        onSkip={onSkip}
        onNext={handleSave}
        loading={saving}
        nextLabel={rows.some((r) => r.degree.trim()) ? 'Save & continue' : 'Continue'}
      />
    </div>
  )
}
