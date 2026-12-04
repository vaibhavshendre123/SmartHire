import { lazy } from 'react'
import { Routes, Route } from 'react-router-dom'
import Layout from './components/Layout'
import ProtectedRoute from './components/ProtectedRoute'

/**
 * Route-level code splitting.
 *
 * Every page is lazily loaded so the initial download is the shell (navbar,
 * router, auth) rather than all 14 pages bundled together. Vite emits one file
 * per route and only fetches it when the route is visited.
 */
const Landing = lazy(() => import('./pages/Landing'))
const Login = lazy(() => import('./pages/Login'))
const Register = lazy(() => import('./pages/Register'))
const FindJobs = lazy(() => import('./pages/FindJobs'))
const JobDetails = lazy(() => import('./pages/JobDetails'))
const SavedJobs = lazy(() => import('./pages/SavedJobs'))

const CandidateDashboard = lazy(() => import('./pages/candidate/Dashboard'))
const MyApplications = lazy(() => import('./pages/candidate/MyApplications'))
const CandidateProfile = lazy(() => import('./pages/candidate/Profile'))
const CandidateOnboarding = lazy(() => import('./pages/onboarding/CandidateOnboarding'))

const RecruiterDashboard = lazy(() => import('./pages/recruiter/Dashboard'))
const MyJobs = lazy(() => import('./pages/recruiter/MyJobs'))
const PostJob = lazy(() => import('./pages/recruiter/PostJob'))
const RecruiterApplications = lazy(() => import('./pages/recruiter/Applications'))
const RecruiterProfile = lazy(() => import('./pages/recruiter/Profile'))

const NotFound = lazy(() => import('./pages/NotFound'))

const CANDIDATE = ['CANDIDATE']
const RECRUITER = ['RECRUITER', 'ADMIN']

export default function App() {
  return (
    <Routes>
        <Route element={<Layout />}>
          {/* Public entry point — visible to everyone. */}
          <Route path="/" element={<Landing />} />

          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />

          {/* Public job browsing */}
          <Route path="/jobs" element={<FindJobs />} />
          <Route path="/jobs/:id" element={<JobDetails />} />
          <Route path="/saved" element={<SavedJobs />} />

          {/* Candidate area — recruiters are bounced out by ProtectedRoute */}
          <Route
            path="/onboarding"
            element={
              <ProtectedRoute allow={CANDIDATE}>
                <CandidateOnboarding />
              </ProtectedRoute>
            }
          />
          <Route
            path="/candidate/dashboard"
            element={
              <ProtectedRoute allow={CANDIDATE}>
                <CandidateDashboard />
              </ProtectedRoute>
            }
          />
          <Route
            path="/candidate/applications"
            element={
              <ProtectedRoute allow={CANDIDATE}>
                <MyApplications />
              </ProtectedRoute>
            }
          />
          <Route
            path="/candidate/profile"
            element={
              <ProtectedRoute allow={CANDIDATE}>
                <CandidateProfile />
              </ProtectedRoute>
            }
          />

          {/* Recruiter area — candidates are bounced out */}
          <Route
            path="/recruiter/dashboard"
            element={
              <ProtectedRoute allow={RECRUITER}>
                <RecruiterDashboard />
              </ProtectedRoute>
            }
          />
          <Route
            path="/recruiter/jobs"
            element={
              <ProtectedRoute allow={RECRUITER}>
                <MyJobs />
              </ProtectedRoute>
            }
          />
          <Route
            path="/recruiter/jobs/new"
            element={
              <ProtectedRoute allow={RECRUITER}>
                <PostJob />
              </ProtectedRoute>
            }
          />
          <Route
            path="/recruiter/applications"
            element={
              <ProtectedRoute allow={RECRUITER}>
                <RecruiterApplications />
              </ProtectedRoute>
            }
          />
          <Route
            path="/recruiter/profile"
            element={
              <ProtectedRoute allow={RECRUITER}>
                <RecruiterProfile />
              </ProtectedRoute>
            }
          />

          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
  )
}
