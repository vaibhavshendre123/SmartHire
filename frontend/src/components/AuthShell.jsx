import { Link } from 'react-router-dom'
import { CheckCircle2, Sparkles } from 'lucide-react'
import { LogoMark } from './Logo'

const POINTS = [
  'Search roles by skill and location',
  'A match score on every application',
  'Track each stage, from applied to offer',
]

/**
 * Two-column shell for Login and Register: a brand panel on large screens
 * and the form on the right. On small screens only the form is shown.
 */
export default function AuthShell({ children }) {
  return (
    <div className="grid min-h-[calc(100vh-4rem)] lg:grid-cols-[0.9fr_1.1fr]">
      <aside
        className="relative hidden overflow-hidden bg-slate-900 p-12 text-white lg:flex
          lg:flex-col lg:justify-between"
      >
        <div
          className="pointer-events-none absolute -left-24 -top-24 h-96 w-96 rounded-full
            bg-brand-600/40 blur-3xl"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute -bottom-32 -right-16 h-96 w-96 rounded-full
            bg-violet-600/30 blur-3xl"
          aria-hidden="true"
        />

        <Link to="/" className="relative inline-flex items-center gap-2.5" aria-label="SmartHire home">
          <LogoMark />
          <span className="text-lg font-semibold tracking-tight">SmartHire</span>
        </Link>

        <div className="relative">
          <span className="inline-flex items-center gap-2 rounded-full border border-white/15
            bg-white/5 px-3 py-1 text-xs font-medium text-brand-100">
            <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
            Skill-based matching
          </span>
          <h2 className="mt-5 text-3xl font-bold leading-tight tracking-tight xl:text-4xl">
            Your next role, or your next hire, starts here.
          </h2>
          <ul className="mt-8 space-y-3.5 text-sm text-slate-300">
            {POINTS.map((p) => (
              <li key={p} className="flex items-start gap-3">
                <CheckCircle2
                  className="mt-0.5 h-5 w-5 shrink-0 text-emerald-400"
                  aria-hidden="true"
                />
                {p}
              </li>
            ))}
          </ul>
        </div>

        <p className="relative text-xs text-slate-400">
          Candidates and recruiters get separate, protected dashboards.
        </p>
      </aside>

      <div className="flex items-center justify-center px-4 py-12 sm:px-6">
        <div className="w-full max-w-md">{children}</div>
      </div>
    </div>
  )
}
