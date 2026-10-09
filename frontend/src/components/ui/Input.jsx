/**
 * Labelled text input with error support.
 *
 * Supports a leading icon and a trailing control (e.g. a password reveal
 * button). The error and hint are linked to the input via aria-describedby so
 * screen readers announce them, and the border turns red for sighted users.
 */
export default function Input({
  label,
  error,
  hint,
  id,
  className = '',
  required = false,
  icon: Icon,
  trailing,
  ...rest
}) {
  const inputId = id || `f-${label?.toLowerCase().replace(/\s+/g, '-')}`
  const errorId = `${inputId}-error`
  const hintId = `${inputId}-hint`
  const describedBy =
    [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(' ') ||
    undefined

  const field = (
    <input
      id={inputId}
      required={required}
      aria-invalid={Boolean(error)}
      aria-describedby={describedBy}
      className={`w-full rounded-lg border bg-white px-3.5 text-sm text-slate-900
        placeholder:text-slate-400 transition-colors duration-150 h-11
        focus:outline-none focus:ring-2 focus:ring-brand-500/40
        ${Icon ? 'pl-10' : ''} ${trailing ? 'pr-11' : ''}
        ${error ? 'border-red-400' : 'border-slate-300 hover:border-slate-400'}`}
      {...rest}
    />
  )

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

      {Icon || trailing ? (
        <div className="relative">
          {Icon && (
            <Icon
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4
                -translate-y-1/2 text-slate-400"
              aria-hidden="true"
            />
          )}
          {field}
          {trailing && (
            <div className="absolute right-1.5 top-1/2 -translate-y-1/2">
              {trailing}
            </div>
          )}
        </div>
      ) : (
        field
      )}

      {hint && !error && (
        <p id={hintId} className="mt-1.5 text-xs text-slate-500">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} className="mt-1.5 text-xs font-medium text-red-600">
          {error}
        </p>
      )}
    </div>
  )
}
