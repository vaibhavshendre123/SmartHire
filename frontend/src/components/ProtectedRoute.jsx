import { useEffect, useState } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { getOnboardingStatus } from '../api/onboardingApi'

/**
 * Actually guards a route — hiding navbar links is not enough.
 *
 * Behaviour:
 *  - no token            -> /login (preserving where the user was going)
 *  - token + wrong role  -> that role's own dashboard (e.g. a candidate hitting
 *                           /recruiter/* is bounced to /candidate/dashboard)
 *  - candidate who has   -> /onboarding, so nobody lands on an empty dashboard
 *    never finished         with no idea why half the features are missing
 *    setup
 *
 * `allow` is an array of roles permitted to view the route.
 */
export default function ProtectedRoute({ allow, children }) {
  const { isAuthenticated, user, initializing } = useAuth()
  const location = useLocation()

  // undefined = still asking the server, null = nothing to ask about.
  const [onboarding, setOnboarding] = useState(undefined)

  // The wizard route itself must not bounce: it is the destination, and
  // checking it here would send every candidate into a redirect loop.
  const shouldCheckOnboarding =
    isAuthenticated &&
    user?.role === 'CANDIDATE' &&
    location.pathname !== '/onboarding'

  useEffect(() => {
    if (!shouldCheckOnboarding) {
      setOnboarding(null)
      return
    }
    let cancelled = false
    getOnboardingStatus()
      .then((data) => {
        if (!cancelled) setOnboarding(data)
      })
      .catch(() => {
        // Fail open. If this one small call fails, the candidate still has a
        // working dashboard; blocking every candidate route on it would turn
        // a transient error into an outage of the whole candidate area.
        if (!cancelled) setOnboarding(null)
      })
    return () => {
      cancelled = true
    }
  }, [shouldCheckOnboarding, location.pathname])

  if (initializing) {
    return (
      <div className="flex min-h-[50vh] items-center justify-center">
        <div
          className="h-8 w-8 animate-spin rounded-full border-2 border-slate-200 border-t-brand-600"
          role="status"
          aria-label="Loading"
        />
      </div>
    )
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />
  }

  if (allow && !allow.includes(user?.role)) {
    const home =
      user?.role === 'RECRUITER' ? '/recruiter/dashboard' : '/candidate/dashboard'
    return <Navigate to={home} replace />
  }

  if (onboarding?.isPending) {
    return (
      <Navigate
        to="/onboarding"
        state={{ from: location.pathname }}
        replace
      />
    )
  }

  return children
}
