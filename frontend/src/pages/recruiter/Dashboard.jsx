import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import {
  Plus,
  Briefcase,
  Globe,
  FileText,
  ArrowRight,
  Inbox,
} from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatCard from '../../components/ui/StatCard'
import Button from '../../components/ui/Button'
import JobCard from '../../components/JobCard'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { JobCardSkeleton } from '../../components/ui/LoadingSkeleton'
import { getJobsByRecruiter } from '../../api/jobApi'
import { getApplicationsForJob } from '../../api/applicationApi'
import { useRecruiterProfile } from '../../hooks/useRecruiterProfile'
import { useAuth } from '../../context/AuthContext'
import { greeting, nameFromEmail, timeAgo } from '../../utils/format'

/**
 * GET /api/v1/profile/recruiter  (for the recruiterId)
 * GET /api/v1/jobs/recruiter/{recruiterId}
 * GET /api/v1/applications/job/{jobId}   (one call per job, for the totals)
 *
 * The backend exposes no aggregate stats endpoint, so every figure on this
 * page is summed from real per-job application lists.
 */
export default function RecruiterDashboard() {
  const { user } = useAuth()
  const {
    recruiterId,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
    exists: profileExists,
  } = useRecruiterProfile()

  const [jobs, setJobs] = useState([])
  const [applications, setApplications] = useState([]) // { jobTitle, appliedAt, status }
  const [loading, setLoading] = useState(true)
  const [counting, setCounting] = useState(false)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (profileLoading) return
    if (!recruiterId) {
      setLoading(false)
      return
    }
    let active = true
    setLoading(true)
    setError(null)

    getJobsByRecruiter(recruiterId)
      .then(async (list) => {
        if (!active) return
        const arr = Array.isArray(list) ? list : []
        setJobs(arr)

        // Sum applications across the recruiter's jobs (real backend data).
        if (arr.length > 0) {
          setCounting(true)
          const results = await Promise.allSettled(
            arr.map((j) => getApplicationsForJob(j.id)),
          )
          if (!active) return

          const all = []
          results.forEach((r, i) => {
            if (r.status === 'fulfilled' && Array.isArray(r.value)) {
              r.value.forEach((a) =>
                all.push({
                  id: a.id,
                  jobId: arr[i].id,
                  jobTitle: a.jobTitle || arr[i].title,
                  appliedAt: a.appliedAt,
                  status: a.status,
                }),
              )
            }
          })
          all.sort((a, b) => new Date(b.appliedAt) - new Date(a.appliedAt))
          setApplications(all)
          setCounting(false)
        } else {
          setApplications([])
          setCounting(false)
        }
      })
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))

    return () => {
      active = false
    }
  }, [recruiterId, profileLoading])

  const firstName = nameFromEmail(user?.email) || 'there'

  /* --------------------------- Profile loading --------------------------- */
  if (profileLoading) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Recruiter Dashboard" />
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="rounded-xl border border-line bg-surface p-5">
              <div className="skeleton h-4 w-24" />
              <div className="skeleton mt-3 h-8 w-16" />
            </div>
          ))}
        </div>
      </div>
    )
  }

  /* ------------------------- Missing recruiterId ------------------------- */
  if (profileError) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Recruiter Dashboard" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  if (!profileExists || !recruiterId) {
    return (
      <div className="container-page py-8">
        <PageHeader title="Recruiter Dashboard" />
        <EmptyState
          icon={Briefcase}
          title="Set up your company profile first"
          description="We couldn't find a company profile for your account. Create one to post jobs and manage your listings."
          action={
            <Link to="/recruiter/profile">
              <Button>Create company profile</Button>
            </Link>
          }
        />
      </div>
    )
  }

  const stats = {
    total: jobs.length,
    active: jobs.filter((j) => j.status === 'PUBLISHED').length,
    applications: applications.length,
    shortlisted: applications.filter((a) => a.status === 'SHORTLISTED').length,
    draft: jobs.filter((j) => j.status === 'DRAFT').length,
  }

  const recent = [...jobs]
    .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
    .slice(0, 3)

  const activity = applications.slice(0, 5)

  return (
    <div className="container-page py-8">
      {/* ------------------------------ Header ------------------------------ */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="min-w-0">
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
            {greeting()}, {firstName} 👋
          </h1>
          <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
            Here&apos;s your hiring activity.
          </p>
        </div>
        <div className="shrink-0">
          <Link to="/recruiter/jobs/new">
            <Button>
              <Plus className="h-4 w-4" aria-hidden="true" /> Post a Job
            </Button>
          </Link>
        </div>
      </div>

      {/* ------------------------------ Stats ------------------------------ */}
      {loading ? (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="rounded-xl border border-line bg-surface p-5">
              <div className="skeleton h-4 w-24" />
              <div className="skeleton mt-3 h-8 w-16" />
            </div>
          ))}
        </div>
      ) : error ? (
        <div className="mt-6">
          <ErrorMessage error={error} onRetry={() => window.location.reload()} />
        </div>
      ) : (
        <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard label="Total jobs" value={stats.total} icon={Briefcase} tone="brand" />
          <StatCard label="Active jobs" value={stats.active} icon={Globe} />
          <StatCard
            label="Applications"
            value={counting ? '…' : stats.applications}
            icon={FileText}
          />
          <StatCard
            label="Shortlisted"
            value={counting ? '…' : stats.shortlisted}
            icon={Inbox}
          />
        </div>
      )}

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        {/* --------------------------- Recent jobs --------------------------- */}
        <section className="lg:col-span-2">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">Recent jobs</h2>
            {jobs.length > 0 && (
              <Link
                to="/recruiter/jobs"
                className="text-sm font-medium text-brand-700 transition-colors
                  hover:text-brand-800"
              >
                View all <ArrowRight className="inline h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            )}
          </div>

          {loading && <JobCardSkeleton count={3} />}

          {!loading && !error && jobs.length === 0 && (
            <EmptyState
              icon={Briefcase}
              title="You haven't posted any jobs"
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
              {recent.map((job) => (
                <JobCard key={job.id} job={job} showStatus />
              ))}
            </div>
          )}
        </section>

        {/* ------------------------- Recent activity ------------------------- */}
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">
              Recent activity
            </h2>
          </div>

          <div className="rounded-xl border border-line bg-surface shadow-card">
            {loading && (
              <div className="space-y-3 p-4">
                {[0, 1, 2].map((i) => (
                  <div key={i} className="skeleton h-10 w-full" />
                ))}
              </div>
            )}

            {!loading && !error && activity.length === 0 && (
              <div className="px-5 py-10 text-center">
                <Inbox className="mx-auto h-7 w-7 text-slate-300" aria-hidden="true" />
                <p className="mt-3 text-sm font-medium text-slate-700">
                  No activity yet
                </p>
                <p className="mx-auto mt-1 max-w-[240px] text-xs leading-relaxed text-slate-500">
                  Applications and status changes will show up here as candidates
                  respond to your jobs.
                </p>
              </div>
            )}

            {!loading && !error && activity.length > 0 && (
              <ul className="divide-y divide-line">
                {activity.map((a) => (
                  <li key={a.id} className="flex items-start gap-3 px-4 py-3.5">
                    <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full
                      bg-brand-500" aria-hidden="true" />
                    <div className="min-w-0 flex-1">
                      <p className="text-sm leading-snug text-slate-700">
                        New application for{' '}
                        <Link
                          to={`/jobs/${a.jobId}`}
                          className="font-medium text-slate-900 transition-colors
                            hover:text-brand-700"
                        >
                          {a.jobTitle}
                        </Link>
                      </p>
                      <p className="mt-0.5 text-xs text-slate-400">
                        {timeAgo(a.appliedAt) || 'Recently'}
                      </p>
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </div>

          {/* Draft hint — real derived stat */}
          {!loading && !error && stats.draft > 0 && (
            <p className="mt-4 text-sm text-slate-500">
              You have {stats.draft} draft job{stats.draft === 1 ? '' : 's'} —
              publish them from{' '}
              <Link
                to="/recruiter/jobs"
                className="font-medium text-brand-700 transition-colors hover:text-brand-800"
              >
                My Jobs
              </Link>{' '}
              to make them visible to candidates.
            </p>
          )}
        </section>
      </div>
    </div>
  )
}
