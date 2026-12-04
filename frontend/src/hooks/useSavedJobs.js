import { useCallback, useEffect, useState } from 'react'

const KEY = 'smarthire.savedJobs'
const EVENT = 'smarthire:saved-jobs'

function read() {
  try {
    const raw = localStorage.getItem(KEY)
    const list = raw ? JSON.parse(raw) : []
    return Array.isArray(list) ? list.map(String) : []
  } catch {
    return []
  }
}

function write(ids) {
  try {
    localStorage.setItem(KEY, JSON.stringify(ids))
  } catch {
    /* storage unavailable (private mode) — saved jobs just won't persist */
  }
  window.dispatchEvent(new Event(EVENT))
}

/**
 * Bookmarked job ids, kept in this browser only.
 * Every component using the hook stays in sync through a window event, so
 * saving on a card updates the navbar count and the Saved page instantly.
 */
export default function useSavedJobs() {
  const [ids, setIds] = useState(read)

  useEffect(() => {
    const sync = () => setIds(read())
    window.addEventListener(EVENT, sync)
    window.addEventListener('storage', sync)
    return () => {
      window.removeEventListener(EVENT, sync)
      window.removeEventListener('storage', sync)
    }
  }, [])

  const isSaved = useCallback((id) => ids.includes(String(id)), [ids])

  const toggle = useCallback((id) => {
    const current = read()
    const key = String(id)
    write(current.includes(key) ? current.filter((x) => x !== key) : [key, ...current])
  }, [])

  return { ids, isSaved, toggle, count: ids.length }
}
