import { useState, useEffect, useCallback } from 'react'
import { useSearchParams, Link } from 'react-router-dom'
import { Search, MapPin, SearchX, X, ArrowRight } from 'lucide-react'
import Button from '../components/ui/Button'
import JobCard from '../components/JobCard'
import ErrorMessage from '../components/ui/ErrorMessage'
import EmptyState from '../components/ui/EmptyState'
import Pagination from '../components/ui/Pagination'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import { searchJobs, getJobs } from '../api/jobApi'

const PAGE_SIZE = 10

/** One-tap searches — sets the URL so results stay shareable. */
const POPULAR = ['Java', 'React', 'Spring Boot', 'SQL', 'Remote', 'Pune']

export default function FindJobs() {
  // URL is the source of truth so searches are shareable/bookmarkable and
  // survive refresh, back and forward.
  const [searchParams, setSearchParams] = useSearchParams()
  const keyword = searchParams.get('skill') || ''
  const locationParam = searchParams.get('location') || ''
  const rawPage = Number(searchParams.get('page'))
  const page = Number.isInteger(rawPage) && rawPage > 0 ? rawPage : 0

  const [form, setForm] = useState({ skill: keyword, location: locationParam })
  const [jobs, setJobs] = useState([])
  const [meta, setMeta] = useState({ totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const load = useCallback(
    async (pageToLoad) => {
      setLoading(true)
      setError(null)
      try {
        let data
        if (keyword || locationParam) {
          // Backend: GET /jobs/search — filters to PUBLISHED only.
          data = await searchJobs({
            skill: keyword,
            location: locationParam,
            page: pageToLoad,
            size: PAGE_SIZE,
          })
        } else {
          // Backend: GET /jobs — returns ALL statuses, so we filter here.
          data = await getJobs({ page: pageToLoad, size: PAGE_SIZE })
        }

        const content = (data.content || []).filter((j) => j.status === 'PUBLISHED')
        setJobs(content)
        setMeta({
          totalElements: data.totalElements ?? content.length,
          totalPages: data.totalPages ?? 1,
        })
      } catch (e) {
        setError(e)
        setJobs([])
      } finally {
        setLoading(false)
      }
    },
    [keyword, locationParam],
  )

  // Reload whenever search terms or page change.
  useEffect(() => {
    load(page)
  }, [load, page])

  // If a stored page number is now past the end (data changed since the URL
  // was copied), snap back to the last real page instead of stranding the user.
  useEffect(() => {
    if (loading || error) return
    if (page > 0 && jobs.length === 0 && meta.totalPages > 0 && page >= meta.totalPages) {
      goToPage(meta.totalPages - 1)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loading, error, jobs.length, page, meta.totalPages])

  function applySearch(e) {
    e.preventDefault()
    const next = {}
    if (form.skill.trim()) next.skill = form.skill.trim()
    if (form.location.trim()) next.location = form.location.trim()
    setSearchParams(next)
  }

  /** Jump to a popular term, clearing any location filter that would narrow it. */
  function searchTerm(term) {
    setForm({ skill: term, location: '' })
    setSearchParams({ skill: term })
  }

  /** Drop one active filter while keeping the rest (and resetting the page). */
  function removeFilter(key) {
    setForm((f) => ({ ...f, [key]: '' }))
    const next = {}
    const remainingSkill = key === 'skill' ? '' : keyword
    const remainingLocation = key === 'location' ? '' : locationParam
    if (remainingSkill) next.skill = remainingSkill
    if (remainingLocation) next.location = remainingLocation
    setSearchParams(next)
  }

  function clearFilters() {
    setForm({ skill: '', location: '' })
    setSearchParams({})
  }

  function goToPage(nextPage) {
    const next = new URLSearchParams(searchParams)
    if (nextPage <= 0) next.delete('page')
    else next.set('page', String(nextPage))
    setSearchParams(next)
  }

  const hasFilters = Boolean(keyword || locationParam)
  const chips = [
    keyword && { key: 'skill', label: keyword },
    locationParam && { key: 'location', label: locationParam },
  ].filter(Boolean)

  const context = [
    keyword && `“${keyword}”`,
    locationParam && `in “${locationParam}”`,
  ]
    .filter(Boolean)
    .join(' ')

  return (
    <>
      {/* ------------------------------- Hero ------------------------------- */}
      <section
        className="border-b border-line"
        style={{
          backgroundImage:
            'radial-gradient(40rem 22rem at 6% -30%, rgb(139 92 246 / 0.16), transparent 62%),' +
            ' radial-gradient(36rem 22rem at 96% -20%, rgb(99 102 241 / 0.14), transparent 64%),' +
            ' linear-gradient(180deg, #f5f3ff 0%, #ffffff 82%)',
        }}
      >
        <div className="container-page py-10 sm:py-12">
          <p className="text-xs font-semibold uppercase tracking-[0.18em] text-brand-700">
            Find jobs
          </p>

          <div className="mt-2 max-w-2xl">
            <h1 className="text-3xl font-semibold tracking-tight text-slate-900 sm:text-4xl">
              Find your next opportunity
            </h1>
            <p className="mt-2 text-sm leading-relaxed text-slate-500">
              Search open roles that match your skills and experience.
            </p>
          </div>

          {/* ------------------------------ Search ------------------------------ */}
          <form
            onSubmit={applySearch}
            className="mt-6 rounded-2xl border border-white/80 bg-surface p-4
              shadow-raised sm:p-5"
            role="search"
          >
            <div className="grid gap-3 md:grid-cols-[1fr_1fr_auto]">
              <div>
                <label
                  htmlFor="jobs-keyword"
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
                    id="jobs-keyword"
                    value={form.skill}
                    onChange={(e) => setForm((f) => ({ ...f, skill: e.target.value }))}
                    placeholder="e.g. java"
                    autoComplete="off"
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white
                      pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                      transition-colors hover:border-slate-400 focus:border-brand-500
                      focus:outline-none focus:ring-2 focus:ring-brand-500/30"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="jobs-location"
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
                    id="jobs-location"
                    value={form.location}
                    onChange={(e) => setForm((f) => ({ ...f, location: e.target.value }))}
                    placeholder="e.g. Pune"
                    autoComplete="off"
                    className="h-11 w-full rounded-lg border border-slate-300 bg-white
                      pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                      transition-colors hover:border-slate-400 focus:border-brand-500
                      focus:outline-none focus:ring-2 focus:ring-brand-500/30"
                  />
                </div>
              </div>

              <div className="md:self-end">
                <Button type="submit" size="md" className="w-full md:w-auto">
                  Search
                </Button>
              </div>
            </div>
          </form>

          {/* Popular searches */}
          <div className="mt-4 flex flex-wrap items-center gap-2 text-sm text-slate-500">
            <span className="font-medium text-slate-600">Popular:</span>
            {POPULAR.map((term) => (
              <button
                key={term}
                type="button"
                onClick={() => searchTerm(term)}
                className="rounded-full border border-line bg-white/80 px-3 py-1
                  text-xs font-medium text-slate-700 transition-colors
                  hover:border-brand-200 hover:bg-white hover:text-brand-700"
              >
                {term}
              </button>
            ))}
          </div>
        </div>
      </section>

      {/* ------------------------------- Results ----------------------------- */}
      <div className="container-page py-8 sm:py-10">
        {/* --------------------------- Results header -------------------------- */}
        <div>
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <p className="text-sm font-medium text-slate-900" aria-live="polite">
              {loading
                ? 'Searching…'
                : error
                  ? 'Results unavailable'
                  : `${meta.totalElements} job${meta.totalElements === 1 ? '' : 's'} found`}
              {context && !loading && !error && (
                <span className="font-normal text-slate-500"> {context}</span>
              )}
            </p>

            {hasFilters && !loading && (
              <button
                type="button"
                onClick={clearFilters}
                className="text-xs font-medium text-brand-700 transition-colors
                  hover:text-brand-800"
              >
                Clear all filters
              </button>
            )}
          </div>

          {/* Active filter chips — each removable individually */}
          {chips.length > 0 && (
            <div className="mt-3 flex flex-wrap gap-2">
              {chips.map((chip) => (
                <span
                  key={chip.key}
                  className="inline-flex items-center gap-1.5 rounded-full border
                    border-brand-200 bg-brand-50 py-1 pl-3 pr-1.5 text-xs font-medium
                    text-brand-700"
                >
                  {chip.label}
                  <button
                    type="button"
                    onClick={() => removeFilter(chip.key)}
                    aria-label={`Remove filter ${chip.label}`}
                    className="grid h-4.5 w-4.5 place-items-center rounded-full
                      text-brand-500 transition-colors hover:bg-brand-100
                      hover:text-brand-800"
                  >
                    <X className="h-3 w-3" aria-hidden="true" />
                  </button>
                </span>
              ))}
            </div>
          )}
        </div>

        {/* ------------------------------ Results ----------------------------- */}
        <div className="mt-5">
          {loading && <JobCardSkeleton count={5} />}

          {error && <ErrorMessage error={error} onRetry={() => load(page)} />}

          {!loading && !error && jobs.length === 0 && (
            <EmptyState
              icon={SearchX}
              title={hasFilters ? 'No jobs match your search' : 'No jobs available yet'}
              description={
                hasFilters
                  ? 'Try different keywords or remove the location filter.'
                  : 'Recruiters haven’t published any roles yet. Please check back soon.'
              }
              action={
                hasFilters ? (
                  <Button variant="secondary" onClick={clearFilters}>
                    Clear filters
                  </Button>
                ) : (
                  <Link to="/">
                    <Button variant="secondary">Back to Home</Button>
                  </Link>
                )
              }
            />
          )}

          {!loading && !error && jobs.length > 0 && (
            <div className="space-y-4">
              {jobs.map((job) => (
                <JobCard key={job.id} job={job} />
              ))}
            </div>
          )}

          {!loading && !error && (
            <Pagination
              page={page}
              totalPages={meta.totalPages}
              onChange={goToPage}
              label="Job results"
            />
          )}
        </div>

        {/* Nudge towards the matching endpoints — decorative, no new routes. */}
        {!loading && !error && jobs.length > 0 && (
          <div className="mt-10 flex flex-wrap items-center justify-between gap-3
            rounded-xl border border-line bg-canvas px-5 py-4">
            <p className="text-sm text-slate-600">
              Keep your profile current — skills are what your match score is
              calculated from.
            </p>
            <Link
              to="/register"
              className="inline-flex items-center gap-1.5 text-sm font-medium
                text-brand-700 transition-colors hover:text-brand-800"
            >
              Create a profile
              <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
            </Link>
          </div>
        )}
      </div>
    </>
  )
}
