import { useState, useEffect, useCallback } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import {
  MapPin,
  IndianRupee,
  Briefcase,
  Clock,
  ArrowLeft,
  CheckCircle2,
  FileText,
  AlertCircle,
} from 'lucide-react'
import Button from '../components/ui/Button'
import StatusBadge from '../components/ui/StatusBadge'
import ErrorMessage from '../components/ui/ErrorMessage'
import { Skeleton } from '../components/ui/LoadingSkeleton'
import { getJob } from '../api/jobApi'
import { applyToJob, getMyApplications } from '../api/applicationApi'
import { useAuth } from '../context/AuthContext'
import { splitSkills, formatDate, postedLabel } from '../utils/format'

export default function JobDetails() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { isAuthenticated, isCandidate, isRecruiter } = useAuth()

  const [job, setJob] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const [applying, setApplying] = useState(false)
  const [applyError, setApplyError] = useState(null)
  const [applied, setApplied] = useState(false)
  const [checkingApplied, setCheckingApplied] = useState(false)
  const [applySuccess, setApplySuccess] = useState(false)

  /**
   * ApplicationResponse carries a real jobId, so "already applied" is an exact
   * id comparison rather than a title match.
   */
  const checkAlreadyApplied = useCallback(async () => {
    if (!isCandidate || !job?.id) return
    setCheckingApplied(true)
    try {
      const list = await getMyApplications()
      if (Array.isArray(list)) {
        setApplied(list.some((a) => a.jobId === job.id))
      }
    } catch {
      // Non-fatal — the Apply button simply stays available.
    } finally {
      setCheckingApplied(false)
    }
  }, [isCandidate, job])

  const load = useCallback(() => {
    setLoading(true)
    setError(null)
    getJob(id)
      .then((data) => setJob(data))
      .catch((e) => setError(e))
      .finally(() => setLoading(false))
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    if (job) checkAlreadyApplied()
  }, [job, checkAlreadyApplied])

  async function handleApply() {
    setApplyError(null)
    setApplying(true)
    try {
      await applyToJob(job.id)
      setApplied(true)
      setApplySuccess(true)
    } catch (e) {
      // 409 "You have already applied for this job" lands here.
      setApplyError(e)
      if (e.response?.status === 409) setApplied(true)
    } finally {
      setApplying(false)
    }
  }

  /* ------------------------------- Loading ------------------------------- */
  if (loading) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 lg:px-8">
        <Skeleton className="h-4 w-24" />
        <Skeleton className="mt-6 h-8 w-2/3" />
        <Skeleton className="mt-3 h-4 w-1/3" />
        <div className="mt-6 flex gap-2">
          <Skeleton className="h-7 w-24 rounded-full" />
          <Skeleton className="h-7 w-28 rounded-full" />
        </div>
        <div className="mt-8 space-y-3 rounded-xl border border-line bg-surface p-6">
          <Skeleton className="h-4 w-full" />
          <Skeleton className="h-4 w-11/12" />
          <Skeleton className="h-4 w-4/5" />
          <Skeleton className="h-4 w-2/3" />
        </div>
      </div>
    )
  }

  /* -------------------------------- Error -------------------------------- */
  if (error) {
    const notFound = error.response?.status === 404
    return (
      <div className="mx-auto max-w-4xl px-4 py-12 sm:px-6 lg:px-8">
        <Link
          to="/jobs"
          className="inline-flex items-center gap-1.5 text-sm font-medium
            text-slate-500 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Back to jobs
        </Link>

        <div className="mt-6">
          {notFound ? (
            <div className="rounded-xl border border-line bg-surface px-6 py-14 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center
                rounded-full bg-slate-100 text-slate-400">
                <AlertCircle className="h-6 w-6" aria-hidden="true" />
              </div>
              <h1 className="mt-4 text-xl font-semibold text-slate-900">
                Job not found
              </h1>
              <p className="mt-2 text-sm text-slate-500">
                This job may have been removed or the link is incorrect.
              </p>
              <div className="mt-6 flex justify-center">
                <Link to="/jobs">
                  <Button>Browse all jobs</Button>
                </Link>
              </div>
            </div>
          ) : (
            <ErrorMessage error={error} onRetry={load} />
          )}
        </div>
      </div>
    )
  }

  if (!job) return null

  const skills = splitSkills(job.requiredSkills)
  const posted = postedLabel(job.createdAt)

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 lg:px-8">
      <Link
        to="/jobs"
        className="inline-flex items-center gap-1.5 text-sm font-medium
          text-slate-500 transition-colors hover:text-slate-900"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Back to jobs
      </Link>

      {/* -------------------------------- Header ------------------------------- */}
      <header className="mt-5 rounded-xl border border-line bg-surface p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
                {job.title}
              </h1>
              <StatusBadge status={job.status} />
            </div>

            {job.companyName && (
              <p className="mt-1 text-sm font-medium text-slate-600">
                {job.companyName}
              </p>
            )}

            <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 text-sm text-slate-500">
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
                  {job.experienceRequired}+ years experience
                </span>
              )}
              {posted && (
                <span className="inline-flex items-center gap-1.5">
                  <Clock className="h-4 w-4 text-slate-400" aria-hidden="true" />
                  {posted}
                </span>
              )}
            </div>
          </div>

          {/* Action — candidates only. Recruiters never see apply controls. */}
          {!isRecruiter && (
            <div className="shrink-0 sm:pl-4">
              {!isAuthenticated ? (
                <div className="flex flex-col gap-2">
                  <Button
                    onClick={() => navigate('/login', { state: { from: `/jobs/${id}` } })}
                  >
                    Login to Apply
                  </Button>
                  <p className="text-center text-xs text-slate-400">
                    Required to apply
                  </p>
                </div>
              ) : !isCandidate ? (
                <p className="max-w-[180px] text-xs text-slate-400">
                  Only candidate accounts can apply.
                </p>
              ) : applied ? (
                <div className="flex items-center gap-2 rounded-lg border
                  border-green-200 bg-green-50 px-4 py-2.5">
                  <CheckCircle2 className="h-5 w-5 text-green-600" aria-hidden="true" />
                  <span className="text-sm font-medium text-green-800">
                    Application Submitted
                  </span>
                </div>
              ) : (
                <div className="flex flex-col gap-2">
                  <Button
                    onClick={handleApply}
                    loading={applying}
                    disabled={checkingApplied}
                    size="lg"
                  >
                    {applying ? 'Applying…' : 'Apply Now'}
                  </Button>
                  <Link
                    to="/candidate/applications"
                    className="text-center text-xs font-medium text-brand-700
                      hover:text-brand-800"
                  >
                    Track in My Applications
                  </Link>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Feedback banners */}
        {applySuccess && (
          <div className="mt-5 flex items-start gap-2.5 rounded-lg border
            border-green-200 bg-green-50 px-4 py-3">
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-green-600" aria-hidden="true" />
            <p className="text-sm text-green-800">
              Your application was submitted. You can track its status in
              My Applications.
            </p>
          </div>
        )}

        {applyError && (
          <div className="mt-5">
            <ErrorMessage error={applyError} />
          </div>
        )}
      </header>

      {/* ------------------------------ Description ---------------------------- */}
      <section className="mt-5 rounded-xl border border-line bg-surface p-6 shadow-sm">
        <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
          <FileText className="h-5 w-5 text-slate-400" aria-hidden="true" />
          Job description
        </h2>

        {job.description ? (
          <div className="mt-3 whitespace-pre-line text-sm leading-relaxed text-slate-600">
            {job.description}
          </div>
        ) : (
          <p className="mt-3 text-sm italic text-slate-400">
            No description provided for this role.
          </p>
        )}
      </section>

      {/* -------------------------------- Skills ------------------------------- */}
      <section className="mt-5 rounded-xl border border-line bg-surface p-6 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Required skills</h2>
        {skills.length > 0 ? (
          <ul className="mt-3 flex flex-wrap gap-2">
            {skills.map((s) => (
              <li
                key={s}
                className="rounded-md bg-slate-100 px-2.5 py-1.5 text-sm
                  font-medium text-slate-700"
              >
                {s}
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-3 text-sm italic text-slate-400">
            No specific skills listed.
          </p>
        )}
      </section>

      {/* ------------------------------- Details ------------------------------- */}
      <section className="mt-5 rounded-xl border border-line bg-surface p-6 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Job details</h2>
        <dl className="mt-3 grid gap-x-6 gap-y-3 sm:grid-cols-2">
          <Detail label="Status" value={<StatusBadge status={job.status} />} />
          <Detail
            label="Experience required"
            value={
              job.experienceRequired != null
                ? `${job.experienceRequired}+ years`
                : '—'
            }
          />
          <Detail label="Company" value={job.companyName || '—'} />
          <Detail label="Location" value={job.location || '—'} />
          <Detail label="Salary" value={job.salaryRange || '—'} />
          <Detail label="Posted" value={formatDate(job.createdAt) || '—'} />
          <Detail label="Job ID" value={`#${job.id}`} />
        </dl>
      </section>
    </div>
  )
}

function Detail({ label, value }) {
  return (
    <div className="flex items-center justify-between gap-4 border-b
      border-line pb-2.5 sm:border-b-0 sm:pb-0">
      <dt className="text-sm text-slate-500">{label}</dt>
      <dd className="text-sm font-medium text-slate-900">{value}</dd>
    </div>
  )
}
