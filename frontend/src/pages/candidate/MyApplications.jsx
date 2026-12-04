import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import { FileText, ExternalLink } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import StatusTimeline from '../../components/ui/StatusTimeline'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import Button from '../../components/ui/Button'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import Pagination from '../../components/ui/Pagination'
import { getMyApplications } from '../../api/applicationApi'
import { formatDate } from '../../utils/format'

const PAGE_SIZE = 10

/**
 * GET /api/v1/applications/my
 *
 * ApplicationResponse = { id, jobId, jobTitle, status, matchScore, appliedAt }
 * `jobId` lets each row link straight to the posting.
 *
 * The endpoint is paginated: it returns a Spring `Page`, so the rows arrive
 * as `data.content` and the paging metadata (`totalPages`) drives the control
 * at the bottom. This used to be a flat array capped at 500 rows, which meant
 * a candidate with a long history paid for every row on every visit.
 */
export default function MyApplications() {
  const [apps, setApps] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [page, setPage] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  function load() {
    setLoading(true)
    setError(null)
    getMyApplications({ page, size: PAGE_SIZE })
      .then((data) => {
        // `content` is the Spring Page field; the guard keeps an unexpected
        // shape from blanking the screen with a TypeError.
        setApps(Array.isArray(data?.content) ? data.content : [])
        setTotalElements(data?.totalElements ?? 0)
        setTotalPages(data?.totalPages ?? 0)
      })
      .catch((e) => setError(e))
      .finally(() => setLoading(false))
  }

  // Re-fetch on page change. `load` reads `page` from state, so it must be a
  // dependency of the effect rather than called once on mount.
  useEffect(load, [page])

  return (
    <div className="container-page py-8">
      <PageHeader
        title="My Applications"
        description="Track every job you've applied to and its current status."
      />

      {loading && <RowSkeleton count={5} />}

      {error && <ErrorMessage error={error} onRetry={load} />}

      {!loading && !error && totalElements === 0 && (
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
          <div className="space-y-4">
            {apps.map((app) => (
              <article
                key={app.id}
                className="rounded-xl border border-line bg-surface p-5 shadow-card
                  transition-colors duration-150 hover:border-slate-300"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h3 className="text-base font-semibold text-slate-900">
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

                    <div className="mt-1.5 flex flex-wrap items-center gap-x-4
                      gap-y-1 text-sm text-slate-500">
                      <span>Applied {formatDate(app.appliedAt) || '—'}</span>
                      {app.matchScore != null && (
                        <span className="inline-flex items-center gap-1.5">
                          <span className="text-slate-400">Match</span>
                          <span className="h-1.5 w-14 overflow-hidden rounded-full
                            bg-slate-200">
                            <span
                              className="block h-full rounded-full bg-brand-600"
                              style={{ width: `${Math.min(app.matchScore, 100)}%` }}
                            />
                          </span>
                          <strong className="font-semibold text-slate-700">
                            {app.matchScore}%
                          </strong>
                        </span>
                      )}
                    </div>
                  </div>

                  <StatusBadge status={app.status} />
                </div>

                <StatusTimeline
                  status={app.status}
                  appliedAt={app.appliedAt}
                  className="mt-5 border-t border-line pt-4"
                />
              </article>
            ))}
          </div>

          <p className="mt-5 flex items-center gap-1.5 text-xs text-slate-400">
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            Recruiters update your status: Applied → Shortlisted → Offer, or Not
            selected.
          </p>

          <p className="mt-2 text-xs text-slate-400">
            Showing {apps.length} of {totalElements} application
            {totalElements === 1 ? '' : 's'}.
          </p>

          <Pagination
            page={page}
            totalPages={totalPages}
            onChange={setPage}
            label="applications"
          />
        </>
      )}
    </div>
  )
}
