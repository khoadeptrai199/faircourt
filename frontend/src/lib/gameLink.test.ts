import { describe, expect, it } from 'vitest'
import { parseGameLink } from './gameLink'

const origin = 'http://localhost:9091'
const parse = (input: string) => parseGameLink(input, origin)

// Test codes only, not real games.
describe('parseGameLink', () => {
  it('takes the code from a full link of this site', () => {
    expect(parse('http://localhost:9091/g/ABCD2345')).toBe('ABCD2345')
  })

  it('takes the code from a path, with a trailing slash, /join, query or hash', () => {
    expect(parse('/g/ABCD2345')).toBe('ABCD2345')
    expect(parse('/g/ABCD2345/')).toBe('ABCD2345')
    expect(parse('/g/ABCD2345/join')).toBe('ABCD2345')
    expect(parse('/g/ABCD2345?x=1#y')).toBe('ABCD2345')
  })

  it('accepts a code alone, trimmed and upper-cased', () => {
    expect(parse('ABCD2345')).toBe('ABCD2345')
    expect(parse('  abcd2345 \n')).toBe('ABCD2345')
  })

  it('finds the first link of this site in a chat message', () => {
    expect(
      parse('Join us tonight: http://localhost:9091/g/ABCD2345 see you!'),
    ).toBe('ABCD2345')
    expect(parse('Join us tonight:\nhttp://localhost:9091/g/ABCD2345')).toBe(
      'ABCD2345',
    )
    expect(
      parse(
        'a http://localhost:9091/g/FIRST111 b http://localhost:9091/g/SECOND22',
      ),
    ).toBe('FIRST111')
  })

  it('skips a foreign link in a message and uses the link of this site', () => {
    expect(
      parse('https://evil.example/g/EVIL1111 http://localhost:9091/g/ABCD2345'),
    ).toBe('ABCD2345')
  })

  it('rejects other sites and non-http schemes', () => {
    expect(parse('https://evil.example/g/ABCD2345')).toBeNull()
    expect(parse('//evil.example/g/ABCD2345')).toBeNull()
    expect(parse('http://localhost:9091@evil.example/g/ABCD2345')).toBeNull()
    expect(parse('http://evil.example@localhost:9091/g/ABCD2345')).toBeNull()
    expect(parse('javascript:alert(1)')).toBeNull()
    expect(parse('data:text/html,x')).toBeNull()
    expect(parse('http://localhost:9092/g/ABCD2345')).toBeNull()
  })

  it('rejects empty text, plain sentences and other pages', () => {
    expect(parse('')).toBeNull()
    expect(parse('   ')).toBeNull()
    expect(parse('hello there')).toBeNull()
    expect(parse('/login')).toBeNull()
    expect(parse('/g/')).toBeNull()
    expect(parse('/host/games/123')).toBeNull()
    expect(parse('A'.repeat(21))).toBeNull()
    expect(parse('ab-cd')).toBeNull()
  })
})
