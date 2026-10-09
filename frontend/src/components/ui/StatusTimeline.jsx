import { formatDate } from '../../utils/format'

/**
 * Application progress timeline.
 *
 * Driven purely by the real ApplicationStatus from the backend:
 *   APPLIED | SHORTLISTED | REJECTED | OFFERED
 *
 * Nothing is fabricated — a candidate who has only applied sees the later
 * steps as pending, and a rejection replaces them with a terminal step.
 */
const FLOW = [
  { key: 'applied', label: 'Applied' },
  { key: 'shortlisted', label: 'Shortlisted' },
  { key: 'offer', label: 'Offer' },
]

function buildSteps(status) {
  switch (status) {
    case 'OFFERED':
      return FLOW.map((s) => ({ ...s, state: 'done' }))
    case 'SHORTLISTED':
      return FLOW.map((s, i) => ({ ...s, state: i < 2 ? 'done' : 'next' }))
    case 'REJECTED':
      return [
        { key: 'applied', label: 'Applied', state: 'done' },
        { key: 'rejected', label: 'Not selected', state: 'rejected' },
      ]
    case 'APPLIED':
    case 'PENDING':
    default:
      return FLOW.map((s, i) => ({ ...s, state: i === 0 ? 'done' : 'next' }))
  }
}

const DOT = {
  done: 'bg-brand-600 ring-brand-100',
  rejected: 'bg-red-500 ring-red-100',
  next: 'bg-slate-200 ring-slate-100',
}

const TEXT = {
  done: 'text-slate-700',
  rejected: 'text-red-600',
  next: 'text-slate-400',
}

export default function StatusTimeline({
  status,
  appliedAt,
  variant = 'full',
  className = '',
}) {
  const steps = buildSteps(status)
  const n = steps.length
  const lastIndex = steps.reduce((acc, s, i) => (s.state === 'done' ? i : acc), 0)

  /* Compact: three/four dots with a screen-reader summary. */
  if (variant === 'compact') {
    return (
      <div className={`flex items-center gap-1.5 ${className}`}>
        {steps.map((s) => (
          <span
            key={s.key}
            className={`h-2 w-2 rounded-full ring-2 ${DOT[s.state]}`}
          />
        ))}
        <span className="sr-only">{describe(status)}</span>
      </div>
    )
  }

  const inset = `${((0.5 / n) * 100).toFixed(2)}%`
  const fillWidth = n > 1 ? (lastIndex / (n - 1)) * 100 : 0

  return (
    <div className={className}>
      <div className="relative">
        {/* Connector track */}
        <span
          className="absolute top-[7px] h-0.5 rounded-full bg-slate-200"
          style={{ left: inset, right: inset }}
          aria-hidden="true"
        />
        {/* Completed portion */}
        <span
          className="absolute top-[7px] h-0.5 rounded-full bg-brand-600"
          style={{ left: inset, width: `${fillWidth}%`, maxWidth: `calc(100% - ${inset} - ${inset})` }}
          aria-hidden="true"
        />

        <ol
          className="relative grid gap-2"
          style={{ gridTemplateColumns: `repeat(${n}, minmax(0, 1fr))` }}
          aria-label={describe(status)}
        >
          {steps.map((s) => (
            <li key={s.key} className="flex flex-col items-center text-center">
              <span
                className={`h-4 w-4 rounded-full ring-4 ${DOT[s.state]}`}
                aria-hidden="true"
              />
              <span
                className={`mt-2 text-xs font-medium leading-tight ${TEXT[s.state]}`}
              >
                {s.label}
              </span>
              {s.key === 'applied' && appliedAt && (
                <span className="mt-0.5 text-[11px] text-slate-400">
                  {formatDate(appliedAt)}
                </span>
              )}
            </li>
          ))}
        </ol>
      </div>
    </div>
  )
}

function describe(status) {
  switch (status) {
    case 'OFFERED':
      return 'Application progress: offer extended'
    case 'SHORTLISTED':
      return 'Application progress: shortlisted, awaiting decision'
    case 'REJECTED':
      return 'Application progress: not selected'
    case 'PENDING':
    case 'APPLIED':
      return 'Application progress: submitted, awaiting review'
    default:
      return 'Application progress'
  }
}
