import { Link } from 'react-router-dom'

// Resolved once at module load — avoids an impure call during render.
const FOOTER_YEAR = new Date().getFullYear()

/** Shared site footer — kept short and professional. */
export default function Footer() {
  return (
    <footer className="mt-auto border-t border-line bg-surface">
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-6 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2">
            <span
              className="flex h-7 w-7 items-center justify-center rounded-md bg-brand-600
                text-xs font-bold text-white"
              aria-hidden="true"
            >
              S
            </span>
            <span className="text-sm font-semibold text-slate-900">
              Smart<span className="text-brand-700">Hire</span>
            </span>
          </div>

          <nav className="flex flex-wrap gap-x-6 gap-y-2" aria-label="Footer">
            <Link to="/" className="text-sm text-slate-500 hover:text-slate-900">
              Home
            </Link>
            <Link to="/jobs" className="text-sm text-slate-500 hover:text-slate-900">
              Find Jobs
            </Link>
            <Link to="/login" className="text-sm text-slate-500 hover:text-slate-900">
              Login
            </Link>
            <Link to="/register" className="text-sm text-slate-500 hover:text-slate-900">
              Register
            </Link>
          </nav>
        </div>

        <p className="mt-6 border-t border-line pt-5 text-xs text-slate-400">
          © {FOOTER_YEAR} SmartHire. A recruitment platform connecting
          candidates and recruiters.
        </p>
      </div>
    </footer>
  )
}
