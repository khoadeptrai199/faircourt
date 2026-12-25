import { useCallback, useState, type FormEvent, type ReactNode } from 'react'
import { Navigate, useNavigate } from 'react-router'
import { ApiError } from '../../api/errors'
import { listVenues } from '../../api/discovery'
import { createGame } from '../../api/games'
import type { Venue } from '../../api/types'
import Button from '../../components/Button'
import ErrorBanner from '../../components/ErrorBanner'
import Logo from '../../components/Logo'
import TextField from '../../components/TextField'
import { copy } from '../../copy/en'
import { useAccount } from '../../hooks/useAccount'
import { useAsync } from '../../hooks/useAsync'
import { useMutation } from '../../hooks/useMutation'
import { formatVndRange } from '../../lib/money'
import { formatGameTime } from '../../lib/time'
import { VISIBILITY_OPTIONS, allowedLevels } from '../../lib/visibility'
import {
  FIELD_ORDER,
  endsNextDay,
  initialValues,
  previewPrice,
  toInput,
  toInstants,
  validate,
  type FieldError,
  type FieldErrors,
  type FieldKey,
  type FormValues,
  type PriceText,
} from './gameForm'

const t = copy.createGame
const tv = copy.visibility
const LOGIN_PATH = `/login?next=${encodeURIComponent('/host/games/new')}`

// Where the focus goes for each field (price lines start at their "From" input).
const FOCUS_ID: Record<FieldKey, string> = {
  title: 'cg-title',
  venue: 'cg-venue',
  visibility: 'cg-visibility-LINK_ONLY',
  day: 'cg-day',
  starts: 'cg-starts',
  ends: 'cg-ends',
  minSets: 'cg-minSets',
  male: 'cg-male-min',
  female: 'cg-female-min',
}

function errorText(error: FieldError): string {
  switch (error.kind) {
    case 'required':
      return t.errorRequired
    case 'tooLong':
      return t.errorTooLong(error.max)
    case 'timeWindow':
      return t.errorTimeWindow
    case 'minSets':
      return t.errorMinSets
    case 'price':
      return t.errorPrice
    case 'listedNeedsVenue':
      return t.listedNeedsVenue
    default: {
      const unreachable: never = error
      return unreachable
    }
  }
}

// /host/games/new: any signed-in account posts a game and becomes its host (blueprint section 13; design section 7).
export default function CreateGamePage() {
  const account = useAccount()
  return (
    <div className="min-h-dvh bg-background text-ink">
      <header className="mx-auto flex max-w-[720px] items-center px-5 pt-4 pb-2 md:px-6 md:pt-6 md:pb-3">
        <Logo />
      </header>
      <main className="mx-auto max-w-[720px] px-4 pt-2 pb-12 md:px-6">
        {(() => {
          switch (account.status) {
            case 'loading':
              return (
                <p role="status" className="text-base">
                  {copy.common.loading}
                </p>
              )
            case 'signedOut':
              return <Navigate to={LOGIN_PATH} replace />
            case 'signedIn':
              return <CreateGameForm />
            case 'error':
              return (
                <ErrorBanner error={account.error} onRetry={account.reload} />
              )
            default: {
              const unreachable: never = account
              return unreachable
            }
          }
        })()}
      </main>
    </div>
  )
}

function FieldMessage({ id, error }: { id: string; error?: FieldError }) {
  if (!error) return null
  return (
    <p id={id} className="mt-1 text-sm font-bold text-error">
      {errorText(error)}
    </p>
  )
}

function CreateGameForm() {
  const navigate = useNavigate()
  const [values, setValues] = useState<FormValues>(initialValues)
  const [touched, setTouched] = useState<Partial<Record<FieldKey, boolean>>>({})
  const [submitted, setSubmitted] = useState(false)
  const create = useMutation(createGame)
  const loadVenues = useCallback(
    (signal: AbortSignal) => listVenues(signal),
    [],
  )
  const venues = useAsync(loadVenues)
  // The list is optional: while it loads, when it is empty or when it fails, only "Other venue" is offered.
  const venueList = venues.status === 'success' ? venues.data.venues : []

  const errors: FieldErrors = validate(values)
  const shown = (key: FieldKey): FieldError | undefined =>
    submitted || touched[key] ? errors[key] : undefined
  const saving = create.status === 'saving'
  // The session ended while the host filled the form: sign in again, then come back here.
  const signedOut =
    create.status === 'error' &&
    create.error instanceof ApiError &&
    create.error.status === 401

  const set = <K extends keyof FormValues>(key: K, value: FormValues[K]) =>
    setValues((current) => ({ ...current, [key]: value }))
  const blur = (key: FieldKey) =>
    setTouched((current) => ({ ...current, [key]: true }))
  const setPrice = (
    line: 'male' | 'female',
    part: keyof PriceText,
    v: string,
  ) =>
    setValues((current) => ({
      ...current,
      [line]: { ...current[line], [part]: v },
    }))

  const submit = async () => {
    setSubmitted(true)
    const firstInvalid = FIELD_ORDER.find((key) => errors[key])
    if (firstInvalid) {
      document.getElementById(FOCUS_ID[firstInvalid])?.focus()
      return
    }
    const input = toInput(values)
    if (!input) return
    const created = await create.run(input)
    if (created) navigate(`/host/games/${created.gameId}`)
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    void submit()
  }

  const describe = (key: FieldKey, extra?: string) => {
    const ids = [extra, shown(key) ? `cg-${key}-error` : undefined].filter(
      Boolean,
    )
    return ids.length > 0 ? ids.join(' ') : undefined
  }

  if (signedOut) return <Navigate to={LOGIN_PATH} replace />

  const nextDay = endsNextDay(values)
  const instants = toInstants(values)

  return (
    <form onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
      <fieldset disabled={saving} className="flex min-w-0 flex-col gap-5">
        <div>
          <h1 className="text-[28px] font-black tracking-tight md:text-4xl">
            {t.title}
          </h1>
          <p className="mt-2 text-base text-muted">{t.intro}</p>
        </div>

        <div>
          <TextField
            id="cg-title"
            label={t.titleLabel}
            value={values.title}
            autoComplete="off"
            aria-invalid={shown('title') ? true : undefined}
            aria-describedby={describe('title', 'cg-title-help')}
            onChange={(e) => set('title', e.target.value)}
            onBlur={() => blur('title')}
          />
          <p id="cg-title-help" className="mt-1 text-sm text-subtle">
            {t.titleHelp}
          </p>
          <FieldMessage id="cg-title-error" error={shown('title')} />
        </div>

        <VenueFields
          values={values}
          venues={venueList}
          error={shown('venue')}
          visibilityError={shown('visibility')}
          describe={describe}
          set={set}
          onBlur={() => blur('venue')}
        />

        <div>
          <TextField
            id="cg-day"
            type="date"
            className={DATE_TIME_FOCUS}
            label={t.dayLabel}
            value={values.day}
            aria-invalid={shown('day') ? true : undefined}
            aria-describedby={describe('day')}
            onChange={(e) => set('day', e.target.value)}
            onBlur={() => blur('day')}
          />
          <FieldMessage id="cg-day-error" error={shown('day')} />
        </div>

        <div>
          <div className="grid grid-cols-2 gap-3">
            <TextField
              id="cg-starts"
              type="time"
              className={DATE_TIME_FOCUS}
              label={t.startsLabel}
              value={values.starts}
              aria-invalid={shown('starts') ? true : undefined}
              aria-describedby={describe('starts')}
              onChange={(e) => set('starts', e.target.value)}
              onBlur={() => blur('starts')}
            />
            <TextField
              id="cg-ends"
              type="time"
              className={DATE_TIME_FOCUS}
              label={t.endsLabel}
              value={values.ends}
              aria-invalid={shown('ends') ? true : undefined}
              aria-describedby={describe(
                'ends',
                nextDay ? 'cg-ends-next-day' : undefined,
              )}
              onChange={(e) => set('ends', e.target.value)}
              onBlur={() => blur('ends')}
            />
          </div>
          {nextDay && (
            <p id="cg-ends-next-day" className="mt-1 text-sm text-subtle">
              {t.endsNextDay}
            </p>
          )}
          <FieldMessage id="cg-starts-error" error={shown('starts')} />
          <FieldMessage id="cg-ends-error" error={shown('ends')} />
        </div>

        <RadioGroup legend={t.courtsLabel}>
          {[1, 2, 3, 4].map((n) => (
            <RadioButton
              key={n}
              name="cg-courts"
              label={String(n)}
              checked={values.courtCount === n}
              onSelect={() => set('courtCount', n)}
            />
          ))}
        </RadioGroup>

        <RadioGroup legend={t.formatLabel}>
          <RadioButton
            name="cg-format"
            label={copy.publicGame.formatDoubles}
            checked={values.matchFormat === 'DOUBLES'}
            onSelect={() => set('matchFormat', 'DOUBLES')}
          />
          <RadioButton
            name="cg-format"
            label={copy.publicGame.formatSingles}
            checked={values.matchFormat === 'SINGLES'}
            onSelect={() => set('matchFormat', 'SINGLES')}
          />
        </RadioGroup>

        <div>
          <TextField
            id="cg-minSets"
            type="number"
            inputMode="numeric"
            min={1}
            max={20}
            label={t.minSetsLabel}
            value={values.minSets}
            aria-invalid={shown('minSets') ? true : undefined}
            aria-describedby={describe('minSets', 'cg-minSets-help')}
            onChange={(e) => set('minSets', e.target.value)}
            onBlur={() => blur('minSets')}
          />
          <p id="cg-minSets-help" className="mt-1 text-sm text-subtle">
            {t.minSetsHelp}
          </p>
          <FieldMessage id="cg-minSets-error" error={shown('minSets')} />
        </div>

        <fieldset className="flex min-w-0 flex-col gap-3">
          <legend className="text-sm font-bold">{t.priceLabel}</legend>
          <p id="cg-price-help" className="text-sm text-subtle">
            {t.priceHelp}
          </p>
          {(['male', 'female'] as const).map((line) => (
            <div key={line}>
              <p className="mb-1.5 text-sm font-bold">
                {line === 'male' ? t.priceMen : t.priceWomen}
              </p>
              <div className="grid grid-cols-2 gap-3">
                <TextField
                  id={`cg-${line}-min`}
                  type="number"
                  min={0}
                  inputMode="numeric"
                  label={t.priceFrom}
                  value={values[line].min}
                  aria-invalid={shown(line) ? true : undefined}
                  aria-describedby={describe(line, 'cg-price-help')}
                  onChange={(e) => setPrice(line, 'min', e.target.value)}
                  onBlur={() => blur(line)}
                />
                <TextField
                  id={`cg-${line}-max`}
                  type="number"
                  min={0}
                  inputMode="numeric"
                  label={t.priceTo}
                  value={values[line].max}
                  aria-invalid={shown(line) ? true : undefined}
                  aria-describedby={describe(line, 'cg-price-help')}
                  onChange={(e) => setPrice(line, 'max', e.target.value)}
                  onBlur={() => blur(line)}
                />
              </div>
              <FieldMessage id={`cg-${line}-error`} error={shown(line)} />
            </div>
          ))}
        </fieldset>

        {instants && (
          <Preview
            values={values}
            startsAt={instants.startsAt}
            endsAt={instants.endsAt}
          />
        )}

        <SubmitResult status={create.status} />

        <Button type="submit" disabled={saving} className="min-h-12 w-full">
          {saving ? t.saving : t.submit}
        </Button>
      </fieldset>
    </form>
  )
}

function Preview({
  values,
  startsAt,
  endsAt,
}: {
  values: FormValues
  startsAt: string
  endsAt: string
}) {
  const time = formatGameTime(startsAt, endsAt)
  const format =
    values.matchFormat === 'DOUBLES'
      ? copy.publicGame.formatDoubles
      : copy.publicGame.formatSingles
  const parts = [
    time.day,
    `${time.start}–${time.end}`,
    `${values.courtCount} ${copy.publicGame.courtWord(values.courtCount)}`,
    format,
  ]
  const men = previewPrice(values.male)
  const women = previewPrice(values.female)
  if (men) parts.push(`${copy.publicGame.priceMale} ${formatVndRange(men)}`)
  if (women) {
    parts.push(`${copy.publicGame.priceFemale} ${formatVndRange(women)}`)
  }
  return (
    <p
      aria-live="polite"
      className="rounded-[18px] bg-highlight px-4 py-3 text-base font-bold"
    >
      {parts.join(' · ')}
    </p>
  )
}

function RadioGroup({
  legend,
  children,
}: {
  legend: string
  children: ReactNode
}) {
  return (
    <fieldset className="min-w-0">
      <legend className="mb-1.5 text-sm font-bold">{legend}</legend>
      <div className="flex flex-wrap gap-2">{children}</div>
    </fieldset>
  )
}

function RadioButton({
  name,
  label,
  checked,
  onSelect,
}: {
  name: string
  label: string
  checked: boolean
  onSelect: () => void
}) {
  return (
    <label className="relative flex-1">
      <input
        type="radio"
        name={name}
        checked={checked}
        onChange={onSelect}
        className="peer sr-only"
      />
      <span className="flex min-h-12 min-w-14 cursor-pointer items-center justify-center gap-2 rounded-xl border-2 border-ink/55 bg-surface px-4 text-base font-extrabold peer-checked:border-action peer-checked:bg-action peer-checked:text-white peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-action peer-disabled:cursor-not-allowed peer-disabled:opacity-60">
        {checked && (
          <svg
            viewBox="0 0 24 24"
            className="h-5 w-5 shrink-0"
            fill="none"
            stroke="currentColor"
            strokeWidth="3"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
          >
            <path d="m5 12.5 4.5 4.5L19 7" />
          </svg>
        )}
        {label}
      </span>
    </label>
  )
}

// Result of the last submit, rendered from the mutation status (conventions, section 16). The "Create game" button is
// the retry, so the banner has no Retry button (design section 7).
function SubmitResult({
  status,
}: {
  status: 'idle' | 'saving' | 'success' | 'conflict' | 'error'
}) {
  switch (status) {
    case 'idle':
    case 'saving':
    case 'success':
    case 'conflict':
      // saving: the button text says it; success: the page navigates away; conflict: the server sends no 409 here.
      return null
    case 'error':
      return (
        <div
          role="alert"
          className="flex items-center gap-3 rounded-[20px] border-2 border-error bg-surface p-4"
        >
          <span
            aria-hidden="true"
            className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-error-soft text-error"
          >
            <svg
              viewBox="0 0 24 24"
              className="h-[22px] w-[22px]"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.4"
              strokeLinecap="round"
              strokeLinejoin="round"
            >
              <path d="M12 3 2.5 20h19z" />
              <path d="M12 10v4" />
              <path d="M12 17.5v.01" />
            </svg>
          </span>
          <p className="text-base font-extrabold text-error">{t.errorFailed}</p>
        </div>
      )
    default: {
      const unreachable: never = status
      return unreachable
    }
  }
}

// Chrome does not match :focus-visible inside date and time parts, so plain :focus gets the same ring.
const DATE_TIME_FOCUS =
  'focus:border-action focus:outline-3 focus:outline-offset-1 focus:outline-action/40'

// Venue picker (venues grouped by area) with "Other venue" that keeps the free-text field, plus the Who can find this game
// radio group, wider levels enabled only with a venue from the list (Game visibility, design section 7).
function VenueFields({
  values,
  venues,
  error,
  visibilityError,
  describe,
  set,
  onBlur,
}: {
  values: FormValues
  venues: Venue[]
  error?: FieldError
  visibilityError?: FieldError
  describe: (key: FieldKey, extra?: string) => string | undefined
  set: <K extends keyof FormValues>(key: K, value: FormValues[K]) => void
  onBlur: () => void
}) {
  const fromList = values.venueId !== ''
  const areas = [...new Set(venues.map((v) => v.area))].sort()
  const choose = (venueId: string) => {
    set('venueId', venueId)
    if (venueId === '') set('visibility', 'LINK_ONLY')
  }
  return (
    <>
      {venues.length > 0 && (
        <div className="flex flex-col gap-1.5">
          <label htmlFor="cg-venueId" className="text-sm font-bold">
            {t.venueFromList}
          </label>
          <select
            id="cg-venueId"
            value={values.venueId}
            onChange={(e) => choose(e.target.value)}
            className="min-h-12 w-full rounded-xl border-2 border-ink/55 bg-surface px-3 text-base text-ink focus-visible:border-action focus-visible:outline-3 focus-visible:outline-offset-1 focus-visible:outline-action/40"
          >
            {areas.map((area) => (
              <optgroup key={area} label={area}>
                {venues
                  .filter((v) => v.area === area)
                  .map((v) => (
                    <option key={v.venueId} value={v.venueId}>
                      {v.name}
                    </option>
                  ))}
              </optgroup>
            ))}
            <option value="">{t.otherVenue}</option>
          </select>
        </div>
      )}

      {!fromList && (
        <div>
          <TextField
            id="cg-venue"
            label={venues.length > 0 ? t.venueName : t.venueLabel}
            value={values.venue}
            autoComplete="off"
            aria-invalid={error ? true : undefined}
            aria-describedby={describe('venue')}
            onChange={(e) => set('venue', e.target.value)}
            onBlur={onBlur}
          />
          <FieldMessage id="cg-venue-error" error={error} />
        </div>
      )}

      <fieldset
        className="flex min-w-0 flex-col gap-2"
        aria-describedby={describe('visibility', 'cg-visibility-note')}
      >
        <legend className="mb-1 text-sm font-bold">{tv.label}</legend>
        {VISIBILITY_OPTIONS.map((option) => {
          const id = `cg-visibility-${option.level}`
          const allowed = allowedLevels(fromList).includes(option.level)
          return (
            <label
              key={option.level}
              htmlFor={id}
              className={`flex min-h-11 items-start gap-3 rounded-xl border-2 px-3 py-2 ${
                values.visibility === option.level
                  ? 'border-ink bg-surface'
                  : 'border-ink/20'
              } ${allowed ? 'cursor-pointer' : 'cursor-not-allowed text-muted'}`}
            >
              <input
                id={id}
                type="radio"
                name="cg-visibility"
                value={option.level}
                checked={values.visibility === option.level}
                disabled={!allowed}
                aria-describedby={
                  allowed
                    ? `${id}-hint`
                    : `${id}-hint cg-visibility-needs-venue`
                }
                onChange={() => set('visibility', option.level)}
                className="mt-0.5 h-5 w-5 shrink-0 accent-action focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action disabled:cursor-not-allowed"
              />
              <span className="flex flex-col">
                <span className="text-base font-bold">{option.label}</span>
                <span id={`${id}-hint`} className="text-sm text-subtle">
                  {option.hint}
                </span>
              </span>
            </label>
          )
        })}
        {!fromList && (
          <p id="cg-visibility-needs-venue" className="text-sm text-subtle">
            {t.listedNeedsVenue}
          </p>
        )}
        <p id="cg-visibility-note" className="text-sm text-subtle">
          {tv.joinNote}
        </p>
        <FieldMessage id="cg-visibility-error" error={visibilityError} />
      </fieldset>
    </>
  )
}
