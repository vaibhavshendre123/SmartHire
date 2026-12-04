import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Bookmark } from 'lucide-react'
import Button from '../components/ui/Button'
import JobCard from '../components/JobCard'
import EmptyState from '../components/ui/EmptyState'
import { JobCardSkeleton } from '../components/ui/LoadingSkeleton'
import { getJob } from '../api/jobApi'
import useSavedJobs from '../hooks/useSavedJobs'

/**
 * Bookmarked jobs. Ids live in this browser; each job is re-fetched so the
 * page always shows current details, and roles that were closed or removed
 * since saving simply drop out of the list.
 */
export default function SavedJobs() {
  const { ids } = useSavedJobs()
  const [jobs, setJobs] = useState([])
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    setLoading(true)
    Promise.allSettled(ids.map((id) => getJob(id))).then((results) => {
      if (!active) return
      setJobs(
        results
          .filter((r) => r.status === 'fulfilled' && r.value?.status === 'PUBLISHED')
          .map((r) => r.value),
      )
      setLoading(false)
    })
    return () => {
      active = false
    }
    // Re-run only when the set of saved ids changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [ids.join(',')])

  return (
    <div className="container-page py-8 sm:py-10">
      <h1 className="text-3xl font-bold text-ink-900 sm:text-4xl">Saved jobs</h1>
      <p className="mt-2 text-base text-slate-600">
        Roles you bookmarked on this device. Come back and apply when you are ready.
      </p>

      <div className="mt-6">
        {loading && ids.length > 0 && <JobCardSkeleton count={3} />}

        {!loading && jobs.length === 0 && (
          <EmptyState
            icon={Bookmark}
            title="No saved jobs yet"
            description="Tap the bookmark on any job to keep it here."
            action={
              <Link to="/jobs">
                <Button>Browse jobs</Button>
              </Link>
            }
          />
        )}

        {!loading && jobs.length > 0 && (
          <div className="grid gap-4 lg:grid-cols-2">
            {jobs.map((job) => (
              <JobCard key={job.id} job={job} />
            ))}
          </div>
        )}
      </div>
    </div>
  )
}
