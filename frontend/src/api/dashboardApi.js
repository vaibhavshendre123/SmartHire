import { api } from './axios'

/**
 * GET /api/v1/dashboard/candidate
 * -> { applicationsByStatus{}, totalApplications, profileCompletion,
 *      recentApplications[], recommendedJobs[] }
 */
export function getCandidateDashboard() {
  return api.get('/api/v1/dashboard/candidate').then((r) => r.data)
}

/**
 * GET /api/v1/dashboard/recruiter
 * -> { jobsByStatus{}, totalJobs, activeJobs, totalApplications,
 *      shortlistedApplications, newApplications, recentJobs[], recentApplications[] }
 */
export function getRecruiterDashboard() {
  return api.get('/api/v1/dashboard/recruiter').then((r) => r.data)
}
