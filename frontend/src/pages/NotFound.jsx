import { Link } from 'react-router-dom'
import { Home, SearchX } from 'lucide-react'
import Button from '../components/ui/Button'

export default function NotFound() {
  return (
    <div className="mx-auto flex min-h-[calc(100vh-8rem)] max-w-7xl items-center
      justify-center px-4 py-12 sm:px-6 lg:px-8">
      <div className="text-center">
        <div className="mx-auto flex h-14 w-14 items-center justify-center
          rounded-full bg-slate-100 text-slate-400">
          <SearchX className="h-7 w-7" strokeWidth={1.75} aria-hidden="true" />
        </div>

        <p className="mt-6 text-sm font-semibold uppercase tracking-widest
          text-brand-700">
          404
        </p>
        <h1 className="mt-2 text-3xl font-semibold tracking-tight text-slate-900">
          Page not found
        </h1>
        <p className="mx-auto mt-3 max-w-md text-sm leading-relaxed text-slate-500">
          The page you're looking for doesn't exist or may have been moved.
        </p>

        <div className="mt-7">
          <Link to="/">
            <Button size="lg">
              <Home className="h-4 w-4" aria-hidden="true" />
              Back to Home
            </Button>
          </Link>
        </div>
      </div>
    </div>
  )
}
