// "Got a game link?" panel on the home page (F26 Game link box). The field to paste the host's link or code is
// visible from the start (owner change 2026-12-10, replaces the tap-to-open step of the first design). Only the code
// is taken from the text (lib/gameLink.ts) and the app goes to its own route /g/<code>, so pasted text can never lead
// to another site. Nothing is stored and no request is made here.
import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import Button from '../../components/Button'
import TextField from '../../components/TextField'
import { copy } from '../../copy/en'
import { parseGameLink } from '../../lib/gameLink'

export default function GameLinkBox() {
  const navigate = useNavigate()
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)

  function submit(event: FormEvent) {
    event.preventDefault()
    if (text.trim() === '') {
      setError(copy.home.linkEmpty)
      return
    }
    const code = parseGameLink(text, window.location.origin)
    if (code === null) {
      setError(copy.home.linkInvalid)
      return
    }
    navigate(`/g/${encodeURIComponent(code)}`)
  }

  return (
    <section
      aria-labelledby="link-title"
      className="mt-8 rounded-[20px] bg-ink p-4 text-white md:mt-12 md:rounded-[24px] md:p-8"
    >
      <div className="flex items-center gap-3.5 md:gap-6">
        <span
          aria-hidden="true"
          className="flex h-11 w-11 shrink-0 items-center justify-center rounded-[14px] bg-accent text-ink md:h-14 md:w-14 md:rounded-2xl"
        >
          <svg
            viewBox="0 0 24 24"
            className="h-[22px] w-[22px] md:h-7 md:w-7"
            fill="none"
            stroke="currentColor"
            strokeWidth="2.4"
            strokeLinecap="round"
            strokeLinejoin="round"
          >
            <path d="M10 14a4.5 4.5 0 0 0 6.4 0l3-3a4.5 4.5 0 0 0-6.4-6.4l-1 1" />
            <path d="M14 10a4.5 4.5 0 0 0-6.4 0l-3 3a4.5 4.5 0 0 0 6.4 6.4l1-1" />
          </svg>
        </span>
        <div className="min-w-0">
          <h2 id="link-title" className="text-base font-extrabold md:text-xl">
            {copy.home.linkTitle}
          </h2>
          <p className="mt-0.5 text-sm leading-relaxed text-white/85 md:mt-1 md:text-base">
            {copy.home.linkBody}
          </p>
        </div>
      </div>

      <form
        onSubmit={submit}
        noValidate
        className="mt-4 flex flex-col gap-3 md:grid md:grid-cols-[1fr_auto] md:items-end md:gap-x-3"
      >
        <div className="min-w-0 text-white">
          <TextField
            id="game-link"
            label={copy.home.linkLabel}
            value={text}
            onChange={(event) => {
              setText(event.target.value)
              setError(null)
            }}
            type="text"
            inputMode="url"
            autoCapitalize="off"
            autoCorrect="off"
            spellCheck={false}
            autoComplete="off"
            aria-invalid={error !== null}
            aria-describedby={error ? 'game-link-error' : undefined}
            className="w-full min-w-0"
          />
        </div>
        {/* Focus ring white on the dark card: the default green ring is faint there. */}
        <Button
          type="submit"
          className="w-full focus-visible:outline-white! md:w-auto"
        >
          {copy.home.linkOpen}
        </Button>
        {error && (
          <p
            id="game-link-error"
            role="alert"
            className="text-sm font-bold text-white md:col-span-2"
          >
            {error}
          </p>
        )}
      </form>
    </section>
  )
}
