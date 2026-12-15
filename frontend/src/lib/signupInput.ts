// The server's email and name rules for a new account, checked in the form before anything is sent (Public signup
// design D-8; auth-service EmailRules and SignupService.cleanName). The server checks again and answers one 400 for
// every refusal, so the form must catch these cases itself to avoid blaming the password.
const FORBIDDEN_IN_EMAIL = /[\s\u0000-\u001f\u007f-\u009f]/
const CONTROL = /[\u0000-\u001f\u007f-\u009f]/

// After trimming: 3 to 254 characters, no whitespace or control characters, exactly one "@" with text on both sides,
// and a dot inside the domain part (not first, not last).
export function isAcceptableEmail(raw: string): boolean {
  const value = raw.trim()
  if (value.length < 3 || value.length > 254) return false
  if (FORBIDDEN_IN_EMAIL.test(value)) return false
  const at = value.indexOf('@')
  if (at < 1 || at !== value.lastIndexOf('@') || at === value.length - 1) {
    return false
  }
  const domain = value.slice(at + 1)
  return (
    domain.indexOf('.') > 0 && !domain.startsWith('.') && !domain.endsWith('.')
  )
}

export function hasControlCharacters(name: string): boolean {
  return CONTROL.test(name)
}
