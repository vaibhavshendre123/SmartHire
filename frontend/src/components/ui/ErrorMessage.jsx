import { AlertTriangle, RefreshCw } from 'lucide-react'
import Button from './Button'

/**
 * Inline API/network error block with an optional retry.
 * Shows `error.friendlyMessage` when available (set by the Axios interceptor).
 */
export default function ErrorMessage({ error, onRetry, className = '' }) {
  const message =
    typeof error === 'string'
      ? error
      : error?.friendlyMessage || error?.message || 'Something went wrong.'

  return (
    <div
      role="alert"
      className={`rounded-xl border border-red-200 bg-red-50 px-5 py-4 ${className}`}
    >
      <div className="flex items-start gap-3">
        <AlertTriangle
          className="mt-0.5 h-5 w-5 shrink-0 text-red-500"
          aria-hidden="true"
        />
        <div className="flex-1">
          <p className="text-sm font-medium text-red-800">
            We couldn't complete that request
          </p>
          <p className="mt-1 text-sm leading-relaxed text-red-700">{message}</p>
          {onRetry && (
            <div className="mt-3">
              <Button variant="secondary" size="sm" onClick={onRetry}>
                <RefreshCw className="h-4 w-4" aria-hidden="true" /> Try again
              </Button>
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
