import { describe, expect, it } from 'vitest'
import type { MyAttendance } from '../../api/types'
import { FIT_OPTIONS, showFeedback } from './feedback'

const due = { matchId: 'm1', matchNo: 4, courtNo: 2 }

describe('showFeedback', () => {
  it('showsTheCardWhenAFinishedMatchIsDueAndNoMatchIsWaiting', () => {
    const me: MyAttendance = {
      attendanceState: 'READY',
      assignment: null,
      feedbackDue: due,
    }

    expect(showFeedback(me)).toBe(true)
  })

  it('hidesTheCardWhenNothingIsDue', () => {
    expect(
      showFeedback({
        attendanceState: 'READY',
        assignment: null,
        feedbackDue: null,
      }),
    ).toBe(false)
  })

  it('hidesTheCardWhileTheCallerIsInAMatch', () => {
    const me: MyAttendance = {
      attendanceState: 'ASSIGNED',
      assignment: { matchNo: 5, courtNo: 1, matchState: 'PLANNED' },
      feedbackDue: due,
    }

    expect(showFeedback(me)).toBe(false)
  })
})

describe('FIT_OPTIONS', () => {
  it('listsTooEasyAboutRightTooHardInThatOrderWithTheApiValues', () => {
    expect(FIT_OPTIONS).toEqual([
      { value: 'TOO_EASY', label: 'Too easy' },
      { value: 'ABOUT_RIGHT', label: 'About right' },
      { value: 'TOO_HARD', label: 'Too hard' },
    ])
  })
})
