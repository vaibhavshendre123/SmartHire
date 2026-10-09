/**
 * SmartHire wordmark + monogram.
 *
 * Rendered inside a <Link> by the navbar, footer and auth screens so the
 * brand mark is defined in exactly one place.
 */
export function LogoMark({ className = 'h-8 w-8 text-sm' }) {
  return (
    <span
      aria-hidden="true"
      className={`grid shrink-0 place-items-center rounded-lg bg-brand-600
        font-bold tracking-tight text-white shadow-sm ring-1 ring-inset
        ring-white/15 ${className}`}
    >
      S
    </span>
  )
}

export default function Logo({ className = '' }) {
  return (
    <span className={`flex items-center gap-2.5 ${className}`}>
      <LogoMark />
      <span className="text-[17px] font-semibold tracking-tight text-slate-900">
        Smart<span className="text-brand-700">Hire</span>
      </span>
    </span>
  )
}
