import { initialsOf } from '../../utils/format'

const SIZES = {
  sm: 'h-8 w-8 text-xs',
  md: 'h-10 w-10 text-sm',
  lg: 'h-12 w-12 text-base',
}

/**
 * Monogram avatar used for the signed-in user and for companies on job cards.
 *
 * The backend has no image endpoints, so initials derived from real data
 * (user email / company name) are shown instead of a broken image placeholder.
 */
export default function Avatar({ name = '', size = 'md', className = '' }) {
  return (
    <span
      aria-hidden="true"
      className={`grid shrink-0 place-items-center rounded-full bg-brand-100
        font-semibold uppercase tracking-tight text-brand-700 ring-1
        ring-inset ring-brand-200 ${SIZES[size]} ${className}`}
    >
      {initialsOf(name) || '?'}
    </span>
  )
}
