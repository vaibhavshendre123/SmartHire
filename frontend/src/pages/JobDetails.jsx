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
  Building2,
} from 'lucide-react'
import Button from '../components/ui/Button'
import StatusBadge from '../components/ui/StatusBadge'
import ErrorMessage from '../components/ui/ErrorMessage'
import Avatar from '../components/ui/Avatar'
import { Skeleton } from '../components/ui/LoadingSkeleton'
import { useToast } from '../components/ui/Toast'
import { getJob } from '../api/jobApi'
import { applyToJob, getMyApplications } from '../api/applicationApi'
import { useAuth } from '../context/AuthContext'
import { useCandidateProfile } from '../hooks/useCandidateProfile'
import { splitSkills, formatDate, timeAgo, formatSalary } from '../utils/format'

export default function JobDetails() {
  const { id } = useParams()
  const navigate = useNavigate()
  const toast = useToast()
  const { isAuthenticated, isCandidate, isRecruiter } = useAuth()

  /**
   * The backend rejects an application when the candidate has no profile yet,
   * so the panel steers them to complete it instead of failing after a click.
   */
  const { profile: myProfile, loading: profileLoading } = useCandidateProfile(
    isAuthenticated && isCandidate,
  )
  const needsProfile = isAuthenticated && isCandidate && !profileLoading && !myProfile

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
      toast.success('Application submitted')
    } catch (e) {
      // 409 "You have already applied for this job" lands here.
      setApplyError(e)
      if (e.response?.status === 409) setApplied(true)
    } finally {
      setApplying(false)
    }
  }

  /* ------------------------------ Apply panel ------------------------------ */
  const applyPrimary = job ? (
    <>
      {!isAuthenticated ? (
        <Button
          size="lg"
          className="w-full"
          onClick={() => navigate('/login', { state: { from: `/jobs/${id}` } })}
        >
          Sign in to apply
        </Button>
      ) : isRecruiter ? (
        <p className="text-center text-xs leading-relaxed text-slate-400">
          Recruiter accounts can’t apply to jobs. Switch to a candidate account
          to submit an application.
        </p>
      ) : applied ? (
        <div className="flex flex-col items-center gap-2 rounded-lg border
          border-green-200 bg-green-50 px-4 py-3 text-center">
          <CheckCircle2 className="h-6 w-6 text-green-600" aria-hidden="true" />
          <span className="text-sm font-semibold text-green-800">
            Application submitted
          </span>
          <Link
            to="/candidate/applications"
            className="text-xs font-medium text-brand-700 hover:text-brand-800"
          >
            Track it in My Applications
          </Link>
        </div>
      ) : needsProfile ? (
        <>
          <Button
            size="lg"
            className="w-full"
            onClick={() => navigate('/candidate/profile')}
          >
            Complete your profile
          </Button>
          <p className="mt-2 text-center text-xs leading-relaxed text-slate-500">
            Your profile is what recruiters see — it&apos;s required before you
            can apply.
          </p>
        </>
      ) : (
        <Button
          size="lg"
          className="w-full"
          onClick={handleApply}
          loading={applying}
          disabled={checkingApplied}
        >
          {applying ? 'Applying…' : 'Apply Now'}
        </Button>
      )}
    </>
  ) : null

  const applyHint =
    job && isAuthenticated && !isRecruiter && !applied && !needsProfile && (
    <Link
      to="/candidate/applications"
      className="mt-2 block text-center text-xs font-medium text-brand-700
        transition-colors hover:text-brand-800"
    >
      Track in My Applications
    </Link>
  )

  /* ------------------------------- Loading ------------------------------- */
  if (loading) {
    return (
      <div className="container-page py-8">
        <Skeleton className="h-4 w-24" />
        <div className="mt-6 grid gap-6 lg:grid-cols-[1fr_320px]">
          <div className="space-y-3">
            <Skeleton className="h-8 w-2/3" />
            <Skeleton className="h-4 w-1/3" />
            <div className="mt-6 space-y-3 rounded-xl border border-line bg-surface p-6">
              <Skeleton className="h-4 w-full" />
              <Skeleton className="h-4 w-11/12" />
              <Skeleton className="h-4 w-4/5" />
              <Skeleton className="h-4 w-2/3" />
            </div>
          </div>
          <div className="h-48 rounded-xl border border-line bg-surface p-6">
            <Skeleton className="h-11 w-full" />
            <Skeleton className="mt-3 h-4 w-2/3" />
          </div>
        </div>
      </div>
    )
  }

  /* -------------------------------- Error -------------------------------- */
  if (error) {
    const notFound = error.response?.status === 404
    return (
      <div className="container-page py-12">
        <Link
          to="/jobs"
          className="inline-flex items-center gap-1.5 text-sm font-medium
            text-slate-500 transition-colors hover:text-slate-900"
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
  const posted = timeAgo(job.createdAt) || formatDate(job.createdAt)
  const salary = formatSalary(job.salaryRange)
  const showApplyPanel = !isRecruiter

  return (
    <div className="container-page py-6 pb-28 sm:pb-8">
      <Link
        to="/jobs"
        className="inline-flex items-center gap-1.5 text-sm font-medium
          text-slate-500 transition-colors hover:text-slate-900"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Back to jobs
      </Link>

      <div className="mt-5 grid gap-6 lg:grid-cols-[1fr_320px]">
        {/* ----------------------------- Main column ----------------------------- */}
        <div className="min-w-0">
          {/* Header */}
          <header
            className="rounded-2xl border border-white/80 p-6 shadow-raised"
            style={{ backgroundImage: 'linear-gradient(135deg, #ffffff 0%, #f5f3ff 100%)' }}
          >
            <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-700">
              Job details
            </p>
            <div className="mt-4 flex items-start gap-4">
              <Avatar name={job.companyName || job.title} size="lg" className="mt-0.5" />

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
              </div>
            </div>

            <div className="mt-5 grid gap-3 border-t border-line pt-4
              sm:grid-cols-2">
              <Meta icon={MapPin} label="Location" value={job.location} />
              <Meta
                icon={Briefcase}
                label="Experience"
                value={
                  job.experienceRequired != null
                    ? `${job.experienceRequired}+ years`
                    : null
                }
              />
              <Meta icon={IndianRupee} label="Salary" value={salary} />
              <Meta icon={Clock} label="Posted" value={formatDate(job.createdAt)} />
            </div>
          </header>

          {/* Description */}
          <section className="mt-5 rounded-2xl border border-line bg-surface p-6 shadow-card">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
              <FileText className="h-5 w-5 text-slate-400" aria-hidden="true" />
              About the role
            </h2>

            {job.description ? (
              <div className="mt-3 whitespace-pre-line text-sm leading-relaxed text-slate-600">
                {job.description}
              </div>
            ) : (
              <p className="mt-3 text-sm italic text-slate-400">
                No description has been provided for this role yet.
              </p>
            )}
          </section>

          {/* Skills */}
          <section className="mt-5 rounded-2xl border border-line bg-surface p-6 shadow-card">
            <h2 className="text-base font-semibold text-slate-900">
              Required skills
            </h2>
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
                No specific skills listed for this role.
              </p>
            )}
          </section>

          {/* Company + details */}
          <section className="mt-5 rounded-2xl border border-line bg-surface p-6 shadow-card">
            <h2 className="flex items-center gap-2 text-base font-semibold text-slate-900">
              <Building2 className="h-5 w-5 text-slate-400" aria-hidden="true" />
              About the company
            </h2>
            <div className="mt-3 flex items-center gap-3">
              <Avatar name={job.companyName || job.title} size="md" />
              <div>
                <p className="text-sm font-medium text-slate-900">
                  {job.companyName || 'Company not set'}
                </p>
                <p className="text-xs text-slate-500">
                  {job.location ? `Based in ${job.location}` : 'Location not set'}
                </p>
              </div>
            </div>

            <p className="mt-4 border-t border-line pt-4 text-xs text-slate-500">
              {applied
                ? 'You have already applied — track its progress in My Applications.'
                : needsProfile
                  ? 'Complete your profile, then apply to share it with the hiring team.'
                  : 'Apply to share your profile and match score with the hiring team.'}
            </p>
          </section>

          {/* Inline feedback */}
          {applySuccess && applied && (
            <div className="mt-5 flex items-start gap-2.5 rounded-lg border
              border-green-200 bg-green-50 px-4 py-3">
              <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-green-600" aria-hidden="true" />
              <div>
                <p className="text-sm font-medium text-green-800">
                  Application submitted
                </p>
                <p className="mt-0.5 text-sm text-green-700">
                  Your application is with the recruiter — track its status in
                  My Applications.
                </p>
              </div>
            </div>
          )}

          {applyError && (
            <div className="mt-5">
              <ErrorMessage error={applyError} />
            </div>
          )}
        </div>

        {/* --------------------------- Action panel ----------------------------- */}
        {showApplyPanel && (
          <aside className="hidden lg:block">
            <div className="sticky top-24 overflow-hidden rounded-2xl border
              border-white/80 bg-surface p-5 shadow-raised">
              <div
                className="-mx-5 -mt-5 mb-5 h-1.5"
                style={{ backgroundImage: 'linear-gradient(90deg, #4f46e5, #9333ea)' }}
                aria-hidden="true"
              />
              <div className="flex flex-col gap-1.5">
                <p className="text-xs font-medium uppercase tracking-wide text-slate-400">
                  Apply for this role
                </p>
                <div className="mt-1">
                  {applyPrimary}
                  {applyHint}
                </div>
              </div>

              <dl className="mt-5 space-y-3 border-t border-line pt-4 text-sm">
                <div className="flex items-center justify-between gap-3">
                  <dt className="text-slate-500">Posted</dt>
                  <dd className="font-medium text-slate-700">{posted || '—'}</dd>
                </div>
                <div className="flex items-center justify-between gap-3">
                  <dt className="text-slate-500">Job ID</dt>
                  <dd className="font-medium text-slate-700">#{job.id}</dd>
                </div>
              </dl>
            </div>
          </aside>
        )}
      </div>

      {/* Mobile bottom action bar */}
      {showApplyPanel && (
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-line
          bg-surface/95 px-4 py-3 backdrop-blur lg:hidden">
          <div className="mx-auto max-w-3xl">{applyPrimary}</div>
        </div>
      )}
    </div>
  )
}

/** Icon + label + value line used in the job header. */
function Meta({ icon: Icon, label, value }) {
  if (!value) return null
  return (
    <div className="flex items-center gap-2 text-sm">
      <Icon className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
      <span className="text-slate-400">{label}</span>
      <span className="ml-auto font-medium text-slate-700">{value}</span>
    </div>
  )
}
