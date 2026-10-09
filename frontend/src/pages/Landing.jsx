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
  Shield,
  Sparkles,
  Wallet,
  MousePointerClick,
  Activity,
  Coffee,
  Atom,
  Sprout,
  Hexagon,
  Database,
  BarChart3,
  Cloud,
  Smartphone,
  FlaskConical,
  Palette,
  ListChecks,
  PenLine,
} from 'lucide-react'
import Button from '../components/ui/Button'
import ErrorMessage from '../components/ui/ErrorMessage'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import EmptyState from '../components/ui/EmptyState'
import JobCard from '../components/JobCard'
import { getJobs } from '../api/jobApi'
import { useAuth } from '../context/AuthContext'

/* ------------------------------- content -------------------------------- */

const POPULAR = ['Java', 'React', 'Python', 'Spring Boot', 'SQL', 'Remote']

const TRUST = [
  {
    icon: Wallet,
    title: 'Free for candidates',
    text: 'Search and apply at no cost.',
  },
  {
    icon: MousePointerClick,
    title: 'One-click apply',
    text: 'Your profile does the paperwork.',
  },
  {
    icon: Target,
    title: 'Skill-based match',
    text: 'Every application is scored.',
  },
  {
    icon: Activity,
    title: 'Live status',
    text: 'Track each stage of your application.',
  },
]

const SKILLS = [
  { label: 'Java', query: 'Java', icon: Coffee },
  { label: 'React', query: 'React', icon: Atom },
  { label: 'Spring Boot', query: 'Spring Boot', icon: Sprout },
  { label: 'Node.js', query: 'Node', icon: Hexagon },
  { label: 'SQL & Data', query: 'SQL', icon: Database },
  { label: 'Data Analysis', query: 'Data', icon: BarChart3 },
  { label: 'DevOps & Cloud', query: 'Cloud', icon: Cloud },
  { label: 'Mobile', query: 'Mobile', icon: Smartphone },
  { label: 'Testing / QA', query: 'Testing', icon: FlaskConical },
  { label: 'UI / UX', query: 'UI', icon: Palette },
]

const FEATURES = [
  {
    icon: Search,
    title: 'Smart search',
    text: 'Filter open roles by skill and location to reach the right match faster.',
  },
  {
    icon: Target,
    title: 'Smart match',
    text: 'Every application is scored against the required skills automatically.',
  },
  {
    icon: Shield,
    title: 'Secure hiring',
    text: 'Separate, protected experiences for candidates and recruiters.',
  },
]

const STEPS = {
  candidates: [
    {
      icon: UserPlus,
      title: 'Create your account',
      text: 'Sign up as a candidate in under a minute — no fees, ever.',
    },
    {
      icon: FileText,
      title: 'Build your profile',
      text: 'Add your skills and experience so matching has something to score.',
    },
    {
      icon: CheckCircle2,
      title: 'Apply in one click',
      text: 'Your profile does the paperwork, and you follow every stage live.',
    },
  ],
  recruiters: [
    {
      icon: UserPlus,
      title: 'Create your account',
      text: 'Sign up as a recruiter and add your company details once.',
    },
    {
      icon: PenLine,
      title: 'Post a role',
      text: 'Describe the skills you need — publish your first role in minutes.',
    },
    {
      icon: ListChecks,
      title: 'Review ranked applicants',
      text: 'Every application arrives scored against your requirements.',
    },
  ],
}

const APPLICANTS = [
  { name: 'Aarav S.', score: 94, status: 'Shortlisted' },
  { name: 'Diya P.', score: 88, status: 'Applied' },
  { name: 'Rohan K.', score: 81, status: 'Applied' },
]

/* ------------------------------ presentation ----------------------------- */

/** Eyebrow + heading + optional supporting copy and trailing action. */
function SectionHeader({ eyebrow, title, text, action }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div className="max-w-2xl">
        <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-700">
          {eyebrow}
        </p>
        <h2 className="mt-2 text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
          {title}
        </h2>
        {text && (
          <p className="mt-2 text-sm leading-relaxed text-slate-500">{text}</p>
        )}
      </div>
      {action}
    </div>
  )
}

const linkAction =
  'shrink-0 text-sm font-medium text-brand-700 transition-colors hover:text-brand-800'

/* --------------------------------- page --------------------------------- */

export default function Landing() {
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()

  const [keyword, setKeyword] = useState('')
  const [location, setLocation] = useState('')
  const [featured, setFeatured] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [audience, setAudience] = useState('candidates')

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

  const steps = STEPS[audience]

  return (
    <>
      {/* ------------------------------- Hero ------------------------------- */}
      <section
        className="overflow-hidden border-b border-line"
        style={{
          backgroundImage:
            'radial-gradient(44rem 26rem at 8% -14%, rgb(139 92 246 / 0.18), transparent 60%),' +
            ' radial-gradient(40rem 26rem at 97% 4%, rgb(99 102 241 / 0.16), transparent 62%),' +
            ' linear-gradient(180deg, #f5f3ff 0%, #ffffff 76%)',
        }}
      >
        <div className="container-page grid items-center gap-10 py-14 sm:py-16
          lg:grid-cols-[1.05fr_0.95fr] lg:gap-12 lg:py-20">
          {/* ----------------------------- Copy ----------------------------- */}
          <div>
            <p className="inline-flex items-center gap-2 rounded-full border
              border-brand-200 bg-white/80 px-3 py-1.5 text-xs font-medium
              text-brand-700 shadow-sm">
              <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
              Skill-based matching for candidates and recruiters
            </p>

            <h1 className="mt-5 text-4xl font-bold leading-[1.08] tracking-tight
              text-slate-900 sm:text-5xl">
              Find the right opportunity.
              <br />
              <span
                className="bg-clip-text text-transparent"
                style={{ backgroundImage: 'linear-gradient(95deg, #4f46e5, #9333ea 70%)' }}
              >
                Build your future.
              </span>
            </h1>

            <p className="mt-4 max-w-xl text-base leading-relaxed text-slate-600 sm:text-lg">
              Discover jobs that match your skills and move your career forward —
              and for recruiters, publish roles and shortlist the strongest match.
            </p>

            {/* -------------------------- Hero search -------------------------- */}
            <form
              onSubmit={handleSearch}
              className="mt-7 rounded-2xl border border-white/80 bg-surface p-4
                shadow-raised sm:p-5"
              role="search"
            >
              <div className="grid gap-3 sm:grid-cols-[1fr_1fr_auto]">
                <div>
                  <label
                    htmlFor="hero-keyword"
                    className="mb-1.5 block text-xs font-medium text-slate-600"
                  >
                    Job title, skill or keyword
                  </label>
                  <div className="relative">
                    <Search
                      className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                        -translate-y-1/2 text-slate-400"
                      aria-hidden="true"
                    />
                    <input
                      id="hero-keyword"
                      value={keyword}
                      onChange={(e) => setKeyword(e.target.value)}
                      placeholder="e.g. Java Developer"
                      autoComplete="off"
                      className="h-12 w-full rounded-lg border border-slate-300 bg-white
                        pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                        transition-colors hover:border-slate-400
                        focus:border-brand-500 focus:outline-none focus:ring-2
                        focus:ring-brand-500/30"
                    />
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="hero-location"
                    className="mb-1.5 block text-xs font-medium text-slate-600"
                  >
                    Location
                  </label>
                  <div className="relative">
                    <MapPin
                      className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                        -translate-y-1/2 text-slate-400"
                      aria-hidden="true"
                    />
                    <input
                      id="hero-location"
                      value={location}
                      onChange={(e) => setLocation(e.target.value)}
                      placeholder="e.g. Pune"
                      autoComplete="off"
                      className="h-12 w-full rounded-lg border border-slate-300 bg-white
                        pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                        transition-colors hover:border-slate-400
                        focus:border-brand-500 focus:outline-none focus:ring-2
                        focus:ring-brand-500/30"
                    />
                  </div>
                </div>

                {/* Search button: own row on mobile, third column on desktop */}
                <div className="sm:col-start-3 sm:row-start-1 sm:self-end">
                  <Button type="submit" size="lg" className="w-full sm:w-auto">
                    Search jobs
                    <ArrowRight className="h-4 w-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            </form>

            {/* Popular searches */}
            <div className="mt-4 flex flex-wrap items-center gap-2 text-sm text-slate-500">
              <span className="font-medium text-slate-600">Popular:</span>
              {POPULAR.map((term) => (
                <Link
                  key={term}
                  to={`/jobs?skill=${encodeURIComponent(term)}`}
                  className="rounded-full border border-line bg-white/80 px-3 py-1
                    text-xs font-medium text-slate-700 transition-colors
                    hover:border-brand-200 hover:bg-white hover:text-brand-700"
                >
                  {term}
                </Link>
              ))}
            </div>

            <p className="mt-5 text-sm text-slate-500">
              Hiring?{' '}
              <Link
                to="/register"
                className="font-medium text-brand-700 transition-colors hover:text-brand-800"
              >
                Create a recruiter account
              </Link>{' '}
              and post your first role today.
            </p>
          </div>

          {/* --------------------- Decorative product mock -------------------- */}
          <div className="relative hidden lg:block" aria-hidden="true">
            <div
              className="rounded-2xl border border-white/80 bg-surface p-5"
              style={{ boxShadow: '0 32px 64px -32px rgb(79 70 229 / 0.45)' }}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3">
                  <span
                    className="flex h-10 w-10 items-center justify-center rounded-lg
                      text-sm font-semibold text-white"
                    style={{ backgroundImage: 'linear-gradient(135deg, #4f46e5, #9333ea)' }}
                  >
                    N
                  </span>
                  <span>
                    <span className="block text-sm font-semibold text-slate-900">
                      Java Backend Developer
                    </span>
                    <span className="block text-xs text-slate-500">
                      Northwind Labs · Pune
                    </span>
                  </span>
                </div>
                <span className="shrink-0 rounded-full border border-emerald-200
                  bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700">
                  92% match
                </span>
              </div>

              <div className="mt-4 flex flex-wrap gap-2">
                {['Java', 'Spring Boot', 'MySQL', 'REST'].map((skill) => (
                  <span
                    key={skill}
                    className="rounded-md border border-line bg-canvas px-2 py-1
                      text-[11px] font-medium text-slate-600"
                  >
                    {skill}
                  </span>
                ))}
              </div>

              <div className="mt-4">
                <div className="flex items-center justify-between text-xs text-slate-500">
                  <span>Match score</span>
                  <span className="font-semibold text-slate-700">92%</span>
                </div>
                <div className="mt-1.5 h-2 rounded-full bg-slate-100">
                  <div
                    className="h-2 rounded-full"
                    style={{
                      width: '92%',
                      backgroundImage: 'linear-gradient(90deg, #4f46e5, #9333ea)',
                    }}
                  />
                </div>
              </div>

              <div className="mt-5 flex items-center justify-between">
                <span className="text-xs text-slate-400">Sample preview</span>
                <span className="inline-flex h-9 items-center rounded-lg bg-brand-600
                  px-4 text-xs font-semibold text-white">
                  Apply now
                </span>
              </div>
            </div>

            {/* Status callout */}
            <div
              className="absolute -bottom-12 left-0 w-56 rounded-xl border border-line
                bg-surface p-3.5"
              style={{ boxShadow: '0 24px 44px -28px rgb(15 23 42 / 0.45)' }}
            >
              <p className="text-[11px] font-medium uppercase tracking-wider text-slate-400">
                Application status
              </p>
              <div className="mt-1.5 flex items-center gap-2">
                <span className="flex h-6 w-6 items-center justify-center rounded-full
                  bg-emerald-50 text-emerald-600">
                  <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                </span>
                <span className="text-sm font-semibold text-slate-900">Shortlisted</span>
              </div>
            </div>

            {/* Top applicant callout */}
            <div
              className="absolute -bottom-14 right-0 w-44 rounded-xl border border-line
                bg-surface p-3.5"
              style={{ boxShadow: '0 24px 44px -28px rgb(15 23 42 / 0.45)' }}
            >
              <p className="text-[11px] font-medium uppercase tracking-wider text-slate-400">
                Top applicant
              </p>
              <div className="mt-1.5 flex items-center justify-between">
                <span className="text-sm font-semibold text-slate-900">Aarav S.</span>
                <span className="text-sm font-bold text-brand-700">94%</span>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* ------------------------------ Trust bar ---------------------------- */}
      <section className="border-b border-line bg-surface">
        <div className="container-page grid gap-6 py-8 sm:grid-cols-2 lg:grid-cols-4">
          {TRUST.map((item) => (
            <div key={item.title} className="flex items-start gap-3">
              <span className="flex h-9 w-9 shrink-0 items-center justify-center
                rounded-lg bg-brand-50 text-brand-700">
                <item.icon className="h-4.5 w-4.5" strokeWidth={1.75} aria-hidden="true" />
              </span>
              <span>
                <span className="block text-sm font-semibold text-slate-900">
                  {item.title}
                </span>
                <span className="mt-0.5 block text-xs leading-relaxed text-slate-500">
                  {item.text}
                </span>
              </span>
            </div>
          ))}
        </div>
      </section>

      {/* ------------------------------ Browse ------------------------------- */}
      <section className="border-b border-line bg-canvas">
        <div className="container-page py-14 sm:py-16">
          <SectionHeader
            eyebrow="Browse"
            title="Explore roles by skill"
            text="Jump straight to openings that match your stack."
            action={
              <Link to="/jobs" className={linkAction}>
                All jobs <ArrowRight className="inline h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            }
          />

          <div className="mt-7 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
            {SKILLS.map((skill) => (
              <Link
                key={skill.label}
                to={`/jobs?skill=${encodeURIComponent(skill.query)}`}
                className="group rounded-xl border border-line bg-surface p-4
                  transition-all duration-150 hover:-translate-y-0.5 hover:border-brand-200
                  hover:shadow-raised"
              >
                <span className="flex h-9 w-9 items-center justify-center rounded-lg
                  bg-brand-50 text-brand-700 transition-colors group-hover:bg-brand-600
                  group-hover:text-white">
                  <skill.icon className="h-4 w-4" strokeWidth={1.75} aria-hidden="true" />
                </span>
                <span className="mt-3 block text-sm font-medium text-slate-700
                  transition-colors group-hover:text-brand-700">
                  {skill.label}
                </span>
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* ---------------------------- Why SmartHire -------------------------- */}
      <section className="container-page py-14 sm:py-16">
        <SectionHeader
          eyebrow="Why SmartHire"
          title="Less searching. Better matches."
          text="Everything needed to move from opening to offer, without the clutter."
        />

        <div className="mt-8 grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {FEATURES.map((f) => (
            <div
              key={f.title}
              className="rounded-xl border border-line bg-surface p-6 transition-colors
                duration-150 hover:border-slate-300 hover:shadow-card"
            >
              <div className="flex h-10 w-10 items-center justify-center rounded-lg
                bg-brand-50 text-brand-700">
                <f.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
              </div>
              <h3 className="mt-4 text-base font-semibold text-slate-900">{f.title}</h3>
              <p className="mt-1.5 text-sm leading-relaxed text-slate-500">{f.text}</p>
            </div>
          ))}
        </div>
      </section>

      {/* --------------------------- 3-step process -------------------------- */}
      <section id="how-it-works" className="scroll-mt-20 border-y border-line bg-surface">
        <div className="container-page py-14 sm:py-16">
          <SectionHeader
            eyebrow="How it works"
            title="Three steps, whichever side you are on"
            action={
              <div className="inline-flex rounded-full border border-line bg-canvas p-1">
                {['candidates', 'recruiters'].map((key) => (
                  <button
                    key={key}
                    type="button"
                    onClick={() => setAudience(key)}
                    aria-pressed={audience === key}
                    className={`rounded-full px-4 py-1.5 text-sm font-medium
                      transition-colors ${
                        audience === key
                          ? 'bg-surface text-brand-700 shadow-sm'
                          : 'text-slate-600 hover:text-slate-900'
                      }`}
                  >
                    For {key}
                  </button>
                ))}
              </div>
            }
          />

          <ol className="mt-8 grid gap-5 sm:grid-cols-3">
            {steps.map((step, i) => (
              <li
                key={step.title}
                className="relative overflow-hidden rounded-xl border border-line
                  bg-surface p-6"
              >
                <span
                  className="absolute right-4 top-2 select-none text-5xl font-bold
                    text-slate-100"
                  aria-hidden="true"
                >
                  {i + 1}
                </span>
                <span className="flex h-10 w-10 items-center justify-center rounded-lg
                  bg-brand-50 text-brand-700">
                  <step.icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
                </span>
                <h3 className="mt-4 text-base font-semibold text-slate-900">
                  {step.title}
                </h3>
                <p className="mt-1.5 text-sm leading-relaxed text-slate-500">
                  {step.text}
                </p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* --------------------------- Featured jobs --------------------------- */}
      <section className="container-page py-14 sm:py-16">
        <SectionHeader
          eyebrow="Fresh openings"
          title="Latest jobs"
          text="Recently published roles on SmartHire."
          action={
            <Link to="/jobs" className={linkAction}>
              View all jobs <ArrowRight className="inline h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          }
        />

        <div className="mt-6">
          {loading && <JobCardSkeleton count={3} />}

          {!loading && error && <ErrorMessage error={error} onRetry={loadFeatured} />}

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
            <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              {featured.map((job) => (
                <JobCard key={job.id} job={job} />
              ))}
            </div>
          )}
        </div>
      </section>

      {/* ---------------------------- For recruiters ------------------------- */}
      <section className="container-page pb-14 sm:pb-16">
        <div
          className="rounded-3xl px-6 py-12 sm:px-10 lg:px-14"
          style={{
            backgroundImage:
              'linear-gradient(135deg, #0f172a 0%, #1e1b4b 58%, #312e81 100%)',
          }}
        >
          <div className="grid gap-10 lg:grid-cols-2 lg:items-center lg:gap-14">
            <div>
              <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-300">
                For recruiters
              </p>
              <h2 className="mt-3 text-2xl font-semibold tracking-tight text-white sm:text-3xl">
                Hire faster with ranked applicants
              </h2>
              <p className="mt-3 max-w-xl text-sm leading-relaxed text-slate-300 sm:text-base">
                Post a role once and SmartHire scores every application against your
                requirements, so the strongest profiles rise to the top.
              </p>

              <ul className="mt-6 space-y-3">
                {[
                  'Skill-based scoring on every application',
                  'An applicant status timeline built in',
                  'One dashboard for your jobs and applicants',
                ].map((point) => (
                  <li key={point} className="flex items-center gap-2.5 text-sm text-slate-200">
                    <CheckCircle2 className="h-4.5 w-4.5 shrink-0 text-emerald-400" aria-hidden="true" />
                    {point}
                  </li>
                ))}
              </ul>

              <div className="mt-8">
                <Link
                  to="/register"
                  className="inline-flex h-12 items-center justify-center gap-2 rounded-lg
                    bg-white px-6 text-base font-semibold text-brand-700 shadow-sm
                    transition-colors hover:bg-slate-100"
                >
                  Start hiring
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Link>
              </div>
            </div>

            {/* Ranked applicants mock */}
            <div className="rounded-2xl border border-line bg-surface p-5 shadow-raised">
              <div className="flex items-center justify-between gap-3 border-b
                border-line pb-3">
                <div>
                  <p className="text-sm font-semibold text-slate-900">Applicants</p>
                  <p className="text-xs text-slate-500">Java Backend Developer</p>
                </div>
                <span className="rounded-full bg-brand-50 px-2.5 py-1 text-xs
                  font-semibold text-brand-700">
                  Ranked by match
                </span>
              </div>

              <ul className="mt-3 space-y-2.5">
                {APPLICANTS.map((applicant) => (
                  <li
                    key={applicant.name}
                    className="rounded-lg border border-line bg-canvas px-3 py-2.5"
                  >
                    <div className="flex items-center gap-3">
                      <span className="flex h-8 w-8 shrink-0 items-center justify-center
                        rounded-full bg-brand-100 text-xs font-semibold text-brand-700">
                        {applicant.name.charAt(0)}
                      </span>
                      <span className="min-w-0 flex-1 truncate text-sm font-medium
                        text-slate-900">
                        {applicant.name}
                      </span>
                      <span className="text-sm font-bold text-brand-700">
                        {applicant.score}%
                      </span>
                    </div>
                    <div className="mt-2 pl-11">
                      <span
                        className={`inline-flex rounded-full px-2 py-0.5 text-[11px]
                          font-medium ${
                            applicant.status === 'Shortlisted'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-brand-50 text-brand-700'
                          }`}
                      >
                        {applicant.status}
                      </span>
                    </div>
                  </li>
                ))}
              </ul>

              <p className="mt-3 text-right text-[11px] text-slate-400">
                Sample preview
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* -------------------------------- CTA -------------------------------- */}
      <section className="container-page pb-16">
        <div
          className="rounded-3xl px-6 py-12 text-center sm:px-10"
          style={{
            backgroundImage: 'linear-gradient(105deg, #4f46e5 0%, #7c3aed 55%, #9333ea 100%)',
          }}
        >
          <h2 className="text-2xl font-semibold tracking-tight text-white sm:text-3xl">
            Ready to take the next step?
          </h2>
          <p className="mx-auto mt-3 max-w-xl text-sm leading-relaxed text-white/85 sm:text-base">
            Create a free account to apply for jobs, or start hiring as a recruiter.
          </p>

          <div className="mt-7 flex flex-wrap justify-center gap-3">
            {isAuthenticated ? (
              <button
                type="button"
                onClick={handleCta}
                className="inline-flex h-12 items-center justify-center gap-2 rounded-lg
                  bg-white px-6 text-base font-semibold text-brand-700 shadow-sm
                  transition-colors hover:bg-slate-100"
              >
                Go to dashboard
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
            ) : (
              <>
                <Link
                  to="/register"
                  className="inline-flex h-12 items-center justify-center gap-2 rounded-lg
                    bg-white px-6 text-base font-semibold text-brand-700 shadow-sm
                    transition-colors hover:bg-slate-100"
                >
                  Create free account
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Link>
                <Link
                  to="/jobs"
                  className="inline-flex h-12 items-center justify-center rounded-lg
                    border border-white/70 px-6 text-base font-semibold text-white
                    transition-colors hover:bg-white/10"
                >
                  Browse jobs
                </Link>
              </>
            )}
          </div>
        </div>
      </section>
    </>
  )
}
