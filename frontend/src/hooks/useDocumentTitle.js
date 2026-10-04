import { useEffect } from 'react'

const SUFFIX = 'SmartHire'

/**
 * Sets `document.title` for the current view.
 *
 * Without this every route reports the title from index.html, so browser tab,
 * history entries and screen-reader announcements all say the same generic
 * thing. Call it once at the top of each page component.
 *
 * @param {string} title page-specific title; empty/undefined falls back to
 *   the bare app name
 */
export function useDocumentTitle(title) {
  useEffect(() => {
    const next = title ? `${title} · ${SUFFIX}` : SUFFIX
    const prev = document.title
    document.title = next
    return () => {
      document.title = prev
    }
  }, [title])
}
