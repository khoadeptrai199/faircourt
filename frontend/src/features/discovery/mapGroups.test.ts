import { describe, expect, it } from 'vitest'
import type { ListedGame } from '../../api/types'
import type { ListedGameView } from './filters'
import { groupByVenue } from './mapGroups'

// Test points only (not real venues).
function view(
  code: string,
  name: string,
  latitude: number,
  longitude: number,
): ListedGameView {
  const game: ListedGame = {
    publicCode: code,
    title: code,
    venue: { name, area: 'a', address: 'x', latitude, longitude },
    startsAt: '2026-12-01T11:00:00Z',
    endsAt: '2026-12-01T13:00:00Z',
    courtCount: 1,
    matchFormat: 'DOUBLES',
    minSets: 6,
    pricePerPerson: null,
  }
  return { game, km: null }
}

const codes = (views: ListedGameView[]) => views.map((v) => v.game.publicCode)

describe('groupByVenue', () => {
  it('puts games at the same coordinates on one point, in first-seen order', () => {
    const groups = groupByVenue([
      view('A', 'X', 10.1, 106.1),
      view('B', 'Y', 10.2, 106.2),
      view('C', 'X', 10.1, 106.1),
    ])

    expect(groups.map((g) => g.venue.name)).toEqual(['X', 'Y'])
    expect(codes(groups[0].games)).toEqual(['A', 'C'])
    expect(codes(groups[1].games)).toEqual(['B'])
  })

  it('groups by coordinates, not by name', () => {
    const groups = groupByVenue([
      view('A', 'Same name', 10.1, 106.1),
      view('B', 'Same name', 10.3, 106.3),
    ])

    expect(groups).toHaveLength(2)
  })

  it('returns no points for no games', () => {
    expect(groupByVenue([])).toEqual([])
  })
})
