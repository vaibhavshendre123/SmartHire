import { useState } from 'react'
import { Plus, Trash2, Briefcase } from 'lucide-react'
import Input from '../../../components/ui/Input'
import Select from '../../../components/ui/Select'
import Button from '../../../components/ui/Button'
import ErrorMessage from '../../../components/ui/ErrorMessage'
import { saveExperience } from '../../../api/onboardingApi'
import StepFooter from './StepFooter'

const TYPES = [
  { value: 'INTERNSHIP', label: 'Internship' },
  { value: 'FULL_TIME', label: 'Full-time' },
  { value: 'PART_TIME', label: 'Part-time' },
  { value: 'CONTRACT', label: 'Contract' },
  { value: 'FREELANCE', label: 'Freelance' },
]

const EMPTY = {
  title: '',
  company: '',
  type: 'FULL_TIME',
  startDate: '',
  endDate: '',
  current: false,
  description: '',
}

/** Month inputs give "2024-06"; the API takes a full date. */
const toApiDate = (value) => (value ? `${value}-01` : null)
/** "...-01" is the only suffix we ever write, so it is safe to strip. */
const fromApiDate = (value) => (value ? String(value).slice(0, 7) : '')

/**
 * Step 3 — work history, internships included.
 *
 * <p>Internships are entries here rather than a separate section: the form is
 * identical apart from the type, and a candidate who did two internships
 * should not have to describe them twice in two places.</p>
 */
export default function ExperienceStep({ initialEntries, onNext, onSkip, onBack }) {
  const [rows, setRows] = useState(() =>
    initialEntries.length > 0
      ? initialEntries.map((e) => ({
          id: e.id,
          title: e.title || '',
          company: e.company || '',
          type: e.type || 'FULL_TIME',
          startDate: fromApiDate(e.startDate),
          endDate: fromApiDate(e.endDate),
          current: Boolean(e.current),
          description: e.description || '',
        }))
      : [{ ...EMPTY }],
  )
  const [errors, setErrors] = useState({})
  const [serverError, setServerError] = useState(null)
  const [saving, setSaving] = useState(false)

  const update = (index, key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setRows((prev) =>
      prev.map((row, i) =>
        i === index
          ? // Ticking "I still work here" clears the end date, because the
            // server rejects the two together — better to do it here than to
            // surface an error the candidate cannot explain.
            key === 'current' && value
              ? { ...row, current: true, endDate: '' }
              : { ...row, [key]: value }
          : row,
      ),
    )
    setErrors((prev) => ({ ...prev, [index]: undefined }))
  }

  function addRow() {
    setRows((prev) => [...prev, { ...EMPTY }])
  }

  function removeRow(index) {
    setRows((prev) => prev.filter((_, i) => i !== index))
  }

  function validate() {
    const next = {}
    rows.forEach((row, index) => {
      const filled =
        row.title.trim() ||
        row.company.trim() ||
        row.startDate ||
        row.endDate ||
        row.description.trim()
      if (!filled) return

      const rowErrors = {}
      if (!row.title.trim()) rowErrors.title = 'Job title is required'
      if (!row.company.trim()) rowErrors.company = 'Company is required'
      if (row.startDate && row.endDate && row.endDate < row.startDate) {
        rowErrors.endDate = 'Cannot be earlier than the start date'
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
      .filter((row) => row.title.trim() && row.company.trim())
      .map((row) => ({
        title: row.title.trim(),
        company: row.company.trim(),
        type: row.type,
        startDate: toApiDate(row.startDate),
        endDate: row.current ? null : toApiDate(row.endDate),
        current: row.current,
        description: row.description.trim() || null,
      }))

    setSaving(true)
    setServerError(null)
    try {
      await saveExperience(entries)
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
        Roles, internships and contract work. Recruiters filter on this, and it
        is entirely optional — add what you have.
      </p>

      {serverError && (
        <div className="mt-4">
          <ErrorMessage error={serverError} />
        </div>
      )}

      <div className="mt-5 space-y-4">
        {rows.map((row, index) => (
          <div key={index} className="rounded-xl border border-line bg-slate-50/60 p-4">
            <div className="flex items-start justify-between gap-3">
              <span className="flex items-center gap-2 text-sm font-medium text-slate-700">
                <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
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
                label="Title"
                required
                value={row.title}
                onChange={update(index, 'title')}
                error={errors[index]?.title}
                placeholder="Software Development Intern"
              />
              <Input
                label="Company"
                required
                value={row.company}
                onChange={update(index, 'company')}
                error={errors[index]?.company}
                placeholder="Acme Technologies"
              />
              <Select
                label="Type"
                value={row.type}
                onChange={update(index, 'type')}
                error={errors[index]?.type}
              >
                {TYPES.map((t) => (
                  <option key={t.value} value={t.value}>
                    {t.label}
                  </option>
                ))}
              </Select>
              <div />
              <Input
                label="Start"
                type="month"
                value={row.startDate}
                onChange={update(index, 'startDate')}
                error={errors[index]?.startDate}
              />
              <Input
                label="End"
                type="month"
                value={row.endDate}
                onChange={update(index, 'endDate')}
                error={errors[index]?.endDate}
                disabled={row.current}
                hint={row.current ? 'You still work here' : 'Leave blank if current'}
              />
              <label className="flex items-center gap-2 text-sm text-slate-700 sm:col-span-2">
                <input
                  type="checkbox"
                  checked={row.current}
                  onChange={update(index, 'current')}
                  className="h-4 w-4 rounded border-slate-300 text-brand-600
                    focus:ring-brand-500/40"
                />
                I still work here
              </label>
            </div>
          </div>
        ))}

        <Button variant="secondary" onClick={addRow} disabled={rows.length >= 20}>
          <Plus className="h-4 w-4" aria-hidden="true" />
          Add another
        </Button>
      </div>

      <StepFooter
        onBack={onBack}
        onSkip={onSkip}
        onNext={handleSave}
        loading={saving}
        nextLabel={rows.some((r) => r.title.trim()) ? 'Save & continue' : 'Continue'}
      />
    </div>
  )
}
