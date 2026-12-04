import { useEffect, useState } from 'react'
import { Link2 } from 'lucide-react'
import Input from '../../../components/ui/Input'
import Button from '../../../components/ui/Button'
import ErrorMessage from '../../../components/ui/ErrorMessage'
import ResumeFileUpload from '../../../components/ResumeFileUpload'
import { useCandidateProfile } from '../../../hooks/useCandidateProfile'
import { updateCandidateProfile } from '../../../api/profileApi'
import StepFooter from './StepFooter'

/**
 * Step 4 — the resume, by upload or by link.
 *
 * <p>Two ways in on purpose. Most candidates have a file to hand, but plenty
 * of people keep a CV on LinkedIn or a personal site and would rather not
 * upload a copy that then goes stale — and the profile already supported the
 * link before upload existed, so dropping it would remove a working option.</p>
 */
export default function ResumeStep({ onNext, onBack }) {
  const { profile, refresh } = useCandidateProfile()

  const [link, setLink] = useState('')
  const [linkError, setLinkError] = useState(null)
  const [linkSaved, setLinkSaved] = useState(false)
  const [busy, setBusy] = useState(false)
  const [serverError, setServerError] = useState(null)

  // The profile arrives after first paint, so the link is seeded from the
  // response rather than from the initial (empty) render.
  useEffect(() => {
    setLink(profile?.resumeLink || '')
  }, [profile?.resumeLink])

  const resume = profile?.resumeFileName
    ? { name: profile.resumeFileName, size: profile.resumeSizeBytes }
    : null

  async function handleSaveLink() {
    setServerError(null)
    setLinkError(null)
    const value = link.trim()
    if (value && !/^https?:\/\//i.test(value)) {
      setLinkError('Link must start with http:// or https://')
      return
    }

    setBusy(true)
    try {
      await updateCandidateProfile({ resumeLink: value || null })
      // Saves only — advancing is the footer's job. Doing both here would
      // mean the candidate never sees the confirmation and cannot tell that
      // the link was accepted.
      await refresh()
      setLinkSaved(true)
    } catch (err) {
      setServerError(err)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div>
      <p className="text-sm text-slate-500">
        Recruiters are far more likely to open a resume they do not have to ask
        for. Upload a file, or link one you already host.
      </p>

      {serverError && (
        <div className="mt-4">
          <ErrorMessage error={serverError} />
        </div>
      )}

      <ResumeFileUpload resume={resume} onChanged={refresh} />

      {/* Hosted link — the alternative path */}
      <div className="mt-5 rounded-xl border border-line p-4">
        <label
          htmlFor="resume-link"
          className="mb-1.5 flex items-center gap-1.5 text-sm font-medium text-slate-700"
        >
          <Link2 className="h-4 w-4 text-slate-400" aria-hidden="true" />
          Or link to a resume hosted online
        </label>
        <Input
          id="resume-link"
          type="url"
          value={link}
          onChange={(e) => {
            setLink(e.target.value)
            setLinkSaved(false)
            setLinkError(null)
          }}
          error={linkError}
          placeholder="https://drive.google.com/…"
        />
        <Button
          variant="secondary"
          size="sm"
          className="mt-3"
          loading={busy}
          onClick={handleSaveLink}
        >
          Save link
        </Button>
        {linkSaved && (
          <p className="mt-2 text-xs font-medium text-green-700" role="status">
            Link saved.
          </p>
        )}
      </div>

      <StepFooter onBack={onBack} onNext={onNext} nextLabel="Finish setup" />
    </div>
  )
}
