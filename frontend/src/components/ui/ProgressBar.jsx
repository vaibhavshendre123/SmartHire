/**
 * Horizontal progress bar used for profile strength and match scores.
 * Real value only — never render a fabricated percentage.
 */
export default function ProgressBar({
  value,
  label,
  tone = 'brand',
  className = '',
}) {
  const pct = Math.max(0, Math.min(100, Math.round(value ?? 0)))
  const fill = tone === 'success' ? 'bg-green-600' : 'bg-brand-600'

  return (
    <div
      role="progressbar"
      aria-valuenow={pct}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-label={label}
      className={`h-2 w-full overflow-hidden rounded-full bg-slate-200 ${className}`}
    >
      <div
        className={`h-full rounded-full transition-[width] duration-300 ${fill}`}
        style={{ width: `${pct}%` }}
      />
    </div>
  )
}
