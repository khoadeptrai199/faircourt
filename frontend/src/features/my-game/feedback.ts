import type { FeedbackDue, FeedbackFit, MyAttendance } from '../../api/types'
import { copy } from '../../copy/en'

const t = copy.myGame

// The three one-tap answers in the order of blueprint section 4: Too easy, About right, Too hard.
export const FIT_OPTIONS: ReadonlyArray<{ value: FeedbackFit; label: string }> =
  [
    { value: 'TOO_EASY', label: t.fitTooEasy },
    { value: 'ABOUT_RIGHT', label: t.fitAboutRight },
    { value: 'TOO_HARD', label: t.fitTooHard },
  ]

// The feedback card is shown only when a finished match is due and the caller is not in a new match (design 7).
export function showFeedback(
  me: MyAttendance,
): me is MyAttendance & { feedbackDue: FeedbackDue } {
  return me.feedbackDue != null && me.assignment === null
}
