/**
 * Small statistic tile for dashboards.
 * `tone` is optional: 'brand' highlights the most important figure.
 */
export default function StatCard({ label, value, icon: Icon, tone = 'default' }) {
  const isBrand = tone === 'brand'

  return (
    <div
      className={`rounded-xl border bg-surface p-5 transition-colors ${
        isBrand ? 'border-brand-200 bg-brand-50/50' : 'border-line'
      }`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-sm font-medium text-slate-500">{label}</p>
          <p
            className={`mt-2 text-3xl font-semibold tracking-tight ${
              isBrand ? 'text-brand-700' : 'text-slate-900'
            }`}
          >
            {value}
          </p>
        </div>
        {Icon && (
          <div
            className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg ${
              isBrand ? 'bg-brand-100 text-brand-700' : 'bg-slate-100 text-slate-500'
            }`}
          >
            <Icon className="h-5 w-5" strokeWidth={1.75} aria-hidden="true" />
          </div>
        )}
      </div>
    </div>
  )
}
