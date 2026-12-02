import { describe, expect, it } from 'vitest'
import type { ListedGame } from '../../api/types'
import {
  applyDistance,
  emptyFilter,
  filterFromParams,
  filterToParams,
  offeredAreas,
  toGameQuery,
  vietnamDay,
  type Filter,
} from './filters'

function game(code: string, latitude: number, longitude: number): ListedGame {
  return {
    publicCode: code,
    title: code,
    venue: { name: 'v', area: 'a', address: 'x', latitude, longitude },
    startsAt: '2026-12-01T11:00:00Z',
    endsAt: '2026-12-01T13:00:00Z',
    courtCount: 1,
    matchFormat: 'DOUBLES',
    minSets: 6,
    pricePerPerson: null,
  }
}

// Test points only (not real venues): along one meridian 1 degree of latitude is about 111.2 km,
// so 0.01 degree is about 1.1 km.
const here = { latitude: 10, longitude: 106 }
const near = game('NEAR', 10.01, 106) // 1.1 km
const mid = game('MID', 10.04, 106) // 4.4 km
const far = game('FAR', 10.2, 106) // 22.2 km

describe('filters in the URL', () => {
  it('round trips a full filter', () => {
    const filter: Filter = {
      date: vietnamDay(1),
      from: '18:00',
      areas: ['District 1', 'Bình Thạnh'],
      format: 'SINGLES',
      maxPriceVnd: 75_000,
      maxKm: 5,
      view: 'map',
    }

    const back = filterFromParams(
      new URLSearchParams(filterToParams(filter).toString()),
    )

    expect(back).toEqual(filter)
  })

  it('an empty URL is the empty filter', () => {
    expect(filterFromParams(new URLSearchParams(''))).toEqual(emptyFilter())
    expect(filterToParams(emptyFilter()).toString()).toBe('')
  })

  it('ignores a start time without a day and values it does not offer', () => {
    const filter = filterFromParams(
      new URLSearchParams('from=18:00&format=TRIPLES&maxPriceVnd=1&maxKm=99'),
    )

    expect(filter).toEqual(emptyFilter())
  })

  it('drops a day outside today ... today + 13 and its start time', () => {
    const now = new Date('2026-12-01T02:00:00Z') // 2026-12-01 in Vietnam
    const parse = (q: string) => filterFromParams(new URLSearchParams(q), now)

    expect(parse('date=2026-11-30&from=18:00')).toEqual(emptyFilter())
    expect(parse('date=2026-12-15&from=18:00')).toEqual(emptyFilter())
    expect(parse('date=2026-12-01&from=18:00')).toMatchObject({
      date: '2026-12-01',
      from: '18:00',
    })
    expect(parse('date=2026-12-14').date).toBe('2026-12-14')
  })

  it('never puts the distance into the server query', () => {
    const query = toGameQuery({ ...emptyFilter(), maxKm: 3, areas: ['A'] })

    expect(query).toEqual({ areas: ['A'] })
  })
})

describe('areas sent to the server', () => {
  const filter = { ...emptyFilter(), areas: ['District 1', 'Nowhere'] }

  it('keeps only areas the venue list offers', () => {
    expect(offeredAreas(filter, ['District 1', 'Bình Thạnh']).areas).toEqual([
      'District 1',
    ])
  })

  it('sends no area while the venue list is not loaded or is empty', () => {
    expect(offeredAreas(filter, []).areas).toEqual([])
    expect(toGameQuery(offeredAreas(filter, []))).toEqual({})
  })
})

describe('local distance filter and sort', () => {
  const list = [far, near, mid]

  it('sorts nearest first and drops games beyond the limit', () => {
    const views = applyDistance(list, here, 5)

    expect(views.map((v) => v.game.publicCode)).toEqual(['NEAR', 'MID'])
    expect(views.map((v) => v.km)).toEqual([1.1, 4.4])
  })

  it('sorts without a limit when only the location is known', () => {
    const views = applyDistance(list, here, null)

    expect(views.map((v) => v.game.publicCode)).toEqual(['NEAR', 'MID', 'FAR'])
  })

  it('without a location keeps the time order and ignores the limit', () => {
    const views = applyDistance(list, null, 3)

    expect(views.map((v) => v.game.publicCode)).toEqual(['FAR', 'NEAR', 'MID'])
    expect(views.every((v) => v.km === null)).toBe(true)
  })
})

describe('vietnamDay', () => {
  it('uses the Vietnam calendar day', () => {
    // 2026-12-01 18:30Z is already 2026-12-02 01:30 in Vietnam.
    const now = new Date('2026-12-01T18:30:00Z')

    expect(vietnamDay(0, now)).toBe('2026-12-02')
    expect(vietnamDay(1, now)).toBe('2026-12-03')
  })
})

describe('list or map view in the URL (Game map)', () => {
  it('reads the map view next to the other filters', () => {
    const filter = filterFromParams(
      new URLSearchParams('view=map&format=DOUBLES'),
    )

    expect(filter.view).toBe('map')
    expect(filter.format).toBe('DOUBLES')
  })

  it('falls back to the list without a view or with an unknown one', () => {
    expect(filterFromParams(new URLSearchParams('')).view).toBe('list')
    expect(filterFromParams(new URLSearchParams('view=globe')).view).toBe(
      'list',
    )
  })

  it('writes only the map view; the list is the default', () => {
    expect(filterToParams({ ...emptyFilter(), view: 'list' }).has('view')).toBe(
      false,
    )
    expect(filterToParams({ ...emptyFilter(), view: 'map' }).get('view')).toBe(
      'map',
    )
  })

  it('never sends the view to the server', () => {
    const filter: Filter = { ...emptyFilter(), format: 'SINGLES' }

    expect(toGameQuery({ ...filter, view: 'map' })).toEqual(
      toGameQuery({ ...filter, view: 'list' }),
    )
    expect('view' in toGameQuery({ ...filter, view: 'map' })).toBe(false)
  })
})
