import { Check, Minus } from 'lucide-react'
import { matchTone } from '../utils/format'

const COMPONENTS = [
  ['skillsScore', 'Skills'],
  ['experienceScore', 'Experience'],
  ['locationScore', 'Location'],
  ['salaryScore', 'Salary'],
  ['workModeScore', 'Work mode'],
]

/**
 * "How well do I fit this job" for a signed-in candidate.
 * `match` is the API's MatchResult: score, matchedSkills[], missingSkills[]
 * and per-component scores. A null component means "not evaluable" (one side
 * never supplied the data), so it is simply not shown.
 */
export default function MatchPanel({ match }) {
  if (!match) return null
  const tone = matchTone(match.score)
  const matched = match.matchedSkills || []
  const missing = match.missingSkills || []
  const total = matched.length + missing.length
  const parts = COMPONENTS.filter(([key]) => match[key] != null)

  return (
    <section
      aria-labelledby="match-heading"
      className="rounded-xl border border-line bg-surface p-6 shadow-card"
    >
      <div className="flex flex-wrap items-center gap-5">
        <div
          className="grid h-20 w-20 shrink-0 place-items-center rounded-full"
          style={{
            background: `conic-gradient(var(--color-brand-500) ${match.score * 3.6}deg, #e2e8f0 0)`,
          }}
        >
          <div className="grid h-[68px] w-[68px] place-items-center rounded-full bg-surface">
            <span className={`font-display text-2xl font-bold tabular-nums ${tone.text}`}>
              {match.score}
              <span className="text-sm">%</span>
            </span>
          </div>
        </div>
        <div className="min-w-0 flex-1">
          <h2 id="match-heading" className="text-lg font-bold text-ink-900">
            {tone.label} for your profile
          </h2>
          {total > 0 && (
            <p className="mt-1 text-sm text-slate-600">
              You have {matched.length} of the {total} required skills.
            </p>
          )}
        </div>
      </div>

      {(matched.length > 0 || missing.length > 0) && (
        <div className="mt-5 grid gap-4 sm:grid-cols-2">
          <div>
            <p className="text-sm font-semibold text-slate-900">You have</p>
            <ul className="mt-2 flex flex-wrap gap-1.5">
              {matched.length === 0 && <li className="text-sm text-slate-400">None yet</li>}
              {matched.map((s) => (
                <li
                  key={s}
                  className="inline-flex items-center gap-1 rounded-md bg-brand-50 px-2 py-1 text-xs
                    font-medium text-brand-700 ring-1 ring-inset ring-brand-200"
                >
                  <Check className="h-3 w-3" aria-hidden="true" />
                  {s}
                </li>
              ))}
            </ul>
          </div>
          <div>
            <p className="text-sm font-semibold text-slate-900">To add or learn</p>
            <ul className="mt-2 flex flex-wrap gap-1.5">
              {missing.length === 0 && <li className="text-sm text-slate-400">Nothing missing</li>}
              {missing.map((s) => (
                <li
                  key={s}
                  className="inline-flex items-center gap-1 rounded-md border border-dashed
                    border-slate-300 px-2 py-1 text-xs font-medium text-slate-600"
                >
                  <Minus className="h-3 w-3" aria-hidden="true" />
                  {s}
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}

      {parts.length > 0 && (
        <dl className="mt-5 grid gap-x-8 gap-y-3 border-t border-line pt-4 sm:grid-cols-2">
          {parts.map(([key, label]) => {
            const v = Math.round(match[key])
            return (
              <div key={key}>
                <div className="flex items-baseline justify-between text-sm">
                  <dt className="text-slate-600">{label}</dt>
                  <dd className="font-medium tabular-nums text-slate-800">{v}%</dd>
                </div>
                <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-slate-100">
                  <div
                    className={`h-full rounded-full ${matchTone(v).bar}`}
                    style={{ width: `${v}%` }}
                  />
                </div>
              </div>
            )
          })}
        </dl>
      )}
    </section>
  )
}
