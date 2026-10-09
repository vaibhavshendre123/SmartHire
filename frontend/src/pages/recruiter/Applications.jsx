import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import { Users, FileText, Inbox, Check, X } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import { useToast } from '../../components/ui/Toast'
import { getJobsByRecruiter } from '../../api/jobApi'
import {
  getApplicationsForJob,
  updateApplicationStatus,
} from '../../api/applicationApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { formatDate } from '../../utils/format'

const APP_STATUSES = ['APPLIED', 'SHORTLISTED', 'REJECTED', 'OFFERED']

/**
 * The backend has no "all applications for my jobs" endpoint, so we load the
 * recruiter's jobs and then fetch each job's applications — a small fan-out
 * over real data.
 *
 * ApplicationResponse = { id, jobId, jobTitle, status, matchScore, appliedAt }
 * It contains no candidate identity, so none is displayed.
 */
export default function RecruiterApplications() {
  const {
    recruiterId,
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()
  const toast = useToast()

  const [rows, setRows] = useState([]) // { job, applications }
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [updatingId, setUpdatingId] = useState(null)
  const [actionError, setActionError] = useState(null)

  const [filter, setFilter] = useState('ALL')

  const load = useCallback(async () => {
    if (profileLoading) return
    if (!recruiterId) {
      setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    try {
      const jobs = await getJobsByRecruiter(recruiterId)
      const list = Array.isArray(jobs) ? jobs : []

      const results = await Promise.allSettled(
        list.map(async (job) => ({
          job,
          applications: await getApplicationsForJob(job.id),
        })),
      )

      const combined = results
        .filter((r) => r.status === 'fulfilled')
        .map((r) => r.value)
        .filter((r) => r.applications?.length > 0)

      // If some job calls failed, surface it only when everything failed.
      const failures = results.filter((r) => r.status === 'rejected')
      if (failures.length > 0 && combined.length === 0) {
        throw failures[0].reason
      }

      setRows(combined)
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }, [recruiterId, profileLoading])

  // `load` is async, so it must not be handed to useEffect directly — React
  // would treat the returned Promise as a cleanup function.
  useEffect(() => {
    load()
  }, [load])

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
  if (!profileExists || !recruiterId) {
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

  const total = rows.reduce((n, r) => n + r.applications.length, 0)

  const filterCounts = APP_STATUSES.reduce((acc, s) => {
    acc[s] = rows.reduce(
      (n, r) => n + r.applications.filter((a) => a.status === s).length,
      0,
    )
    return acc
  }, {})

  // Rows for the selected status — same underlying data, just filtered.
  const visibleRows = rows.filter((row) =>
    filter === 'ALL' ? true : row.applications.some((a) => a.status === filter),
  )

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

      {!loading && !error && total === 0 && (
        <EmptyState
          icon={Inbox}
          title="No applications yet"
          description="When candidates apply to your published jobs, they'll appear here."
          action={
            <Link to="/recruiter/jobs">
              <Button variant="secondary">Manage my jobs</Button>
            </Link>
          }
        />
      )}

      {!loading && !error && total > 0 && (
        <>
          {/* ------------------------------ Filters ------------------------------ */}
          <div className="mb-5 flex flex-wrap gap-2" role="group"
            aria-label="Filter applications by status">
            <FilterChip
              active={filter === 'ALL'}
              onClick={() => setFilter('ALL')}
              label="All"
              count={total}
            />
            {APP_STATUSES.map((s) => (
              <FilterChip
                key={s}
                active={filter === s}
                onClick={() => setFilter(s)}
                label={s.charAt(0) + s.slice(1).toLowerCase()}
                count={filterCounts[s]}
              />
            ))}
          </div>

          {/* ------------------------------- List -------------------------------- */}
          {visibleRows.length === 0 ? (
            <EmptyState
              icon={FileText}
              title={`No ${filter.toLowerCase()} applications`}
              description="Try a different status filter."
              action={
                <Button variant="secondary" size="sm" onClick={() => setFilter('ALL')}>
                  Show all
                </Button>
              }
            />
          ) : (
            <div className="space-y-4">
              {visibleRows.map((row) => {
                const apps =
                  filter === 'ALL'
                    ? row.applications
                    : row.applications.filter((a) => a.status === filter)

                return (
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
                          {row.job.location || 'Location not set'} ·{' '}
                          {apps.length} application{apps.length === 1 ? '' : 's'}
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
                      {apps.map((app, i) => (
                        <li
                          key={app.id}
                          className={`flex flex-col gap-3 px-5 py-4 sm:flex-row
                            sm:items-center sm:justify-between ${
                              i > 0 ? 'border-t border-line' : ''
                            }`}
                        >
                          <div className="min-w-0 flex-1">
                            <div className="flex flex-wrap items-center gap-2.5">
                              <span className="text-sm font-medium text-slate-900">
                                Application #{app.id}
                              </span>
                              <StatusBadge status={app.status} />
                            </div>

                            <div className="mt-1.5 flex flex-wrap items-center
                              gap-x-4 gap-y-1 text-xs text-slate-500">
                              <span>
                                Applied {formatDate(app.appliedAt) || '—'}
                              </span>
                              {app.matchScore != null && (
                                <span className="inline-flex items-center gap-1.5">
                                  Match
                                  <span className="inline-flex h-1.5 w-14 overflow-hidden
                                    rounded-full bg-slate-200 align-middle">
                                    <span
                                      className="h-full rounded-full bg-brand-600"
                                      style={{
                                        width: `${Math.min(app.matchScore, 100)}%`,
                                      }}
                                    />
                                  </span>
                                  <strong className="font-semibold text-slate-700">
                                    {app.matchScore}%
                                  </strong>
                                </span>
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
                )
              })}
            </div>
          )}

          <p className="mt-5 text-xs text-slate-400">
            Match scores are calculated from your required skills and each
            candidate&apos;s profile.
          </p>
        </>
      )}
    </div>
  )
}

function FilterChip({ active, onClick, label, count }) {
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
      <span
        className={`rounded-full px-1.5 py-0.5 text-xs ${
          active ? 'bg-brand-100 text-brand-700' : 'bg-slate-100 text-slate-500'
        }`}
      >
        {count}
      </span>
    </button>
  )
}
