/** Labelled <select> matching the Input styling. */
export default function Select({
  label,
  error,
  id,
  className = '',
  children,
  required = false,
  ...rest
}) {
  const selectId = id || `f-${label?.toLowerCase().replace(/\s+/g, '-')}`

  return (
    <div className={className}>
      {label && (
        <label
          htmlFor={selectId}
          className="mb-1.5 block text-sm font-medium text-slate-700"
        >
          {label}
          {required && <span className="ml-0.5 text-red-500">*</span>}
        </label>
      )}
      <select
        id={selectId}
        required={required}
        aria-invalid={Boolean(error)}
        className={`w-full rounded-lg border bg-white px-3.5 text-sm text-slate-900
          transition-colors duration-150 h-11 appearance-none
          focus:outline-none focus:ring-2 focus:ring-brand-500/40
          ${error ? 'border-red-400' : 'border-slate-300 hover:border-slate-400'}`}
        {...rest}
      >
        {children}
      </select>
      {error && (
        <p className="mt-1.5 text-xs font-medium text-red-600">{error}</p>
      )}
    </div>
  )
}
