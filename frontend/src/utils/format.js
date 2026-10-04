/** Formatters shared across pages. */

/** "2026-10-04T03:50:34" -> "4 Oct 2026" (never throws on bad input). */
export function formatDate(value) {
  if (!value) return null
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return null
  return d.toLocaleDateString('en-GB', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

/** Relative "posted" label: "Today", "3 days ago", or a date if older. */
export function postedLabel(value) {
  if (!value) return null
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return null
  const days = Math.floor((Date.now() - d.getTime()) / 86400000)
  if (days <= 0) return 'Posted today'
  if (days === 1) return 'Posted yesterday'
  if (days < 30) return `Posted ${days} days ago`
  return `Posted ${formatDate(value)}`
}

/** "java, spring, sql" -> ["java","spring","sql"] */
export function splitSkills(value) {
  if (!value) return []
  return value
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
}

/** Turn "Senior Java Developer" into "senior java developer" for search. */
export function normalise(value) {
  return (value || '').trim().toLowerCase()
}
