import { Bookmark } from 'lucide-react'
import useSavedJobs from '../hooks/useSavedJobs'

/** Bookmark toggle. `label` shows the text variant used on the job page. */
export default function SaveJobButton({ jobId, label = false, className = '' }) {
  const { isSaved, toggle } = useSavedJobs()
  const saved = isSaved(jobId)

  return (
    <button
      type="button"
      onClick={() => toggle(jobId)}
      aria-pressed={saved}
      aria-label={saved ? 'Remove from saved jobs' : 'Save job'}
      className={`inline-flex items-center justify-center gap-2 rounded-lg text-sm
        font-medium transition-colors ${
          label
            ? 'h-11 w-full border border-slate-300 bg-white px-4 hover:bg-slate-50'
            : 'h-9 w-9 hover:bg-slate-100'
        } ${saved ? 'text-brand-700' : 'text-slate-500'} ${className}`}
    >
      <Bookmark
        className="h-4.5 w-4.5"
        fill={saved ? 'currentColor' : 'none'}
        aria-hidden="true"
      />
      {label && (saved ? 'Saved' : 'Save job')}
    </button>
  )
}
