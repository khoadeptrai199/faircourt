import { describe, expect, it } from 'vitest'
import { copy } from '../copy/en'
import { ApiError, errorKind } from './errors'

describe('errorKind', () => {
  it('maps a 429 with code TOO_MANY_REQUESTS to its own kind', () => {
    const error = new ApiError(429, {
      code: 'TOO_MANY_REQUESTS',
      message: 'x',
      requestId: 'r1',
    })

    expect(errorKind(error)).toBe('tooManyRequests')
    expect(copy.errors.tooManyRequests).toBe(
      'Too many requests. Wait a moment and try again.',
    )
  })

  it('keeps every other error as other', () => {
    expect(errorKind(new ApiError(503, null))).toBe('other')
    expect(errorKind(new ApiError(429, null))).toBe('other')
    expect(
      errorKind(
        new ApiError(409, {
          code: 'MATCH_CONFLICT',
          message: 'x',
          requestId: 'r',
        }),
      ),
    ).toBe('other')
    expect(errorKind(new Error('network'))).toBe('other')
    expect(errorKind(null)).toBe('other')
  })
})
