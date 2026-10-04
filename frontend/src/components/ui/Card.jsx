/** Simple surface container — the single card style used across the app. */
export default function Card({ title, actions, children, className = '' }) {
  return (
    <section
      className={`rounded-xl border border-line bg-surface shadow-sm ${className}`}
    >
      {(title || actions) && (
        <header className="flex items-center justify-between gap-4 border-b border-line px-5 py-4">
          {title && (
            <h2 className="text-base font-semibold text-slate-900">{title}</h2>
          )}
          {actions && <div className="shrink-0">{actions}</div>}
        </header>
      )}
      <div className="p-5">{children}</div>
    </section>
  )
}
