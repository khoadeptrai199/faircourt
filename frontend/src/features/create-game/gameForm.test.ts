import { describe, expect, it } from 'vitest'
import { initialValues, toInput, validate, type FormValues } from './gameForm'

const now = new Date('2026-12-01T02:00:00Z')

function values(patch: Partial<FormValues>): FormValues {
  return {
    ...initialValues(),
    title: 'Friday doubles',
    venue: 'My court',
    day: '2026-12-01',
    starts: '18:00',
    ends: '20:00',
    ...patch,
  }
}

const VENUE_ID = '11111111-1111-4111-8111-111111111111'

describe('Who can find this game', () => {
  it('is Link only by default', () => {
    expect(initialValues().visibility).toBe('LINK_ONLY')
  })

  it('blocks Signed-in players and Everyone with Other venue', () => {
    for (const visibility of ['SIGNED_IN', 'EVERYONE'] as const) {
      const errors = validate(values({ visibility, venueId: '' }), now)

      expect(errors.visibility).toEqual({ kind: 'listedNeedsVenue' })
    }
  })

  it('with a venue from the list sends venueId and visibility, no free-text venue', () => {
    const form = values({
      visibility: 'SIGNED_IN',
      venueId: VENUE_ID,
      venue: 'ignored',
    })

    expect(validate(form, now)).toEqual({})
    const input = toInput(form)
    expect(input?.venueId).toBe(VENUE_ID)
    expect(input?.visibility).toBe('SIGNED_IN')
    expect(input).not.toHaveProperty('venue')
    expect(input).not.toHaveProperty('listed')
  })

  it('a venue from the list needs no free-text venue', () => {
    const errors = validate(values({ venueId: VENUE_ID, venue: '' }), now)

    expect(errors.venue).toBeUndefined()
  })

  it('Other venue keeps the free-text venue and sends neither venueId nor visibility', () => {
    const input = toInput(values({ venue: '  My court  ' }))

    expect(input?.venue).toBe('My court')
    expect(input).not.toHaveProperty('venueId')
    expect(input).not.toHaveProperty('visibility')
    expect(input).not.toHaveProperty('listed')
  })

  it('Other venue still requires the free-text venue', () => {
    const errors = validate(values({ venue: ' ' }), now)

    expect(errors.venue).toEqual({ kind: 'required' })
  })
})
