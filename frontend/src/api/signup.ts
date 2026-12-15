import { apiPost } from './client'

export type ConsentPurpose = 'ACCOUNT' | 'PLAY'
export type ConsentAcceptance = { purpose: ConsentPurpose; textVersion: string }

// Step 1: ask for a code. The answer is always 202, whether or not the email already has an account.
export async function requestSignupCode(email: string): Promise<void> {
  await apiPost('/auth/signup/code', { email })
}

// Step 2: code, name, password and the consents shown. Every bad code looks the same (401); 400 = a field is not
// acceptable; 409 = a consent text changed; 404 = signup is switched off. The password is sent once and not kept.
export async function completeSignup(input: {
  email: string
  code: string
  password: string
  displayName: string
  consents: ConsentAcceptance[]
}): Promise<void> {
  await apiPost('/auth/signup', input)
}
