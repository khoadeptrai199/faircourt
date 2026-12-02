import type { GameQuery } from '../../api/discovery'
import type { ListedGame, MatchFormat } from '../../api/types'
import { distanceKm, type Point } from '../../lib/distance'

// Filter state of the Find a game page (design section 7). Everything except `maxKm` and `view` goes to the server;
// `maxKm` and the sort by distance are applied here in the browser, so the visitor's location never leaves the device.
// `view` (Game map design section 7) only picks list or map; it never changes the request.

export type View = 'list' | 'map'

export type Filter = {
  date: string // '' = no day (next 7 days)
  from: string // '' = any time; only with a date
  areas: string[]
  format: MatchFormat | ''
  maxPriceVnd: number | null
  maxKm: number | null
  view: View
}

export const START_TIMES = Array.from(
  { length: 16 },
  (_, i) => `${String(i + 6).padStart(2, '0')}:00`,
)
export const PRICE_CHOICES = [50_000, 75_000, 100_000, 150_000]
export const KM_CHOICES = [3, 5, 10]

const MAX_AREAS = 10
const MAX_AREA_LENGTH = 60
const DAY_PATTERN = /^\d{4}-\d{2}-\d{2}$/

export function emptyFilter(): Filter {
  return {
    date: '',
    from: '',
    areas: [],
    format: '',
    maxPriceVnd: null,
    maxKm: null,
    view: 'list',
  }
}

export function filterFromParams(
  params: URLSearchParams,
  now: Date = new Date(),
): Filter {
  const filter = emptyFilter()
  const date = params.get('date') ?? ''
  // Only the days the page offers: Vietnam today ... today + 13 (YYYY-MM-DD compares as text).
  if (
    DAY_PATTERN.test(date) &&
    date >= vietnamDay(0, now) &&
    date <= vietnamDay(13, now)
  ) {
    filter.date = date
  }
  const from = params.get('from') ?? ''
  if (filter.date && START_TIMES.includes(from)) filter.from = from
  const areas = params
    .getAll('area')
    .filter((a) => a !== '' && a.length <= MAX_AREA_LENGTH)
  filter.areas = [...new Set(areas)].slice(0, MAX_AREAS)
  const format = params.get('format')
  if (format === 'SINGLES' || format === 'DOUBLES') filter.format = format
  const price = Number(params.get('maxPriceVnd'))
  if (PRICE_CHOICES.includes(price)) filter.maxPriceVnd = price
  const km = Number(params.get('maxKm'))
  if (KM_CHOICES.includes(km)) filter.maxKm = km
  if (params.get('view') === 'map') filter.view = 'map'
  return filter
}

export function filterToParams(filter: Filter): URLSearchParams {
  const params = new URLSearchParams()
  if (filter.date) params.set('date', filter.date)
  if (filter.date && filter.from) params.set('from', filter.from)
  for (const area of filter.areas) params.append('area', area)
  if (filter.format) params.set('format', filter.format)
  if (filter.maxPriceVnd !== null) {
    params.set('maxPriceVnd', String(filter.maxPriceVnd))
  }
  if (filter.maxKm !== null) params.set('maxKm', String(filter.maxKm))
  // The list is the default view and is not written.
  if (filter.view === 'map') params.set('view', 'map')
  return params
}

// The part of the filter the server gets (never the distance, never a location).
export function toGameQuery(filter: Filter): GameQuery {
  return {
    ...(filter.date ? { date: filter.date } : {}),
    ...(filter.date && filter.from ? { from: filter.from } : {}),
    ...(filter.areas.length > 0 ? { areas: filter.areas } : {}),
    ...(filter.format ? { format: filter.format } : {}),
    ...(filter.maxPriceVnd !== null ? { maxPriceVnd: filter.maxPriceVnd } : {}),
  }
}

// Areas from the URL narrow the list only when the loaded venue list offers them, so the list is never filtered
// by a choice the visitor cannot see. While the venue list is not loaded, no area is sent.
export function offeredAreas(
  filter: Filter,
  venueAreas: readonly string[],
): Filter {
  return {
    ...filter,
    areas: filter.areas.filter((area) => venueAreas.includes(area)),
  }
}

export type ListedGameView = { game: ListedGame; km: number | null }

// Distance filter and sort, local. Without a location the games keep the server's time order and `maxKm` is ignored.
// With a location: nearest first (the sort is stable, so equal distances keep the time order), and games farther than
// `maxKm` are left out.
export function applyDistance(
  games: ListedGame[],
  here: Point | null,
  maxKm: number | null,
): ListedGameView[] {
  if (here === null) return games.map((game) => ({ game, km: null }))
  const views = games.map((game) => ({
    game,
    km: distanceKm(here, game.venue),
  }))
  const near = maxKm === null ? views : views.filter((v) => v.km <= maxKm)
  return near.sort((a, b) => a.km - b.km)
}

const dayFormat = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

// The Vietnam calendar day `offset` days from `now`, as YYYY-MM-DD.
export function vietnamDay(offset: number, now: Date = new Date()): string {
  const [year, month, date] = dayFormat.format(now).split('-').map(Number)
  return new Date(Date.UTC(year, month - 1, date + offset))
    .toISOString()
    .slice(0, 10)
}
