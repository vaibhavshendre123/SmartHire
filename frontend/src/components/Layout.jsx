import { Suspense, useEffect } from 'react'
import { Outlet, useLocation, matchPath } from 'react-router-dom'
import Navbar from './Navbar'
import Footer from './Footer'
import RouteFallback from './RouteFallback'

const APP_NAME = 'SmartHire'

/** Routes rendered on the tinted auth canvas — see .auth-canvas in index.css. */
const AUTH_ROUTES = ['/login', '/register']

/**
 * Route -> document title.
 *
 * One table instead of a hook call in 14 pages: the title always matches the
 * URL the user is actually on, including parameterised routes such as
 * /jobs/:id (which resolves to "Job Details").
 */
const TITLES = [
  ['/', 'Find Talent & Jobs'],
  ['/login', 'Sign In'],
  ['/register', 'Create Account'],
  ['/jobs/:id', 'Job Details'],
  ['/jobs', 'Find Jobs'],
  ['/candidate/dashboard', 'Candidate Dashboard'],
  ['/candidate/applications', 'My Applications'],
  ['/candidate/profile', 'My Profile'],
  ['/recruiter/dashboard', 'Recruiter Dashboard'],
  ['/recruiter/jobs/new', 'Post a Job'],
  ['/recruiter/jobs', 'My Jobs'],
  ['/recruiter/applications', 'Applications'],
  ['/recruiter/profile', 'Company Profile'],
]

function titleFor(pathname) {
  for (const [pattern, title] of TITLES) {
    if (matchPath(pattern, pathname)) return title
  }
  return 'Page Not Found'
}

/**
 * Application shell: sticky navbar, routed content, footer.
 * The min-height keeps the footer pinned to the bottom on short pages.
 */
export default function Layout() {
  const { pathname } = useLocation()

  // Document title follows the route.
  useEffect(() => {
    const title = titleFor(pathname)
    document.title = `${title} · ${APP_NAME}`
  }, [pathname])

  // A new page always starts at the top — the browser does not know that
  // these are distinct SPA routes.
  useEffect(() => {
    window.scrollTo({ top: 0, left: 0, behavior: 'instant' })
  }, [pathname])

  return (
    <div className="flex min-h-screen flex-col">
      {/* Keyboard users land here instead of tabbing through the navbar. */}
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4
          focus:top-4 focus:z-50 focus:rounded-lg focus:border focus:border-line
          focus:bg-white focus:px-4 focus:py-2 focus:text-sm
          focus:font-medium focus:text-slate-900 focus:shadow-md"
      >
        Skip to main content
      </a>

      <Navbar />

      <main
        id="main-content"
        className={`flex-1 ${AUTH_ROUTES.includes(pathname) ? 'auth-canvas' : ''}`}
        tabIndex={-1}
      >
        {/* Suspense lives here rather than above <Routes> so the navbar and
            footer stay mounted while a route chunk downloads. */}
        <Suspense fallback={<RouteFallback />}>
          <Outlet />
        </Suspense>
      </main>

      <Footer />
    </div>
  )
}
