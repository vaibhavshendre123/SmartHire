import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import { Users, Inbox, Check, X, MapPin, Briefcase, ExternalLink } from 'lucide-react'
import Avatar from '../../components/ui/Avatar'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import Pagination from '../../components/ui/Pagination'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import { useToast } from '../../components/ui/Toast'
import {
  getMyRecruiterApplications,
  updateApplicationStatus,
} from '../../api/applicationApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { formatDate, splitSkills, matchTone } from '../../utils/format'

const APP_STATUSES = ['APPLIED', 'SHORTLISTED', 'REJECTED', 'OFFERED']
const PAGE_SIZE = 20

/**
 * Recruiter pipeline.
 *
 * ApplicationResponse = { id, jobId, jobTitle, status, matchScore, appliedAt,
 *   candidateName, candidateSkills, candidateExperienceYears, candidateLocation,
 *   resumeLink } — the applicant summary is only returned to the job's owner.
 *
 * <b>Why one request and not one per job.</b> This screen used to load every
 * job the recruiter owned and then fire a request for each job's
 * applications. That is O(jobs) round trips, it gets slower as the recruiter
 * grows, and — the real problem — it cannot be paginated: the only order it
 * could produce was "all of job 1's applicants, then all of job 2's", so there
 * was no page 2 to ask for. It now asks the backend for one paginated set
 * across all owned jobs and groups whatever page it received by job for
 * display. Grouping is a presentation concern; paging is a data concern.
 *
 * <b>Why the status filter is sent to the server.</b> Filtering client-side
 * would filter the 20 rows on this page, so "Shortlisted" would silently mean
 * "shortlisted among the first 20". The filter is a query parameter, so it is
 * applied before paging and the counts mean what they say.
 */
export default function RecruiterApplications() {
  const {
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()
  const toast = useToast()

  const [rows, setRows] = useState([]) // { job, applications } for the current page
  const [totalElements, setTotalElements] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [updatingId, setUpdatingId] = useState(null)
  const [actionError, setActionError] = useState(null)

  const [filter, setFilter] = useState('ALL')

  const load = useCallback(async () => {
    if (profileLoading) return
    setLoading(true)
    setError(null)
    try {
      const data = await getMyRecruiterApplications({
        page,
        size: PAGE_SIZE,
        status: filter === 'ALL' ? undefined : filter,
      })
      const content = Array.isArray(data?.content) ? data.content : []

      // Group this page by job so the existing visual layout survives. Note
      // that a job's applicants can straddle two pages — that is the correct
      // consequence of paging a flat list, not a bug.
      const byJob = new Map()
      for (const app of content) {
        const key = app.jobId ?? 'unknown'
        if (!byJob.has(key)) {
          byJob.set(key, {
            job: { id: app.jobId, title: app.jobTitle, location: null },
            applications: [],
          })
        }
        byJob.get(key).applications.push(app)
      }

      setRows([...byJob.values()])
      setTotalElements(data?.totalElements ?? 0)
      setTotalPages(data?.totalPages ?? 0)
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }, [page, filter, profileLoading])

  // `load` is async, so it must not be handed to useEffect directly — React
  // would treat the returned Promise as a cleanup function.
  useEffect(() => {
    load()
  }, [load])

  function changeFilter(next) {
    setFilter(next)
    // The server filters before paging, so the old page index may no longer
    // exist. Starting at 0 always lands on a valid page.
    setPage(0)
  }

  async function changeStatus(app, status) {
    if (status === app.status) return
    setActionError(null)
    setUpdatingId(app.id)
    try {
      const updated = await updateApplicationStatus(app.id, status)
      setRows((prev) =>
        prev.map((row) => ({
          ...row,
          applications: row.applications.map((a) =>
            a.id === app.id ? { ...a, ...updated } : a,
          ),
        })),
      )
      toast.success(`Application marked ${status.toLowerCase()}`)
    } catch (e) {
      setActionError(e)
    } finally {
      setUpdatingId(null)
    }
  }

  /* --------------------------- Profile loading ---------------------------- */
  if (profileLoading) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Applications" />
        <RowSkeleton count={5} />
      </div>
    )
  }

  if (profileError) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Applications" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  /* --------------------------- Missing recruiterId -------------------------- */
  if (!profileExists) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Applications" />
        <EmptyState
          icon={Users}
          title="Set up your company profile first"
          description="A company profile is required before you can review applications."
          action={
            <Link to="/recruiter/profile">
              <Button>Create company profile</Button>
            </Link>
          }
        />
      </div>
    )
  }

  return (
    <div className="container-page py-8">
      <PageHeader
        title="Applications"
        description="Review candidates who applied to your jobs and update their status."
      />

      {actionError && (
        <div className="mb-5">
          <ErrorMessage error={actionError} onRetry={() => setActionError(null)} />
        </div>
      )}

      {loading && <RowSkeleton count={5} />}

      {error && <ErrorMessage error={error} onRetry={load} />}

      {!loading && !error && totalElements === 0 && (
        <EmptyState
          icon={Inbox}
          title={filter === 'ALL' ? 'No applications yet' : `No ${filter.toLowerCase()} applications`}
          description={
            filter === 'ALL'
              ? "When candidates apply to your published jobs, they'll appear here."
              : 'Try a different status filter.'
          }
          action={
            filter === 'ALL' ? (
              <Link to="/recruiter/jobs">
                <Button variant="secondary">Manage my jobs</Button>
              </Link>
            ) : (
              <Button variant="secondary" size="sm" onClick={() => changeFilter('ALL')}>
                Show all
              </Button>
            )
          }
        />
      )}

      {!loading && !error && totalElements > 0 && (
        <>
          {/* ------------------------------ Filters ------------------------------ */}
          <div className="mb-5 flex flex-wrap items-center gap-3">
            <div
              className="flex flex-wrap gap-2"
              role="group"
              aria-label="Filter applications by status"
            >
              <FilterChip
                active={filter === 'ALL'}
                onClick={() => changeFilter('ALL')}
                label="All"
              />
              {APP_STATUSES.map((s) => (
                <FilterChip
                  key={s}
                  active={filter === s}
                  onClick={() => changeFilter(s)}
                  label={s.charAt(0) + s.slice(1).toLowerCase()}
                />
              ))}
            </div>
          </div>

          {/* ------------------------------- List -------------------------------- */}
          <div className="space-y-4">
            {rows.map((row) => (
              <section
                key={row.job.id}
                className="overflow-hidden rounded-xl border border-line
                  bg-surface shadow-card"
              >
                <header className="flex flex-wrap items-center justify-between
                  gap-3 border-b border-line bg-slate-50 px-5 py-3.5">
                  <div className="min-w-0">
                    <h2 className="truncate text-sm font-semibold text-slate-900">
                      {row.job.title}
                    </h2>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {row.applications.length} on this page
                    </p>
                  </div>
                  <Link
                    to={`/jobs/${row.job.id}`}
                    className="shrink-0 text-xs font-medium text-brand-700
                      transition-colors hover:text-brand-800"
                  >
                    View job posting
                  </Link>
                </header>

                <ul>
                  {row.applications.map((app, i) => (
                    <li
                      key={app.id}
                      className={`flex flex-col gap-3 px-5 py-4 sm:flex-row
                        sm:items-center sm:justify-between ${
                          i > 0 ? 'border-t border-line' : ''
                        }`}
                    >
                      <div className="flex min-w-0 flex-1 items-start gap-3">
                        <Avatar name={app.candidateName || `Application ${app.id}`} size="md" />
                        <div className="min-w-0 flex-1">
                          <div className="flex flex-wrap items-center gap-2.5">
                            <span className="text-sm font-semibold text-slate-900">
                              {app.candidateName || `Application #${app.id}`}
                            </span>
                            <StatusBadge status={app.status} />
                            {app.matchScore != null && (
                              <span
                                className={`rounded-full px-2 py-0.5 text-xs font-semibold ring-1 ring-inset ${matchTone(app.matchScore).chip}`}
                              >
                                {app.matchScore}% match
                              </span>
                            )}
                          </div>

                          <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-500">
                            {app.candidateExperienceYears != null && (
                              <span className="inline-flex items-center gap-1">
                                <Briefcase className="h-3.5 w-3.5" aria-hidden="true" />
                                {app.candidateExperienceYears} yrs experience
                              </span>
                            )}
                            {app.candidateLocation && (
                              <span className="inline-flex items-center gap-1">
                                <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                                {app.candidateLocation}
                              </span>
                            )}
                            <span>Applied {formatDate(app.appliedAt) || '—'}</span>
                            {app.resumeLink && (
                              <a
                                href={app.resumeLink}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="inline-flex items-center gap-1 font-medium text-brand-700 hover:text-brand-800"
                              >
                                Resume
                                <ExternalLink className="h-3 w-3" aria-hidden="true" />
                              </a>
                            )}
                          </div>

                          {app.candidateSkills && (
                            <ul className="mt-2 flex flex-wrap gap-1.5">
                              {splitSkills(app.candidateSkills).slice(0, 6).map((sk) => (
                                <li
                                  key={sk}
                                  className="rounded bg-slate-100 px-1.5 py-0.5 text-[11px] font-medium text-slate-600"
                                >
                                  {sk}
                                </li>
                              ))}
                            </ul>
                          )}
                        </div>
                      </div>

                      {/* Actions */}
                      <div className="flex shrink-0 flex-wrap items-center gap-2">
                        {app.status === 'APPLIED' && (
                          <>
                            <Button
                              size="sm"
                              variant="secondary"
                              loading={updatingId === app.id}
                              onClick={() => changeStatus(app, 'SHORTLISTED')}
                            >
                              <Check className="h-4 w-4" aria-hidden="true" />
                              Shortlist
                            </Button>
                            <Button
                              size="sm"
                              variant="danger"
                              loading={updatingId === app.id}
                              onClick={() => changeStatus(app, 'REJECTED')}
                            >
                              <X className="h-4 w-4" aria-hidden="true" />
                              Reject
                            </Button>
                          </>
                        )}

                        <label
                          htmlFor={`app-status-${app.id}`}
                          className="sr-only"
                        >
                          Change status for application #{app.id}
                        </label>
                        <select
                          id={`app-status-${app.id}`}
                          value={app.status}
                          disabled={updatingId === app.id}
                          onChange={(e) => changeStatus(app, e.target.value)}
                          className="h-10 rounded-lg border border-slate-300
                            bg-white px-3 text-sm text-slate-900 transition-colors
                            hover:border-slate-400 focus:outline-none focus:ring-2
                            focus:ring-brand-500/40 disabled:opacity-60"
                        >
                          {APP_STATUSES.map((s) => (
                            <option key={s} value={s}>
                              {s.charAt(0) + s.slice(1).toLowerCase()}
                            </option>
                          ))}
                        </select>
                      </div>
                    </li>
                  ))}
                </ul>
              </section>
            ))}
          </div>

          <p className="mt-5 text-xs text-slate-400">
            Showing {rows.reduce((n, r) => n + r.applications.length, 0)} of{' '}
            {totalElements} application{totalElements === 1 ? '' : 's'}.
          </p>

          <Pagination
            page={page}
            totalPages={totalPages}
            onChange={setPage}
            label="applications"
          />

          <p className="mt-5 text-xs text-slate-400">
            Match scores are calculated from your required skills and each
            candidate&apos;s profile.
          </p>
        </>
      )}
    </div>
  )
}

function FilterChip({ active, onClick, label }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1.5
        text-sm font-medium transition-colors ${
          active
            ? 'border-brand-500 bg-brand-50 text-brand-700'
            : 'border-slate-300 bg-white text-slate-600 hover:bg-slate-50'
        }`}
    >
      {label}
    </button>
  )
}
