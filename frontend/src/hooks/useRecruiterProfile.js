import { useCallback, useEffect, useState } from 'react'
import { getRecruiterProfile } from '../api/profileApi'

/**
 * Loads the signed-in recruiter's company profile from the backend.
 *
 * The recruiterId needed by the job endpoints comes from this record, so the
 * app no longer has to stash it in localStorage after a create response.
 *
 * @returns {{
 *   profile: object|null,
 *   recruiterId: number|null,
 *   loading: boolean,
 *   error: unknown,
 *   exists: boolean,
 *   refresh: () => void
 * }}
 */
export function useRecruiterProfile() {
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [reloadKey, setReloadKey] = useState(0)

  const refresh = useCallback(() => setReloadKey((k) => k + 1), [])

  useEffect(() => {
    let active = true
    setLoading(true)
    setError(null)

    getRecruiterProfile()
      .then((data) => active && setProfile(data))
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))

    return () => {
      active = false
    }
  }, [reloadKey])

  return {
    profile,
    recruiterId: profile?.id ?? null,
    loading,
    error,
    exists: Boolean(profile),
    refresh,
  }
}
