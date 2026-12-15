import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { ApiError } from '../../api/errors'
import { completeSignup } from '../../api/signup'
import AuthPageShell from '../../components/AuthPageShell'
import Button from '../../components/Button'
import ErrorBanner from '../../components/ErrorBanner'
import TextField from '../../components/TextField'
import { copy } from '../../copy/en'
import type { MutationState } from '../../hooks/useMutation'
import { useMutation } from '../../hooks/useMutation'
import { checkNewPassword } from '../../lib/passwordRules'
import { hasControlCharacters, isAcceptableEmail } from '../../lib/signupInput'
import ConsentChecks from './ConsentChecks'

const t = copy.signupVerify
const copySignup = copy.signup

type Input = {
  email: string
  code: string
  password: string
  displayName: string
}

// What to show for each state of the request. Every bad code looks the same (401).
function describe(state: MutationState<unknown>): {
  message: string | null
  unavailable: boolean
  clearPasswords: boolean
} {
  switch (state.status) {
    case 'idle':
    case 'saving':
    case 'success':
      return { message: null, unavailable: false, clearPasswords: false }
    case 'conflict':
      // 409: the consent text changed while the page was open.
      return {
        message: t.consentChanged,
        unavailable: false,
        clearPasswords: true,
      }
    case 'error': {
      const status = state.error instanceof ApiError ? state.error.status : 0
      const known = (message: string, clearPasswords: boolean) => ({
        message,
        unavailable: false,
        clearPasswords,
      })
      if (status === 401) return known(copy.reset.invalidCode, true)
      if (status === 404) return known(copy.signup.closed, true)
      if (status === 429) return known(copy.errors.tooManyRequests, false)
      // 400 after the form's own checks passed (email, name, password length and email rule, consents): the only rule
      // left is the server's list of very common passwords. The server's 400 body is the same for every rule.
      if (status === 400) return known(copy.reset.tooCommon, true)
      return { message: null, unavailable: true, clearPasswords: false }
    }
    default: {
      const unreachable: never = state
      return unreachable
    }
  }
}

// /signup/verify: step 2, the code from the mail, name, password twice and the two consents (public signup, design
// F29). No automatic sign-in: after success the person signs in on the login page.
export default function SignupVerifyPage() {
  const location = useLocation()
  const fromSignup = (location.state as { email?: string } | null)?.email ?? ''
  const [email, setEmail] = useState(fromSignup)
  const [code, setCode] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [account, setAccount] = useState(false)
  const [play, setPlay] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const submit = useMutation((i: Input) =>
    completeSignup({
      ...i,
      consents: [
        { purpose: 'ACCOUNT', textVersion: copy.consentVersions.ACCOUNT },
        { purpose: 'PLAY', textVersion: copy.consentVersions.PLAY },
      ],
    }),
  )
  const shown = describe(submit)

  // A password does not stay in the page after an answer. Kept only when the service was down, so Try again works.
  useEffect(() => {
    if (shown.clearPasswords) {
      setPassword('')
      setRepeat('')
    }
  }, [shown.clearPasswords, submit.status])

  async function attempt() {
    const name = displayName.trim()
    if (!email.trim() || !/^\d{8}$/.test(code.trim())) {
      return setProblem(copy.reset.invalidCode)
    }
    if (!isAcceptableEmail(email)) return setProblem(copySignup.invalidEmail)
    if (!name) return setProblem(t.nameRequired)
    if ([...name].length > 80) return setProblem(t.nameTooLong)
    if (hasControlCharacters(name)) return setProblem(t.nameInvalid)
    const rule = checkNewPassword(email, password)
    if (rule === 'tooShort') return setProblem(copy.reset.tooShort)
    if (rule === 'tooLong') return setProblem(copy.reset.tooLong)
    if (rule === 'sameAsEmail') return setProblem(copy.reset.tooCommon)
    if (password !== repeat) return setProblem(copy.reset.mismatch)
    if (!account || !play) return setProblem(t.consentRequired)
    setProblem(null)
    await submit.run({
      email: email.trim(),
      code: code.trim(),
      password,
      displayName: name,
    })
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    void attempt()
  }

  const saving = submit.status === 'saving'

  if (submit.status === 'success') {
    return (
      <AuthPageShell titleId="signup-verify-title" title={t.title}>
        <p
          role="status"
          className="rounded-xl bg-highlight px-3.5 py-3 text-base font-bold"
        >
          {t.success}
        </p>
        <Link
          to="/login"
          className="inline-flex min-h-[52px] items-center justify-center rounded-2xl bg-action px-6 text-[17px] font-extrabold text-white hover:bg-action-dark focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
        >
          {copy.reset.toLogin}
        </Link>
      </AuthPageShell>
    )
  }

  const message = problem ?? shown.message

  return (
    <AuthPageShell titleId="signup-verify-title" title={t.title}>
      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-4">
        <TextField
          id="signup-verify-email"
          label={copy.login.email}
          type="email"
          name="email"
          autoComplete="email"
          autoCapitalize="none"
          spellCheck={false}
          inputMode="email"
          maxLength={254}
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          disabled={saving}
        />
        <TextField
          id="signup-verify-code"
          label={copy.reset.code}
          type="text"
          name="code"
          autoComplete="one-time-code"
          inputMode="numeric"
          pattern="[0-9]*"
          maxLength={8}
          value={code}
          onChange={(event) => setCode(event.target.value.replace(/\D/g, ''))}
          disabled={saving}
        />
        <div className="flex flex-col gap-1.5">
          <TextField
            id="signup-verify-name"
            label={t.displayName}
            type="text"
            name="displayName"
            autoComplete="nickname"
            value={displayName}
            onChange={(event) => setDisplayName(event.target.value)}
            disabled={saving}
          />
          <p className="text-sm text-muted">{t.displayNameHelp}</p>
        </div>
        <TextField
          id="signup-verify-password"
          label={copy.login.password}
          type="password"
          name="new-password"
          autoComplete="new-password"
          maxLength={128}
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          disabled={saving}
        />
        <TextField
          id="signup-verify-repeat"
          label={t.repeat}
          type="password"
          name="repeat-password"
          autoComplete="new-password"
          maxLength={128}
          value={repeat}
          onChange={(event) => setRepeat(event.target.value)}
          disabled={saving}
        />
        <ConsentChecks
          account={account}
          play={play}
          disabled={saving}
          onAccount={setAccount}
          onPlay={setPlay}
        />

        {message && (
          <p
            role="alert"
            className="rounded-xl bg-error-soft px-3.5 py-3 text-sm font-bold text-error"
          >
            {message}
          </p>
        )}
        {shown.unavailable && <ErrorBanner onRetry={() => void attempt()} />}

        <Button
          type="submit"
          disabled={saving}
          className="min-h-[52px] text-[17px]"
        >
          {saving ? t.saving : t.submit}
        </Button>
      </form>
    </AuthPageShell>
  )
}
