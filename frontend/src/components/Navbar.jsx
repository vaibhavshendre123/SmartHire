import { useState, useEffect, useRef, useCallback } from 'react'
import { Link, NavLink, useNavigate, useLocation } from 'react-router-dom'
import { Menu, X, LogOut, ChevronDown, LayoutDashboard, UserRound } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import Logo from './Logo'
import Avatar from './ui/Avatar'
import { nameFromEmail } from '../utils/format'

/**
 * Desktop link — active route gets the brand colour and a thin underline
 * bar pinned to the bottom of the header.
 */
const linkClass = ({ isActive }) =>
  `relative flex h-16 items-center text-sm font-medium transition-colors
   after:absolute after:inset-x-0 after:bottom-0 after:h-0.5 after:origin-left
   after:transition-transform after:duration-200 ${
     isActive
       ? 'text-brand-700 after:scale-x-100 after:bg-brand-600'
       : 'text-slate-600 hover:text-slate-900 after:scale-x-0 after:bg-slate-900'
   }`

const mobileLinkClass = ({ isActive }) =>
  `flex items-center rounded-lg px-3 py-2.5 text-sm font-medium transition-colors ${
    isActive ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:bg-slate-50'
  }`

/**
 * Role-aware application shell.
 * Guest / candidate / recruiter each get their own navigation set, with a
 * desktop profile menu and an animated mobile panel.
 */
export default function Navbar() {
  const { isAuthenticated, user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const [menuOpen, setMenuOpen] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)

  const menuRef = useRef(null)
  const triggerRef = useRef(null)
  const mobileRef = useRef(null)

  const isRecruiter = user?.role === 'RECRUITER'
  const displayName = nameFromEmail(user?.email) || 'Account'
  const roleLabel = isRecruiter ? 'Recruiter' : 'Candidate'

  const guestLinks = [
    { to: '/', label: 'Home' },
    { to: '/jobs', label: 'Find Jobs' },
    { to: '/saved', label: 'Saved' },
  ]
  const candidateLinks = [
    { to: '/candidate/dashboard', label: 'Dashboard' },
    { to: '/jobs', label: 'Find Jobs' },
    { to: '/saved', label: 'Saved' },
    { to: '/candidate/applications', label: 'Applications' },
  ]
  const recruiterLinks = [
    { to: '/recruiter/dashboard', label: 'Dashboard' },
    { to: '/recruiter/jobs', label: 'My Jobs' },
    { to: '/recruiter/jobs/new', label: 'Post Job' },
    { to: '/recruiter/applications', label: 'Applications' },
  ]

  const links = !isAuthenticated
    ? guestLinks
    : isRecruiter
      ? recruiterLinks
      : candidateLinks

  const profileLinks = isAuthenticated
    ? isRecruiter
      ? [
          { to: '/recruiter/dashboard', label: 'Dashboard', icon: LayoutDashboard },
          { to: '/recruiter/profile', label: 'Company profile', icon: UserRound },
        ]
      : [
          { to: '/candidate/dashboard', label: 'Dashboard', icon: LayoutDashboard },
          { to: '/candidate/profile', label: 'Profile', icon: UserRound },
        ]
    : []

  /* --------------------------- menu helpers --------------------------- */

  const closeMenu = useCallback((restoreFocus = true) => {
    setMenuOpen(false)
    if (restoreFocus) triggerRef.current?.focus()
  }, [])

  // Click / tap outside closes the profile menu.
  useEffect(() => {
    if (!menuOpen) return
    function onPointerDown(e) {
      if (
        !menuRef.current?.contains(e.target) &&
        !triggerRef.current?.contains(e.target)
      ) {
        setMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', onPointerDown)
    return () => document.removeEventListener('mousedown', onPointerDown)
  }, [menuOpen])

  // Escape closes whichever panel is open.
  useEffect(() => {
    function onKeyDown(e) {
      if (e.key !== 'Escape') return
      if (menuOpen) closeMenu()
      if (mobileOpen) {
        setMobileOpen(false)
        document.getElementById('mobile-menu-toggle')?.focus()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [menuOpen, mobileOpen, closeMenu])

  // Profile menu keyboard navigation (roving focus over menu items).
  function onMenuKeyDown(e) {
    const items = [...(menuRef.current?.querySelectorAll('[role="menuitem"]') || [])]
    if (!items.length) return
    const index = items.indexOf(document.activeElement)

    if (e.key === 'ArrowDown') {
      e.preventDefault()
      items[(index + 1) % items.length].focus()
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      items[(index - 1 + items.length) % items.length].focus()
    } else if (e.key === 'Home') {
      e.preventDefault()
      items[0].focus()
    } else if (e.key === 'End') {
      e.preventDefault()
      items[items.length - 1].focus()
    } else if (e.key === 'Tab') {
      setMenuOpen(false)
    }
  }

  function openMenu(focusLast = false) {
    setMenuOpen(true)
    requestAnimationFrame(() => {
      const items = menuRef.current?.querySelectorAll('[role="menuitem"]')
      if (!items?.length) return
      ;(focusLast ? items[items.length - 1] : items[0])?.focus()
    })
  }

  /* ----------------------------- mobile panel ---------------------------- */

  // Lock body scroll while the mobile panel is open.
  useEffect(() => {
    if (!mobileOpen) return
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = prev
    }
  }, [mobileOpen])

  // Close the mobile panel on navigation.
  useEffect(() => {
    setMobileOpen(false)
  }, [location.pathname])

  // Move focus into the panel when it opens.
  useEffect(() => {
    if (mobileOpen) mobileRef.current?.focus()
  }, [mobileOpen])

  function handleLogout() {
    logout()
    setMobileOpen(false)
    setMenuOpen(false)
    navigate('/')
  }

  /* ------------------------------- markup -------------------------------- */

  const guestActions = (
    <div className="flex items-center gap-2">
      <Link
        to="/login"
        className="inline-flex h-9 items-center rounded-lg px-3 text-sm font-medium
          text-slate-600 transition-colors hover:bg-slate-100 hover:text-slate-900"
      >
        Sign in
      </Link>
      <Link
        to="/register"
        className="inline-flex h-9 items-center rounded-lg bg-brand-600 px-4 text-sm
          font-medium text-white shadow-sm transition-colors hover:bg-brand-700"
      >
        Get started
      </Link>
    </div>
  )

  const profileMenu = (
    <div className="relative hidden md:block">
      <button
        ref={triggerRef}
        type="button"
        onClick={() => (menuOpen ? setMenuOpen(false) : openMenu())}
        onKeyDown={(e) => {
          if (e.key === 'ArrowDown') {
            e.preventDefault()
            openMenu()
          } else if (e.key === 'ArrowUp') {
            e.preventDefault()
            openMenu(true)
          }
        }}
        aria-haspopup="menu"
        aria-expanded={menuOpen}
        aria-controls="profile-menu"
        className="flex h-10 items-center gap-2 rounded-lg pl-1.5 pr-2 transition-colors
          hover:bg-slate-100"
      >
        <Avatar name={displayName} size="sm" />
        <span className="max-w-[9rem] truncate text-sm font-medium text-slate-700">
          {displayName}
        </span>
        <ChevronDown
          className={`h-4 w-4 text-slate-400 transition-transform duration-150 ${
            menuOpen ? 'rotate-180' : ''
          }`}
          aria-hidden="true"
        />
      </button>

      {menuOpen && (
        <div
          ref={menuRef}
          id="profile-menu"
          role="menu"
          aria-label="Account menu"
          onKeyDown={onMenuKeyDown}
          className="animate-menu absolute right-0 top-[calc(100%+8px)] w-60
            overflow-hidden rounded-xl border border-line bg-surface shadow-overlay"
        >
          <div className="flex items-center gap-3 border-b border-line px-4 py-3">
            <Avatar name={displayName} size="md" />
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-slate-900">
                {displayName}
              </p>
              <p className="truncate text-xs text-slate-500">{roleLabel}</p>
            </div>
          </div>

          <div className="py-1.5">
            {profileLinks.map((l) => (
              <Link
                key={l.to}
                to={l.to}
                role="menuitem"
                tabIndex={-1}
                onClick={() => setMenuOpen(false)}
                className="flex items-center gap-2.5 px-4 py-2 text-sm text-slate-600
                  transition-colors hover:bg-slate-50 hover:text-slate-900"
              >
                <l.icon className="h-4 w-4 text-slate-400" aria-hidden="true" />
                {l.label}
              </Link>
            ))}
          </div>

          <div className="border-t border-line py-1.5">
            <button
              type="button"
              role="menuitem"
              tabIndex={-1}
              onClick={handleLogout}
              className="flex w-full items-center gap-2.5 px-4 py-2 text-left text-sm
                text-slate-600 transition-colors hover:bg-slate-50 hover:text-slate-900"
            >
              <LogOut className="h-4 w-4 text-slate-400" aria-hidden="true" />
              Sign out
            </button>
          </div>
        </div>
      )}
    </div>
  )

  return (
    <header className="sticky top-0 z-40 border-b border-line bg-surface/95 backdrop-blur">
      <nav className="container-page flex h-16 items-center justify-between gap-4">
        <Link to="/" className="flex shrink-0 items-center" aria-label="SmartHire home">
          <Logo />
        </Link>

        {/* Desktop links */}
        <div className="hidden items-center gap-6 md:flex">
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} className={linkClass} end={l.to === '/'}>
              {l.label}
            </NavLink>
          ))}
        </div>

        {/* Desktop auth / profile */}
        <div className="hidden md:block">
          {isAuthenticated ? profileMenu : guestActions}
        </div>

        {/* Mobile toggle */}
        <button
          id="mobile-menu-toggle"
          type="button"
          onClick={() => setMobileOpen((v) => !v)}
          aria-expanded={mobileOpen}
          aria-controls="mobile-menu"
          aria-label={mobileOpen ? 'Close menu' : 'Open menu'}
          className="inline-flex h-10 w-10 items-center justify-center rounded-lg
            text-slate-600 transition-colors hover:bg-slate-100 md:hidden"
        >
          {mobileOpen ? (
            <X className="h-5 w-5" aria-hidden="true" />
          ) : (
            <Menu className="h-5 w-5" aria-hidden="true" />
          )}
        </button>
      </nav>

      {/* Backdrop behind the mobile panel.
          Positioned absolutely: the header uses backdrop-blur, which makes it
          the containing block for fixed descendants, so `fixed` would collapse
          to the height of the navbar. */}
      {mobileOpen && (
        <div
          className="absolute inset-x-0 top-16 h-[calc(100vh-4rem)] bg-slate-900/30
            md:hidden"
          aria-hidden="true"
          onClick={() => setMobileOpen(false)}
        />
      )}

      {/* Mobile panel */}
      <div
        id="mobile-menu"
        ref={mobileRef}
        tabIndex={-1}
        hidden={!mobileOpen}
        className={`animate-menu absolute inset-x-0 top-16 max-h-[calc(100vh-4rem)]
          overflow-y-auto border-t border-line bg-surface px-4 pb-6 pt-3
          outline-none md:hidden`}
      >
        <nav className="flex flex-col gap-1" aria-label="Mobile navigation">
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} end={l.to === '/'} className={mobileLinkClass}>
              {l.label}
            </NavLink>
          ))}
        </nav>

        <div className="mt-4 border-t border-line pt-4">
          {isAuthenticated ? (
            <div className="flex flex-col gap-3">
              <div className="flex items-center gap-3 px-1">
                <Avatar name={displayName} size="md" />
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-slate-900">
                    {displayName}
                  </p>
                  <p className="truncate text-xs text-slate-500">{roleLabel}</p>
                </div>
              </div>
              <button
                type="button"
                onClick={handleLogout}
                className="inline-flex h-11 items-center justify-center gap-2 rounded-lg
                  border border-slate-300 text-sm font-medium text-slate-700
                  transition-colors hover:bg-slate-50"
              >
                <LogOut className="h-4 w-4" aria-hidden="true" />
                Sign out
              </button>
            </div>
          ) : (
            <div className="flex flex-col gap-2.5">
              <Link
                to="/login"
                className="inline-flex h-11 items-center justify-center rounded-lg
                  border border-slate-300 text-sm font-medium text-slate-700
                  transition-colors hover:bg-slate-50"
              >
                Sign in
              </Link>
              <Link
                to="/register"
                className="inline-flex h-11 items-center justify-center rounded-lg
                  bg-brand-600 text-sm font-medium text-white transition-colors
                  hover:bg-brand-700"
              >
                Get started
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
