import { Component } from 'react'
import { AlertTriangle, RotateCcw } from 'lucide-react'
import Button from './ui/Button'

/**
 * Top-level error boundary.
 *
 * React render errors do not bubble to `window.onerror`, so without this a
 * single bad render would leave a permanently blank screen. This catches the
 * failure, explains it in plain language and offers a way back.
 *
 * Placed OUTSIDE the router (see main.jsx) so a crash inside a route still
 * renders something useful instead of nothing at all.
 */
export default class ErrorBoundary extends Component {
  constructor(props) {
    super(props)
    this.state = { error: null }
  }

  static getDerivedStateFromError(error) {
    return { error }
  }

  componentDidCatch(error, info) {
    // Console is the only sink available in a browser bundle.
    console.error('Unhandled UI error:', error, info?.componentStack)
  }

  handleReset = () => {
    this.setState({ error: null })
  }

  handleReload = () => {
    window.location.assign('/')
  }

  render() {
    const { error } = this.state
    if (!error) return this.props.children

    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4">
        <div className="w-full max-w-md rounded-xl border border-line
          bg-surface p-8 text-center shadow-sm">
          <div className="mx-auto flex h-12 w-12 items-center justify-center
            rounded-full bg-amber-100 text-amber-700">
            <AlertTriangle className="h-6 w-6" aria-hidden="true" />
          </div>

          <h1 className="mt-4 text-lg font-semibold text-slate-900">
            Something went wrong
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-slate-500">
            An unexpected error occurred while rendering this page. Your data is
            safe — try again, or go back to the home page.
          </p>

          <div className="mt-6 flex flex-col justify-center gap-2 sm:flex-row">
            <Button onClick={this.handleReset}>
              <RotateCcw className="h-4 w-4" aria-hidden="true" /> Try again
            </Button>
            <Button variant="secondary" onClick={this.handleReload}>
              Go to home
            </Button>
          </div>

          {import.meta.env.DEV && (
            <pre className="mt-6 overflow-auto rounded-lg bg-slate-900
              px-3 py-2.5 text-left text-[11px] leading-relaxed text-slate-200"
              dir="ltr">
              {String(error?.message || error)}
            </pre>
          )}
        </div>
      </div>
    )
  }
}
