import { describe, expect, it } from 'vitest'
import {
  BAND_OPTIONS,
  NOTE_MAX,
  buildAssessment,
  canAssessState,
  canSave,
  noteLength,
} from './assess'

describe('canSave', () => {
  it('needsBothALevelAndAStatus', () => {
    expect(canSave(null, null, '')).toBe(false)
    expect(canSave(3, null, '')).toBe(false)
    expect(canSave(null, 'OBSERVED', '')).toBe(false)
    expect(canSave(3, 'OBSERVED', '')).toBe(true)
  })

  it('blocksANoteLongerThan300CharactersAfterTrim', () => {
    expect(canSave(2, 'CONFIRMED', 'x'.repeat(NOTE_MAX))).toBe(true)
    expect(canSave(2, 'CONFIRMED', 'x'.repeat(NOTE_MAX + 1))).toBe(false)
    expect(canSave(2, 'CONFIRMED', `  ${'x'.repeat(NOTE_MAX)}  `)).toBe(true)
  })
})

describe('BAND_OPTIONS', () => {
  it('listsFourLevelsInOrderWithTheApprovedLabels', () => {
    expect(BAND_OPTIONS).toEqual([
      { value: 1, label: 'Level 1 · Starter' },
      { value: 2, label: 'Level 2 · Developing' },
      { value: 3, label: 'Level 3 · Steady' },
      { value: 4, label: 'Level 4 · Strong' },
    ])
  })
})

describe('noteLength', () => {
  it('countsCharactersAfterTrim', () => {
    expect(noteLength('  abc \n')).toBe(3)
    expect(noteLength('   ')).toBe(0)
  })
})

describe('buildAssessment', () => {
  it('trimsTheNoteAndLeavesItOutWhenEmpty', () => {
    expect(buildAssessment('a1', 3, 'OBSERVED', '  good serve ')).toEqual({
      attendanceId: 'a1',
      band: 3,
      bandStatus: 'OBSERVED',
      note: 'good serve',
    })
    expect(buildAssessment('a1', 3, 'CONFIRMED', '  ')).toEqual({
      attendanceId: 'a1',
      band: 3,
      bandStatus: 'CONFIRMED',
    })
  })
})

describe('canAssessState', () => {
  it('isOfferedForEveryStateExceptLeft', () => {
    expect(canAssessState('LEFT')).toBe(false)
    for (const s of [
      'PENDING',
      'READY',
      'RESTING',
      'ASSIGNED',
      'PLAYING',
    ] as const) {
      expect(canAssessState(s)).toBe(true)
    }
  })
})
