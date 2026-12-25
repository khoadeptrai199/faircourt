import { Suspense, lazy, useCallback, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router'
import { listGames, listVenues } from '../../api/discovery'
import ErrorBanner from '../../components/ErrorBanner'
import Logo from '../../components/Logo'
import { copy } from '../../copy/en'
import { useAccount } from '../../hooks/useAccount'
import { useAsync } from '../../hooks/useAsync'
import type { Point } from '../../lib/distance'
import FilterPanel, { type LocationState } from './FilterPanel'
import GameCard from './GameCard'
import SignInHint from './SignInHint'
import { groupByVenue } from './mapGroups'
import VenueGames from './VenueGames'
import ViewSwitch from './ViewSwitch'
import {
  applyDistance,
  emptyFilter,
  filterFromParams,
  filterToParams,
  offeredAreas,
  toGameQuery,
  type Filter,
  type ListedGameView,
  type View,
} from './filters'

const t = copy.discovery

// The map (and Leaflet) loads only when the visitor opens the map view, so the list stays light.
const GameMap = lazy(() => import('./GameMap'))

// /games: listed, open games with filters in the URL (design section 7), as a list or a map (Game map design
// section 7: same answer, same filters; switching the view fetches nothing). Distance is computed here from the
// venue coordinates; the visitor's position stays in this component's state only (not sent, not in the URL, not stored).
export default function FindGamePage() {
  const [params, setParams] = useSearchParams()
  const filter = useMemo(() => filterFromParams(params), [params])
  const [here, setHere] = useState<Point | null>(null)
  const account = useAccount()
  const [location, setLocation] = useState<LocationState>('off')
  const [filtersOpen, setFiltersOpen] = useState(false)
  const [selectedKey, setSelectedKey] = useState<string | null>(null)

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

  const views: ListedGameView[] = useMemo(
    () =>
      games.status === 'success'
        ? applyDistance(games.data.games, here, filter.maxKm)
        : [],
    [games, here, filter.maxKm],
  )
  const groups = useMemo(() => groupByVenue(views), [views])
  // The map view fits these: every venue of the server answer, never filtered or sorted by the visitor's position.
  const fitGroups = useMemo(
    () =>
      groupByVenue(
        games.status === 'success'
          ? games.data.games.map((game) => ({ game, km: null }))
          : [],
      ),
    [games],
  )
  const selected = groups.find((g) => g.key === selectedKey) ?? null

  const change = (next: Filter) => setParams(filterToParams(next))
  // Clearing the filters keeps the list or map the visitor is looking at.
  const clear = () =>
    setParams(filterToParams({ ...emptyFilter(), view: filter.view }))
  const changeView = (view: View) => change({ ...filter, view })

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

          <section className="flex min-w-0 flex-1 flex-col gap-4">
            {account.status === 'signedOut' && <SignInHint />}
            <ViewSwitch view={filter.view} onChange={changeView} />
            {(() => {
              switch (games.status) {
                case 'loading':
                  return (
                    <p role="status" className="text-base">
                      {copy.common.loading}
                    </p>
                  )
                case 'empty':
                case 'success': {
                  if (filter.view === 'map') {
                    return (
                      <div>
                        <p className="mb-3 text-base text-muted">
                          {t.mapHint}
                          <span className="sr-only"> {t.mapA11y}</span>
                        </p>
                        <Suspense
                          fallback={
                            <p role="status" className="text-base">
                              {copy.common.loading}
                            </p>
                          }
                        >
                          <GameMap
                            groups={groups}
                            fitGroups={fitGroups}
                            here={here}
                            selectedKey={selected?.key ?? null}
                            onSelect={setSelectedKey}
                          />
                        </Suspense>
                        {selected && (
                          <VenueGames
                            group={selected}
                            onClose={() => setSelectedKey(null)}
                          />
                        )}
                        {views.length === 0 && (
                          <div className="mt-4">
                            <NoGames onClear={clear} />
                          </div>
                        )}
                        {games.status === 'success' && games.data.more && (
                          <p role="status" className="mt-4 text-base font-bold">
                            {t.more}
                          </p>
                        )}
                      </div>
                    )
                  }
                  if (games.status === 'empty' || views.length === 0) {
                    return <NoGames onClear={clear} />
                  }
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
                  return (
                    <ErrorBanner error={games.error} onRetry={games.reload} />
                  )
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
