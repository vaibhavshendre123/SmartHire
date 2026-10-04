import { useState, useEffect, useCallback } from 'react'
import { useSearchParams, Link } from 'react-router-dom'
import { Search, MapPin, SearchX } from 'lucide-react'
import Button from '../components/ui/Button'
import JobCard from '../components/JobCard'
import ErrorMessage from '../components/ui/ErrorMessage'
import EmptyState from '../components/ui/EmptyState'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import { searchJobs, getJobs } from '../api/jobApi'

const PAGE_SIZE = 10

export default function FindJobs() {
  // URL is the source of truth so searches are shareable/bookmarkable.
  const [searchParams, setSearchParams] = useSearchParams()
  const keyword = searchParams.get('skill') || ''
  const locationParam = searchParams.get('location') || ''

  const [form, setForm] = useState({
    skill: keyword,
    location: locationParam,
  })
  const [jobs, setJobs] = useState([])
  const [meta, setMeta] = useState({ totalElements: 0, totalPages: 0 })
  const [page, setPage] = useState(0)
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

  function applySearch(e) {
    e.preventDefault()
    setPage(0)
    const next = {}
    if (form.skill.trim()) next.skill = form.skill.trim()
    if (form.location.trim()) next.location = form.location.trim()
    setSearchParams(next)
  }

  function clearFilters() {
    setForm({ skill: '', location: '' })
    setPage(0)
    setSearchParams({})
  }

  const hasFilters = Boolean(keyword || locationParam)

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      {/* ------------------------------ Header ------------------------------ */}
      <div className="max-w-2xl">
        <h1 className="text-3xl font-semibold tracking-tight text-slate-900">
          Find your next opportunity
        </h1>
        <p className="mt-2 text-sm leading-relaxed text-slate-500">
          Search open roles by skill and location.
        </p>
      </div>

      {/* ------------------------------ Search ------------------------------ */}
      <form
        onSubmit={applySearch}
        className="mt-6 rounded-xl border border-line bg-surface p-4 shadow-sm"
        role="search"
      >
        <div className="grid gap-3 md:grid-cols-[1fr_1fr_auto]">
          <div className="relative">
            <Search
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
            <input
              value={form.skill}
              onChange={(e) => setForm((f) => ({ ...f, skill: e.target.value }))}
              placeholder="Job title or keyword (e.g. java)"
              aria-label="Job title or keyword"
              className="h-11 w-full rounded-lg border border-slate-300 bg-white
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
              value={form.location}
              onChange={(e) => setForm((f) => ({ ...f, location: e.target.value }))}
              placeholder="Location (e.g. Pune)"
              aria-label="Location"
              className="h-11 w-full rounded-lg border border-slate-300 bg-white
                pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400
                hover:border-slate-400 focus:outline-none focus:ring-2
                focus:ring-brand-500/40"
            />
          </div>

          <Button type="submit" size="md">
            Search
          </Button>
        </div>

        {hasFilters && (
          <div className="mt-3 flex flex-wrap items-center gap-3 border-t border-line pt-3">
            <span className="text-xs text-slate-500">
              Filtering by{' '}
              {keyword && <strong className="font-medium">“{keyword}”</strong>}
              {keyword && locationParam && ' in '}
              {locationParam && <strong className="font-medium">“{locationParam}”</strong>}
            </span>
            <button
              type="button"
              onClick={clearFilters}
              className="text-xs font-medium text-brand-700 hover:text-brand-800"
            >
              Clear filters
            </button>
          </div>
        )}
      </form>

      {/* ------------------------------ Results ----------------------------- */}
      <div className="mt-6">
        {!loading && !error && (
          <p className="mb-4 text-sm text-slate-500" aria-live="polite">
            {meta.totalElements === 0
              ? 'No jobs found'
              : `${meta.totalElements} job${meta.totalElements === 1 ? '' : 's'} found`}
          </p>
        )}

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
          <div className="space-y-3">
            {jobs.map((job) => (
              <JobCard key={job.id} job={job} />
            ))}
          </div>
        )}

        {/* ---------------------------- Pagination --------------------------- */}
        {!loading && !error && meta.totalPages > 1 && (
          <nav
            className="mt-8 flex items-center justify-center gap-3"
            aria-label="Job results pages"
          >
            <Button
              variant="secondary"
              size="sm"
              disabled={page === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              Previous
            </Button>
            <span className="text-sm text-slate-500">
              Page {page + 1} of {meta.totalPages}
            </span>
            <Button
              variant="secondary"
              size="sm"
              disabled={page + 1 >= meta.totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Next
            </Button>
          </nav>
        )}
      </div>
    </div>
  )
}
