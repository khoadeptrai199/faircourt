import { describe, expect, it } from 'vitest'
import { hasControlCharacters, isAcceptableEmail } from './signupInput'

describe('isAcceptableEmail', () => {
  it('accepts a normal address, trimmed', () => {
    expect(isAcceptableEmail('lan@example.vn')).toBe(true)
    expect(isAcceptableEmail('  lan@example.vn  ')).toBe(true)
    expect(isAcceptableEmail('a@b.c')).toBe(true)
  })

  it('refuses a missing or doubled @ and empty parts', () => {
    for (const bad of ['', 'lan', 'lan@', '@example.vn', 'a@@b.c', 'a@b@c.d']) {
      expect(isAcceptableEmail(bad), bad).toBe(false)
    }
  })

  it('needs a dot inside the domain part', () => {
    for (const bad of ['lan@example', 'lan@.vn', 'lan@example.', 'lan@.']) {
      expect(isAcceptableEmail(bad), bad).toBe(false)
    }
  })

  it('refuses whitespace and control characters inside', () => {
    for (const bad of [
      'la n@example.vn',
      'lan@exa\tmple.vn',
      'lan@ex\u0007.vn',
    ]) {
      expect(isAcceptableEmail(bad), bad).toBe(false)
    }
  })

  it('allows 254 characters and refuses 255', () => {
    const tail = '@example.vn'
    expect(isAcceptableEmail('a'.repeat(254 - tail.length) + tail)).toBe(true)
    expect(isAcceptableEmail('a'.repeat(255 - tail.length) + tail)).toBe(false)
  })
})

describe('hasControlCharacters', () => {
  it('finds control characters only', () => {
    expect(hasControlCharacters('Lan\u0007')).toBe(true)
    expect(hasControlCharacters('Lan\nNguyen')).toBe(true)
    expect(hasControlCharacters('Lan Nguyễn 🏸')).toBe(false)
  })
})
