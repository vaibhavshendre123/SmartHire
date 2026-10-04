import { useState, useEffect } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  Search,
  MapPin,
  ArrowRight,
  UserPlus,
  Briefcase,
  FileText,
  CheckCircle2,
  Users,
  Target,
  Shield,
} from 'lucide-react'
import Button from '../components/ui/Button'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import EmptyState from '../components/ui/EmptyState'
import JobCard from '../components/JobCard'
import { getJobs } from '../api/jobApi'
import { useAuth } from '../context/AuthContext'

const STEPS = [
  {
    icon: UserPlus,
    title: 'Create your account',
    text: 'Sign up as a candidate or a recruiter in under a minute.',
  },
  {
    icon: FileText,
    title: 'Build your profile',
    text: 'Candidates add skills and experience; recruiters add company details.',
  },
  {
    icon: CheckCircle2,
    title: 'Apply or hire',
    text: 'Candidates apply with one click. Recruiters shortlist the best fit.',
  },
]

const FEATURES = [
  {
    icon: Search,
    title: 'Smart search',
    text: 'Filter open roles by skill and location to reach the right match faster.',
  },
  {
    icon: Target,
    title: 'Match scoring',
    text: 'Every application is scored against the required skills automatically.',
  },
  {
    icon: Shield,
    title: 'Role-based access',
    text: 'Separate, protected experiences for candidates and recruiters.',
  },
]

export default function Landing() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()

  const [keyword, setKeyword] = useState('')
  const [location, setLocation] = useState('')
  const [featured, setFeatured] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // Latest published jobs — real backend data, no placeholders.
  useEffect(() => {
    let active = true
    setLoading(true)
    getJobs({ page: 0, size: 3 })
      .then((data) => {
        if (!active) return
        const published = (data.content || []).filter(
          (j) => j.status === 'PUBLISHED',
        )
        setFeatured(published)
        setError(null)
      })
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))
    return () => {
      active = false
    }
  }, [])

  function handleSearch(e) {
    e.preventDefault()
    const params = new URLSearchParams()
    if (keyword.trim()) params.set('skill', keyword.trim())
    if (location.trim()) params.set('location', location.trim())
    navigate(`/jobs${params.toString() ? `?${params}` : ''}`)
  }

  function handleCta() {
    if (isAuthenticated) {
      navigate(
        user?.role === 'RECRUITER' ? '/recruiter/dashboard' : '/candidate/dashboard',
      )
    } else {
      navigate('/jobs')
    }
  }

  return (
    <>
      {/* ------------------------------- Hero ------------------------------- */}
      <section className="border-b border-line bg-surface">
        <div className="mx-auto max-w-7xl px-4 py-16 sm:px-6 sm:py-20 lg:px-8 lg:py-24">
          <div className="max-w-3xl">
            <span className="inline-flex items-center rounded-full border border-brand-200
              bg-brand-50 px-3 py-1 text-xs font-medium text-brand-700">
              A modern job portal
            </span>

            <h1 className="mt-5 text-4xl font-semibold leading-tight tracking-tight
              text-slate-900 sm:text-5xl">
              Find the right opportunity.
              <br />
              <span className="text-brand-700">Build your future.</span>
            </h1>

            <p className="mt-5 max-w-2xl text-base leading-relaxed text-slate-600 sm:text-lg">
              SmartHire connects skilled candidates with recruiters in one place.
              Search open roles, apply in seconds, and track every application —
              while recruiters publish jobs and shortlist the strongest match.
            </p>

            <div className="mt-8 flex flex-wrap gap-3">
              <Button size="lg" onClick={handleCta}>
                Find Jobs
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Button>
              {!isAuthenticated && (
                <Link
                  to="/register"
                  className="inline-flex h-12 items-center justify-center rounded-lg
                    border border-slate-300 bg-white px-6 text-base font-medium
                    text-slate-700 transition-colors hover:bg-slate-50"
                >
                  Create Account
                </Link>
              )}
            </div>

            {/* Search section */}
            <form
              onSubmit={handleSearch}
              className="mt-10 rounded-xl border border-line bg-canvas p-4 sm:p-5"
              role="search"
            >
              <div className="grid gap-3 sm:grid-cols-[1fr_1fr_auto]">
                <div className="relative">
                  <Search
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                      -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    value={keyword}
                    onChange={(e) => setKeyword(e.target.value)}
                    placeholder="Job title or keyword"
                    aria-label="Job title or keyword"
                    className="h-12 w-full rounded-lg border border-slate-300 bg-white
                      pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                      hover:border-slate-400 focus:outline-none focus:ring-2
                      focus:ring-brand-500/40"
                  />
                </div>

                <div className="relative">
                  <MapPin
                    className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                      -translate-y-1/2 text-slate-400"
                    aria-hidden="true"
                  />
                  <input
                    value={location}
                    onChange={(e) => setLocation(e.target.value)}
                    placeholder="Location"
                    aria-label="Location"
                    className="h-12 w-full rounded-lg border border-slate-300 bg-white
                      pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                      hover:border-slate-400 focus:outline-none focus:ring-2
                      focus:ring-brand-500/40"
                  />
                </div>

                <Button type="submit" size="lg" className="sm:w-auto">
                  Search
                </Button>
              </div>
            </form>
          </div>
        </div>
      </section>

      {/* ---------------------------- Why SmartHire -------------------------- */}
      <section className="mx-auto max-w-7xl px-4 py-14 sm:px-6 lg:px-8">
        <div className="max-w-2xl">
          <h2 className="text-2xl font-semibold tracking-tight text-slate-900">
            Why SmartHire
          </h2>
          <p className="mt-2 text-sm leading-relaxed text-slate-500">
            Everything needed to move from opening to offer, without the clutter.
          </p>
        </div>

        <div className="mt-8 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {FEATURES.map((f) => (
            <div
              key={f.title}
              className="rounded-xl border border-line bg-surface p-6 transition-colors
                hover:border-slate-300"
            >
              <div className="flex h-10 w-10 items-center justify-center rounded-lg
                bg-brand-50 text-brand-700">
                <f.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </div>
              <h3 className="mt-4 text-base font-semibold text-slate-900">
                {f.title}
              </h3>
              <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
                {f.text}
              </p>
            </div>
          ))}
        </div>
      </section>

      {/* --------------------------- 3-step process -------------------------- */}
      <section className="border-y border-line bg-surface">
        <div className="mx-auto max-w-7xl px-4 py-14 sm:px-6 lg:px-8">
          <h2 className="text-2xl font-semibold tracking-tight text-slate-900">
            How it works
          </h2>
          <p className="mt-2 text-sm text-slate-500">Three simple steps.</p>

          <ol className="mt-8 grid gap-6 sm:grid-cols-3">
            {STEPS.map((s, i) => (
              <li key={s.title} className="relative">
                <div className="flex items-center gap-3">
                  <span className="flex h-9 w-9 shrink-0 items-center justify-center
                    rounded-full bg-brand-600 text-sm font-semibold text-white">
                    {i + 1}
                  </span>
                  <s.icon className="h-5 w-5 text-slate-400" aria-hidden="true" />
                </div>
                <h3 className="mt-4 text-base font-semibold text-slate-900">
                  {s.title}
                </h3>
                <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
                  {s.text}
                </p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* --------------------------- Featured jobs --------------------------- */}
      <section className="mx-auto max-w-7xl px-4 py-14 sm:px-6 lg:px-8">
        <div className="flex items-end justify-between gap-4">
          <div>
            <h2 className="text-2xl font-semibold tracking-tight text-slate-900">
              Latest jobs
            </h2>
            <p className="mt-2 text-sm text-slate-500">
              Recently published roles on SmartHire.
            </p>
          </div>
          <Link
            to="/jobs"
            className="shrink-0 text-sm font-medium text-brand-700 hover:text-brand-800"
          >
            View all jobs →
          </Link>
        </div>

        <div className="mt-6">
          {loading && <JobCardSkeleton count={3} />}

          {!loading && error && (
            <p className="text-sm text-slate-500">
              Job listings are unavailable right now. Please try again shortly.
            </p>
          )}

          {!loading && !error && featured.length === 0 && (
            <EmptyState
              icon={Briefcase}
              title="No published jobs yet"
              description="New roles are added by recruiters regularly — check back soon."
              action={
                <Link to="/jobs">
                  <Button variant="secondary">Browse all jobs</Button>
                </Link>
              }
            />
          )}

          {!loading && !error && featured.length > 0 && (
            <div className="space-y-3">
              {featured.map((job) => (
                <JobCard key={job.id} job={job} />
              ))}
            </div>
          )}
        </div>
      </section>

      {/* -------------------------------- CTA -------------------------------- */}
      <section className="mx-auto max-w-7xl px-4 pb-16 sm:px-6 lg:px-8">
        <div className="rounded-xl border border-line bg-surface px-6 py-10 text-center
          sm:px-10">
          <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-lg
            bg-brand-50 text-brand-700">
            <Users className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
          </div>
          <h2 className="mt-4 text-xl font-semibold tracking-tight text-slate-900 sm:text-2xl">
            Ready to take the next step?
          </h2>
          <p className="mx-auto mt-2 max-w-xl text-sm leading-relaxed text-slate-500">
            Create a free account to apply for jobs, or start hiring as a recruiter.
          </p>
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <Link to="/jobs">
              <Button size="lg">Find Jobs</Button>
            </Link>
            {!isAuthenticated && (
              <Link
                to="/register"
                className="inline-flex h-12 items-center justify-center rounded-lg
                  border border-slate-300 bg-white px-6 text-base font-medium
                  text-slate-700 transition-colors hover:bg-slate-50"
              >
                Create Account
              </Link>
            )}
          </div>
        </div>
      </section>
    </>
  )
}
