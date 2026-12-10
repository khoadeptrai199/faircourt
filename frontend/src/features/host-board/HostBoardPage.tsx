import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, Navigate, useParams } from 'react-router'
import {
  changeAttendance,
  getHostBoard,
  recordAssessment,
} from '../../api/host'
import { ApiError } from '../../api/errors'
import { cancelMatch, finishMatch, startMatch } from '../../api/matches'
import type {
  AttendanceState,
  AttendanceTarget,
  HostBoard,
  HostBoardPlayer,
  RecordAssessment,
} from '../../api/types'
import BackHomeLink from '../../components/BackHomeLink'
import Button from '../../components/Button'
import CourtCard from '../../components/CourtCard'
import EmptyState from '../../components/EmptyState'
import ErrorBanner from '../../components/ErrorBanner'
import Logo from '../../components/Logo'
import { copy } from '../../copy/en'
import { useAsync } from '../../hooks/useAsync'
import { useMutation, type MutationState } from '../../hooks/useMutation'
import { HOST_ATTENDANCE_STATUS } from '../../lib/status'
import AssessPanel from './AssessPanel'
import CourtActions, { type MatchAction } from './CourtActions'
import GameStrip from './GameStrip'
import PlayerList from './PlayerList'

const t = copy.hostBoard

// Order of the status lists (blueprint section 3). READY has its own place beside the courts on desktop.
const OTHER_STATES: AttendanceState[] = [
  'PENDING',
  'ASSIGNED',
  'PLAYING',
  'RESTING',
  'LEFT',
]

function statusOf(error: unknown): number | null {
  return error instanceof ApiError ? error.status : null
}

const MATCH_CALLS = {
  start: startMatch,
  finish: finishMatch,
  cancel: cancelMatch,
}

function changeMatch(request: { matchId: string; action: MatchAction }) {
  return MATCH_CALLS[request.action](request.matchId)
}

function isForbidden(error: unknown): boolean {
  return (
    error instanceof ApiError &&
    error.status === 403 &&
    error.code === 'FORBIDDEN'
  )
}

// /host/games/:gameId: the host's full view of one game (blueprint sections 6, 13, 16). Reads only; a Refresh
// button, no polling.
export default function HostBoardPage() {
  const { gameId = '' } = useParams()
  const load = useCallback(
    (signal: AbortSignal) => getHostBoard(gameId, signal),
    [gameId],
  )
  const board = useAsync(load)
  const change = useMutation(changeAttendance)
  const [changingId, setChangingId] = useState<string | null>(null)
  const { status: changeStatus } = change
  const matchChange = useMutation(changeMatch)
  const [actingMatchId, setActingMatchId] = useState<string | null>(null)
  const [actingAction, setActingAction] = useState<MatchAction | null>(null)
  const { status: matchStatus } = matchChange
  const { reload, refresh: refreshBoard } = board
  const assess = useMutation(recordAssessment)
  const [assessId, setAssessId] = useState<string | null>(null)
  const { status: assessStatus } = assess
  const { reset: resetAssess } = assess

  // One change at a time: every action button is disabled while one is saving. After a change (or a 409) the
  // board is read again with refresh(): no loading flash, so scroll position and focus stay where they were.
  useEffect(() => {
    if (changeStatus === 'success' || changeStatus === 'conflict') {
      refreshBoard()
    }
    // A failed change gets no refresh; drop the focus target so a later, unrelated update does not move focus.
    if (changeStatus === 'error') focusAfter.current = null
  }, [changeStatus, refreshBoard])
  useEffect(() => {
    if (matchStatus === 'success' || matchStatus === 'conflict') {
      refreshBoard()
    }
    if (matchStatus === 'error') focusAfter.current = null
  }, [matchStatus, refreshBoard])

  // Keyboard focus after a change: the button that was used goes back under focus; when the new board no longer has
  // it (the player moved to another list, the match ended), focus goes to the heading of the list it was in, or to
  // the page title for a match.
  const focusAfter = useRef<{
    button: Element | null
    listLabel: string | null
  } | null>(null)
  const boardData = board.status === 'success' ? board.data : null
  useEffect(() => {
    const wanted = focusAfter.current
    if (!wanted || !boardData) return
    focusAfter.current = null
    if (wanted.button instanceof HTMLElement && wanted.button.isConnected) {
      wanted.button.focus()
      return
    }
    const heading = wanted.listLabel
      ? [...document.querySelectorAll('section[aria-label]')]
          .find((s) => s.getAttribute('aria-label') === wanted.listLabel)
          ?.querySelector('h3')
      : document.getElementById('host-board-title')
    if (heading instanceof HTMLElement) {
      heading.tabIndex = -1
      heading.focus()
    }
  }, [boardData])

  useEffect(() => {
    // refresh() keeps the dialog and the typed form mounted; reload() would show the loading state.
    if (assessStatus === 'conflict' || assessStatus === 'error') refreshBoard()
  }, [assessStatus, refreshBoard])

  const onAssess = (player: HostBoardPlayer) => {
    resetAssess()
    setAssessId(player.attendanceId)
  }
  // Only an explicit Cancel / Escape resets the mutation; the dialog closing by itself never does.
  const onAssessCancel = () => {
    setAssessId(null)
    resetAssess()
  }
  const onAssessSave = async (body: RecordAssessment) => {
    const saved = await assess.run({ gameId, body })
    if (saved) {
      setAssessId(null)
      resetAssess()
      // refresh() keeps the board mounted, so closing the dialog returns focus to the row's "Set level" button.
      refreshBoard()
    }
  }
  const onAssessRetry = () => {
    resetAssess()
    refreshBoard()
  }
  const assessFailure =
    assess.status === 'error' ? statusOf(assess.error) : null
  const assessForbidden = assess.status === 'error' && isForbidden(assess.error)

  const onMatchAction = (matchId: string, action: MatchAction) => {
    focusAfter.current = { button: document.activeElement, listLabel: null }
    setActingMatchId(matchId)
    setActingAction(action)
    void matchChange.run({ matchId, action })
  }
  const matchFailure =
    matchChange.status === 'error' ? statusOf(matchChange.error) : null
  const matchForbidden =
    matchChange.status === 'error' && isForbidden(matchChange.error)

  const onChange = (attendanceId: string, state: AttendanceTarget) => {
    const from = boardData?.players.find(
      (p) => p.attendanceId === attendanceId,
    )?.state
    focusAfter.current = {
      button: document.activeElement,
      listLabel: from ? HOST_ATTENDANCE_STATUS[from].label : null,
    }
    setChangingId(attendanceId)
    void change.run({ gameId, attendanceId, state })
  }
  const changeFailure =
    change.status === 'error' ? statusOf(change.error) : null
  // Only a real FORBIDDEN answer is the "not your game" view; a 403 for a bad CSRF token is an ordinary error.
  const changeForbidden =
    change.status === 'error' &&
    change.error instanceof ApiError &&
    change.error.status === 403 &&
    change.error.code === 'FORBIDDEN'
  const { reset } = change
  const { reset: resetMatch } = matchChange
  // Refresh / Try again: clear the failed write so its banner goes away, then read the board again.
  const refresh = () => {
    reset()
    resetMatch()
    resetAssess()
    reload()
  }

  return (
    <div className="min-h-dvh bg-background text-ink">
      <header className="mx-auto flex max-w-[1200px] items-center px-5 pt-4 pb-2 md:px-6 md:pt-6 md:pb-3">
        <Logo />
      </header>
      <main className="mx-auto flex max-w-[1200px] flex-col gap-4 px-4 pt-2 pb-6 md:px-6 md:pt-3">
        {(() => {
          if (
            changeFailure === 401 ||
            matchFailure === 401 ||
            assessFailure === 401
          ) {
            return (
              <Navigate
                to={`/login?next=${encodeURIComponent(`/host/games/${gameId}`)}`}
                replace
              />
            )
          }
          if (changeForbidden || matchForbidden || assessForbidden)
            return <Forbidden />
          switch (board.status) {
            case 'loading':
              return (
                <p role="status" className="text-base">
                  {copy.common.loading}
                </p>
              )
            case 'empty':
              return <NotFound />
            case 'success':
              return (
                <>
                  {board.refreshError !== null && (
                    <ErrorBanner
                      error={board.refreshError}
                      onRetry={refreshBoard}
                    />
                  )}
                  <Board
                    board={board.data}
                    onRefresh={refresh}
                    onListingChanged={refreshBoard}
                    change={change}
                    matchChange={matchChange}
                    assess={assess}
                    assessId={assessId}
                    busy={
                      changeStatus === 'saving' ||
                      matchStatus === 'saving' ||
                      assessStatus === 'saving'
                    }
                    savingId={changeStatus === 'saving' ? changingId : null}
                    matchSavingId={
                      matchStatus === 'saving' ? actingMatchId : null
                    }
                    matchSavingAction={
                      matchStatus === 'saving' ? actingAction : null
                    }
                    onChange={onChange}
                    onMatchAction={onMatchAction}
                    onAssess={onAssess}
                    onAssessSave={onAssessSave}
                    onAssessCancel={onAssessCancel}
                    onAssessRetry={onAssessRetry}
                  />
                </>
              )
            case 'error':
              switch (statusOf(board.error)) {
                case 401:
                  return (
                    <Navigate
                      to={`/login?next=${encodeURIComponent(`/host/games/${gameId}`)}`}
                      replace
                    />
                  )
                case 403:
                  return <Forbidden />
                case 404:
                  return <NotFound />
                default:
                  return (
                    <ErrorBanner error={board.error} onRetry={board.reload} />
                  )
              }
            default: {
              const unreachable: never = board
              return unreachable
            }
          }
        })()}
      </main>
    </div>
  )
}

function NotFound() {
  return (
    <EmptyState
      title={copy.common.pageNotFoundTitle}
      action={<BackHomeLink />}
    />
  )
}

// 403: the 403 answer carries no public code, so the page cannot link to this game's public page; it offers home.
function Forbidden() {
  return (
    <EmptyState
      title={t.forbidden}
      action={
        <Link
          to="/"
          className="inline-flex min-h-11 items-center font-extrabold text-action underline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
        >
          {copy.common.backHome}
        </Link>
      }
    />
  )
}

function Board({
  board,
  onRefresh,
  onListingChanged,
  change,
  matchChange,
  assess,
  assessId,
  busy,
  savingId,
  matchSavingId,
  matchSavingAction,
  onChange,
  onMatchAction,
  onAssess,
  onAssessSave,
  onAssessCancel,
  onAssessRetry,
}: {
  board: HostBoard
  onRefresh: () => void
  onListingChanged: () => void
  change: MutationState<unknown>
  matchChange: MutationState<unknown>
  assess: MutationState<unknown>
  assessId: string | null
  busy: boolean
  savingId: string | null
  matchSavingId: string | null
  matchSavingAction: MatchAction | null
  onChange: (attendanceId: string, state: AttendanceTarget) => void
  onMatchAction: (matchId: string, action: MatchAction) => void
  onAssess: (player: HostBoardPlayer) => void
  onAssessSave: (body: RecordAssessment) => void
  onAssessCancel: () => void
  onAssessRetry: () => void
}) {
  const { game, players, courts, asOf } = board
  const names = new Map(players.map((p) => [p.attendanceId, p.displayName]))
  const nameOf = (id: string) => names.get(id) ?? ''
  const assessPlayer = players.find((p) => p.attendanceId === assessId) ?? null
  const assessView = (() => {
    switch (assess.status) {
      case 'conflict':
        return { conflict: true, failed: false, error: null }
      case 'error':
        return { conflict: false, failed: true, error: assess.error }
      case 'idle':
      case 'saving':
      case 'success':
        return { conflict: false, failed: false, error: null }
      default: {
        const unreachable: never = assess
        return unreachable
      }
    }
  })()
  const ready = players.filter((p) => p.state === 'READY')
  const needed = game.matchFormat === 'DOUBLES' ? 4 : 2
  const readyNote =
    ready.length === 0
      ? t.noReady
      : ready.length < needed
        ? game.matchFormat === 'DOUBLES'
          ? t.fewerThanFour
          : t.fewerThanTwo
        : undefined

  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1
          id="host-board-title"
          tabIndex={-1}
          className="text-xl font-extrabold"
        >
          {t.title}
        </h1>
        <Button variant="secondary" onClick={onRefresh}>
          {t.refresh}
        </Button>
      </div>
      <GameStrip game={game} onListingChanged={onListingChanged} />
      {(() => {
        switch (change.status) {
          case 'conflict':
            return (
              <p role="status" className="text-base font-bold text-ink">
                {t.changeConflict}
              </p>
            )
          case 'error':
            return <ErrorBanner error={change.error} onRetry={onRefresh} />
          case 'idle':
          case 'saving':
          case 'success':
            return null
          default: {
            const unreachable: never = change
            return unreachable
          }
        }
      })()}
      {(() => {
        switch (matchChange.status) {
          case 'conflict':
            return (
              <p role="status" className="text-base font-bold text-ink">
                {t.matchConflict}
              </p>
            )
          case 'error':
            return <ErrorBanner error={matchChange.error} onRetry={onRefresh} />
          case 'idle':
          case 'saving':
          case 'success':
            return null
          default: {
            const unreachable: never = matchChange
            return unreachable
          }
        }
      })()}
      <AssessPanel
        player={assessPlayer}
        saving={assess.status === 'saving'}
        conflict={assessView.conflict}
        failed={assessView.failed}
        error={assessView.error}
        onRetry={onAssessRetry}
        onSave={onAssessSave}
        onCancel={onAssessCancel}
      />
      {game.state === 'CLOSED' && (
        <p
          id="host-board-closed-note"
          role="status"
          className="text-base font-bold text-muted"
        >
          {t.closedNote}
        </p>
      )}

      <div className="flex flex-col gap-4 md:grid md:grid-cols-[minmax(0,1fr)_340px] md:items-start md:gap-6">
        <div className="-mx-4 flex snap-x snap-mandatory gap-3 overflow-x-auto px-4 pb-2 md:mx-0 md:grid md:grid-cols-1 md:overflow-visible md:px-0 lg:grid-cols-2 xl:grid-cols-3">
          {courts.map((court) => {
            const m = court.match
            return (
              <CourtCard
                key={court.courtNo}
                courtNo={court.courtNo}
                match={
                  m && {
                    matchNo: m.matchNo,
                    state: m.state,
                    teams: {
                      A: m.teams.A.map(nameOf),
                      B: m.teams.B.map(nameOf),
                    },
                  }
                }
                actions={
                  m && game.state !== 'CLOSED' ? (
                    <CourtActions
                      matchNo={m.matchNo}
                      state={m.state}
                      saving={busy}
                      savingAction={
                        matchSavingId === m.matchId ? matchSavingAction : null
                      }
                      onAction={(action) => onMatchAction(m.matchId, action)}
                    />
                  ) : undefined
                }
              />
            )
          })}
        </div>
        <PlayerList
          state="READY"
          players={ready}
          asOf={asOf}
          minSets={game.minSets}
          note={readyNote}
          gameClosed={game.state === 'CLOSED'}
          busy={busy}
          savingId={savingId}
          onChange={onChange}
          onAssess={onAssess}
        />
      </div>

      <div className="grid gap-4 md:grid-cols-2">
        {OTHER_STATES.map((state) => (
          <PlayerList
            key={state}
            state={state}
            players={players.filter((p) => p.state === state)}
            asOf={asOf}
            minSets={game.minSets}
            gameClosed={game.state === 'CLOSED'}
            busy={busy}
            savingId={savingId}
            onChange={onChange}
            onAssess={onAssess}
          />
        ))}
      </div>

      <div className="sticky bottom-0 -mx-4 flex flex-col items-center gap-1 bg-background/95 px-4 py-3 md:mx-0 md:px-0">
        {game.state === 'CLOSED' ? (
          <>
            <Button
              disabled
              aria-describedby="host-board-closed-note"
              className="min-h-14 w-full text-[17px] md:max-w-sm"
            >
              {t.suggest}
            </Button>
          </>
        ) : (
          <Link
            to={`/host/games/${game.id}/review`}
            className="inline-flex min-h-14 w-full items-center justify-center rounded-2xl bg-action px-4 text-[17px] font-extrabold text-white hover:bg-action-dark focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action md:max-w-sm"
          >
            {t.suggest}
          </Link>
        )}
      </div>
    </>
  )
}
