import { JobCardSkeleton } from './ui/LoadingSkeleton'

/**
 * Placeholder shown while a lazily-loaded route's chunk is fetched.
 *
 * Kept deliberately close to the real page (a page header plus a few rows)
 * rather than a spinner, so the layout does not jump when content arrives.
 */
export default function RouteFallback() {
  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      <div className="skeleton h-7 w-56" />
      <div className="skeleton mt-3 h-4 w-80 max-w-full" />
      <div className="mt-8">
        <JobCardSkeleton count={3} />
      </div>
    </div>
  )
}
