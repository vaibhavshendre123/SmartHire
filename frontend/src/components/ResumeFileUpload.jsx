import { useRef, useState } from 'react'
import { Upload, FileText, Trash2, Download } from 'lucide-react'
import Button from './ui/Button'
import ErrorMessage from './ui/ErrorMessage'
import { uploadResume, deleteResume, downloadResume } from '../api/profileApi'

const MAX_BYTES = 5 * 1024 * 1024
const ALLOWED = ['pdf', 'doc', 'docx', 'txt', 'rtf']

function formatBytes(bytes) {
  if (bytes == null) return ''
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

/**
 * Upload, replace, download and remove a candidate's resume file.
 *
 * <p>Shared by the onboarding wizard and the profile page on purpose: two
 * implementations of "upload a resume" would drift, and the one that drifted
 * would be the one nobody tests — the rules about size and type live here
 * exactly once, mirroring what the server enforces.</p>
 *
 * <p>The client-side size and type checks are a courtesy, not a control: they
 * turn a rejected round-trip into an instant message. The server re-checks
 * both regardless, because anything the browser can be made to skip is
 * reachable with a direct API call.</p>
 *
 * @param {{name: string, size: number}|null} resume the current file, if any
 * @param {() => Promise<void>} onChanged called after a successful change so
 *        the caller can refetch its profile
 */
export default function ResumeFileUpload({ resume, onChanged }) {
  const fileInputRef = useRef(null)
  const [busy, setBusy] = useState(false)
  const [dragging, setDragging] = useState(false)
  const [error, setError] = useState(null)

  async function handleUpload(file) {
    if (!file) return
    setError(null)

    const extension = file.name.split('.').pop()?.toLowerCase() || ''
    if (!ALLOWED.includes(extension)) {
      setError(new Error(`Unsupported file type. Use one of: ${ALLOWED.join(', ')}`))
      return
    }
    if (file.size > MAX_BYTES) {
      setError(new Error('That file is over 5 MB. Try a smaller one.'))
      return
    }

    setBusy(true)
    try {
      await uploadResume(file)
      await onChanged?.()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  async function handleRemove() {
    setError(null)
    setBusy(true)
    try {
      await deleteResume()
      await onChanged?.()
    } catch (err) {
      setError(err)
    } finally {
      setBusy(false)
    }
  }

  async function handleDownload() {
    setError(null)
    try {
      const { url, name } = await downloadResume()
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = name
      anchor.click()
      // The blob stays allocated until the object URL is released, so
      // downloading the same file twice in a session leaks nothing.
      URL.revokeObjectURL(url)
    } catch (err) {
      setError(err)
    }
  }

  return (
    <div>
      {error && <ErrorMessage error={error} />}

      <div
        onDragOver={(e) => {
          e.preventDefault()
          setDragging(true)
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault()
          setDragging(false)
          handleUpload(e.dataTransfer.files?.[0])
        }}
        className={`mt-3 rounded-xl border-2 border-dashed p-6 text-center transition-colors
          ${dragging ? 'border-brand-500 bg-brand-50/50' : 'border-slate-300 bg-slate-50/40'}`}
      >
        {resume ? (
          <div className="flex flex-col items-center gap-3">
            <span className="grid h-11 w-11 place-items-center rounded-full bg-green-100 text-green-700">
              <FileText className="h-5 w-5" aria-hidden="true" />
            </span>
            <div>
              <p className="text-sm font-medium text-slate-900">{resume.name}</p>
              <p className="mt-0.5 text-xs text-slate-500">{formatBytes(resume.size)}</p>
            </div>
            <div className="flex items-center gap-2">
              <Button variant="secondary" size="sm" onClick={handleDownload}>
                <Download className="h-4 w-4" aria-hidden="true" />
                Download
              </Button>
              <Button variant="danger" size="sm" onClick={handleRemove} loading={busy}>
                <Trash2 className="h-4 w-4" aria-hidden="true" />
                Remove
              </Button>
            </div>
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="text-xs font-medium text-brand-700 hover:text-brand-800"
            >
              Replace with a different file
            </button>
          </div>
        ) : (
          <>
            <Upload className="mx-auto h-8 w-8 text-slate-400" aria-hidden="true" />
            <p className="mt-2 text-sm font-medium text-slate-700">
              Drag a file here, or
            </p>
            <Button
              variant="secondary"
              size="sm"
              className="mt-2"
              loading={busy}
              onClick={() => fileInputRef.current?.click()}
            >
              Browse files
            </Button>
            <p className="mt-2 text-xs text-slate-400">
              PDF, DOC, DOCX, TXT or RTF — up to 5 MB
            </p>
          </>
        )}

        <input
          ref={fileInputRef}
          type="file"
          accept=".pdf,.doc,.docx,.txt,.rtf"
          className="sr-only"
          onChange={(e) => {
            handleUpload(e.target.files?.[0])
            e.target.value = ''
          }}
        />
      </div>
    </div>
  )
}
