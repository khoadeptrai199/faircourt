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

describe('Show in Discovery', () => {
  it('is off by default', () => {
    expect(initialValues().listed).toBe(false)
  })

  it('is blocked with Other venue', () => {
    const errors = validate(values({ listed: true, venueId: '' }), now)

    expect(errors.listed).toEqual({ kind: 'listedNeedsVenue' })
  })

  it('with a venue from the list sends venueId and listed, no free-text venue', () => {
    const form = values({ listed: true, venueId: VENUE_ID, venue: 'ignored' })

    expect(validate(form, now)).toEqual({})
    const input = toInput(form)
    expect(input?.venueId).toBe(VENUE_ID)
    expect(input?.listed).toBe(true)
    expect(input).not.toHaveProperty('venue')
  })

  it('a venue from the list needs no free-text venue', () => {
    const errors = validate(values({ venueId: VENUE_ID, venue: '' }), now)

    expect(errors.venue).toBeUndefined()
  })

  it('Other venue keeps the free-text venue and sends neither venueId nor listed', () => {
    const input = toInput(values({ venue: '  My court  ' }))

    expect(input?.venue).toBe('My court')
    expect(input).not.toHaveProperty('venueId')
    expect(input).not.toHaveProperty('listed')
  })

  it('Other venue still requires the free-text venue', () => {
    const errors = validate(values({ venue: ' ' }), now)

    expect(errors.venue).toEqual({ kind: 'required' })
  })
})
