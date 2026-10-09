import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react'
import { createPortal } from 'react-dom'
import { CheckCircle2, XCircle, AlertTriangle, Info, X } from 'lucide-react'

/**
 * Lightweight toast system.
 *
 *   const toast = useToast()
 *   toast.success('Application submitted')
 *
 * - stacks up to three notifications
 * - auto-dismisses (4s by default) with a manual close button
 * - announced politely to screen readers
 * - respects prefers-reduced-motion via CSS
 */
const ToastContext = createContext(null)

const VARIANTS = {
  success: { Icon: CheckCircle2, tone: 'text-green-600' },
  error: { Icon: XCircle, tone: 'text-red-600' },
  warning: { Icon: AlertTriangle, tone: 'text-amber-600' },
  info: { Icon: Info, tone: 'text-brand-600' },
}

const MAX_VISIBLE = 3
const DEFAULT_DURATION = 4000

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const idRef = useRef(0)
  const timersRef = useRef(new Map())

  const dismiss = useCallback((id) => {
    setToasts((list) => list.filter((t) => t.id !== id))
    const timer = timersRef.current.get(id)
    if (timer) {
      clearTimeout(timer)
      timersRef.current.delete(id)
    }
  }, [])

  const show = useCallback(
    (message, variant = 'info', duration = DEFAULT_DURATION) => {
      const id = ++idRef.current
      setToasts((list) => [...list.slice(-(MAX_VISIBLE - 1)), { id, message, variant }])
      if (duration > 0) {
        timersRef.current.set(
          id,
          setTimeout(() => dismiss(id), duration),
        )
      }
      return id
    },
    [dismiss],
  )

  // Clear any pending timers if the provider unmounts.
  useEffect(() => {
    const timers = timersRef.current
    return () => {
      timers.forEach((t) => clearTimeout(t))
      timers.clear()
    }
  }, [])

  const value = useMemo(
    () => ({
      show,
      dismiss,
      success: (m, d) => show(m, 'success', d),
      error: (m, d) => show(m, 'error', d),
      warning: (m, d) => show(m, 'warning', d),
      info: (m, d) => show(m, 'info', d),
    }),
    [show, dismiss],
  )

  return (
    <ToastContext.Provider value={value}>
      {children}
      <ToastViewport toasts={toasts} onDismiss={dismiss} />
    </ToastContext.Provider>
  )
}

function ToastViewport({ toasts, onDismiss }) {
  if (typeof document === 'undefined') return null

  return createPortal(
    <div
      className="pointer-events-none fixed inset-x-4 bottom-4 z-[60] flex
        flex-col items-stretch gap-2 sm:inset-x-auto sm:right-6 sm:bottom-6
        sm:w-80"
      role="status"
      aria-live="polite"
      aria-label="Notifications"
    >
      {toasts.map((t) => (
        <ToastItem key={t.id} toast={t} onDismiss={onDismiss} />
      ))}
    </div>,
    document.body,
  )
}

function ToastItem({ toast, onDismiss }) {
  const { Icon, tone } = VARIANTS[toast.variant] || VARIANTS.info

  return (
    <div
      className="animate-toast pointer-events-auto flex items-start gap-3
        rounded-xl border border-line bg-surface px-4 py-3 shadow-raised"
    >
      <Icon className={`mt-0.5 h-4.5 w-4.5 shrink-0 ${tone}`} aria-hidden="true" />
      <p className="flex-1 text-sm leading-snug text-slate-700">{toast.message}</p>
      <button
        type="button"
        onClick={() => onDismiss(toast.id)}
        aria-label="Dismiss notification"
        className="-mr-1.5 shrink-0 rounded-md p-1 text-slate-400 transition-colors
          hover:bg-slate-100 hover:text-slate-600"
      >
        <X className="h-4 w-4" aria-hidden="true" />
      </button>
    </div>
  )
}

export function useToast() {
  const ctx = useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used inside <ToastProvider>')
  return ctx
}
