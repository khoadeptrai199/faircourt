import { copy } from '../../copy/en'
import type { AttendanceState, RecordAssessment } from '../../api/types'

export const NOTE_MAX = 300

export type AssessStatus = RecordAssessment['bandStatus']

// The four levels in order, with the approved labels (blueprint section 4 band names).
export const BAND_OPTIONS: { value: number; label: string }[] = [
  { value: 1, label: copy.hostBoard.band1 },
  { value: 2, label: copy.hostBoard.band2 },
  { value: 3, label: copy.hostBoard.band3 },
  { value: 4, label: copy.hostBoard.band4 },
]

export const STATUS_OPTIONS: { value: AssessStatus; label: string }[] = [
  { value: 'OBSERVED', label: copy.hostBoard.statusObserved },
  { value: 'CONFIRMED', label: copy.hostBoard.statusConfirmed },
]

// Same states as the server (design D-3): everyone except LEFT.
export function canAssessState(state: AttendanceState): boolean {
  return state !== 'LEFT'
}

// The counter and the limit count characters after trim, as the server does.
export function noteLength(note: string): number {
  return note.trim().length
}

export function canSave(
  band: number | null,
  status: AssessStatus | null,
  note: string,
): boolean {
  return band !== null && status !== null && noteLength(note) <= NOTE_MAX
}

// Optional note: trimmed, left out when empty.
export function buildAssessment(
  attendanceId: string,
  band: number,
  bandStatus: AssessStatus,
  note: string,
): RecordAssessment {
  const trimmed = note.trim()
  return {
    attendanceId,
    band,
    bandStatus,
    ...(trimmed ? { note: trimmed } : {}),
  }
}
