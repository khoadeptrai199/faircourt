import { describe, expect, it } from 'vitest'
import { distanceKm } from './distance'

// Test points only, not real venues.
const a = { latitude: 10.776, longitude: 106.7 }
const b = { latitude: 10.804, longitude: 106.714 }

describe('distanceKm', () => {
  it('is 0 for the same point', () => {
    expect(distanceKm(a, a)).toBe(0)
  })

  it('is the same in both directions', () => {
    expect(distanceKm(a, b)).toBe(distanceKm(b, a))
  })

  // Independent value: haversine by hand for these two points is 3.469 km, shown as 3.5.
  it('is about 3.5 km for the two test points', () => {
    expect(Math.abs(distanceKm(a, b) - 3.469)).toBeLessThanOrEqual(0.1)
  })

  it('is rounded to 0.1 km', () => {
    const km = distanceKm(a, b)

    expect(Math.round(km * 10) / 10).toBe(km)
  })

  it('one degree of latitude is about 111.2 km', () => {
    expect(
      distanceKm({ latitude: 0, longitude: 0 }, { latitude: 1, longitude: 0 }),
    ).toBe(111.2)
  })
})
