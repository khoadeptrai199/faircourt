import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError } from '../../api/errors'
import { requestSignupCode } from '../../api/signup'
import AuthPageShell from '../../components/AuthPageShell'
import Button from '../../components/Button'
import ErrorBanner from '../../components/ErrorBanner'
import TextField from '../../components/TextField'
import { copy } from '../../copy/en'
import { useMutation } from '../../hooks/useMutation'
import { isAcceptableEmail } from '../../lib/signupInput'

const t = copy.signup

// /signup: step 1, ask for a code (public signup, design F29). The answer is always the same, so the page never says
// whether the email already has an account.
export default function SignupPage() {
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [missing, setMissing] = useState(false)
  // A malformed email is stopped here, as the server would refuse it with 400.
  const [malformed, setMalformed] = useState(false)
  const submit = useMutation((e: string) => requestSignupCode(e))

  async function attempt() {
    if (!email.trim()) {
      setMissing(true)
      return
    }
    setMissing(false)
    setMalformed(!isAcceptableEmail(email))
    if (!isAcceptableEmail(email)) return
    await submit.run(email.trim())
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    void attempt()
  }

  const saving = submit.status === 'saving'
  const status =
    submit.status === 'error' && submit.error instanceof ApiError
      ? submit.error.status
      : 0
  const alertClass =
    'rounded-xl bg-error-soft px-3.5 py-3 text-sm font-bold text-error'

  return (
    <AuthPageShell titleId="signup-title" title={t.title}>
      {submit.status === 'success' ? (
        <>
          <p
            role="status"
            className="rounded-xl bg-highlight px-3.5 py-3 text-base font-bold"
          >
            {t.sent}
          </p>
          <Button
            onClick={() =>
              navigate('/signup/verify', { state: { email: email.trim() } })
            }
            className="min-h-[52px] text-[17px]"
          >
            {t.haveCode}
          </Button>
        </>
      ) : (
        <form onSubmit={onSubmit} noValidate className="flex flex-col gap-4">
          <TextField
            id="signup-email"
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
          {missing && (
            <p role="alert" className={alertClass}>
              {copy.login.required}
            </p>
          )}
          {malformed && (
            <p role="alert" className={alertClass}>
              {t.invalidEmail}
            </p>
          )}
          {status === 404 ? (
            <p role="alert" className={alertClass}>
              {t.closed}
            </p>
          ) : status === 429 ? (
            <p role="alert" className={alertClass}>
              {copy.errors.tooManyRequests}
            </p>
          ) : (
            (submit.status === 'error' || submit.status === 'conflict') && (
              <ErrorBanner onRetry={() => void attempt()} />
            )
          )}
          <Button
            type="submit"
            disabled={saving}
            className="min-h-[52px] text-[17px]"
          >
            {t.submit}
          </Button>
          <Link
            to="/signup/verify"
            className="inline-flex min-h-11 items-center self-start text-sm font-bold text-action underline-offset-2 hover:underline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
          >
            {t.haveCode}
          </Link>
        </form>
      )}
    </AuthPageShell>
  )
}
