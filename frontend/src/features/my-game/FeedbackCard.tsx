import { useCallback, useEffect } from 'react'
import { ApiError } from '../../api/errors'
import { giveFeedback } from '../../api/attendance'
import type { FeedbackDue, FeedbackFit } from '../../api/types'
import Button from '../../components/Button'
import ErrorBanner from '../../components/ErrorBanner'
import { copy } from '../../copy/en'
import { useMutation } from '../../hooks/useMutation'
import { FIT_OPTIONS } from './feedback'

const t = copy.myGame

type Props = {
  gameId: string
  due: FeedbackDue
  // Reads the page again: after an answer or a conflict the prompt goes away.
  onDone: () => void
  // The answer got 401 (guest access gone): the page shows its expired view.
  onExpired: () => void
}

// Private one-tap question after a finished match (blueprint section 4). Three real buttons, one per row on phones,
// a row from 768 px; disabled while saving. Nobody else sees the answer.
export default function FeedbackCard({
  gameId,
  due,
  onDone,
  onExpired,
}: Props) {
  const send = useCallback(
    (fit: FeedbackFit) => giveFeedback(gameId, due.matchId, fit),
    [gameId, due.matchId],
  )
  const answer = useMutation(send)

  const finished = answer.status === 'success' || answer.status === 'conflict'
  useEffect(() => {
    if (finished) onDone()
  }, [finished, onDone])

  const unauthorized =
    answer.status === 'error' &&
    answer.error instanceof ApiError &&
    answer.error.status === 401
  useEffect(() => {
    if (unauthorized) onExpired()
  }, [unauthorized, onExpired])

  const saving = answer.status === 'saving'

  return (
    <section
      aria-labelledby="feedback-title"
      className="flex flex-col gap-4 rounded-3xl border-2 border-ink/15 bg-surface p-5 md:p-6"
    >
      <div className="flex flex-col gap-1">
        <h2 id="feedback-title" className="text-lg font-extrabold">
          {t.feedbackTitle}
        </h2>
        <p className="text-base text-muted">
          {t.feedbackMatch(due.matchNo, due.courtNo)}
        </p>
      </div>
      {(() => {
        switch (answer.status) {
          case 'success':
            return (
              <p role="status" className="text-base font-bold">
                {t.feedbackThanks}
              </p>
            )
          case 'idle':
          case 'saving':
          case 'conflict':
          case 'error':
            return (
              <>
                {answer.status === 'error' && (
                  <ErrorBanner error={answer.error} onRetry={answer.reset} />
                )}
                <div className="flex flex-col gap-3 md:flex-row">
                  {FIT_OPTIONS.map((option) => (
                    <Button
                      key={option.value}
                      variant="secondary"
                      disabled={saving}
                      onClick={() => void answer.run(option.value)}
                      className="min-h-14 flex-1 text-[17px]"
                    >
                      {option.label}
                    </Button>
                  ))}
                </div>
                <p className="text-sm text-muted">{t.feedbackPrivate}</p>
              </>
            )
          default: {
            const unreachable: never = answer
            return unreachable
          }
        }
      })()}
    </section>
  )
}
