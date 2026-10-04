import { Link } from 'react-router-dom'
import { MapPin, IndianRupee, Briefcase, Clock } from 'lucide-react'
import StatusBadge from './ui/StatusBadge'
import { splitSkills, postedLabel } from '../utils/format'

/**
 * Job card used on Find Jobs, dashboards and the landing page.
 *
 * Every field comes straight from JobResponse: `companyName` is resolved by
 * the backend from the owning recruiter profile.
 * `showStatus` is enabled for recruiters, who also see DRAFT/CLOSED jobs.
 */
export default function JobCard({ job, showStatus = false }) {
  const skills = splitSkills(job.requiredSkills).slice(0, 5)
  const posted = postedLabel(job.createdAt)

  return (
    <article
      className="rounded-xl border border-line bg-surface p-5 shadow-sm
        transition-all duration-150 hover:border-slate-300 hover:shadow-md"
    >
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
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
            <p className="mt-1 text-sm font-medium text-slate-600">
              {job.companyName}
            </p>
          )}

          <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-sm text-slate-500">
            {job.location && (
              <span className="inline-flex items-center gap-1.5">
                <MapPin className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {job.location}
              </span>
            )}
            {job.salaryRange && (
              <span className="inline-flex items-center gap-1.5">
                <IndianRupee className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {job.salaryRange}
              </span>
            )}
            {job.experienceRequired != null && (
              <span className="inline-flex items-center gap-1.5">
                <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {job.experienceRequired}+ yrs
              </span>
            )}
            {posted && (
              <span className="inline-flex items-center gap-1.5">
                <Clock className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {posted}
              </span>
            )}
          </div>

          {skills.length > 0 && (
            <ul className="mt-3 flex flex-wrap gap-1.5">
              {skills.map((s) => (
                <li
                  key={s}
                  className="rounded-md bg-slate-100 px-2 py-1 text-xs font-medium text-slate-600"
                >
                  {s}
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="shrink-0">
          <Link
            to={`/jobs/${job.id}`}
            className="inline-flex h-10 w-full items-center justify-center rounded-lg
              border border-slate-300 bg-white px-4 text-sm font-medium text-slate-700
              transition-colors hover:bg-slate-50 sm:w-auto"
          >
            View Details
          </Link>
        </div>
      </div>
    </article>
  )
}
