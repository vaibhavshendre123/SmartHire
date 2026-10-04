import { useState, useEffect } from 'react'
import { Link, NavLink, useNavigate, useLocation } from 'react-router-dom'
import { Menu, X, LogOut, LayoutDashboard } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import Button from './ui/Button'

/** NavLink style helper — active link gets the brand colour + underline. */
const linkClass = ({ isActive }) =>
  `relative px-1 py-2 text-sm font-medium transition-colors ${
    isActive ? 'text-brand-700' : 'text-slate-600 hover:text-slate-900'
  }`

/**
 * Role-aware application shell.
 * Guest / candidate / recruiter each get their own navigation set, and the
 * mobile menu collapses into a clean hamburger panel.
 */
export default function Navbar() {
  const { isAuthenticated, user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [open, setOpen] = useState(false)

  // Close the mobile menu whenever the route changes.
  useEffect(() => {
    setOpen(false)
  }, [location.pathname])

  const isRecruiter = user?.role === 'RECRUITER'

  const guestLinks = [
    { to: '/', label: 'Home' },
    { to: '/jobs', label: 'Find Jobs' },
  ]
  const candidateLinks = [
    { to: '/candidate/dashboard', label: 'Home' },
    { to: '/jobs', label: 'Find Jobs' },
    { to: '/candidate/applications', label: 'My Applications' },
    { to: '/candidate/profile', label: 'Profile' },
  ]
  const recruiterLinks = [
    { to: '/recruiter/dashboard', label: 'Dashboard' },
    { to: '/recruiter/jobs', label: 'My Jobs' },
    { to: '/recruiter/jobs/new', label: 'Post Job' },
    { to: '/recruiter/applications', label: 'Applications' },
    { to: '/recruiter/profile', label: 'Profile' },
  ]

  const links = !isAuthenticated
    ? guestLinks
    : isRecruiter
      ? recruiterLinks
      : candidateLinks

  function handleLogout() {
    logout()
    navigate('/')
  }

  const authActions = isAuthenticated ? (
    <div className="flex items-center gap-3">
      <span
        className="hidden max-w-[180px] truncate text-sm text-slate-500 md:inline"
        title={user?.email}
      >
        {user?.email}
      </span>
      <Button variant="secondary" size="sm" onClick={handleLogout}>
        <LogOut className="h-4 w-4" aria-hidden="true" />
        Logout
      </Button>
    </div>
  ) : (
    <div className="flex items-center gap-2.5">
      <Link
        to="/login"
        className="inline-flex h-9 items-center rounded-lg px-3 text-sm font-medium
          text-slate-600 transition-colors hover:bg-slate-100 hover:text-slate-900"
      >
        Login
      </Link>
      <Link
        to="/register"
        className="inline-flex h-9 items-center rounded-lg bg-brand-600 px-4 text-sm
          font-medium text-white transition-colors hover:bg-brand-700"
      >
        Register
      </Link>
    </div>
  )

  return (
    <header className="sticky top-0 z-40 border-b border-line bg-surface/95 backdrop-blur">
      <nav className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
        {/* Logo */}
        <Link to="/" className="flex shrink-0 items-center gap-2">
          <span
            className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-600
              text-sm font-bold text-white"
            aria-hidden="true"
          >
            S
          </span>
          <span className="text-lg font-semibold tracking-tight text-slate-900">
            Smart<span className="text-brand-700">Hire</span>
          </span>
        </Link>

        {/* Desktop links */}
        <div className="hidden items-center gap-6 md:flex">
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} className={linkClass} end={l.to === '/'}>
              {l.label}
            </NavLink>
          ))}
        </div>

        {/* Desktop auth */}
        <div className="hidden md:flex">{authActions}</div>

        {/* Mobile toggle */}
        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          aria-expanded={open}
          aria-controls="mobile-menu"
          aria-label={open ? 'Close menu' : 'Open menu'}
          className="inline-flex h-10 w-10 items-center justify-center rounded-lg
            text-slate-600 transition-colors hover:bg-slate-100 md:hidden"
        >
          {open ? (
            <X className="h-5 w-5" aria-hidden="true" />
          ) : (
            <Menu className="h-5 w-5" aria-hidden="true" />
          )}
        </button>
      </nav>

      {/* Mobile panel */}
      {open && (
        <div
          id="mobile-menu"
          className="border-t border-line bg-surface px-4 pb-5 pt-3 md:hidden"
        >
          <div className="flex flex-col gap-1">
            {links.map((l) => (
              <NavLink
                key={l.to}
                to={l.to}
                end={l.to === '/'}
                className={({ isActive }) =>
                  `rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
                    isActive
                      ? 'bg-brand-50 text-brand-700'
                      : 'text-slate-600 hover:bg-slate-50'
                  }`
                }
              >
                {l.label}
              </NavLink>
            ))}
          </div>

          <div className="mt-4 border-t border-line pt-4">
            {isAuthenticated ? (
              <div className="flex flex-col gap-3">
                <p className="truncate px-1 text-xs text-slate-500">
                  Signed in as {user?.email}
                </p>
                <Button variant="secondary" size="md" onClick={handleLogout}>
                  <LogOut className="h-4 w-4" aria-hidden="true" />
                  Logout
                </Button>
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                <Link
                  to="/login"
                  className="inline-flex h-11 items-center justify-center rounded-lg
                    border border-slate-300 text-sm font-medium text-slate-700
                    transition-colors hover:bg-slate-50"
                >
                  Login
                </Link>
                <Link
                  to="/register"
                  className="inline-flex h-11 items-center justify-center rounded-lg
                    bg-brand-600 text-sm font-medium text-white transition-colors
                    hover:bg-brand-700"
                >
                  Register
                </Link>
              </div>
            )}
          </div>
        </div>
      )}
    </header>
  )
}

/** Small helper reused by dashboards for a "role" chip in the header area. */
export function RolePill({ role }) {
  if (!role) return null
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full bg-slate-100
      px-2.5 py-1 text-xs font-medium text-slate-600">
      <LayoutDashboard className="h-3.5 w-3.5" aria-hidden="true" />
      {role.charAt(0) + role.slice(1).toLowerCase()}
    </span>
  )
}
