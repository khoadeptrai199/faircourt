import { describe, expect, it } from 'vitest'
import { copy } from './en'

// The two messages for the client-side email and name checks (approved by the owner 2026-12-15, Gate 3 review of
// Public signup). The pages have no component test setup; the rules behind them are tested in lib/signupInput.test.ts.
describe('signup form messages', () => {
  it('use the approved wording', () => {
    expect(copy.signup.invalidEmail).toBe('Enter a valid email address.')
    expect(copy.signupVerify.nameInvalid).toBe(
      'Use letters, numbers and spaces in your name.',
    )
  })
})
