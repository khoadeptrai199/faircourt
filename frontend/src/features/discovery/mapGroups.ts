import type { ListedGame } from '../../api/types'
import type { ListedGameView } from './filters'

export type VenueGroup = {
  key: string
  venue: ListedGame['venue']
  games: ListedGameView[]
}

// One map point per venue (Game map design section 5): games with the same coordinates share a point. Groups come in
// the order their first game appears, and each group keeps the list's order (time, or distance with a location).
export function groupByVenue(views: readonly ListedGameView[]): VenueGroup[] {
  const groups = new Map<string, VenueGroup>()
  for (const view of views) {
    const { latitude, longitude } = view.game.venue
    const key = `${latitude},${longitude}`
    const group = groups.get(key)
    if (group) {
      group.games.push(view)
    } else {
      groups.set(key, { key, venue: view.game.venue, games: [view] })
    }
  }
  return [...groups.values()]
}
