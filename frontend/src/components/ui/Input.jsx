/**
 * Labelled text input with error support.
 * The error message is linked to the input via aria-describedby so screen
 * readers announce it, and the border turns red for sighted users.
 */
export default function Input({
  label,
  error,
  hint,
  id,
  className = '',
  required = false,
  ...rest
}) {
  const inputId = id || `f-${label?.toLowerCase().replace(/\s+/g, '-')}`
  const errorId = `${inputId}-error`

  return (
    <div className={className}>
      {label && (
        <label
          htmlFor={inputId}
          className="mb-1.5 block text-sm font-medium text-slate-700"
        >
          {label}
          {required && <span className="ml-0.5 text-red-500">*</span>}
        </label>
      )}
      <input
        id={inputId}
        required={required}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? errorId : undefined}
        className={`w-full rounded-lg border bg-white px-3.5 text-sm text-slate-900
          placeholder:text-slate-400 transition-colors duration-150
          h-11 focus:outline-none focus:ring-2 focus:ring-brand-500/40
          ${error ? 'border-red-400' : 'border-slate-300 hover:border-slate-400'}`}
        {...rest}
      />
      {hint && !error && (
        <p className="mt-1.5 text-xs text-slate-500">{hint}</p>
      )}
      {error && (
        <p id={errorId} className="mt-1.5 text-xs font-medium text-red-600">
          {error}
        </p>
      )}
    </div>
  )
}
