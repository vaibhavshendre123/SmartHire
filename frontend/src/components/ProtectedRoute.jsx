import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

/**
 * Actually guards a route — hiding navbar links is not enough.
 *
 * Behaviour:
 *  - no token            -> /login (preserving where the user was going)
 *  - token + wrong role  -> that role's own dashboard (e.g. a candidate hitting
 *                           /recruiter/* is bounced to /candidate/dashboard)
 *
 * `allow` is an array of roles permitted to view the route.
 */
export default function ProtectedRoute({ allow, children }) {
  const { isAuthenticated, user, initializing } = useAuth()
  const location = useLocation()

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

  return children
}
