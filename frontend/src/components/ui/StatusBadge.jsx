/**
 * Status badge driven by the REAL backend enums.
 * JobStatus:      DRAFT | PUBLISHED | CLOSED
 * ApplicationStatus: APPLIED | SHORTLISTED | REJECTED | OFFERED
 *
 * Colours are defined as design tokens in index.css so the mapping lives
 * in exactly one place.
 */
const STYLE = {
  // Application status
  APPLIED: 'bg-status-applied-bg text-status-applied-fg',
  PENDING: 'bg-status-pending-bg text-status-pending-fg',
  SHORTLISTED: 'bg-status-shortlisted-bg text-status-shortlisted-fg',
  REJECTED: 'bg-status-rejected-bg text-status-rejected-fg',
  OFFERED: 'bg-status-offered-bg text-status-offered-fg',
  // Job status
  DRAFT: 'bg-status-draft-bg text-status-draft-fg',
  PUBLISHED: 'bg-status-published-bg text-status-published-fg',
  CLOSED: 'bg-status-closed-bg text-status-closed-fg',
}

const LABEL = {
  APPLIED: 'Applied',
  PENDING: 'Pending',
  SHORTLISTED: 'Shortlisted',
  REJECTED: 'Rejected',
  OFFERED: 'Offered',
  DRAFT: 'Draft',
  PUBLISHED: 'Published',
  CLOSED: 'Closed',
}

/**
 * Spec-facing alias. `StatusBadge` renders both job and application statuses;
 * this named export exists so job views can import the domain-specific name
 * used in the requirements doc without duplicating the mapping.
 */
export function JobStatusBadge({ status, className = '' }) {
  return <StatusBadge status={status} className={className} />
}

export default function StatusBadge({ status, className = '' }) {
  if (!status) return null
  const key = String(status).toUpperCase()
  const style = STYLE[key] || 'bg-slate-100 text-slate-600'
  const label = LABEL[key] || String(status)

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5
        text-xs font-medium whitespace-nowrap ${style} ${className}`}
    >
      <span className="h-1.5 w-1.5 rounded-full bg-current opacity-60" aria-hidden="true" />
      {label}
    </span>
  )
}
