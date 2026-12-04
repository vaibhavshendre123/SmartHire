import { useState, useEffect, useCallback } from 'react'
import { useSearchParams, Link } from 'react-router-dom'
import { Search, MapPin, SearchX, X, ArrowUpDown, Briefcase } from 'lucide-react'
import Button from '../components/ui/Button'
import JobCard from '../components/JobCard'
import ErrorMessage from '../components/ui/ErrorMessage'
import EmptyState from '../components/ui/EmptyState'
import Pagination from '../components/ui/Pagination'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import { searchJobs } from '../api/jobApi'

const PAGE_SIZE = 10

const SORTS = [
  { value: 'NEWEST', label: 'Newest first' },
  { value: 'OLDEST', label: 'Oldest first' },
  { value: 'RELEVANT', label: 'Best text match' },
]

const EXPERIENCE = [
  { value: '', label: 'Any experience' },
  { value: '0', label: 'Fresher (0 years)' },
  { value: '1', label: 'Up to 1 year' },
  { value: '2', label: 'Up to 2 years' },
  { value: '3', label: 'Up to 3 years' },
  { value: '5', label: 'Up to 5 years' },
  { value: '8', label: 'Up to 8 years' },
]

const QUICK_PICKS = ['Java', 'React', 'Python', 'SQL', 'Spring Boot', 'Testing']

const selectClass = `h-10 appearance-none rounded-lg border border-slate-300 bg-white
  pl-9 pr-8 text-sm text-slate-800 transition-colors hover:border-slate-400
  focus:border-brand-500 focus:outline-none focus:ring-2 focus:ring-brand-500/30`

export default function FindJobs() {
  // The URL is the source of truth, so every search is shareable and survives
  // refresh, back and forward. `skill` is read as a fallback so old links work.
  const [searchParams, setSearchParams] = useSearchParams()
  const keyword = searchParams.get('q') || searchParams.get('skill') || ''
  const locationParam = searchParams.get('location') || ''
  const experience = searchParams.get('experience') || ''
  const sort = SORTS.some((s) => s.value === searchParams.get('sort'))
    ? searchParams.get('sort')
    : 'NEWEST'
  const rawPage = Number(searchParams.get('page'))
  const page = Number.isInteger(rawPage) && rawPage > 0 ? rawPage : 0

  const [form, setForm] = useState({ q: keyword, location: locationParam })
  const [jobs, setJobs] = useState([])
  const [meta, setMeta] = useState({ totalElements: 0, totalPages: 0 })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  const load = useCallback(
    async (pageToLoad) => {
      setLoading(true)
      setError(null)
      try {
        const data = await searchJobs({
          keyword,
          location: locationParam,
          experience,
          sort,
          page: pageToLoad,
          size: PAGE_SIZE,
        })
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
    [keyword, locationParam, experience, sort],
  )

  useEffect(() => {
    load(page)
  }, [load, page])

  // A stale page number (data shrank since the link was copied) snaps back
  // to the last real page instead of stranding the visitor on an empty one.
  useEffect(() => {
    if (loading || error) return
    if (page > 0 && jobs.length === 0 && meta.totalPages > 0 && page >= meta.totalPages) {
      goToPage(meta.totalPages - 1)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [loading, error, jobs.length, page, meta.totalPages])

  /** Write the full filter state to the URL; empty values are dropped. */
  function update(next) {
    const merged = {
      q: keyword,
      location: locationParam,
      experience,
      sort,
      ...next,
    }
    const params = {}
    if (merged.q) params.q = merged.q
    if (merged.location) params.location = merged.location
    if (merged.experience !== '') params.experience = merged.experience
    if (merged.sort && merged.sort !== 'NEWEST') params.sort = merged.sort
    setSearchParams(params)
  }

  function applySearch(e) {
    e.preventDefault()
    update({ q: form.q.trim(), location: form.location.trim() })
  }

  function removeFilter(key) {
    if (key === 'q') setForm((f) => ({ ...f, q: '' }))
    if (key === 'location') setForm((f) => ({ ...f, location: '' }))
    update({ [key]: '' })
  }

  function clearFilters() {
    setForm({ q: '', location: '' })
    setSearchParams({})
  }

  function goToPage(nextPage) {
    const next = new URLSearchParams(searchParams)
    if (nextPage <= 0) next.delete('page')
    else next.set('page', String(nextPage))
    setSearchParams(next)
  }

  const experienceLabel = EXPERIENCE.find((e) => e.value === experience)?.label
  const chips = [
    keyword && { key: 'q', label: keyword },
    locationParam && { key: 'location', label: locationParam },
    experience !== '' && { key: 'experience', label: experienceLabel || `${experience} yrs` },
  ].filter(Boolean)
  const hasFilters = chips.length > 0

  return (
    <div className="container-page py-8 sm:py-10">
      {/* ------------------------------ Header ------------------------------ */}
      <div className="max-w-2xl">
        <h1 className="text-3xl font-bold text-ink-900 sm:text-4xl">Find your next role</h1>
        <p className="mt-2 text-base text-slate-600">
          Search by skill, title or city. Narrow by the experience you have.
        </p>
      </div>

      {/* ------------------------------ Search ------------------------------ */}
      <form
        onSubmit={applySearch}
        className="mt-6 rounded-2xl border border-line bg-surface p-4 shadow-card"
        role="search"
      >
        <div className="grid gap-3 md:grid-cols-[1fr_1fr_auto]">
          <div>
            <label htmlFor="jobs-keyword" className="mb-1.5 block text-xs font-medium text-slate-600">
              Job title, skill or keyword
            </label>
            <div className="relative">
              <Search
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                id="jobs-keyword"
                value={form.q}
                onChange={(e) => setForm((f) => ({ ...f, q: e.target.value }))}
                placeholder="e.g. Java developer"
                autoComplete="off"
                className="h-11 w-full rounded-lg border border-slate-300 bg-white pl-10 pr-3.5
                  text-sm text-slate-900 placeholder:text-slate-400 transition-colors
                  hover:border-slate-400 focus:border-brand-500 focus:outline-none
                  focus:ring-2 focus:ring-brand-500/30"
              />
            </div>
          </div>

          <div>
            <label htmlFor="jobs-location" className="mb-1.5 block text-xs font-medium text-slate-600">
              Location
            </label>
            <div className="relative">
              <MapPin
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                id="jobs-location"
                value={form.location}
                onChange={(e) => setForm((f) => ({ ...f, location: e.target.value }))}
                placeholder="e.g. Pune"
                autoComplete="off"
                className="h-11 w-full rounded-lg border border-slate-300 bg-white pl-10 pr-3.5
                  text-sm text-slate-900 placeholder:text-slate-400 transition-colors
                  hover:border-slate-400 focus:border-brand-500 focus:outline-none
                  focus:ring-2 focus:ring-brand-500/30"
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

      {/* Quick picks */}
      <div className="mt-4 flex flex-wrap items-center gap-2">
        <span className="text-sm text-slate-500">Popular:</span>
        {QUICK_PICKS.map((q) => (
          <button
            key={q}
            type="button"
            onClick={() => {
              setForm((f) => ({ ...f, q }))
              update({ q })
            }}
            className="rounded-full border border-slate-200 bg-white px-3 py-1 text-sm font-medium
              text-slate-600 transition-colors hover:border-brand-300 hover:bg-brand-50
              hover:text-brand-700"
          >
            {q}
          </button>
        ))}
      </div>

      {/* --------------------------- Results header -------------------------- */}
      <div className="mt-7 flex flex-wrap items-center justify-between gap-3 border-b border-line pb-4">
        <p className="text-sm font-medium text-slate-900" aria-live="polite">
          {loading
            ? 'Searching…'
            : error
              ? 'Results unavailable'
              : `${meta.totalElements} job${meta.totalElements === 1 ? '' : 's'} found`}
        </p>

        <div className="flex flex-wrap items-center gap-2">
          <label className="relative">
            <span className="sr-only">Experience</span>
            <Briefcase
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <select
              value={experience}
              onChange={(e) => update({ experience: e.target.value })}
              className={selectClass}
            >
              {EXPERIENCE.map((o) => (
                <option key={o.value} value={o.value}>
                  {o.label}
                </option>
              ))}
            </select>
          </label>

          <label className="relative">
            <span className="sr-only">Sort by</span>
            <ArrowUpDown
              className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <select
              value={sort}
              onChange={(e) => update({ sort: e.target.value })}
              className={selectClass}
            >
              {SORTS.map((o) => (
                <option key={o.value} value={o.value}>
                  {o.label}
                </option>
              ))}
            </select>
          </label>
        </div>
      </div>

      {hasFilters && (
        <div className="mt-3 flex flex-wrap items-center gap-2">
          {chips.map((chip) => (
            <span
              key={chip.key}
              className="inline-flex items-center gap-1.5 rounded-full border border-brand-200
                bg-brand-50 py-1 pl-3 pr-1.5 text-xs font-medium text-brand-700"
            >
              {chip.label}
              <button
                type="button"
                onClick={() => removeFilter(chip.key)}
                aria-label={`Remove filter ${chip.label}`}
                className="grid h-5 w-5 place-items-center rounded-full text-brand-500
                  transition-colors hover:bg-brand-100 hover:text-brand-800"
              >
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            </span>
          ))}
          <button
            type="button"
            onClick={clearFilters}
            className="text-xs font-medium text-brand-700 transition-colors hover:text-brand-800"
          >
            Clear all
          </button>
        </div>
      )}

      {/* ------------------------------ Results ----------------------------- */}
      <div className="mt-5">
        {loading && <JobCardSkeleton count={5} />}

        {error && <ErrorMessage error={error} onRetry={() => load(page)} />}

        {!loading && !error && jobs.length === 0 && (
          <EmptyState
            icon={SearchX}
            title={hasFilters ? 'No jobs match these filters' : 'No jobs published yet'}
            description={
              hasFilters
                ? 'Try a broader keyword, remove the location, or raise the experience limit.'
                : 'Recruiters haven’t published any roles yet. Check back soon.'
            }
            action={
              hasFilters ? (
                <Button variant="secondary" onClick={clearFilters}>
                  Clear filters
                </Button>
              ) : (
                <Link to="/">
                  <Button variant="secondary">Back to home</Button>
                </Link>
              )
            }
          />
        )}

        {!loading && !error && jobs.length > 0 && (
          <div className="grid gap-4 lg:grid-cols-2">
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
    </div>
  )
}
