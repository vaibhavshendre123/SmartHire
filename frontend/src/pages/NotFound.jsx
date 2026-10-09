import { Link } from 'react-router-dom'
import { Search } from 'lucide-react'
import Button from '../components/ui/Button'
import Logo from '../components/Logo'

export default function NotFound() {
  return (
    <div className="container-page flex min-h-[calc(100vh-8rem)] flex-col
      items-center justify-center py-12 text-center">
      <Link to="/" className="mb-10 inline-flex items-center" aria-label="SmartHire home">
        <Logo />
      </Link>

      <p className="text-6xl font-semibold tracking-tight text-brand-700" aria-hidden="true">
        404
      </p>
      <h1 className="mt-3 text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
        Page not found
      </h1>
      <p className="mt-3 max-w-md text-sm leading-relaxed text-slate-500">
        The page you&apos;re looking for doesn&apos;t exist or may have been moved.
      </p>

      <div className="mt-7 flex flex-wrap justify-center gap-3">
        <Link to="/">
          <Button size="lg">Go Home</Button>
        </Link>
        <Link
          to="/jobs"
          className="inline-flex h-12 items-center justify-center gap-2 rounded-lg
            border border-slate-300 bg-white px-6 text-base font-medium text-slate-700
            transition-colors hover:bg-slate-50"
        >
          <Search className="h-4 w-4" aria-hidden="true" />
          Find Jobs
        </Link>
      </div>
    </div>
  )
}
