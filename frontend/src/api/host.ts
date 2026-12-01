import { apiGet, apiPatch, apiPost } from './client'
import type {
  AttendanceTarget,
  HostAssessment,
  HostAttendanceChange,
  HostBoard,
  HostedGame,
  HostListing,
  RecordAssessment,
} from './types'

// Host write (blueprint sections 4, 13): record a private level for one player of this game.
export function recordAssessment(request: {
  gameId: string
  body: RecordAssessment
}): Promise<HostAssessment> {
  return apiPost<HostAssessment>(
    `/host/games/${encodeURIComponent(request.gameId)}/assessments`,
    request.body,
  )
}

// Host-only reads (blueprint section 13). `gameId` names the game, never the caller; the server checks the owner.
export function getHostBoard(
  gameId: string,
  signal?: AbortSignal,
): Promise<HostBoard> {
  return apiGet<HostBoard>(
    `/host/games/${encodeURIComponent(gameId)}/board`,
    signal,
  )
}

export async function getHostedGames(
  signal?: AbortSignal,
): Promise<HostedGame[]> {
  const answer = await apiGet<{ games: HostedGame[] }>('/host/games', signal)
  return answer.games
}

// Host write (blueprint section 13): approve a pending guest (READY) or mark a player as left (LEFT).
export function changeAttendance(change: {
  gameId: string
  attendanceId: string
  state: AttendanceTarget
}): Promise<HostAttendanceChange> {
  return apiPatch<HostAttendanceChange>(
    `/host/games/${encodeURIComponent(change.gameId)}/attendance/${encodeURIComponent(change.attendanceId)}`,
    { state: change.state },
  )
}

// Host write (Game list with filters): show this game in Discovery or take it out again (open games with a venue
// from the list only).
export function setListing(request: {
  gameId: string
  listed: boolean
}): Promise<HostListing> {
  return apiPatch<HostListing>(
    `/host/games/${encodeURIComponent(request.gameId)}/listing`,
    { listed: request.listed },
  )
}
