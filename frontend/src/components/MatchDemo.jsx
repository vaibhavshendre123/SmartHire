import { useMemo, useState } from 'react'
import { Check, Plus } from 'lucide-react'
import { matchTone } from '../utils/format'

/**
 * Interactive sample of what SmartHire does: tap the skills you have and the
 * sample jobs re-rank by how much of each job's required skill list you cover.
 *
 * Clearly labelled as a sample. The real score (MatchResult on the API) also
 * weighs experience, location, salary and work mode.
 */

const SKILLS = ['Java', 'Spring Boot', 'MySQL', 'React', 'SQL', 'Docker', 'AWS', 'Testing']

const JOBS = [
  { id: 'j1', title: 'Java Backend Developer', company: 'Northwind Labs', skills: ['Java', 'Spring Boot', 'MySQL', 'REST'] },
  { id: 'j2', title: 'Full Stack Developer', company: 'Brightpath Tech', skills: ['React', 'Node.js', 'SQL', 'Docker'] },
  { id: 'j3', title: 'DevOps Engineer', company: 'Cloudnine Soft', skills: ['AWS', 'Docker', 'Kubernetes', 'Linux'] },
  { id: 'j4', title: 'QA Automation Engineer', company: 'Orbit Systems', skills: ['Testing', 'Selenium', 'Java'] },
]

export default function MatchDemo() {
  const [picked, setPicked] = useState(['Java', 'Spring Boot', 'MySQL', 'SQL'])

  const ranked = useMemo(() => {
    const have = new Set(picked)
    return JOBS.map((j) => {
      const hit = j.skills.filter((s) => have.has(s))
      return { ...j, hit, score: Math.round((hit.length / j.skills.length) * 100) }
    }).sort((a, b) => b.score - a.score)
  }, [picked])

  function toggle(skill) {
    setPicked((p) => (p.includes(skill) ? p.filter((s) => s !== skill) : [...p, skill]))
  }

  return (
    <div className="rounded-2xl bg-white p-5 shadow-raised ring-1 ring-slate-200 sm:p-6">
      <p className="font-display text-lg font-bold text-ink-900">Which skills do you have?</p>
      <p className="mt-1 text-sm text-slate-500">Tap to add or remove. Jobs re-rank instantly.</p>

      <div className="mt-4 flex flex-wrap gap-2" role="group" aria-label="Your skills">
        {SKILLS.map((s) => {
          const on = picked.includes(s)
          return (
            <button
              key={s}
              type="button"
              onClick={() => toggle(s)}
              aria-pressed={on}
              className={`inline-flex h-8 items-center gap-1 rounded-full border px-3 text-sm font-medium
                transition-colors ${
                  on
                    ? 'border-brand-600 bg-brand-600 text-white'
                    : 'border-slate-300 bg-white text-slate-600 hover:border-brand-300 hover:text-brand-700'
                }`}
            >
              {on ? <Check className="h-3.5 w-3.5" aria-hidden="true" /> : <Plus className="h-3.5 w-3.5" aria-hidden="true" />}
              {s}
            </button>
          )
        })}
      </div>

      <ol className="mt-5 divide-y divide-line border-t border-line" aria-live="polite">
        {ranked.map((j) => {
          const tone = matchTone(j.score)
          return (
            <li key={j.id} className="py-3.5">
              <div className="flex items-baseline justify-between gap-3">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-slate-900">{j.title}</p>
                  <p className="truncate text-xs text-slate-500">{j.company}</p>
                </div>
                <p className={`shrink-0 font-display text-xl font-bold tabular-nums ${tone.text}`}>
                  {j.score}%
                </p>
              </div>
              <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-slate-100">
                <div
                  className={`h-full rounded-full transition-[width] duration-500 ease-out ${tone.bar}`}
                  style={{ width: `${j.score}%` }}
                />
              </div>
              <p className="mt-2 flex flex-wrap gap-1.5">
                {j.skills.map((s) => (
                  <span
                    key={s}
                    className={`rounded px-1.5 py-0.5 text-[11px] font-medium ${
                      j.hit.includes(s) ? 'bg-brand-50 text-brand-700' : 'bg-slate-100 text-slate-500'
                    }`}
                  >
                    {s}
                  </span>
                ))}
              </p>
            </li>
          )
        })}
      </ol>

      <p className="mt-1 border-t border-line pt-3 text-xs text-slate-400">
        Sample jobs. Real scores also weigh experience, location, salary and work mode.
      </p>
    </div>
  )
}
