/**
 * Multi-line textarea with label + error, same visual language as Input.
 */
export default function Textarea({
  label,
  error,
  hint,
  id,
  className = '',
  rows = 6,
  required = false,
  ...rest
}) {
  const areaId = id || `f-${label?.toLowerCase().replace(/\s+/g, '-')}`

  return (
    <div className={className}>
      {label && (
        <label
          htmlFor={areaId}
          className="mb-1.5 block text-sm font-medium text-slate-700"
        >
          {label}
          {required && <span className="ml-0.5 text-red-500">*</span>}
        </label>
      )}
      <textarea
        id={areaId}
        rows={rows}
        required={required}
        aria-invalid={Boolean(error)}
        className={`w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900
          placeholder:text-slate-400 transition-colors duration-150 resize-y
          focus:outline-none focus:ring-2 focus:ring-brand-500/40
          ${error ? 'border-red-400' : 'border-slate-300 hover:border-slate-400'}`}
        {...rest}
      />
      {hint && !error && <p className="mt-1.5 text-xs text-slate-500">{hint}</p>}
      {error && (
        <p className="mt-1.5 text-xs font-medium text-red-600">{error}</p>
      )}
    </div>
  )
}
