import { useState, useEffect, useCallback, useMemo } from 'react'
import { Link } from 'react-router-dom'
import {
  Plus,
  Briefcase,
  Eye,
  MapPin,
  IndianRupee,
  Clock,
  Search,
  Users,
  ShieldAlert,
} from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import Modal from '../../components/ui/Modal'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import { useToast } from '../../components/ui/Toast'
import { getJobsByRecruiter, updateJobStatus } from '../../api/jobApi'
import { getCompany } from '../../api/companyApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { postedLabel, splitSkills, formatSalary } from '../../utils/format'

const JOB_STATUSES = ['DRAFT', 'PUBLISHED', 'CLOSED']

/**
 * GET /api/v1/jobs/recruiter/{recruiterId}
 * PATCH /api/v1/jobs/{id}/status?status=DRAFT|PUBLISHED|CLOSED
 *
 * The endpoint returns the recruiter's entire list in one call, so search and
 * the status filter run client-side over that real data.
 */
export default function MyJobs() {
  const {
    recruiterId,
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()
  const toast = useToast()

  const [jobs, setJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [updatingId, setUpdatingId] = useState(null)
  const [statusError, setStatusError] = useState(null)
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  // Closing a posting stops candidates seeing it, so it is confirmed first.
  const [pendingClose, setPendingClose] = useState(null)
  // Whether this recruiter's company may publish. null = unknown (say nothing
  // rather than guess); the gate itself is enforced server-side and this only
  // stops people discovering it by clicking Publish.
  const [canPublish, setCanPublish] = useState(null)

  useEffect(() => {
    getCompany()
      .then((c) => setCanPublish(Boolean(c?.canPublishJobs)))
      .catch(() => setCanPublish(null))
  }, [])

  const load = useCallback(() => {
    if (profileLoading || !recruiterId) {
      if (!profileLoading) setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    getJobsByRecruiter(recruiterId)
      .then((data) => setJobs(Array.isArray(data) ? data : []))
      .catch((e) => setError(e))
      .finally(() => setLoading(false))
  }, [recruiterId, profileLoading])

  useEffect(load, [load])

  async function changeStatus(job, status) {
    if (status === job.status) return

    // Closing is not reversible from the candidate's perspective — confirm.
    if (status === 'CLOSED') {
      setPendingClose(job)
      return
    }

    setStatusError(null)
    setUpdatingId(job.id)
    try {
      const updated = await updateJobStatus(job.id, status)
      setJobs((prev) => prev.map((j) => (j.id === job.id ? { ...j, ...updated } : j)))
      toast.success(`“${job.title}” is now ${status.toLowerCase()}`)
    } catch (e) {
      setStatusError(e)
    } finally {
      setUpdatingId(null)
    }
  }

  async function confirmClose() {
    const job = pendingClose
    if (!job) return
    setPendingClose(null)
    setStatusError(null)
    setUpdatingId(job.id)
    try {
      const updated = await updateJobStatus(job.id, 'CLOSED')
      setJobs((prev) => prev.map((j) => (j.id === job.id ? { ...j, ...updated } : j)))
      toast.success(`“${job.title}” is now closed`)
    } catch (e) {
      setStatusError(e)
    } finally {
      setUpdatingId(null)
    }
  }

  const visible = useMemo(() => {
    const q = query.trim().toLowerCase()
    return jobs.filter((job) => {
      const matchesQuery =
        !q ||
        job.title?.toLowerCase().includes(q) ||
        job.location?.toLowerCase().includes(q) ||
        job.requiredSkills?.toLowerCase().includes(q)
      const matchesStatus = statusFilter === 'ALL' || job.status === statusFilter
      return matchesQuery && matchesStatus
    })
  }, [jobs, query, statusFilter])

  /* --------------------------- Profile loading ---------------------------- */
  if (profileLoading) {
    return (
      <div className="container-page py-8">
        <PageHeader title="My Jobs" />
        <RowSkeleton count={4} />
      </div>
    )
  }

  if (profileError) {
    return (
      <div className="container-page py-8">
        <PageHeader title="My Jobs" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  /* --------------------------- Missing recruiterId -------------------------- */
  if (!profileExists || !recruiterId) {
    return (
      <div className="container-page py-8">
        <PageHeader title="My Jobs" />
        <EmptyState
          icon={Briefcase}
          title="Set up your company profile first"
          description="A company profile is required to load your job listings."
          action={
            <Link to="/recruiter/profile">
              <Button>Create company profile</Button>
            </Link>
          }
        />
      </div>
    )
  }

  const hasToolbar = jobs.length > 0

  return (
    <div className="container-page py-8">
      <PageHeader
        title="My Jobs"
        description="Manage your job postings and change their visibility."
        actions={
          <Link to="/recruiter/jobs/new">
            <Button>
              <Plus className="h-4 w-4" aria-hidden="true" /> Post a Job
            </Button>
          </Link>
        }
      />

      {canPublish === false && (
        <div
          className="mb-5 flex items-start gap-2.5 rounded-lg border
            border-amber-200 bg-amber-50 px-4 py-3"
          role="alert"
        >
          <ShieldAlert
            className="mt-0.5 h-4 w-4 shrink-0 text-amber-600"
            aria-hidden="true"
          />
          <p className="text-sm leading-relaxed text-amber-900">
            Your company isn&apos;t verified yet, so jobs can be drafted but not
            published.{' '}
            <Link
              to="/recruiter/profile"
              className="font-semibold underline decoration-amber-400 underline-offset-2
                hover:text-amber-950"
            >
              Verify your company
            </Link>{' '}
            — it takes a code sent to a company email address.
          </p>
        </div>
      )}

      {statusError && (
        <div className="mb-5">
          <ErrorMessage error={statusError} onRetry={() => setStatusError(null)} />
        </div>
      )}

      {loading && <RowSkeleton count={4} />}

      {error && <ErrorMessage error={error} onRetry={load} />}

      {!loading && !error && jobs.length === 0 && (
        <EmptyState
          icon={Briefcase}
          title="No jobs posted yet"
          description="Create your first job posting to start receiving applications."
          action={
            <Link to="/recruiter/jobs/new">
              <Button>
                <Plus className="h-4 w-4" aria-hidden="true" /> Post a Job
              </Button>
            </Link>
          }
        />
      )}

      {/* ------------------------------ Toolbar ------------------------------ */}
      {!loading && !error && hasToolbar && (
        <div className="mb-5 flex flex-col gap-3 sm:flex-row sm:items-center">
          <div className="relative flex-1">
            <label htmlFor="job-search" className="sr-only">
              Search your jobs
            </label>
            <Search
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <input
              id="job-search"
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search by title, skill or location…"
              className="h-11 w-full rounded-lg border border-slate-300 bg-white
                pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                transition-colors hover:border-slate-400 focus:border-brand-500
                focus:outline-none focus:ring-2 focus:ring-brand-500/30"
            />
          </div>

          <div>
            <label htmlFor="job-status-filter" className="sr-only">
              Filter by status
            </label>
            <select
              id="job-status-filter"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="h-11 w-full rounded-lg border border-slate-300 bg-white
                px-3.5 text-sm text-slate-900 transition-colors hover:border-slate-400
                focus:border-brand-500 focus:outline-none focus:ring-2
                focus:ring-brand-500/30 sm:w-48"
            >
              <option value="ALL">All statuses</option>
              {JOB_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {s.charAt(0) + s.slice(1).toLowerCase()}
                </option>
              ))}
            </select>
          </div>
        </div>
      )}

      {/* -------------------------------- List -------------------------------- */}
      {!loading && !error && hasToolbar && visible.length === 0 && (
        <EmptyState
          icon={Search}
          title="No jobs match your filters"
          description="Try a different search term or switch the status filter."
          action={
            <Button
              variant="secondary"
              onClick={() => {
                setQuery('')
                setStatusFilter('ALL')
              }}
            >
              Clear filters
            </Button>
          }
        />
      )}

      {!loading && !error && visible.length > 0 && (
        <div className="space-y-4">
          {visible.map((job) => {
            const skills = splitSkills(job.requiredSkills).slice(0, 4)
            const posted = postedLabel(job.createdAt)
            const salary = formatSalary(job.salaryRange)

            return (
              <article
                key={job.id}
                className="rounded-xl border border-line bg-surface p-5 shadow-card
                  transition-colors duration-150 hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-start
                  lg:justify-between">
                  {/* Info */}
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h3 className="text-base font-semibold text-slate-900">
                        {job.title}
                      </h3>
                      <StatusBadge status={job.status} />
                    </div>

                    <div className="mt-2 flex flex-wrap items-center gap-x-4
                      gap-y-1.5 text-sm text-slate-500">
                      {job.location && (
                        <span className="inline-flex items-center gap-1.5">
                          <MapPin className="h-4 w-4 text-slate-400" aria-hidden="true" />
                          {job.location}
                        </span>
                      )}
                      {salary && (
                        <span className="inline-flex items-center gap-1.5">
                          <IndianRupee className="h-4 w-4 text-slate-400" aria-hidden="true" />
                          {salary}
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
                            className="rounded-md bg-slate-100 px-2 py-1 text-xs
                              font-medium text-slate-600"
                          >
                            {s}
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>

                  {/* Actions */}
                  <div className="flex shrink-0 flex-col gap-2.5 lg:w-64">
                    <div className="flex gap-2.5">
                      <Link to={`/jobs/${job.id}`} className="flex-1">
                        <Button variant="secondary" size="sm" className="w-full">
                          <Eye className="h-4 w-4" aria-hidden="true" /> View
                        </Button>
                      </Link>
                      <Link to="/recruiter/applications" className="flex-1">
                        <Button variant="secondary" size="sm" className="w-full">
                          <Users className="h-4 w-4" aria-hidden="true" /> Applications
                        </Button>
                      </Link>
                    </div>

                    <div>
                      <label
                        htmlFor={`status-${job.id}`}
                        className="mb-1.5 block text-xs font-medium text-slate-500"
                      >
                        Change status
                      </label>
                      <select
                        id={`status-${job.id}`}
                        value={job.status}
                        disabled={updatingId === job.id}
                        onChange={(e) => changeStatus(job, e.target.value)}
                        className="h-10 w-full rounded-lg border border-slate-300
                          bg-white px-3 text-sm text-slate-900 transition-colors
                          hover:border-slate-400 focus:outline-none focus:ring-2
                          focus:ring-brand-500/40 disabled:opacity-60"
                      >
                        {JOB_STATUSES.map((s) => (
                          <option key={s} value={s}>
                            {s.charAt(0) + s.slice(1).toLowerCase()}
                          </option>
                        ))}
                      </select>
                      {updatingId === job.id && (
                        <p className="mt-1 text-xs text-slate-400" role="status">
                          Updating…
                        </p>
                      )}
                    </div>
                  </div>
                </div>
              </article>
            )
          })}
        </div>
      )}

      {/* --------------------- Confirm: close a posting --------------------- */}
      <Modal
        open={Boolean(pendingClose)}
        title="Close this job posting?"
        description="This will stop candidates from applying to this position."
        onClose={() => setPendingClose(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setPendingClose(null)}>
              Cancel
            </Button>
            <Button variant="danger" onClick={confirmClose} loading={updatingId === pendingClose?.id}>
              Close Job
            </Button>
          </>
        }
      >
        <p>
          “{pendingClose?.title}” will be hidden from the public job list.
          Existing applications are kept, and you can publish it again at any
          time from this page.
        </p>
      </Modal>
    </div>
  )
}
