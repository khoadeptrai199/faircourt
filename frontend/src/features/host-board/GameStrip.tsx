import { useCallback, useEffect } from 'react'
import { Link } from 'react-router'
import { setListing } from '../../api/host'
import type { HostBoardGame } from '../../api/types'
import Button from '../../components/Button'
import StatusBadge from '../../components/StatusBadge'
import { copy } from '../../copy/en'
import { useMutation } from '../../hooks/useMutation'
import { GAME_STATUS, MATCH_FORMAT } from '../../lib/status'
import { formatGameTime } from '../../lib/time'

const t = copy.hostBoard

// Top strip of the host board: this game's title, time, venue, courts and format, with a link to the public page.
// With a venue from the list it also holds the "Shown in Discovery" switch (Game list with filters).
export default function GameStrip({
  game,
  onListingChanged,
}: {
  game: HostBoardGame
  onListingChanged: () => void
}) {
  const time = formatGameTime(game.startsAt, game.endsAt)
  const status = GAME_STATUS[game.state]
  const gameId = game.id
  const save = useCallback(
    (listed: boolean) => setListing({ gameId, listed }),
    [gameId],
  )
  const toggle = useMutation(save)
  const toggleStatus = toggle.status
  // After a change, or after a 409 (the game closed meanwhile), the board is read again.
  useEffect(() => {
    if (toggleStatus === 'success' || toggleStatus === 'conflict') {
      onListingChanged()
    }
  }, [toggleStatus, onListingChanged])
  return (
    <section
      aria-label={game.title}
      className="flex flex-col gap-1 rounded-[20px] bg-ink p-4 text-white"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="min-w-0 text-xl font-black [overflow-wrap:anywhere]">
          {game.title}
        </h2>
        <StatusBadge label={status.label} tone={status.tone} />
      </div>
      <p className="text-base font-bold [overflow-wrap:anywhere]">
        {time.day} · {time.start}–{time.end} · {game.venue}
      </p>
      <p className="text-base">
        {game.courtCount} {copy.publicGame.courtWord(game.courtCount)} ·{' '}
        {MATCH_FORMAT[game.matchFormat]}
      </p>
      {game.venueFromList && (
        <div className="mt-1 flex flex-wrap items-center gap-3">
          <Button
            variant="secondary"
            aria-pressed={game.listed}
            disabled={toggleStatus === 'saving' || game.state !== 'OPEN'}
            onClick={() => void toggle.run(!game.listed)}
          >
            {t.listed}: {game.listed ? t.listedOn : t.listedOff}
          </Button>
          {toggleStatus === 'error' && (
            <p role="alert" className="text-base font-bold text-highlight">
              {copy.common.errorTitle}
            </p>
          )}
        </div>
      )}
      <Link
        to={`/g/${game.publicCode}`}
        className="mt-1 inline-flex min-h-11 items-center self-start font-extrabold text-highlight underline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-highlight"
      >
        {copy.hostBoard.toPublicPage}
      </Link>
    </section>
  )
}
