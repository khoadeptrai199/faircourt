import { useCallback, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { listGames, listVenues } from '../../api/discovery'
import ErrorBanner from '../../components/ErrorBanner'
import Logo from '../../components/Logo'
import { copy } from '../../copy/en'
import { useAsync } from '../../hooks/useAsync'
import type { Point } from '../../lib/distance'
import FilterPanel, { type LocationState } from './FilterPanel'
import GameCard from './GameCard'
import {
  applyDistance,
  emptyFilter,
  filterFromParams,
  filterToParams,
  offeredAreas,
  toGameQuery,
  type Filter,
} from './filters'

const t = copy.discovery

// /games: listed, open games with filters in the URL (design section 7). Distance is computed here from the
// venue coordinates; the visitor's position stays in this component's state only (not sent, not in the URL, not stored).
export default function FindGamePage() {
  const [params, setParams] = useSearchParams()
  const filter = useMemo(() => filterFromParams(params), [params])
  const [here, setHere] = useState<Point | null>(null)
  const [location, setLocation] = useState<LocationState>('off')
  const [filtersOpen, setFiltersOpen] = useState(false)

  const loadVenues = useCallback(
    (signal: AbortSignal) => listVenues(signal),
    [],
  )
  const venues = useAsync(loadVenues)
  const areas = venues.status === 'success' ? venues.data.areas : []

  // Only the server part of the filter starts a new fetch; the distance limit is applied locally.
  // Areas count only when the venue list offers them (none while it loads, failed or empty).
  const queryKey = JSON.stringify(toGameQuery(offeredAreas(filter, areas)))
  const query = useMemo(
    () => toGameQuery(offeredAreas(filter, areas)),
    // Keyed on the serialised query so the same filter keeps the same object.
    [queryKey],
  )
  const load = useCallback(
    (signal: AbortSignal) => listGames(query, signal),
    [query],
  )
  const games = useAsync(load, (list) => list.games.length === 0)

  const change = (next: Filter) => setParams(filterToParams(next))
  const clear = () => setParams(filterToParams(emptyFilter()))

  const useLocation = () => {
    if (!('geolocation' in navigator)) {
      setLocation('denied')
      return
    }
    setLocation('asking')
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setHere({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
        })
        setLocation('on')
      },
      () => {
        setHere(null)
        setLocation('denied')
      },
    )
  }

  return (
    <div className="min-h-dvh bg-background text-ink">
      <header className="mx-auto flex max-w-[1080px] items-center px-5 pt-4 pb-2 md:px-6 md:pt-6 md:pb-3">
        <Logo />
      </header>
      <main className="mx-auto max-w-[1080px] px-4 pt-2 pb-12 md:px-6 md:pt-3">
        <h1 className="text-[28px] font-black tracking-tight md:text-4xl">
          {t.title}
        </h1>
        <p className="mt-2 text-base text-muted">{t.intro}</p>

        <div className="mt-5 flex flex-col gap-5 md:flex-row md:items-start md:gap-8">
          <aside className="md:w-72 md:shrink-0" aria-label={t.filters}>
            <button
              type="button"
              aria-expanded={filtersOpen}
              aria-controls="fd-panel"
              onClick={() => setFiltersOpen((open) => !open)}
              className="inline-flex min-h-11 w-full items-center justify-between rounded-xl border-2 border-ink bg-surface px-4 text-base font-extrabold focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action md:hidden"
            >
              {t.filters}
              <span aria-hidden="true">{filtersOpen ? '−' : '+'}</span>
            </button>
            <div
              id="fd-panel"
              className={`${filtersOpen ? 'mt-4 block' : 'hidden'} md:mt-0 md:block`}
            >
              <FilterPanel
                filter={filter}
                areas={areas}
                location={location}
                onChange={change}
                onUseLocation={useLocation}
              />
            </div>
          </aside>

          <section className="min-w-0 flex-1">
            {(() => {
              switch (games.status) {
                case 'loading':
                  return (
                    <p role="status" className="text-base">
                      {copy.common.loading}
                    </p>
                  )
                case 'empty':
                  return <NoGames onClear={clear} />
                case 'success': {
                  const views = applyDistance(
                    games.data.games,
                    here,
                    filter.maxKm,
                  )
                  if (views.length === 0) return <NoGames onClear={clear} />
                  return (
                    <>
                      <ul className="grid gap-3 md:grid-cols-2 md:gap-4">
                        {views.map((view) => (
                          <GameCard
                            key={view.game.publicCode}
                            game={view.game}
                            km={view.km}
                          />
                        ))}
                      </ul>
                      {games.data.more && (
                        <p role="status" className="mt-4 text-base font-bold">
                          {t.more}
                        </p>
                      )}
                    </>
                  )
                }
                case 'error':
                  return <ErrorBanner onRetry={games.reload} />
                default: {
                  const unreachable: never = games
                  return unreachable
                }
              }
            })()}
          </section>
        </div>
      </main>
    </div>
  )
}

function NoGames({ onClear }: { onClear: () => void }) {
  return (
    <div className="flex flex-col items-start gap-3">
      <p role="status" className="text-lg font-extrabold">
        {t.empty}
      </p>
      <button
        type="button"
        onClick={onClear}
        className="inline-flex min-h-11 items-center rounded-xl border-2 border-ink bg-surface px-4 text-base font-extrabold hover:bg-highlight focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
      >
        {t.clear}
      </button>
    </div>
  )
}
