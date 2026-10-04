import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import {
  Send,
  Clock,
  CheckCircle2,
  XCircle,
  Briefcase,
  ArrowRight,
} from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import StatCard from '../../components/ui/StatCard'
import Card from '../../components/ui/Card'
import Button from '../../components/ui/Button'
import JobCard from '../../components/JobCard'
import StatusBadge from '../../components/ui/StatusBadge'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { RowSkeleton, JobCardSkeleton } from '../../components/ui/LoadingSkeleton'
import { getMyApplications } from '../../api/applicationApi'
import { getJobs } from '../../api/jobApi'
import { useAuth } from '../../context/AuthContext'
import { useCandidateProfile } from '../../hooks/useCandidateProfile'
import { formatDate } from '../../utils/format'

export default function CandidateDashboard() {
  const { user } = useAuth()
  const {
    exists: profileExists,
    loading: profileLoading,
    refresh: refreshProfile,
  } = useCandidateProfile()

  const [applications, setApplications] = useState([])
  const [jobs, setJobs] = useState([])
  const [loadingApps, setLoadingApps] = useState(true)
  const [loadingJobs, setLoadingJobs] = useState(true)
  const [error, setError] = useState(null)

  useEffect(() => {
    let active = true
    setLoadingApps(true)
    getMyApplications()
      .then((data) => active && setApplications(Array.isArray(data) ? data : []))
      .catch((e) => active && setError(e))
      .finally(() => active && setLoadingApps(false))
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    let active = true
    setLoadingJobs(true)
    getJobs({ page: 0, size: 4 })
      .then((data) => {
        if (!active) return
        // GET /jobs already returns PUBLISHED only; this is belt-and-braces.
        setJobs((data.content || []).filter((j) => j.status === 'PUBLISHED'))
      })
      .catch(() => {})
      .finally(() => active && setLoadingJobs(false))
    return () => {
      active = false
    }
  }, [])

  /*
   * Stats derived ONLY from real application records.
   * Backend ApplicationStatus = APPLIED | SHORTLISTED | REJECTED | OFFERED
   * "Pending" maps to APPLIED (still awaiting a recruiter decision).
   */
  const stats = {
    total: applications.length,
    pending: applications.filter((a) => a.status === 'APPLIED').length,
    shortlisted: applications.filter((a) => a.status === 'SHORTLISTED').length,
    rejected: applications.filter((a) => a.status === 'REJECTED').length,
  }

  const recent = applications.slice(0, 5)

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      <PageHeader
        title={`Welcome back${user?.email ? `, ${user.email.split('@')[0]}` : ''}`}
        description="Here's a summary of your job search activity."
        actions={
          <Link to="/jobs">
            <Button>
              Find Jobs <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Button>
          </Link>
        }
      />

      {/* ------------------------------ Stats ------------------------------ */}
      {loadingApps ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="rounded-xl border border-line bg-surface p-5">
              <div className="skeleton h-4 w-24" />
              <div className="skeleton mt-3 h-8 w-16" />
            </div>
          ))}
        </div>
      ) : error ? (
        <ErrorMessage error={error} onRetry={() => window.location.reload()} />
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <StatCard label="Applications" value={stats.total} icon={Send} tone="brand" />
          <StatCard label="Pending" value={stats.pending} icon={Clock} />
          <StatCard label="Shortlisted" value={stats.shortlisted} icon={CheckCircle2} />
          <StatCard label="Rejected" value={stats.rejected} icon={XCircle} />
        </div>
      )}

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        {/* ------------------------ Recent applications -------------------- */}
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">
              Recent applications
            </h2>
            {applications.length > 0 && (
              <Link
                to="/candidate/applications"
                className="text-sm font-medium text-brand-700 hover:text-brand-800"
              >
                View all
              </Link>
            )}
          </div>

          {loadingApps && <RowSkeleton count={3} />}

          {!loadingApps && !error && recent.length === 0 && (
            <EmptyState
              icon={Briefcase}
              title="No applications yet"
              description="Start applying to jobs and they'll show up here."
              action={
                <Link to="/jobs">
                  <Button size="sm">Browse jobs</Button>
                </Link>
              }
            />
          )}

          {!loadingApps && recent.length > 0 && (
            <div className="overflow-hidden rounded-xl border border-line bg-surface">
              {recent.map((app, i) => (
                <div
                  key={app.id}
                  className={`flex items-center justify-between gap-3 p-4 ${
                    i > 0 ? 'border-t border-line' : ''
                  }`}
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-900">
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
                    </p>
                    <p className="mt-0.5 text-xs text-slate-500">
                      {formatDate(app.appliedAt) || 'Date unavailable'}
                      {app.matchScore != null && ` · ${app.matchScore}% match`}
                    </p>
                  </div>
                  <StatusBadge status={app.status} />
                </div>
              ))}
            </div>
          )}
        </section>

        {/* -------------------------- Available jobs ------------------------ */}
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">Latest jobs</h2>
            <Link
              to="/jobs"
              className="text-sm font-medium text-brand-700 hover:text-brand-800"
            >
              View all
            </Link>
          </div>

          {loadingJobs && <JobCardSkeleton count={3} />}

          {!loadingJobs && jobs.length === 0 && (
            <EmptyState
              icon={Briefcase}
              title="No published jobs"
              description="New roles will appear here as recruiters publish them."
            />
          )}

          {!loadingJobs && jobs.length > 0 && (
            <div className="space-y-3">
              {jobs.slice(0, 3).map((job) => (
                <JobCard key={job.id} job={job} />
              ))}
            </div>
          )}
        </section>
      </div>

      {/* Complete profile nudge — driven by GET /api/v1/profile/candidate. */}
      {!profileLoading && !profileExists && (
        <Card className="mt-6">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center
            sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-slate-900">
                Complete your profile
              </h2>
              <p className="mt-1 text-sm text-slate-500">
                Add your skills and experience so recruiters can find you.
              </p>
            </div>
            <Link to="/candidate/profile">
              <Button variant="secondary" onClick={refreshProfile}>
                Set up profile
              </Button>
            </Link>
          </div>
        </Card>
      )}
    </div>
  )
}
