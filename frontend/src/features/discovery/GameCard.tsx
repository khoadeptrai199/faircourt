import { Link } from 'react-router'
import type { ListedGame } from '../../api/types'
import { copy } from '../../copy/en'
import { formatVndRange } from '../../lib/money'
import { MATCH_FORMAT } from '../../lib/status'
import { formatGameTime } from '../../lib/time'

const t = copy.publicGame

// One listed game: the whole card is a link to the public game page. Public facts only (design section 7).
export default function GameCard({
  game,
  km,
}: {
  game: ListedGame
  km: number | null
}) {
  const time = formatGameTime(game.startsAt, game.endsAt)
  const price = game.pricePerPerson
  const priceLines = price
    ? [
        price.male && `${t.priceMale} ${formatVndRange(price.male)}`,
        price.female && `${t.priceFemale} ${formatVndRange(price.female)}`,
      ].filter(Boolean)
    : []
  return (
    <li>
      <Link
        to={`/g/${game.publicCode}`}
        className="flex h-full flex-col gap-1.5 rounded-[20px] border-2 border-ink/55 bg-surface p-4 hover:bg-highlight focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
      >
        <span className="text-lg font-black [overflow-wrap:anywhere]">
          {game.title}
        </span>
        <span className="text-base font-bold [overflow-wrap:anywhere]">
          {game.venue.name} · {game.venue.area}
        </span>
        <span className="text-base tabular-nums">
          {time.day} · {time.start}–{time.end}
        </span>
        <span className="text-base">
          {MATCH_FORMAT[game.matchFormat]} · {game.minSets}+ {t.minSetsWord}
        </span>
        {priceLines.length > 0 ? (
          <span className="text-base font-bold tabular-nums">
            {priceLines.join(' · ')}
          </span>
        ) : (
          <span className="text-base text-muted">
            {copy.discovery.priceNotSet}
          </span>
        )}
        {km !== null && (
          <span className="text-sm font-bold text-action-dark">
            {copy.discovery.kmAway(km)}
          </span>
        )}
      </Link>
    </li>
  )
}
