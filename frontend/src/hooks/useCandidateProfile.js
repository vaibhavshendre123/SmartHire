import { useCallback, useEffect, useState } from 'react'
import { getCandidateProfile } from '../api/profileApi'

/**
 * Loads the signed-in candidate's profile from the backend.
 * Returns `null` (not an error) when no profile has been created yet.
 *
 * Pass `enabled = false` for views that are not candidate-specific (guests,
 * recruiters) so no pointless request is made.
 */
export function useCandidateProfile(enabled = true) {
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [reloadKey, setReloadKey] = useState(0)

  const refresh = useCallback(() => setReloadKey((k) => k + 1), [])

  useEffect(() => {
    if (!enabled) {
      setProfile(null)
      setError(null)
      setLoading(false)
      return
    }

    let active = true
    setLoading(true)
    setError(null)

    getCandidateProfile()
      .then((data) => active && setProfile(data))
      .catch((e) => active && setError(e))
      .finally(() => active && setLoading(false))

    return () => {
      active = false
    }
  }, [reloadKey, enabled])

  return {
    profile,
    loading,
    error,
    exists: Boolean(profile),
    refresh,
  }
}
