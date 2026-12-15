import { describe, expect, it } from 'vitest'
import { copy } from './en'

// Pins the pair of version ids that auth-service ConsentTexts also holds (design D-7). Changing a consent text means
// a new version id on both sides; this test makes a one-sided edit show up in review.
describe('consent versions', () => {
  it('match the versions of the approved draft texts', () => {
    expect(copy.consentVersions.ACCOUNT).toBe('ACCOUNT-draft-2026-12-15')
    expect(copy.consentVersions.PLAY).toBe('PLAY-draft-2026-12-15')
  })

  it('keep the PLACEHOLDER prefix while the wording is a draft', () => {
    expect(copy.signupVerify.consentAccount).toMatch(/^PLACEHOLDER: /)
    expect(copy.signupVerify.consentPlay).toMatch(/^PLACEHOLDER: /)
  })

  // The version id stands for these exact words: a changed word with the same id would put a wrong text next to a
  // stored consent record. Change the wording => new version id in en.ts and in auth-service ConsentTexts, then
  // update this test.
  it('pin the exact wording of the current versions', () => {
    expect(copy.consentVersions.ACCOUNT).toBe('ACCOUNT-draft-2026-12-15')
    expect(copy.signupVerify.consentAccount).toBe(
      'PLACEHOLDER: I agree that FairCourt uses my email address to create and protect my account (sign-in, codes and security mails).',
    )
    expect(copy.consentVersions.PLAY).toBe('PLAY-draft-2026-12-15')
    expect(copy.signupVerify.consentPlay).toBe(
      'PLACEHOLDER: I agree that FairCourt shows my name, and the playing level that hosts record for me, to the hosts of the games I join, so they can form fair matches.',
    )
  })
})
