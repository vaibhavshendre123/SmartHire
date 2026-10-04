import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import {
  Plus,
  Briefcase,
  Globe,
  Archive,
  FileText,
  ArrowRight,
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

/**
 * GET /api/v1/profile/recruiter  (for the recruiterId)
 * GET /api/v1/jobs/recruiter/{recruiterId}
 *
 * The recruiterId comes from the server-side company profile, so it is no
 * longer cached on the device.
 *
 * The backend exposes no aggregate stats endpoint, so totals are summed from
 * real per-job application lists.
 */
export default function RecruiterDashboard() {
  const {
    recruiterId,
    loading: profileLoading,
    error: profileError,
    refresh: refreshProfile,
    exists: profileExists,
  } = useRecruiterProfile()

  const [jobs, setJobs] = useState([])
  const [appCount, setAppCount] = useState(0)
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
          const total = results.reduce((sum, r) => {
            return sum + (r.status === 'fulfilled' && Array.isArray(r.value) ? r.value.length : 0)
          }, 0)
          setAppCount(total)
          setCounting(false)
        }
      })
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))

    return () => {
      active = false
    }
  }, [recruiterId, profileLoading])

  /* --------------------------- Profile loading --------------------------- */
  if (profileLoading) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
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
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="Recruiter Dashboard" />
        <ErrorMessage error={profileError} onRetry={refreshProfile} />
      </div>
    )
  }

  if (!profileExists || !recruiterId) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <PageHeader title="Recruiter Dashboard" />
        <EmptyState
          icon={Briefcase}
          title="Set up your company profile first"
          description="We couldn't find a company profile for your account. Create one to post jobs and load your listings."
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
    closed: jobs.filter((j) => j.status === 'CLOSED').length,
    draft: jobs.filter((j) => j.status === 'DRAFT').length,
  }

  const recent = [...jobs]
    .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
    .slice(0, 4)

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      <PageHeader
        title="Recruiter Dashboard"
        description="An overview of your jobs and candidate activity."
        actions={
          <Link to="/recruiter/jobs/new">
            <Button>
              <Plus className="h-4 w-4" aria-hidden="true" /> Post a Job
            </Button>
          </Link>
        }
      />

      {loading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="rounded-xl border border-line bg-surface p-5">
              <div className="skeleton h-4 w-24" />
              <div className="skeleton mt-3 h-8 w-16" />
            </div>
          ))}
        </div>
      ) : error ? (
        <ErrorMessage
          error={error}
          onRetry={() => window.location.reload()}
        />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard label="Total jobs" value={stats.total} icon={Briefcase} tone="brand" />
          <StatCard label="Active jobs" value={stats.active} icon={Globe} />
          <StatCard label="Closed jobs" value={stats.closed} icon={Archive} />
          <StatCard
            label="Applications"
            value={counting ? '…' : appCount}
            icon={FileText}
          />
        </div>
      )}

      {/* --------------------------- Recent jobs --------------------------- */}
      <div className="mt-8">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">Recent jobs</h2>
          {jobs.length > 0 && (
            <Link
              to="/recruiter/jobs"
              className="text-sm font-medium text-brand-700 hover:text-brand-800"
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
          <div className="space-y-3">
            {recent.map((job) => (
              <JobCard key={job.id} job={job} showStatus />
            ))}
          </div>
        )}
      </div>

      {/* Draft hint — real derived stat */}
      {!loading && !error && stats.draft > 0 && (
        <p className="mt-4 text-sm text-slate-500">
          You have {stats.draft} draft job{stats.draft === 1 ? '' : 's'} — publish
          them from{' '}
          <Link to="/recruiter/jobs" className="font-medium text-brand-700 hover:text-brand-800">
            My Jobs
          </Link>{' '}
          to make them visible to candidates.
        </p>
      )}
    </div>
  )
}
