import Button from '../../../components/ui/Button'

/**
 * Shared wizard footer: back, an explicitly optional "skip", and the primary
 * action.
 *
 * <p>The skip is a plain link-styled button rather than a second submit. Every
 * step is skippable by design — a candidate who cannot fill in their education
 * yet should still reach the dashboard — and hiding skip behind a tooltip or
 * making it look like a destructive action would push people into entering
 * false data just to get past the screen.</p>
 */
export default function StepFooter({
  onBack,
  onSkip,
  onNext,
  loading = false,
  nextLabel = 'Save & continue',
  backHidden = false,
}) {
  return (
    <div className="mt-8 flex flex-col gap-3 border-t border-line pt-5 sm:flex-row sm:items-center">
      {!backHidden && (
        <Button variant="secondary" onClick={onBack} disabled={loading} className="sm:order-1">
          Back
        </Button>
      )}

      <div className="flex flex-1 items-center justify-end gap-3 sm:order-2">
        <button
          type="button"
          onClick={onSkip}
          disabled={loading}
          className="text-sm font-medium text-slate-500 transition-colors
            hover:text-slate-700 disabled:opacity-60"
        >
          Skip this step
        </button>
        <Button onClick={onNext} loading={loading}>
          {nextLabel}
        </Button>
      </div>
    </div>
  )
}
