import { useState, useEffect, useCallback } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  Search,
  MapPin,
  ArrowRight,
  UserPlus,
  Briefcase,
  FileText,
  CheckCircle2,
  Target,
  ShieldCheck,
  Zap,
  Gift,
  Activity,
  Code2,
  Database,
  Palette,
  Server,
  BarChart3,
  Bug,
  Smartphone,
  Cloud,
  RefreshCw,
  Users,
  ClipboardList,
} from 'lucide-react'
import Button from '../components/ui/Button'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import EmptyState from '../components/ui/EmptyState'
import JobCard from '../components/JobCard'
import MatchDemo from '../components/MatchDemo'
import { getJobs } from '../api/jobApi'
import { useAuth } from '../context/AuthContext'

/* ------------------------------ Static content ----------------------------- */

const POPULAR = ['Java', 'React', 'Python', 'Spring Boot', 'SQL', 'Remote']

const HIGHLIGHTS = [
  { icon: Gift, title: 'Free for candidates', text: 'Search and apply at no cost.' },
  { icon: Zap, title: 'One-click apply', text: 'Your profile does the paperwork.' },
  { icon: Target, title: 'Skill-based match', text: 'Every application is scored.' },
  { icon: Activity, title: 'Live status', text: 'Track each stage of your application.' },
]

const CATEGORIES = [
  { icon: Code2, label: 'Java', skill: 'Java' },
  { icon: Code2, label: 'React', skill: 'React' },
  { icon: Server, label: 'Spring Boot', skill: 'Spring Boot' },
  { icon: Server, label: 'Node.js', skill: 'Node.js' },
  { icon: Database, label: 'SQL & Data', skill: 'SQL' },
  { icon: BarChart3, label: 'Data Analysis', skill: 'Python' },
  { icon: Cloud, label: 'DevOps & Cloud', skill: 'AWS' },
  { icon: Smartphone, label: 'Mobile', skill: 'Android' },
  { icon: Bug, label: 'Testing / QA', skill: 'Testing' },
  { icon: Palette, label: 'UI / UX', skill: 'Figma' },
]

const FEATURES = [
  {
    icon: Search,
    title: 'Search by skill and location',
    text: 'Skip the noise. Filter open roles by the skills you actually have and the city you want.',
  },
  {
    icon: Target,
    title: 'A match score on every application',
    text: 'Candidates see how well they fit. Recruiters see the strongest fits first.',
  },
  {
    icon: ShieldCheck,
    title: 'Separate, secure workspaces',
    text: 'Candidates and recruiters each get their own protected dashboard, with role-based access.',
  },
]

const FLOWS = {
  candidate: {
    label: 'For candidates',
    steps: [
      { icon: UserPlus, title: 'Create your account', text: 'Sign up in under a minute.' },
      { icon: FileText, title: 'Build your profile', text: 'Add your skills, experience and resume.' },
      { icon: CheckCircle2, title: 'Apply in one click', text: 'Track every application to the offer.' },
    ],
  },
  recruiter: {
    label: 'For recruiters',
    steps: [
      { icon: UserPlus, title: 'Set up your company', text: 'Create a recruiter account and company profile.' },
      { icon: ClipboardList, title: 'Post a role', text: 'List required skills and experience.' },
      { icon: Users, title: 'Shortlist the best fit', text: 'Review ranked applicants and move them forward.' },
    ],
  },
}

/* ------------------------------ Small pieces ------------------------------- */

function SectionHeading({ title, text, action }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-2xl">
        <h2 className="text-2xl font-bold text-ink-900 sm:text-3xl">
          {title}
        </h2>
        {text && <p className="mt-2 text-base text-slate-600">{text}</p>}
      </div>
      {action}
    </div>
  )
}

/* --------------------------------- Page ------------------------------------ */

export default function Landing() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()

  const [keyword, setKeyword] = useState('')
  const [location, setLocation] = useState('')
  const [featured, setFeatured] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [flow, setFlow] = useState('candidate')

  // Latest published jobs — real backend data, no placeholders.
  const loadFeatured = useCallback(() => {
    let active = true
    setLoading(true)
    setError(null)
    getJobs({ page: 0, size: 3 })
      .then((data) => {
        if (!active) return
        setFeatured((data.content || []).filter((j) => j.status === 'PUBLISHED'))
      })
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))
    return () => {
      active = false
    }
  }, [])

  useEffect(() => {
    const cleanup = loadFeatured()
    return cleanup
  }, [loadFeatured])

  function go(skill, loc) {
    const params = new URLSearchParams()
    if (skill && skill.trim()) params.set('q', skill.trim())
    if (loc && loc.trim()) params.set('location', loc.trim())
    navigate(`/jobs${params.toString() ? `?${params}` : ''}`)
  }

  function handleSearch(e) {
    e.preventDefault()
    go(keyword, location)
  }

  const dashboardPath =
    user?.role === 'RECRUITER' || user?.role === 'ADMIN'
      ? '/recruiter/dashboard'
      : '/candidate/dashboard'

  return (
    <>
      {/* ------------------------------- Hero ------------------------------- */}
      <section
        className="relative overflow-hidden border-b border-line bg-white"
        style={{
          backgroundImage:
            'radial-gradient(48rem 30rem at 0% -10%, rgb(99 102 241 / 0.14), transparent 60%), radial-gradient(40rem 28rem at 100% 10%, rgb(139 92 246 / 0.12), transparent 60%), radial-gradient(30rem 20rem at 60% 110%, rgb(14 165 233 / 0.10), transparent 60%)',
        }}
      >
        <div className="container-page relative grid items-center gap-12 py-14 sm:py-20 lg:grid-cols-[1.05fr_0.95fr] lg:gap-16 lg:py-24">
          <div className="animate-fade-up">
            <h1 className="text-4xl font-extrabold leading-[1.08] tracking-tight text-slate-900 sm:text-5xl">
              Jobs ranked by how well you actually fit.
            </h1>

            <p className="mt-5 max-w-lg text-base leading-relaxed text-slate-600 sm:text-lg">
              Add your skills once. SmartHire scores every role against them, so candidates
              apply where they have a real chance and recruiters see the strongest match first.
            </p>

            <form
              onSubmit={handleSearch}
              role="search"
              className="mt-8 rounded-2xl border border-slate-200 bg-white p-2 shadow-raised sm:flex sm:items-center sm:gap-1"
            >
              <label htmlFor="hero-keyword" className="sr-only">
                Job title, skill or keyword
              </label>
              <div className="relative flex-1">
                <Search
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="hero-keyword"
                  value={keyword}
                  onChange={(e) => setKeyword(e.target.value)}
                  placeholder="Job title or skill"
                  autoComplete="off"
                  className="h-12 w-full rounded-xl bg-transparent pl-10 pr-3 text-sm text-slate-900
                    placeholder:text-slate-400 focus:bg-slate-50 focus:outline-none"
                />
              </div>

              <span className="mx-1 hidden h-7 w-px bg-slate-200 sm:block" aria-hidden="true" />

              <label htmlFor="hero-location" className="sr-only">
                Location
              </label>
              <div className="relative flex-1">
                <MapPin
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="hero-location"
                  value={location}
                  onChange={(e) => setLocation(e.target.value)}
                  placeholder="City, e.g. Pune"
                  autoComplete="off"
                  className="h-12 w-full rounded-xl bg-transparent pl-10 pr-3 text-sm text-slate-900
                    placeholder:text-slate-400 focus:bg-slate-50 focus:outline-none"
                />
              </div>

              <Button type="submit" size="lg" className="mt-2 w-full sm:mt-0 sm:w-auto">
                Search jobs
              </Button>
            </form>

            <div className="mt-5 flex flex-wrap items-center gap-2">
              <span className="text-sm text-slate-500">Popular:</span>
              {POPULAR.map((p) => (
                <button
                  key={p}
                  type="button"
                  onClick={() => (p === 'Remote' ? go('', 'Remote') : go(p, ''))}
                  className="rounded-full border border-slate-200 bg-white px-3 py-1 text-sm font-medium
                    text-slate-600 transition-colors hover:border-brand-300 hover:bg-brand-50 hover:text-brand-700"
                >
                  {p}
                </button>
              ))}
            </div>

            {!isAuthenticated && (
              <p className="mt-6 text-sm text-slate-500">
                Hiring?{' '}
                <Link to="/register" className="font-semibold text-brand-700 hover:text-brand-800">
                  Create a recruiter account
                </Link>{' '}
                and post your first role today.
              </p>
            )}
          </div>

          <div className="animate-fade-up">
            <MatchDemo />
          </div>
        </div>
      </section>

      {/* ------------------------------ Highlights -------------------------- */}
      <section className="border-b border-line bg-white">
        <ul className="container-page grid gap-6 py-8 sm:grid-cols-2 lg:grid-cols-4">
          {HIGHLIGHTS.map((h) => (
            <li key={h.title} className="flex items-start gap-3">
              <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl
                bg-brand-50 text-brand-600">
                <h.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </span>
              <div>
                <p className="text-sm font-semibold text-slate-900">{h.title}</p>
                <p className="mt-0.5 text-sm text-slate-500">{h.text}</p>
              </div>
            </li>
          ))}
        </ul>
      </section>

      {/* ------------------------------ Categories -------------------------- */}
      <section className="container-page py-16 sm:py-20">
        <SectionHeading
          title="Explore roles by skill"
          text="Jump straight to openings that match your stack."
          action={
            <Link
              to="/jobs"
              className="inline-flex items-center gap-1 text-sm font-semibold text-brand-700
                hover:text-brand-800"
            >
              All jobs <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          }
        />
        <div className="mt-8 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
          {CATEGORIES.map((c) => (
            <Link
              key={c.label}
              to={`/jobs?q=${encodeURIComponent(c.skill)}`}
              className="group flex items-center gap-3 rounded-xl border border-line bg-white
                p-4 transition-all duration-150 hover:-translate-y-0.5 hover:border-brand-300
                hover:shadow-raised"
            >
              <span className="grid h-10 w-10 shrink-0 place-items-center rounded-lg
                bg-slate-100 text-slate-600 transition-colors group-hover:bg-brand-600
                group-hover:text-white">
                <c.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </span>
              <span className="text-sm font-semibold text-slate-800">{c.label}</span>
            </Link>
          ))}
        </div>
      </section>

      {/* ------------------------------ Features ---------------------------- */}
      <section className="border-y border-line bg-white">
        <div className="container-page py-16 sm:py-20">
          <SectionHeading
            title="Less searching. Better matches."
            text="Everything needed to move from opening to offer, without the clutter."
          />
          <div className="mt-10 grid gap-6 md:grid-cols-3">
            {FEATURES.map((f) => (
              <div
                key={f.title}
                className="rounded-2xl border border-line bg-white p-7 transition-shadow duration-150 hover:shadow-raised"
              >
                <span className="grid h-12 w-12 place-items-center rounded-xl bg-gradient-to-br from-brand-500 to-violet-500 text-white shadow-sm">
                  <f.icon className="h-6 w-6" strokeWidth={1.75} aria-hidden="true" />
                </span>
                <h3 className="mt-5 text-lg font-semibold text-slate-900">{f.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-slate-600">{f.text}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* ---------------------------- How it works -------------------------- */}
      <section id="how-it-works" className="container-page scroll-mt-20 py-16 sm:py-20">
        <SectionHeading
          title="Three steps, whichever side you are on"
          action={
            <div
              role="tablist"
              aria-label="Choose your role"
              className="inline-flex rounded-xl border border-line bg-white p-1"
            >
              {Object.entries(FLOWS).map(([key, f]) => (
                <button
                  key={key}
                  role="tab"
                  type="button"
                  aria-selected={flow === key}
                  onClick={() => setFlow(key)}
                  className={`rounded-lg px-4 py-2 text-sm font-medium transition-colors ${
                    flow === key
                      ? 'bg-brand-600 text-white shadow-sm'
                      : 'text-slate-600 hover:text-slate-900'
                  }`}
                >
                  {f.label}
                </button>
              ))}
            </div>
          }
        />

        <ol className="mt-10 grid gap-5 md:grid-cols-3" role="tabpanel">
          {FLOWS[flow].steps.map((s, i) => (
            <li
              key={s.title}
              className="relative rounded-2xl border border-line bg-white p-6"
            >
              <span className="absolute right-5 top-4 text-5xl font-extrabold text-slate-100">
                {i + 1}
              </span>
              <span className="relative grid h-11 w-11 place-items-center rounded-xl
                bg-brand-50 text-brand-600">
                <s.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </span>
              <h3 className="relative mt-4 text-base font-semibold text-slate-900">
                {s.title}
              </h3>
              <p className="relative mt-1.5 text-sm leading-relaxed text-slate-600">
                {s.text}
              </p>
            </li>
          ))}
        </ol>
      </section>

      {/* --------------------------- Latest jobs ---------------------------- */}
      <section className="border-y border-line bg-slate-50/70">
        <div className="container-page py-16 sm:py-20">
          <SectionHeading
            title="Latest jobs"
            text="Recently published roles on SmartHire."
            action={
              <Link
                to="/jobs"
                className="inline-flex items-center gap-1 text-sm font-semibold text-brand-700
                  hover:text-brand-800"
              >
                View all jobs <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </Link>
            }
          />

          <div className="mt-8">
            {loading && <JobCardSkeleton count={3} />}

            {!loading && error && (
              <div className="flex flex-col items-center rounded-2xl border border-dashed
                border-slate-300 bg-white px-6 py-12 text-center">
                <span className="grid h-12 w-12 place-items-center rounded-xl bg-slate-100
                  text-slate-500">
                  <RefreshCw className="h-5 w-5" aria-hidden="true" />
                </span>
                <h3 className="mt-4 text-base font-semibold text-slate-900">
                  Jobs are taking a moment to load
                </h3>
                <p className="mt-1 max-w-sm text-sm text-slate-500">
                  We could not fetch the latest roles right now. Please try again.
                </p>
                <div className="mt-5 flex gap-3">
                  <Button variant="secondary" onClick={loadFeatured}>
                    Try again
                  </Button>
                  <Link to="/jobs">
                    <Button>Browse all jobs</Button>
                  </Link>
                </div>
              </div>
            )}

            {!loading && !error && featured.length === 0 && (
              <EmptyState
                icon={Briefcase}
                title="No published jobs yet"
                description="New roles are added by recruiters regularly. Check back soon."
                action={
                  <Link to="/jobs">
                    <Button variant="secondary">Browse all jobs</Button>
                  </Link>
                }
              />
            )}

            {!loading && !error && featured.length > 0 && (
              <div className="grid gap-4 lg:grid-cols-3">
                {featured.map((job) => (
                  <JobCard key={job.id} job={job} />
                ))}
              </div>
            )}
          </div>
        </div>
      </section>

      {/* ------------------------- Recruiter section ------------------------ */}
      <section className="container-page py-16 sm:py-20">
        <div className="relative overflow-hidden rounded-3xl bg-slate-900 px-6 py-12 sm:px-12
          lg:grid lg:grid-cols-2 lg:items-center lg:gap-12">
          <div
            className="pointer-events-none absolute -right-24 -top-24 h-72 w-72 rounded-full
              bg-brand-600/30 blur-3xl"
            aria-hidden="true"
          />
          <div className="relative">
            <h2 className="text-3xl font-bold tracking-tight text-white sm:text-4xl">
              Hire faster with ranked applicants
            </h2>
            <p className="mt-4 max-w-md text-base leading-relaxed text-slate-300">
              Publish a role, and every application is scored against your required
              skills, so the best fits rise to the top.
            </p>
            <ul className="mt-6 space-y-3 text-sm text-slate-200">
              {[
                'Post and manage roles from one dashboard',
                'See a match score for every applicant',
                'Shortlist, reject or offer in a click',
              ].map((t) => (
                <li key={t} className="flex items-start gap-2.5">
                  <CheckCircle2
                    className="mt-0.5 h-4 w-4 shrink-0 text-brand-200"
                    aria-hidden="true"
                  />
                  {t}
                </li>
              ))}
            </ul>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link to={isAuthenticated ? '/recruiter/jobs/new' : '/register'}>
                <Button size="lg">
                  {isAuthenticated ? 'Post a job' : 'Start hiring'}
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Link>
            </div>
          </div>

          {/* Sample applicant list */}
          <div className="relative mt-10 lg:mt-0" aria-hidden="true">
            <div className="rounded-2xl bg-white p-5 shadow-overlay">
              <p className="text-sm font-semibold text-slate-900">
                Applicants · Java Backend Developer
              </p>
              <ul className="mt-3 divide-y divide-slate-100">
                {[
                  ['Aarav S.', 94, 'Shortlisted', 'bg-emerald-50 text-emerald-700'],
                  ['Diya P.', 88, 'Applied', 'bg-blue-50 text-blue-700'],
                  ['Rohan K.', 81, 'Applied', 'bg-blue-50 text-blue-700'],
                ].map(([name, score, status, tone]) => (
                  <li key={name} className="flex items-center gap-3 py-3">
                    <span className="grid h-9 w-9 place-items-center rounded-full bg-slate-100
                      text-xs font-semibold text-slate-600">
                      {name[0]}
                    </span>
                    <span className="flex-1 text-sm font-medium text-slate-800">{name}</span>
                    <span className="text-sm font-semibold text-slate-700">{score}%</span>
                    <span className={`rounded-full px-2.5 py-1 text-xs font-medium ${tone}`}>
                      {status}
                    </span>
                  </li>
                ))}
              </ul>
              <p className="mt-2 text-xs text-slate-400">Sample preview</p>
            </div>
          </div>
        </div>
      </section>

      {/* -------------------------------- CTA -------------------------------- */}
      {!isAuthenticated ? (
        <section className="container-page pb-20">
          <div className="rounded-3xl bg-gradient-to-r from-brand-600 via-violet-600
            to-brand-700 px-6 py-12 text-center sm:px-12">
            <h2 className="text-2xl font-bold tracking-tight text-white sm:text-3xl">
              Ready to take the next step?
            </h2>
            <p className="mx-auto mt-3 max-w-xl text-base text-brand-100">
              Create a free account to apply for jobs, or start hiring as a recruiter.
            </p>
            <div className="mt-7 flex flex-wrap justify-center gap-3">
              <Link
                to="/register"
                className="inline-flex h-12 items-center justify-center rounded-lg bg-white px-6
                  text-base font-semibold text-brand-700 transition-colors hover:bg-brand-50"
              >
                Create free account
              </Link>
              <Link
                to="/jobs"
                className="inline-flex h-12 items-center justify-center rounded-lg border
                  border-white/40 px-6 text-base font-semibold text-white transition-colors
                  hover:bg-white/10"
              >
                Browse jobs
              </Link>
            </div>
          </div>
        </section>
      ) : (
        <section className="container-page pb-20">
          <div className="rounded-3xl bg-gradient-to-r from-brand-600 to-violet-600 px-6
            py-10 text-center">
            <h2 className="text-2xl font-bold text-white">Welcome back</h2>
            <Link
              to={dashboardPath}
              className="mt-5 inline-flex h-12 items-center justify-center rounded-lg bg-white
                px-6 text-base font-semibold text-brand-700 hover:bg-brand-50"
            >
              Go to dashboard
            </Link>
          </div>
        </section>
      )}
    </>
  )
}
