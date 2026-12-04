/** Formatters shared across pages — all never throw on bad input. */

/** "2026-10-04T03:50:34" -> "4 Oct 2026" */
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

/** Relative "posted" label: "Posted today", "Posted 3 days ago", or a date. */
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

/**
 * Conversational relative time: "just now", "5 minutes ago",
 * "2 days ago", falling back to "4 Oct 2026".
 */
export function timeAgo(value) {
  if (!value) return null
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return null

  const seconds = Math.floor((Date.now() - d.getTime()) / 1000)
  if (seconds < 60) return 'just now'

  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes} minute${minutes === 1 ? '' : 's'} ago`

  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} hour${hours === 1 ? '' : 's'} ago`

  const days = Math.floor(hours / 24)
  if (days < 30) return `${days} day${days === 1 ? '' : 's'} ago`

  return formatDate(value)
}

/**
 * Standardises how salary is shown.
 *   "800000-1200000"  -> "₹8–12 LPA"
 *   "20-30 LPA"       -> "₹20–30 LPA"
 *   "Negotiable"      -> "Negotiable" (free text is left alone)
 */
export function formatSalary(value) {
  if (!value) return null
  const raw = String(value).trim()

  const range = raw.match(/^₹?\s*(\d+)\s*(?:-|–|\s+to\s+)\s*(\d+)\s*(.*)$/i)
  if (range) {
    const low = Number(range[1])
    const high = Number(range[2])
    const unit = (range[3] || '').trim()

    if (!unit && low >= 100000 && high >= 100000) {
      return `₹${toLpa(low)}–${toLpa(high)} LPA`
    }
    return `₹${low}–${high}${unit ? ` ${unit}` : ''}`
  }

  const single = raw.match(/^₹?\s*(\d{6,})$/)
  if (single) return `₹${toLpa(Number(single[1]))} LPA`

  return raw
}

function toLpa(amount) {
  const lpa = amount / 100000
  return Number.isInteger(lpa) ? String(lpa) : lpa.toFixed(1)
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

/** "Rahul Sharma" -> "RS", "a@b.com" -> "A" (never throws). */
export function initialsOf(name) {
  const text = String(name || '').trim()
  if (!text) return ''
  const words = text.split(/[\s._-]+/).filter(Boolean)
  if (words.length === 0) return ''
  if (words.length === 1) return words[0].slice(0, 2)
  return `${words[0][0]}${words[1][0]}`
}

/**
 * First, human-friendly part of an email, turned into a display name:
 * "vaibhav@x.com" -> "Vaibhav", "john.doe-x@x.com" -> "John Doe X".
 */
export function nameFromEmail(email) {
  if (!email) return ''
  const local = String(email).split('@')[0]
  const words = local.split(/[._+-]+/).filter(Boolean)
  if (words.length === 0) return local
  return words
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ')
}

/** Time-of-day greeting used by both dashboards. */
export function greeting(date = new Date()) {
  const h = date.getHours()
  if (h < 12) return 'Good morning'
  if (h < 17) return 'Good afternoon'
  return 'Good evening'
}

/** WorkMode enum -> label. ANY / missing values show nothing. */
export function workModeLabel(value) {
  switch (value) {
    case 'REMOTE':
      return 'Remote'
    case 'HYBRID':
      return 'Hybrid'
    case 'ON_SITE':
      return 'On-site'
    default:
      return null
  }
}

/** Match score 0-100 -> tone used for colour + wording. */
export function matchTone(score) {
  if (score >= 75) return { label: 'Strong match', text: 'text-brand-700', bar: 'bg-brand-500', chip: 'bg-brand-50 text-brand-700 ring-brand-200' }
  if (score >= 50) return { label: 'Good match', text: 'text-signal-600', bar: 'bg-signal-400', chip: 'bg-signal-100 text-signal-600 ring-signal-400/40' }
  return { label: 'Partial match', text: 'text-slate-600', bar: 'bg-slate-400', chip: 'bg-slate-100 text-slate-600 ring-slate-200' }
}
