// API data types. Names mirror the backend records without the "Response" suffix (conventions).

export type GameState = 'OPEN' | 'CLOSED'
// Who can find a game in Find a game (Game visibility design section 3). Values equal the backend enum.
export type GameVisibility = 'LINK_ONLY' | 'SIGNED_IN' | 'EVERYONE'

export type MatchFormat = 'SINGLES' | 'DOUBLES'

export type PriceRange = {
  minVnd: number
  maxVnd: number
}

export type PricePerPerson = {
  male: PriceRange | null
  female: PriceRange | null
}

// GET /api/v1/public/games/{publicCode}: public summary, no names or private data.
export type PublicGame = {
  gameId: string
  title: string
  venue: string
  startsAt: string
  endsAt: string
  courtCount: number
  state: GameState
  matchFormat: MatchFormat
  minSets: number
  pricePerPerson: PricePerPerson | null
}

// POST /api/v1/auth/login and GET /api/v1/me: the signed-in person's own identity.
export type Account = {
  userId: string
  email: string
}

export type ApiErrorBody = {
  code: string
  message: string
  requestId: string
}

// POST /api/v1/public/games/{publicCode}/guests: guest check-in (Guest check-in, design section 3).
// Each answer is 0-3 (Still learning ... Consistently); "answers: null" means "not sure about my level".
export type SkillAnswers = {
  serve: number
  rally: number
  movement: number
  positioning: number
}

export type GuestCheckInRequest = {
  displayName: string
  answers: SkillAnswers | null
}

export type AttendanceState =
  'PENDING' | 'READY' | 'ASSIGNED' | 'PLAYING' | 'RESTING' | 'LEFT'

export type GuestCheckIn = {
  attendanceState: AttendanceState
  message: string | null
}

// The caller's own unreleased match: only these three fields, never opponents or other players (blueprint section 11).
export type MyMatchState = 'PLANNED' | 'ACTIVE'

export type MyAssignment = {
  matchNo: number
  courtNo: number
  matchState: MyMatchState
}

// Match-fit feedback (blueprint section 4): one answer per player and finished match.
export type FeedbackFit = 'TOO_EASY' | 'ABOUT_RIGHT' | 'TOO_HARD'

export type FeedbackDue = {
  matchId: string
  matchNo: number
  courtNo: number
}

export type Feedback = {
  fit: FeedbackFit
}

// GET /api/v1/games/{gameId}/me: the caller's own entry only. `assignment` is null while no match is waiting.
// `feedbackDue` is the caller's own last finished match that still waits for an answer; null = none.
// POST /api/v1/games/{gameId}/join answers with `attendanceState` only.
export type MyAttendance = {
  attendanceState: AttendanceState
  assignment: MyAssignment | null
  feedbackDue: FeedbackDue | null
}

export type MemberJoin = {
  attendanceState: AttendanceState
}

// GET /api/v1/host/games/{gameId}/board: host only, never reused for another audience (blueprint section 13).
export type BandStatus = 'SELF_REPORTED' | 'OBSERVED' | 'CONFIRMED'

export type PlayerKind = 'MEMBER' | 'GUEST'

export type HostBoardGame = {
  id: string
  publicCode: string
  title: string
  venue: string
  startsAt: string
  endsAt: string
  courtCount: number
  state: GameState
  matchFormat: MatchFormat
  minSets: number
  // Game visibility: who can find this game in Find a game / the venue is from the list (the control needs it).
  visibility: GameVisibility
  venueFromList: boolean
}

export type HostBoardPlayer = {
  attendanceId: string
  displayName: string
  kind: PlayerKind | null
  state: AttendanceState
  band: number | null
  bandStatus: BandStatus | null
  checkedInAt: string
  availableSince: string
  matchesPlayed: number
}

export type CourtMatchState = 'PLANNED' | 'ACTIVE'

export type HostBoardMatch = {
  matchId: string
  matchNo: number
  state: CourtMatchState
  teams: { A: string[]; B: string[] }
}

export type HostBoardCourt = {
  courtNo: number
  match: HostBoardMatch | null
}

export type HostBoard = {
  asOf: string
  game: HostBoardGame
  players: HostBoardPlayer[]
  courts: HostBoardCourt[]
}

// The host can only approve (READY) or release (LEFT) a player.
export type AttendanceTarget = 'READY' | 'LEFT'

// PATCH /api/v1/host/games/{gameId}/attendance/{attendanceId}: the changed entry.
export type HostAttendanceChange = {
  attendanceId: string
  state: AttendanceState
  availableSince: string
}

// POST /api/v1/host/games/{gameId}/assessments: the host's private level for one player (blueprint section 4).
export type RecordAssessment = {
  attendanceId: string
  band: number
  bandStatus: 'OBSERVED' | 'CONFIRMED'
  note?: string
}

export type HostAssessment = {
  attendanceId: string
  band: number
  bandStatus: BandStatus
}

// PATCH /api/v1/host/matches/{matchId}/start | finish | cancel: the match after the change.
export type HostMatchState = {
  matchId: string
  matchNo: number
  courtNo: number
  state: 'PLANNED' | 'ACTIVE' | 'FINISHED' | 'CANCELLED'
}

// GET /api/v1/host/games: the games the caller hosts, newest first.
export type HostedGame = {
  id: string
  publicCode: string
  title: string
  venue: string
  startsAt: string
  endsAt: string
  courtCount: number
  state: GameState
}

// POST /api/v1/games body. One price bound alone is allowed (the server uses it as both).
export type CreateGamePriceLine = { minVnd?: number; maxVnd?: number }

export type CreateGameInput = {
  title: string
  // Free-text venue; omitted when `venueId` names a venue from the list.
  venue?: string
  venueId?: string
  visibility?: GameVisibility
  startsAt: string
  endsAt: string
  courtCount: number
  matchFormat: MatchFormat
  minSets: number
  pricePerPerson: {
    male?: CreateGamePriceLine
    female?: CreateGamePriceLine
  } | null
}

// POST /api/v1/games answer (201).
export type CreatedGame = {
  gameId: string
  publicCode: string
}

// POST /api/v1/host/games/{gameId}/suggestions: host only, attendance ids only (names and levels come from the board).
export type ReasonCode = 'SIMILAR_LEVEL' | 'BALANCED_TEAMS' | 'LONG_WAIT'

export type SuggestionWarning = 'WIDE_SKILL_GAP' | 'UNKNOWN_LEVEL'

export type NoSuggestionReason = 'WAITING_FOR_PLAYERS' | 'NO_FREE_COURT'

export type MatchProposal = {
  courtNo: number
  teams: { A: string[]; B: string[] }
  reasonCodes: ReasonCode[]
  warnings: SuggestionWarning[]
}

export type MatchSuggestions = {
  suggestions: MatchProposal[]
  noSuggestionReason: NoSuggestionReason | null
}

// POST /api/v1/host/games/{gameId}/matches: confirm one court as a PLANNED match (Match confirm design section 3).
export type ConfirmMatchRequest = {
  courtNo: number
  teams: { A: string[]; B: string[] }
}

export type ConfirmedMatch = {
  matchId: string
  matchNo: number
  courtNo: number
  state: CourtMatchState
}

// A venue from the public list (GET /api/v1/public/venues). Coordinates are public facts about the place.
export type Venue = {
  venueId: string
  name: string
  area: string
  address: string
  latitude: number
  longitude: number
}

export type VenueList = {
  venues: Venue[]
  areas: string[]
}

// GET /api/v1/public/games: the listed, open, not finished games (Game list with filters, design section 3.1).
export type ListedGame = {
  publicCode: string
  title: string
  venue: Omit<Venue, 'venueId'>
  startsAt: string
  endsAt: string
  courtCount: number
  matchFormat: MatchFormat
  minSets: number
  pricePerPerson: PricePerPerson | null
}

export type PublicGameList = {
  games: ListedGame[]
  more: boolean
}

// PATCH /api/v1/host/games/{gameId}/listing answer.
export type HostListing = {
  visibility: GameVisibility
}
