import { useEffect, useRef } from 'react'
import { copy } from '../../copy/en'
import GameCard from './GameCard'
import type { VenueGroup } from './mapGroups'

const t = copy.discovery

// The games of the map point the visitor chose (Game map design section 7): venue facts, then the same cards as
// the list. Focus moves to the heading when it opens.
export default function VenueGames({
  group,
  onClose,
}: {
  group: VenueGroup
  onClose: () => void
}) {
  const headingRef = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    headingRef.current?.focus()
  }, [group.key])

  return (
    <section
      aria-labelledby="fd-venue-heading"
      className="mt-4 flex flex-col gap-3"
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h2
            id="fd-venue-heading"
            ref={headingRef}
            tabIndex={-1}
            className="text-xl font-black [overflow-wrap:anywhere] focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
          >
            {group.venue.name}
          </h2>
          <p className="text-base [overflow-wrap:anywhere]">
            {group.venue.area} · {group.venue.address}
          </p>
          <p className="text-base font-bold">{t.gamesAt(group.games.length)}</p>
        </div>
        <button
          type="button"
          onClick={onClose}
          className="inline-flex min-h-11 shrink-0 items-center rounded-xl border-2 border-ink bg-surface px-4 text-base font-extrabold hover:bg-highlight focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
        >
          {t.closeVenue}
        </button>
      </div>
      <ul className="grid gap-3 md:grid-cols-2 md:gap-4">
        {group.games.map((view) => (
          <GameCard key={view.game.publicCode} game={view.game} km={view.km} />
        ))}
      </ul>
    </section>
  )
}
