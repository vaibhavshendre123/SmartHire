import { ChevronLeft, ChevronRight } from 'lucide-react'

/** Build a compact page list: 1 … 4 5 6 … 10 */
function pageList(current, total) {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i + 1)

  const pages = new Set([1, total, current, current - 1, current + 1])
  if (current <= 3) [2, 3, 4].forEach((p) => pages.add(p))
  if (current >= total - 2) [total - 1, total - 2, total - 3].forEach((p) => pages.add(p))

  const sorted = [...pages].filter((p) => p >= 1 && p <= total).sort((a, b) => a - b)
  const out = []
  let prev = 0
  for (const p of sorted) {
    if (prev && p - prev > 1) out.push('…')
    out.push(p)
    prev = p
  }
  return out
}

/**
 * Accessible pagination.
 *
 * Desktop: Previous · 1 2 3 … 10 · Next
 * Mobile:  Previous · 2 / 10 · Next
 *
 * `page` is 0-based to match the backend's Spring Page contract.
 */
export default function Pagination({ page, totalPages, onChange, label = 'pages' }) {
  if (totalPages <= 1) return null

  const current = page + 1
  const items = pageList(current, totalPages)

  return (
    <nav
      className="mt-8 flex items-center justify-between gap-3"
      aria-label={`${label} navigation`}
    >
      <button
        type="button"
        onClick={() => onChange(Math.max(0, page - 1))}
        disabled={page === 0}
        className="inline-flex h-10 items-center gap-1.5 rounded-lg border
          border-slate-300 bg-white px-3.5 text-sm font-medium text-slate-700
          transition-colors hover:bg-slate-50 disabled:cursor-not-allowed
          disabled:opacity-50"
      >
        <ChevronLeft className="h-4 w-4" aria-hidden="true" />
        Previous
      </button>

      {/* Page numbers — hidden on the smallest screens */}
      <ul className="hidden items-center gap-1 sm:flex">
        {items.map((item, i) =>
          item === '…' ? (
            <li key={`gap-${i}`} className="px-1.5 text-sm text-slate-400" aria-hidden="true">
              …
            </li>
          ) : (
            <li key={item}>
              <button
                type="button"
                onClick={() => onChange(item - 1)}
                aria-current={item === current ? 'page' : undefined}
                aria-label={`Page ${item}`}
                className={`h-10 min-w-10 rounded-lg px-3 text-sm font-medium
                  transition-colors ${
                    item === current
                      ? 'bg-brand-600 text-white'
                      : 'text-slate-600 hover:bg-slate-100'
                  }`}
              >
                {item}
              </button>
            </li>
          ),
        )}
      </ul>

      {/* Compact indicator on mobile */}
      <span className="text-sm text-slate-500 sm:hidden" aria-hidden="true">
        {current} / {totalPages}
      </span>
      <span className="sr-only sm:hidden">
        Page {current} of {totalPages}
      </span>

      <button
        type="button"
        onClick={() => onChange(Math.min(totalPages - 1, page + 1))}
        disabled={page + 1 >= totalPages}
        className="inline-flex h-10 items-center gap-1.5 rounded-lg border
          border-slate-300 bg-white px-3.5 text-sm font-medium text-slate-700
          transition-colors hover:bg-slate-50 disabled:cursor-not-allowed
          disabled:opacity-50"
      >
        Next
        <ChevronRight className="h-4 w-4" aria-hidden="true" />
      </button>
    </nav>
  )
}
