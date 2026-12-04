import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Check, Loader2 } from 'lucide-react'
import PageHeader from '../../components/ui/PageHeader'
import ErrorMessage from '../../components/ui/ErrorMessage'
import { useToast } from '../../components/ui/Toast'
import {
  getOnboardingStatus,
  completeOnboarding,
  skipOnboarding,
  resetOnboardingStatus,
} from '../../api/onboardingApi'
import AboutStep from './steps/AboutStep'
import EducationStep from './steps/EducationStep'
import ExperienceStep from './steps/ExperienceStep'
import ResumeStep from './steps/ResumeStep'

const STEPS = [
  { key: 'about', label: 'About you', component: AboutStep },
  { key: 'education', label: 'Education', component: EducationStep },
  { key: 'experience', label: 'Experience', component: ExperienceStep },
  { key: 'resume', label: 'Resume', component: ResumeStep },
]

/**
 * Candidate onboarding wizard.
 *
 * <h2>Every step is skippable, and that is deliberate</h2>
 *
 * <p>Two exits: "Skip this step" leaves one section blank, "Skip setup" leaves
 * all of them. Neither is hidden or styled as a warning. A candidate who
 * cannot remember their CGPA, or who wants to look for a job right now, will
 * either enter something invented or abandon the wizard — and invented data
 * is worse for them than missing data, because the matching engine trusts it.
 *
 * <p>Skipping is not a dead end: the dashboard shows a profile-strength
 * prompt, and applying is blocked until the two fields that actually matter
 * exist, so an incomplete candidate is nudged back at the moment it counts
 * rather than being trapped in a wizard.</p>
 */
export default function CandidateOnboarding() {
  const navigate = useNavigate()
  const toast = useToast()

  const [status, setStatus] = useState(null)
  const [loadError, setLoadError] = useState(null)
  const [stepIndex, setStepIndex] = useState(0)
  const [finishing, setFinishing] = useState(false)

  const leave = useCallback(
    (message) => {
      resetOnboardingStatus()
      if (message) toast.success(message)
      navigate('/candidate/dashboard', { replace: true })
    },
    [navigate, toast],
  )

  useEffect(() => {
    let cancelled = false
    getOnboardingStatus({ force: true })
      .then((data) => {
        if (cancelled) return
        // Already settled — sending them through the wizard again would be
        // the wrong default after a refresh or a second visit.
        if (!data.isPending) {
          navigate('/candidate/dashboard', { replace: true })
          return
        }
        setStatus(data)
      })
      .catch((err) => {
        if (!cancelled) setLoadError(err)
      })
    return () => {
      cancelled = true
    }
  }, [navigate])

  async function handleFinish() {
    setFinishing(true)
    try {
      const updated = await completeOnboarding()
      setStatus(updated)
      leave('Setup complete')
    } catch (err) {
      setLoadError(err)
      setFinishing(false)
    }
  }

  async function handleSkipAll() {
    setFinishing(true)
    try {
      await skipOnboarding()
      leave()
    } catch (err) {
      setLoadError(err)
      setFinishing(false)
    }
  }

  /* ------------------------------- States ------------------------------- */

  if (loadError) {
    return (
      <div className="container-page py-10">
        <PageHeader title="Set up your profile" />
        <ErrorMessage error={loadError} />
      </div>
    )
  }

  if (!status) {
    return (
      <div className="flex min-h-[50vh] items-center justify-center">
        <Loader2 className="h-6 w-6 animate-spin text-slate-400" aria-hidden="true" />
        <span className="sr-only">Loading your setup</span>
      </div>
    )
  }

  const Current = STEPS[stepIndex].component
  const stepProps = {
    onBack: () => setStepIndex((i) => Math.max(0, i - 1)),
    onSkip: () => setStepIndex((i) => Math.min(STEPS.length - 1, i + 1)),
    onNext: async () => {
      if (stepIndex === STEPS.length - 1) await handleFinish()
      else setStepIndex((i) => i + 1)
    },
    initialEntries:
      STEPS[stepIndex].key === 'education'
        ? status.educationEntries || []
        : STEPS[stepIndex].key === 'experience'
          ? status.experienceEntries || []
          : undefined,
  }

  return (
    <div className="container-page py-8">
      <div className="mx-auto max-w-2xl">
        <PageHeader
          title="Set up your profile"
          subtitle="Four short steps. Anything you would rather do later can be skipped."
        />

        {/* Global skip — always visible, never styled as a warning. */}
        <div className="mt-2 flex justify-end">
          <button
            type="button"
            onClick={handleSkipAll}
            disabled={finishing}
            className="text-sm font-medium text-slate-500 transition-colors
              hover:text-slate-700 disabled:opacity-60"
          >
            Skip setup for now
          </button>
        </div>

        {/* Progress */}
        <ol className="mt-4 flex items-center gap-2" aria-label="Setup progress">
          {STEPS.map((step, index) => {
            const done = index < stepIndex
            const active = index === stepIndex
            return (
              <li key={step.key} className="flex flex-1 flex-col gap-1.5">
                <span
                  className={`h-1.5 rounded-full transition-colors ${
                    done || active ? 'bg-brand-600' : 'bg-slate-200'
                  }`}
                  aria-hidden="true"
                />
                <span
                  className={`flex items-center gap-1 text-xs ${
                    active
                      ? 'font-semibold text-slate-900'
                      : done
                        ? 'text-slate-500'
                        : 'text-slate-400'
                  }`}
                >
                  {done && <Check className="h-3 w-3 text-brand-600" aria-hidden="true" />}
                  {step.label}
                </span>
              </li>
            )
          })}
        </ol>

        <div className="mt-6 rounded-xl border border-line bg-surface p-6 shadow-card sm:p-8">
          <h2 className="text-lg font-semibold text-slate-900">
            {STEPS[stepIndex].label}
          </h2>
          <div className="mt-4">
            <Current {...stepProps} />
          </div>
        </div>

        <p className="mt-4 text-center text-xs text-slate-400">
          Step {stepIndex + 1} of {STEPS.length} · you can finish this later from
          your profile
        </p>
      </div>
    </div>
  )
}
