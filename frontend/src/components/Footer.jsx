import { Link } from 'react-router-dom'
import Logo from './Logo'

// Resolved once at module load — avoids an impure call during render.
const FOOTER_YEAR = new Date().getFullYear()

/** Shared site footer — short, professional, and only links to real routes. */
export default function Footer() {
  return (
    <footer className="mt-auto border-t border-line bg-surface">
      <div className="container-page py-10">
        <div className="grid gap-8 sm:grid-cols-2 lg:grid-cols-[1.5fr_1fr_1fr]">
          {/* Brand */}
          <div className="max-w-sm">
            <Link to="/" className="inline-flex items-center" aria-label="SmartHire home">
              <Logo />
            </Link>
            <p className="mt-3 text-sm leading-relaxed text-slate-500">
              Connecting talent with opportunity — a simple, professional way
              to discover roles and build teams.
            </p>
          </div>

          {/* Product */}
          <nav aria-label="Product">
            <h2 className="text-sm font-semibold text-slate-900">Product</h2>
            <ul className="mt-3 space-y-2.5">
              <li>
                <Link to="/jobs" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  Find Jobs
                </Link>
              </li>
              <li>
                <Link to="/saved" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  Saved Jobs
                </Link>
              </li>
              <li>
                <Link to="/#how-it-works" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  How it Works
                </Link>
              </li>
              <li>
                <Link to="/register" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  For Recruiters
                </Link>
              </li>
            </ul>
          </nav>

          {/* Account */}
          <nav aria-label="Account">
            <h2 className="text-sm font-semibold text-slate-900">Account</h2>
            <ul className="mt-3 space-y-2.5">
              <li>
                <Link to="/login" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  Sign in
                </Link>
              </li>
              <li>
                <Link to="/register" className="text-sm text-slate-500 transition-colors hover:text-slate-900">
                  Create account
                </Link>
              </li>
            </ul>
          </nav>
        </div>

        <p className="mt-8 border-t border-line pt-6 text-xs text-slate-400">
          © {FOOTER_YEAR} SmartHire. All rights reserved.
        </p>
      </div>
    </footer>
  )
}
