import { describe, expect, it } from 'vitest'
import { checkNewPassword } from './passwordRules'

const email = 'lan@example.vn'

describe('checkNewPassword', () => {
  it('refuses 14 characters and accepts 15', () => {
    expect(checkNewPassword(email, 'fourteen chars')).toBe('tooShort')
    expect(checkNewPassword(email, 'fifteen chars!!')).toBeNull()
  })

  it('counts characters as code points: an emoji is one', () => {
    expect(checkNewPassword(email, '🏸'.repeat(14))).toBe('tooShort')
    expect(checkNewPassword(email, '🏸'.repeat(14) + 'a')).toBeNull()
    expect(checkNewPassword(email, '🏸'.repeat(18) + 'ab')).toBe('tooLong')
    expect(checkNewPassword(email, '🏸'.repeat(9) + 'abcdefg')).toBeNull()
  })

  it('refuses more than 72 bytes', () => {
    expect(checkNewPassword(email, 'a'.repeat(72))).toBeNull()
    expect(checkNewPassword(email, 'a'.repeat(73))).toBe('tooLong')
    expect(checkNewPassword(email, 'é'.repeat(37))).toBe('tooLong')
  })

  it('refuses the email itself, ignoring case and spaces', () => {
    expect(
      checkNewPassword('long.address@example.vn', ' Long.Address@Example.vn '),
    ).toBe('sameAsEmail')
  })
})
