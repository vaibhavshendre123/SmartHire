import { useEffect, useState } from 'react'
import {
  Building2,
  BadgeCheck,
  ShieldAlert,
  Mail,
  MapPin,
  Plus,
  Trash2,
  Upload,
  FileCheck2,
} from 'lucide-react'
import Card from '../ui/Card'
import Input from '../ui/Input'
import Select from '../ui/Select'
import Button from '../ui/Button'
import ErrorMessage from '../ui/ErrorMessage'
import {
  getCompany,
  saveCompany,
  uploadCertificate,
  deleteCertificate,
  requestVerificationCode,
  confirmVerificationCode,
} from '../../api/companyApi'

const BANDS = [
  { value: '', label: 'Prefer not to say' },
  { value: 'SOLO', label: 'Just me' },
  { value: 'SMALL', label: '2–10 employees' },
  { value: 'MEDIUM', label: '11–50 employees' },
  { value: 'LARGE', label: '51–200 employees' },
  { value: 'ENTERPRISE', label: '201+ employees' },
]

const CERT_TYPES = ['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png']

const EMPTY_FORM = {
  legalName: '',
  displayName: '',
  website: '',
  industry: '',
  employeeCountBand: '',
  foundedYear: '',
  about: '',
  registrationNumber: '',
  verificationEmail: '',
  services: '',
}

const EMPTY_LOCATION = { city: '', state: '', country: '', headQuarters: false }

function formatBytes(bytes) {
  if (bytes == null) return ''
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

/**
 * Structured company details and domain verification.
 *
 * <h2>Why this form is long</h2>
 *
 * <p>Because a single "company name" text box is what this replaces. Every
 * field here is something a reviewer — or a candidate deciding whether to
 * apply — can check: a legal name, a registration number, a website, where
 * the offices are, what the company does. Collecting them is the difference
 * between a company the system knows about and one somebody merely claimed.</p>
 *
 * <h2>Editing does not change verification</h2>
 *
 * <p>The status banner is independent of the form on purpose. Correcting a
 * typo in the About text must not cost a verified company its standing, and
 * typing a registration number must not grant one — status only moves when
 * something is proved, which happens in the verification block below.</p>
 */
export default function CompanySetup() {
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState(null)
  const [company, setCompany] = useState(null)
  const [form, setForm] = useState(EMPTY_FORM)
  const [locations, setLocations] = useState([{ ...EMPTY_LOCATION, headQuarters: true }])
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [saved, setSaved] = useState(false)

  // Verification state
  const [code, setCode] = useState('')
  const [codeSent, setCodeSent] = useState(null)
  const [verifying, setVerifying] = useState(false)
  const [verifyMessage, setVerifyMessage] = useState(null)

  async function load() {
    setLoading(true)
    setLoadError(null)
    try {
      const data = await getCompany()
      setCompany(data)
      if (data) {
        setForm({
          legalName: data.legalName || '',
          displayName: data.displayName || '',
          website: data.website || '',
          industry: data.industry || '',
          employeeCountBand: data.employeeCountBand || '',
          foundedYear: data.foundedYear != null ? String(data.foundedYear) : '',
          about: data.about || '',
          registrationNumber: data.registrationNumber || '',
          verificationEmail: data.verificationEmail || '',
          services: (data.services || []).join(', '),
        })
        setLocations(
          data.locations?.length
            ? data.locations.map((l) => ({ ...l }))
            : [{ ...EMPTY_LOCATION, headQuarters: true }],
        )
      }
    } catch (err) {
      setLoadError(err)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const update = (key) => (e) => {
    setForm((f) => ({ ...f, [key]: e.target.value }))
    setErrors((prev) => ({ ...prev, [key]: undefined }))
    setSaved(false)
  }

  const updateLocation = (index, key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value
    setLocations((prev) =>
      prev.map((row, i) => (i === index ? { ...row, [key]: value } : row)),
    )
  }

  function validate() {
    const next = {}
    if (!form.legalName.trim()) next.legalName = 'Legal name is required'
    if (!form.displayName.trim()) next.displayName = 'Display name is required'
    if (form.website && !/^https?:\/\//i.test(form.website.trim()))
      next.website = 'Must start with http:// or https://'
    if (form.verificationEmail && !/^\S+@\S+\.\S+$/.test(form.verificationEmail.trim()))
      next.verificationEmail = 'Enter a valid email address'
    if (form.foundedYear) {
      const y = Number(form.foundedYear)
      if (Number.isNaN(y) || y < 1800 || y > 2200)
        next.foundedYear = 'Enter a year between 1800 and 2200'
    }
    locations.forEach((row, index) => {
      if (!row.city?.trim() && !row.country?.trim()) return
      if (!row.city?.trim()) next[`loc-${index}-city`] = 'City is required'
      if (!row.country?.trim()) next[`loc-${index}-country`] = 'Country is required'
    })
    return next
  }

  async function handleSubmit(e) {
    e.preventDefault()
    setServerError(null)
    setSaved(false)

    const validation = validate()
    if (Object.keys(validation).length > 0) {
      setErrors(validation)
      return
    }

    const payload = {
      ...form,
      legalName: form.legalName.trim(),
      displayName: form.displayName.trim(),
      website: form.website.trim() || null,
      industry: form.industry.trim() || null,
      employeeCountBand: form.employeeCountBand || null,
      foundedYear: form.foundedYear ? Number(form.foundedYear) : null,
      about: form.about.trim() || null,
      registrationNumber: form.registrationNumber.trim() || null,
      verificationEmail: form.verificationEmail.trim() || null,
      services: form.services
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean),
      locations: locations
        .filter((row) => row.city?.trim() && row.country?.trim())
        .map((row) => ({
          city: row.city.trim(),
          state: row.state?.trim() || null,
          country: row.country.trim(),
          headQuarters: Boolean(row.headQuarters),
        })),
    }

    setSaving(true)
    try {
      const result = await saveCompany(payload)
      setCompany(result)
      setSaved(true)
      setServerError(null)
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  async function handleCertificate(file) {
    if (!file) return
    setServerError(null)
    const ext = file.name.split('.').pop()?.toLowerCase() || ''
    if (!CERT_TYPES.includes(ext)) {
      setServerError(new Error(`Unsupported file type. Use one of: ${CERT_TYPES.join(', ')}`))
      return
    }
    if (file.size > 5 * 1024 * 1024) {
      setServerError(new Error('That file is over 5 MB. Try a smaller one.'))
      return
    }
    setSaving(true)
    try {
      setCompany(await uploadCertificate(file))
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  async function handleRemoveCertificate() {
    setServerError(null)
    setSaving(true)
    try {
      setCompany(await deleteCertificate())
    } catch (err) {
      setServerError(err)
    } finally {
      setSaving(false)
    }
  }

  async function handleRequestCode() {
    setServerError(null)
    setVerifyMessage(null)
    setVerifying(true)
    try {
      const state = await requestVerificationCode()
      setCodeSent(state)
      setCode('')
      setVerifyMessage({
        kind: 'info',
        text: `Code sent to ${state.sentTo}. It expires in 15 minutes.`,
      })
    } catch (err) {
      setServerError(err)
    } finally {
      setVerifying(false)
    }
  }

  async function handleConfirmCode(e) {
    e.preventDefault()
    setServerError(null)
    setVerifyMessage(null)
    setVerifying(true)
    try {
      const state = await confirmVerificationCode(code.trim())
      setCodeSent(state)
      setCode('')
      if (state.verified) {
        setVerifyMessage({
          kind: 'success',
          text: 'Company verified. You can publish jobs now.',
        })
        // Refresh so the banner and canPublishJobs reflect the new status.
        const data = await getCompany()
        setCompany(data)
      }
    } catch (err) {
      setServerError(err)
    } finally {
      setVerifying(false)
    }
  }

  /* ------------------------------- States ------------------------------- */

  if (loading) {
    return (
      <Card>
        <div className="h-4 w-40 animate-pulse rounded bg-slate-200" />
        <div className="mt-4 h-11 w-full rounded-lg bg-slate-100" />
        <div className="mt-4 h-11 w-full rounded-lg bg-slate-100" />
      </Card>
    )
  }

  if (loadError) {
    return (
      <Card>
        <ErrorMessage error={loadError} onRetry={load} />
      </Card>
    )
  }

  const status = company?.verificationStatus || 'NONE'

  return (
    <div className="mt-6 space-y-6">
      {/* ---------------------------- Verification --------------------------- */}
      <Card>
        <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
          <BadgeCheck className="h-4 w-4 text-slate-400" aria-hidden="true" />
          Verification
        </div>

        {company ? (
          <>
            {status === 'DOMAIN_VERIFIED' || status === 'VERIFIED' ? (
              <div
                className="mt-4 flex items-start gap-2.5 rounded-lg border
                  border-green-200 bg-green-50 px-4 py-3"
                role="status"
              >
                <BadgeCheck className="mt-0.5 h-4 w-4 shrink-0 text-green-600" aria-hidden="true" />
                <div className="text-sm text-green-800">
                  <p className="font-medium">
                    {status === 'VERIFIED' ? 'Company verified' : 'Company domain verified'}
                  </p>
                  <p className="mt-0.5 text-green-700">
                    Your company can publish jobs. This was proved by receiving a code
                    at your company email address.
                  </p>
                </div>
              </div>
            ) : status === 'REJECTED' ? (
              <div
                className="mt-4 flex items-start gap-2.5 rounded-lg border
                  border-red-200 bg-red-50 px-4 py-3"
                role="alert"
              >
                <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />
                <div className="text-sm text-red-800">
                  <p className="font-medium">Verification declined</p>
                  {company.rejectionReason && (
                    <p className="mt-0.5">{company.rejectionReason}</p>
                  )}
                </div>
              </div>
            ) : (
              <>
                <p className="mt-3 text-sm text-slate-600">
                  Your company is <strong>unverified</strong>. You can draft jobs, but
                  publishing waits until you prove control of a company email address —
                  that is what keeps anyone from claiming to be any company.
                </p>

                <div className="mt-4 rounded-lg border border-slate-200 bg-slate-50 p-4">
                  <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
                    <Mail className="h-4 w-4 text-slate-400" aria-hidden="true" />
                    Verify by company email
                  </div>

                  {!codeSent ? (
                    <div className="mt-3 flex flex-wrap items-center gap-3">
                      <p className="text-xs text-slate-500">
                        We send a 6-digit code to{' '}
                        <strong className="text-slate-700">
                          {company.verificationEmail || 'your verification email'}
                        </strong>
                        .{!company.verificationEmail && ' Save one below first.'}
                      </p>
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={handleRequestCode}
                        loading={verifying}
                        disabled={!company.verificationEmail}
                      >
                        Send code
                      </Button>
                    </div>
                  ) : (
                    <form onSubmit={handleConfirmCode} className="mt-3 flex flex-wrap items-end gap-3">
                      <Input
                        label="6-digit code"
                        value={code}
                        onChange={(e) => setCode(e.target.value)}
                        placeholder="123456"
                        inputMode="numeric"
                        autoComplete="one-time-code"
                        maxLength={6}
                        className="w-40"
                        hint={`${codeSent.attemptsRemaining} attempts left`}
                      />
                      <Button type="submit" size="sm" loading={verifying} disabled={code.length !== 6}>
                        Verify
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        onClick={handleRequestCode}
                        loading={verifying}
                      >
                        Resend
                      </Button>
                    </form>
                  )}
                </div>
              </>
            )}

            {verifyMessage && (
              <p
                role="status"
                className={`mt-3 text-sm font-medium ${
                  verifyMessage.kind === 'success' ? 'text-green-700' : 'text-slate-600'
                }`}
              >
                {verifyMessage.text}
              </p>
            )}
          </>
        ) : (
          <p className="mt-3 text-sm text-slate-600">
            Save your company details below to start verification.
          </p>
        )}
      </Card>

      {/* --------------------------- Structured setup ------------------------ */}
      <Card>
        <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
          <Building2 className="h-4 w-4 text-slate-400" aria-hidden="true" />
          Company details
        </div>

        {serverError && (
          <div className="mt-4">
            <ErrorMessage error={serverError} />
          </div>
        )}
        {saved && (
          <p
            role="status"
            className="mt-4 rounded-lg border border-green-200 bg-green-50 px-4 py-3
              text-sm text-green-800"
          >
            Company details saved.
          </p>
        )}

        <form onSubmit={handleSubmit} noValidate className="mt-4 space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Legal name"
              required
              value={form.legalName}
              onChange={update('legalName')}
              error={errors.legalName}
              placeholder="Acme Technologies Pvt Ltd"
            />
            <Input
              label="Display name"
              required
              value={form.displayName}
              onChange={update('displayName')}
              error={errors.displayName}
              placeholder="Acme Technologies"
              hint="What candidates see on job cards."
            />
            <Input
              label="Website"
              value={form.website}
              onChange={update('website')}
              error={errors.website}
              placeholder="https://acme.com"
            />
            <Input
              label="Industry"
              value={form.industry}
              onChange={update('industry')}
              error={errors.industry}
              placeholder="Cloud infrastructure"
            />
            <Select
              label="Company size"
              value={form.employeeCountBand}
              onChange={update('employeeCountBand')}
              error={errors.employeeCountBand}
            >
              {BANDS.map((b) => (
                <option key={b.value} value={b.value}>
                  {b.label}
                </option>
              ))}
            </Select>
            <Input
              label="Founded"
              type="number"
              min="1800"
              max="2200"
              value={form.foundedYear}
              onChange={update('foundedYear')}
              error={errors.foundedYear}
              placeholder="2016"
            />
            <Input
              label="Registration / CIN number"
              value={form.registrationNumber}
              onChange={update('registrationNumber')}
              error={errors.registrationNumber}
              placeholder="U12345MH2016PTC000000"
              hint="Optional — helps reviewers match your certificate."
            />
            <Input
              label="Verification email"
              type="email"
              value={form.verificationEmail}
              onChange={update('verificationEmail')}
              error={errors.verificationEmail}
              placeholder="hiring@acme.com"
              hint="Codes are sent here. Use an address on your own domain."
            />
            <Input
              label="What you do"
              value={form.services}
              onChange={update('services')}
              error={errors.services}
              placeholder="Cloud infrastructure, Developer tools"
              hint="Comma separated tags."
              className="sm:col-span-2"
            />
            <label className="sm:col-span-2 block">
              <span className="mb-1.5 block text-sm font-medium text-slate-700">
                About
              </span>
              <textarea
                value={form.about}
                onChange={update('about')}
                rows={4}
                maxLength={2000}
                placeholder="What the company builds, who it serves, and why someone should work here."
                className="w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5
                  text-sm text-slate-900 transition-colors hover:border-slate-400
                  focus:outline-none focus:ring-2 focus:ring-brand-500/40"
              />
            </label>
          </div>

          {/* Locations */}
          <div className="border-t border-line pt-5">
            <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
              <MapPin className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Locations
            </div>
            <div className="mt-3 space-y-3">
              {locations.map((row, index) => (
                <div
                  key={index}
                  className="grid gap-3 rounded-lg border border-slate-200 bg-slate-50/60
                    p-3 sm:grid-cols-[1fr_1fr_1fr_auto]"
                >
                  <Input
                    label="City"
                    value={row.city}
                    onChange={updateLocation(index, 'city')}
                    error={errors[`loc-${index}-city`]}
                    placeholder="Pune"
                  />
                  <Input
                    label="State / region"
                    value={row.state || ''}
                    onChange={updateLocation(index, 'state')}
                    placeholder="Maharashtra"
                  />
                  <Input
                    label="Country"
                    value={row.country}
                    onChange={updateLocation(index, 'country')}
                    error={errors[`loc-${index}-country`]}
                    placeholder="India"
                  />
                  <div className="flex items-end gap-3 pb-2">
                    <label className="flex items-center gap-1.5 text-xs text-slate-600">
                      <input
                        type="checkbox"
                        checked={Boolean(row.headQuarters)}
                        onChange={updateLocation(index, 'headQuarters')}
                        className="h-4 w-4 rounded border-slate-300 text-brand-600
                          focus:ring-brand-500/40"
                      />
                      HQ
                    </label>
                    {locations.length > 1 && (
                      <button
                        type="button"
                        aria-label={`Remove location ${index + 1}`}
                        onClick={() =>
                          setLocations((prev) => prev.filter((_, i) => i !== index))
                        }
                        className="grid h-8 w-8 place-items-center rounded-md text-slate-400
                          transition-colors hover:bg-red-50 hover:text-red-600"
                      >
                        <Trash2 className="h-4 w-4" aria-hidden="true" />
                      </button>
                    )}
                  </div>
                </div>
              ))}
              <Button
                variant="secondary"
                size="sm"
                onClick={() => setLocations((prev) => [...prev, { ...EMPTY_LOCATION }])}
                disabled={locations.length >= 20}
              >
                <Plus className="h-4 w-4" aria-hidden="true" />
                Add a branch
              </Button>
            </div>
          </div>

          {/* Certificate */}
          <div className="border-t border-line pt-5">
            <div className="flex items-center gap-2 text-sm font-medium text-slate-700">
              <FileCheck2 className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Registration certificate
            </div>
            <p className="mt-1 text-xs text-slate-500">
              Optional now, and what a reviewer checks to grant full verification.
            </p>
            {company?.certificateFileName ? (
              <div className="mt-3 flex flex-wrap items-center gap-3 rounded-lg border
                border-green-200 bg-green-50 px-4 py-3">
                <FileCheck2 className="h-4 w-4 text-green-600" aria-hidden="true" />
                <span className="text-sm text-green-800">
                  {company.certificateFileName}{' '}
                  <span className="text-green-600">
                    ({formatBytes(company.certificateSizeBytes)})
                  </span>
                </span>
                <Button variant="danger" size="sm" onClick={handleRemoveCertificate} loading={saving}>
                  Remove
                </Button>
              </div>
            ) : (
              <div className="mt-3 flex flex-wrap items-center gap-3">
                <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg
                  border border-slate-300 bg-white px-4 py-2 text-sm font-medium
                  text-slate-700 transition-colors hover:bg-slate-50">
                  <Upload className="h-4 w-4" aria-hidden="true" />
                  Upload certificate
                  <input
                    type="file"
                    accept=".pdf,.doc,.docx,.jpg,.jpeg,.png"
                    className="sr-only"
                    onChange={(e) => {
                      handleCertificate(e.target.files?.[0])
                      e.target.value = ''
                    }}
                  />
                </label>
                <span className="text-xs text-slate-400">PDF, DOC, DOCX, JPG or PNG — up to 5 MB</span>
              </div>
            )}
          </div>

          <div className="flex items-center gap-3 border-t border-line pt-5">
            <Button type="submit" loading={saving}>
              Save company details
            </Button>
            {company && (
              <span className="text-xs text-slate-400">
                Editing details does not change your verification status.
              </span>
            )}
          </div>
        </form>
      </Card>
    </div>
  )
}
