import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import {
  Send,
  Clock,
  CheckCircle2,
  Circle,
  Award,
  Briefcase,
  ArrowRight,
  Sparkles,
} from 'lucide-react'
import StatCard from '../../components/ui/StatCard'
import Button from '../../components/ui/Button'
import ProgressBar from '../../components/ui/ProgressBar'
import JobCard from '../../components/JobCard'
import StatusBadge from '../../components/ui/StatusBadge'
import ErrorMessage from '../../components/ui/ErrorMessage'
import EmptyState from '../../components/ui/EmptyState'
import { RowSkeleton, JobCardSkeleton } from '../../components/ui/LoadingSkeleton'
import { getMyApplications } from '../../api/applicationApi'
import { getJobs, getRecommendedJobs } from '../../api/jobApi'
import { useAuth } from '../../context/AuthContext'
import { useCandidateProfile } from '../../hooks/useCandidateProfile'
import { formatDate, greeting, nameFromEmail } from '../../utils/format'

/** Profile checklist — derived from the real profile record, nothing invented. */
function profileChecks(profile) {
  if (!profile) {
    return [
      { key: 'basic', label: 'Basic information', done: false },
      { key: 'skills', label: 'Skills', done: false },
      { key: 'experience', label: 'Experience', done: false },
      { key: 'resume', label: 'Resume', done: false },
    ]
  }
  return [
    { key: 'basic', label: 'Basic information', done: Boolean(profile.fullName) },
    { key: 'skills', label: 'Skills', done: Boolean(profile.skills) },
    {
      key: 'experience',
      label: 'Experience',
      done: profile.experienceYears != null,
    },
    { key: 'resume', label: 'Resume', done: Boolean(profile.resumeLink) },
  ]
}

export default function CandidateDashboard() {
  const { user } = useAuth()
  const {
    profile,
    exists: profileExists,
    loading: profileLoading,
  } = useCandidateProfile()

  const [applications, setApplications] = useState([])
  const [jobs, setJobs] = useState([])
  const [recs, setRecs] = useState([])
  const [loadingApps, setLoadingApps] = useState(true)
  const [loadingJobs, setLoadingJobs] = useState(true)
  const [error, setError] = useState(null)

  useEffect(() => {
    let active = true
    setLoadingApps(true)
    getMyApplications({ page: 0, size: 5 })
      // The endpoint is a Spring Page; the dashboard wants a short recent
      // slice, so it reads the first page's `content` rather than the whole
      // history.
      .then((data) => active && setApplications(data?.content ?? []))
      .catch((e) => active && setError(e))
      .finally(() => active && setLoadingApps(false))
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    let active = true
    setLoadingJobs(true)
    // Best matches first; falls back to the latest jobs when the candidate
    // has no profile yet (the API has nothing to score against).
    getRecommendedJobs(3)
      .then((list) => active && setRecs(Array.isArray(list) ? list : []))
      .catch(() => {})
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
   * "In review" maps to APPLIED (submitted, awaiting a recruiter decision).
   */
  const stats = {
    total: applications.length,
    inReview: applications.filter((a) => a.status === 'APPLIED').length,
    shortlisted: applications.filter((a) => a.status === 'SHORTLISTED').length,
    offers: applications.filter((a) => a.status === 'OFFERED').length,
  }

  const recent = applications.slice(0, 5)

  const checks = profileChecks(profile)
  const strength = Math.round(
    (checks.filter((c) => c.done).length / checks.length) * 100,
  )
  const firstName =
    profile?.fullName?.split(' ')[0] || nameFromEmail(user?.email) || 'there'

  return (
    <div className="container-page py-8">
      {/* ------------------------------ Header ------------------------------ */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div className="min-w-0">
          <h1 className="text-2xl font-bold text-ink-900 sm:text-3xl">
            {greeting()}, {firstName}
          </h1>
          <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
            Here&apos;s what&apos;s happening with your job search.
          </p>
        </div>
        <div className="shrink-0">
          <Link to="/jobs">
            <Button>
              Find Jobs <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Button>
          </Link>
        </div>
      </div>

      {/* ------------------------------ Stats ------------------------------ */}
      {loadingApps ? (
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
          <StatCard label="Applications" value={stats.total} icon={Send} tone="brand" />
          <StatCard label="In review" value={stats.inReview} icon={Clock} />
          <StatCard label="Shortlisted" value={stats.shortlisted} icon={CheckCircle2} />
          <StatCard label="Offers" value={stats.offers} icon={Award} />
        </div>
      )}

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        {/* ------------------------ Recent applications -------------------- */}
        <section className="lg:col-span-2">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">
              Recent applications
            </h2>
            {applications.length > 0 && (
              <Link
                to="/candidate/applications"
                className="text-sm font-medium text-brand-700 transition-colors
                  hover:text-brand-800"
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
              description="Explore open positions and submit your first application — it will show up here."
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

        {/* ------------------------- Profile strength ---------------------- */}
        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">
              Profile strength
            </h2>
          </div>

          <div className="rounded-xl border border-line bg-surface p-5 shadow-card">
            <div className="flex items-center justify-between gap-3">
              <span className="text-sm font-medium text-slate-600">
                {profileLoading
                  ? 'Checking…'
                  : strength === 100
                    ? 'Profile complete'
                    : `${strength}% complete`}
              </span>
              {!profileLoading && strength === 100 && (
                <CheckCircle2 className="h-4.5 w-4.5 text-green-600" aria-hidden="true" />
              )}
            </div>

            <ProgressBar
              value={profileLoading ? 0 : strength}
              label="Profile strength"
              className="mt-2.5"
            />

            <ul className="mt-4 space-y-2">
              {checks.map((c) => (
                <li key={c.key} className="flex items-center gap-2 text-sm">
                  {c.done ? (
                    <CheckCircle2 className="h-4 w-4 shrink-0 text-green-600" aria-hidden="true" />
                  ) : (
                    <Circle className="h-4 w-4 shrink-0 text-slate-300" aria-hidden="true" />
                  )}
                  <span className={c.done ? 'text-slate-700' : 'text-slate-500'}>
                    {c.label}
                  </span>
                </li>
              ))}
            </ul>

            <p className="mt-4 text-xs leading-relaxed text-slate-500">
              A complete profile helps recruiters find you and improves your
              match score.
            </p>

            <div className="mt-4">
              <Link to="/candidate/profile">
                <Button variant="secondary" size="sm" className="w-full">
                  {profileExists ? 'Edit profile' : 'Complete profile'}
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Link>
            </div>
          </div>

          {!profileLoading && !profileExists && (
            <div className="mt-4 flex items-start gap-2.5 rounded-xl border
              border-brand-200 bg-brand-50 px-4 py-3">
              <Sparkles className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" aria-hidden="true" />
              <p className="text-xs leading-relaxed text-brand-800">
                You haven&apos;t set up your profile yet — it&apos;s required
                before you can apply.
              </p>
            </div>
          )}
        </section>
      </div>

      {/* -------------------------- Available jobs ------------------------ */}
      <section className="mt-8">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">
            {recs.length > 0 ? 'Recommended for you' : 'Latest jobs'}
          </h2>
          <Link
            to="/jobs"
            className="text-sm font-medium text-brand-700 transition-colors
              hover:text-brand-800"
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

        {!loadingJobs && recs.length > 0 && (
          <div className="space-y-4">
            {recs.map((r) => (
              <JobCard
                key={r.job.id}
                job={r.job}
                matchScore={r.matchScore}
                matchedSkills={r.matchedSkills}
              />
            ))}
          </div>
        )}

        {!loadingJobs && recs.length === 0 && jobs.length > 0 && (
          <div className="space-y-4">
            {jobs.slice(0, 3).map((job) => (
              <JobCard key={job.id} job={job} />
            ))}
          </div>
        )}
      </section>
    </div>
  )
}
