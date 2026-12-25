import { describe, expect, it } from 'vitest'
import { signInHref } from './redirect'

describe('signInHref', () => {
  it('keeps the path, filters and view in next', () => {
    const href = signInHref(
      '/games',
      '?day=2026-12-24&area=District+1&view=map',
    )

    expect(href.startsWith('/login?next=')).toBe(true)
    expect(new URLSearchParams(href.slice(7)).get('next')).toBe(
      '/games?day=2026-12-24&area=District+1&view=map',
    )
  })

  it('works without a query', () => {
    const href = signInHref('/games', '')

    expect(new URLSearchParams(href.slice(7)).get('next')).toBe('/games')
  })
})
