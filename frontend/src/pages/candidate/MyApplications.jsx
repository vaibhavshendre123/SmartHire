import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import { FileText, ExternalLink } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import Button from '../../components/ui/Button'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import { getMyApplications } from '../../api/applicationApi'
import { formatDate } from '../../utils/format'

/**
 * GET /api/v1/applications/my
 *
 * ApplicationResponse = { id, jobId, jobTitle, status, matchScore, appliedAt }
 * `jobId` lets each row link straight to the posting.
 */
export default function MyApplications() {
  const [apps, setApps] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  function load() {
    setLoading(true)
    setError(null)
    getMyApplications()
      .then((data) => setApps(Array.isArray(data) ? data : []))
      .catch((e) => setError(e))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 lg:px-8">
      <PageHeader
        title="My Applications"
        description="Track every job you've applied to and its current status."
      />

      {loading && <RowSkeleton count={5} />}

      {error && <ErrorMessage error={error} onRetry={load} />}

      {!loading && !error && apps.length === 0 && (
        <EmptyState
          icon={FileText}
          title="You haven't applied to any jobs yet"
          description="Browse open positions and apply — your applications will be listed here with their status and match score."
          action={
            <Link to="/jobs">
              <Button>Browse jobs</Button>
            </Link>
          }
        />
      )}

      {!loading && !error && apps.length > 0 && (
        <>
          {/* --------------------------- Desktop --------------------------- */}
          <div className="hidden overflow-hidden rounded-xl border border-line
            bg-surface md:block">
            <table className="w-full text-left">
              <thead>
                <tr className="border-b border-line bg-slate-50">
                  <th scope="col" className="px-5 py-3 text-xs font-semibold
                    uppercase tracking-wide text-slate-500">
                    Job
                  </th>
                  <th scope="col" className="px-5 py-3 text-xs font-semibold
                    uppercase tracking-wide text-slate-500">
                    Applied
                  </th>
                  <th scope="col" className="px-5 py-3 text-xs font-semibold
                    uppercase tracking-wide text-slate-500">
                    Match
                  </th>
                  <th scope="col" className="px-5 py-3 text-xs font-semibold
                    uppercase tracking-wide text-slate-500">
                    Status
                  </th>
                </tr>
              </thead>
              <tbody>
                {apps.map((app) => (
                  <tr key={app.id} className="border-b border-line last:border-b-0
                    transition-colors hover:bg-slate-50/60">
                    <td className="px-5 py-4">
                      {app.jobId ? (
                        <Link
                          to={`/jobs/${app.jobId}`}
                          className="text-sm font-medium text-slate-900
                            transition-colors hover:text-brand-700"
                        >
                          {app.jobTitle}
                        </Link>
                      ) : (
                        <span className="text-sm font-medium text-slate-900">
                          {app.jobTitle}
                        </span>
                      )}
                    </td>
                    <td className="px-5 py-4 text-sm text-slate-500">
                      {formatDate(app.appliedAt) || '—'}
                    </td>
                    <td className="px-5 py-4">
                      {app.matchScore != null ? (
                        <div className="flex items-center gap-2">
                          <div className="h-1.5 w-16 overflow-hidden rounded-full
                            bg-slate-200">
                            <div
                              className="h-full rounded-full bg-brand-600"
                              style={{ width: `${Math.min(app.matchScore, 100)}%` }}
                            />
                          </div>
                          <span className="text-sm font-medium text-slate-700">
                            {app.matchScore}%
                          </span>
                        </div>
                      ) : (
                        <span className="text-sm text-slate-400">—</span>
                      )}
                    </td>
                    <td className="px-5 py-4">
                      <StatusBadge status={app.status} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* ---------------------------- Mobile --------------------------- */}
          <div className="space-y-3 md:hidden">
            {apps.map((app) => (
              <article key={app.id} className="rounded-xl border border-line
                bg-surface p-4 shadow-sm">
                <div className="flex items-start justify-between gap-3">
                  <h3 className="text-sm font-semibold text-slate-900">
                    {app.jobId ? (
                      <Link
                        to={`/jobs/${app.jobId}`}
                        className="transition-colors hover:text-brand-700"
                      >
                        {app.jobTitle}
                      </Link>
                    ) : (
                      app.jobTitle
                    )}
                  </h3>
                  <StatusBadge status={app.status} />
                </div>

                <div className="mt-3 space-y-2">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-slate-500">Applied</span>
                    <span className="font-medium text-slate-700">
                      {formatDate(app.appliedAt) || '—'}
                    </span>
                  </div>

                  {app.matchScore != null && (
                    <div className="flex items-center justify-between text-xs">
                      <span className="text-slate-500">Match score</span>
                      <span className="font-medium text-slate-700">
                        {app.matchScore}%
                      </span>
                    </div>
                  )}
                </div>

                {app.matchScore != null && (
                  <div className="mt-3 h-1.5 w-full overflow-hidden rounded-full
                    bg-slate-200">
                    <div
                      className="h-full rounded-full bg-brand-600"
                      style={{ width: `${Math.min(app.matchScore, 100)}%` }}
                    />
                  </div>
                )}
              </article>
            ))}
          </div>

          <p className="mt-5 flex items-center gap-1.5 text-xs text-slate-400">
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            Statuses are updated by recruiters: Applied → Shortlisted → Rejected / Offered.
          </p>
        </>
      )}
    </div>
  )
}
