import { useState, useEffect, useCallback } from 'react'
import { Link } from 'react-router-dom'
import {
  Plus,
  Briefcase,
  Eye,
  MapPin,
  IndianRupee,
  Clock,
} from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatusBadge from '../../components/ui/StatusBadge'
import Button from '../../components/ui/Button'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import Modal from '../../components/ui/Modal'
import { RowSkeleton } from '../../components/ui/LoadingSkeleton'
import { getJobsByRecruiter, updateJobStatus } from '../../api/jobApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { postedLabel, splitSkills } from '../../utils/format'

const JOB_STATUSES = ['DRAFT', 'PUBLISHED', 'CLOSED']

/**
 * GET /api/v1/jobs/recruiter/{recruiterId}
 * PATCH /api/v1/jobs/{id}/status?status=DRAFT|PUBLISHED|CLOSED
 */
export default function MyJobs() {
  const {
    recruiterId,
    exists: profileExists,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
  } = useRecruiterProfile()

  const [jobs, setJobs] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [updatingId, setUpdatingId] = useState(null)
  const [statusError, setStatusError] = useState(null)
  const [notice, setNotice] = useState(null)
  // Closing a posting stops candidates seeing it, so it is confirmed first.
  const [pendingClose, setPendingClose] = useState(null)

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
    setNotice(null)
    setUpdatingId(job.id)
    try {
      const updated = await updateJobStatus(job.id, status)
      setJobs((prev) => prev.map((j) => (j.id === job.id ? { ...j, ...updated } : j)))
      setNotice(`“${job.title}” is now ${status.toLowerCase()}.`)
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
    setNotice(null)
    setUpdatingId(job.id)
    try {
      const updated = await updateJobStatus(job.id, 'CLOSED')
      setJobs((prev) => prev.map((j) => (j.id === job.id ? { ...j, ...updated } : j)))
      setNotice(`“${job.title}” is now closed.`)
    } catch (e) {
      setStatusError(e)
    } finally {
      setUpdatingId(null)
    }
  }

  /* --------------------------- Profile loading ---------------------------- */
  if (profileLoading) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="My Jobs" />
        <RowSkeleton rows={4} />
      </div>
    )
  }

  if (profileError) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="My Jobs" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  /* --------------------------- Missing recruiterId -------------------------- */
  if (!profileExists || !recruiterId) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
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

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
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

      {statusError && (
        <div className="mb-5">
          <ErrorMessage error={statusError} onRetry={() => setStatusError(null)} />
        </div>
      )}

      {notice && (
        <div className="mb-5 flex items-center gap-2.5 rounded-lg border
          border-green-200 bg-green-50 px-4 py-3">
          <span className="text-sm text-green-800">{notice}</span>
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

      {!loading && !error && jobs.length > 0 && (
        <div className="space-y-4">
          {jobs.map((job) => {
            const skills = splitSkills(job.requiredSkills).slice(0, 4)
            const posted = postedLabel(job.createdAt)

            return (
              <article
                key={job.id}
                className="rounded-xl border border-line bg-surface p-5 shadow-sm
                  transition-colors hover:border-slate-300"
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
                      {job.salaryRange && (
                        <span className="inline-flex items-center gap-1.5">
                          <IndianRupee className="h-4 w-4 text-slate-400" aria-hidden="true" />
                          {job.salaryRange}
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
                    <Link to={`/jobs/${job.id}`}>
                      <Button variant="secondary" size="sm" className="w-full">
                        <Eye className="h-4 w-4" aria-hidden="true" /> View
                      </Button>
                    </Link>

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
                        <p className="mt-1 text-xs text-slate-400">Updating…</p>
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
        onClose={() => setPendingClose(null)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setPendingClose(null)}>
              Cancel
            </Button>
            <Button onClick={confirmClose} loading={updatingId === pendingClose?.id}>
              Close posting
            </Button>
          </>
        }
      >
        <p>
          “{pendingClose?.title}” will be hidden from the public job list.
          Candidates will no longer be able to apply, though existing
          applications are kept.
        </p>
        <p className="mt-3 text-slate-500">
          You can set it back to Published at any time from this page.
        </p>
      </Modal>
    </div>
  )
}
