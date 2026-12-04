import { Link } from 'react-router-dom'
import { MapPin, IndianRupee, Briefcase, ArrowRight } from 'lucide-react'
import StatusBadge from './ui/StatusBadge'
import Avatar from './ui/Avatar'
import SaveJobButton from './SaveJobButton'
import { splitSkills, postedLabel, formatSalary, workModeLabel, matchTone } from '../utils/format'

/**
 * Job card used on Find Jobs, dashboards and the landing page.
 *
 * Every field comes straight from JobResponse: `companyName` is resolved by
 * the backend from the owning recruiter profile. `showStatus` is enabled for
 * recruiters, who also see DRAFT/CLOSED jobs.
 */
export default function JobCard({ job, showStatus = false, matchScore = null, matchedSkills = [] }) {
  const skills = splitSkills(job.requiredSkills).slice(0, 5)
  const posted = postedLabel(job.createdAt)
  const salary = formatSalary(job.salaryRange)
  const workMode = workModeLabel(job.workMode)
  const tone = matchScore != null ? matchTone(matchScore) : null
  const matched = new Set(matchedSkills.map((m) => String(m).toLowerCase()))

  return (
    <article
      className="rounded-xl border border-line bg-surface p-5 shadow-card
        transition-all duration-150 hover:-translate-y-0.5 hover:border-brand-300
        hover:shadow-raised"
    >
      {/* ------------------------------ Header ------------------------------ */}
      <div className="flex items-start gap-3.5">
        <Avatar name={job.companyName || job.title} size="md" className="mt-0.5" />

        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="text-base font-semibold leading-snug">
              <Link
                to={`/jobs/${job.id}`}
                className="text-slate-900 transition-colors hover:text-brand-700"
              >
                {job.title}
              </Link>
            </h3>
            {showStatus && <StatusBadge status={job.status} />}
          </div>

          {job.companyName && (
            <p className="mt-0.5 truncate text-sm text-slate-500">
              {job.companyName}
            </p>
          )}
        </div>

        {tone ? (
          <span
            className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset ${tone.chip}`}
          >
            {matchScore}% match
          </span>
        ) : (
          !showStatus && <SaveJobButton jobId={job.id} className="-mr-1 -mt-1" />
        )}
      </div>

      {/* ------------------------------- Meta -------------------------------- */}
      <div className="mt-3.5 flex flex-wrap items-center gap-x-4 gap-y-2 text-sm
        text-slate-600">
        {job.location && (
          <span className="inline-flex items-center gap-1.5">
            <MapPin className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
            {job.location}
          </span>
        )}
        {salary && (
          <span className="inline-flex items-center gap-1.5">
            <IndianRupee className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
            {salary}
          </span>
        )}
        {job.experienceRequired != null && (
          <span className="inline-flex items-center gap-1.5">
            <Briefcase className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
            {job.experienceRequired}+ years
          </span>
        )}
        {workMode && (
          <span className="rounded-full bg-ink-900/5 px-2 py-0.5 text-xs font-medium text-ink-800">
            {workMode}
          </span>
        )}
      </div>

      {/* ------------------------------ Skills ------------------------------- */}
      {skills.length > 0 && (
        <ul className="mt-3.5 flex flex-wrap gap-1.5">
          {skills.map((s) => (
            <li
              key={s}
              className={`rounded-md px-2 py-1 text-xs font-medium ${
                matched.has(s.toLowerCase())
                  ? 'bg-brand-50 text-brand-700 ring-1 ring-inset ring-brand-200'
                  : 'bg-slate-100 text-slate-600'
              }`}
            >
              {s}
            </li>
          ))}
        </ul>
      )}

      {/* ------------------------------ Footer ------------------------------- */}
      <div className="mt-4 flex items-center justify-between gap-3 border-t
        border-line pt-3.5">
        <p className="text-xs text-slate-400">
          {posted}
          {showStatus && ` · #${job.id}`}
        </p>
        <Link
          to={`/jobs/${job.id}`}
          className="inline-flex shrink-0 items-center gap-1.5 text-sm font-medium
            text-brand-700 transition-colors hover:text-brand-800"
        >
          View Job
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>
    </article>
  )
}
