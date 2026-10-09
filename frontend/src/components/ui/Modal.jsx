import { useEffect, useRef } from 'react'
import { createPortal } from 'react-dom'
import { X } from 'lucide-react'

/**
 * Accessible confirmation/detail dialog.
 *
 * Behaviour:
 *  - rendered in a portal on `document.body` so it escapes stacking contexts
 *  - `Esc` closes it (the primary keyboard affordance)
 *  - focus moves into the dialog on open and returns to the trigger on close
 *  - the backdrop click closes it, unless `dismissible={false}`
 *  - background scroll is locked while open
 *
 * Never render two Modals at once — the consumer owns which one is shown.
 */
export default function Modal({
  open,
  title,
  description,
  onClose,
  children,
  footer,
  dismissible = true,
  labelledBy = 'modal-title',
  describedBy = 'modal-description',
}) {
  const panelRef = useRef(null)
  const lastActiveRef = useRef(null)

  // Remember the trigger so focus can be restored on close.
  useEffect(() => {
    if (open) lastActiveRef.current = document.activeElement
  }, [open])

  // Move focus into the panel when it opens.
  useEffect(() => {
    if (!open) return
    const node = panelRef.current
    const focusable = node?.querySelector(
      'button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])',
    )
    ;(focusable || node)?.focus()
  }, [open])

  // Esc to close, Tab is trapped inside, focus returns to the trigger.
  useEffect(() => {
    if (!open) return

    function onKeyDown(e) {
      if (e.key === 'Escape' && dismissible) {
        e.stopPropagation()
        onClose?.()
        return
      }

      if (e.key !== 'Tab') return

      // Focus trap: keep keyboard users inside the dialog.
      const focusables = panelRef.current?.querySelectorAll(
        'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
      )
      if (!focusables || focusables.length === 0) return

      const first = focusables[0]
      const last = focusables[focusables.length - 1]
      const active = document.activeElement

      if (e.shiftKey && (active === first || active === panelRef.current)) {
        e.preventDefault()
        last.focus()
      } else if (!e.shiftKey && active === last) {
        e.preventDefault()
        first.focus()
      }
    }

    document.addEventListener('keydown', onKeyDown)
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'

    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = prevOverflow
      lastActiveRef.current?.focus?.()
    }
  }, [open, dismissible, onClose])

  if (!open) return null

  return createPortal(
    <div
      className="fixed inset-0 z-50 flex items-end justify-center p-4
        sm:items-center"
      role="presentation"
      onMouseDown={(e) => {
        // Only a mousedown that STARTED on the backdrop closes it, so a drag
        // out of an input does not dismiss the dialog.
        if (dismissible && e.target === e.currentTarget) onClose?.()
      }}
    >
      {/* Backdrop */}
      <div
        className="absolute inset-0 bg-slate-900/40"
        aria-hidden="true"
      />

      {/* Panel */}
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={labelledBy}
        aria-describedby={description ? describedBy : undefined}
        tabIndex={-1}
        className="relative max-h-[85vh] w-full overflow-y-auto rounded-xl
          border border-line bg-surface p-6 shadow-overlay outline-none"
      >
        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0">
            <h2
              id={labelledBy}
              className="text-base font-semibold text-slate-900"
            >
              {title}
            </h2>
            {description && (
              <p id={describedBy} className="mt-1 text-sm text-slate-500">
                {description}
              </p>
            )}
          </div>

          {dismissible && (
            <button
              type="button"
              onClick={() => onClose?.()}
              aria-label="Close dialog"
              className="-m-1.5 shrink-0 rounded-lg p-1.5 text-slate-400
                transition-colors hover:bg-slate-100 hover:text-slate-700
                focus:outline-none focus:ring-2 focus:ring-brand-500/40"
            >
              <X className="h-4.5 w-4.5" aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="mt-4 text-sm leading-relaxed text-slate-600">
          {children}
        </div>

        {footer && (
          <div className="mt-6 flex flex-col-reverse gap-2 border-t
            border-line pt-4 sm:flex-row sm:justify-end">
            {footer}
          </div>
        )}
      </div>
    </div>,
    document.body,
  )
}
