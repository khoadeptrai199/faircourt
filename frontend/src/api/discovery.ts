import { apiGet } from './client'
import type { MatchFormat, PublicGameList, VenueList } from './types'

// Filters the server understands (Game list with filters, design section 3.1). The visitor's location is never one of
// them: distance is worked out in the browser.
export type GameQuery = {
  date?: string
  from?: string
  areas?: string[]
  format?: MatchFormat
  maxPriceVnd?: number
}

export function listGames(
  query: GameQuery,
  signal?: AbortSignal,
): Promise<PublicGameList> {
  const params = new URLSearchParams()
  if (query.date) params.set('date', query.date)
  if (query.from) params.set('from', query.from)
  for (const area of query.areas ?? []) params.append('area', area)
  if (query.format) params.set('format', query.format)
  if (query.maxPriceVnd !== undefined) {
    params.set('maxPriceVnd', String(query.maxPriceVnd))
  }
  const text = params.toString()
  return apiGet<PublicGameList>(
    text === '' ? '/public/games' : `/public/games?${text}`,
    signal,
  )
}

export function listVenues(signal?: AbortSignal): Promise<VenueList> {
  return apiGet<VenueList>('/public/venues', signal)
}
