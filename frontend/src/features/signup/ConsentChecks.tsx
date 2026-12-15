import { copy } from '../../copy/en'

type Props = {
  account: boolean
  play: boolean
  disabled: boolean
  onAccount: (value: boolean) => void
  onPlay: (value: boolean) => void
}

// The two required consents (OD-45 = b). Real checkboxes, unticked at load, whole label clickable, at least 44 px.
export default function ConsentChecks({
  account,
  play,
  disabled,
  onAccount,
  onPlay,
}: Props) {
  const t = copy.signupVerify
  const row = 'flex min-h-11 items-start gap-3 text-sm'
  const box = 'mt-0.5 h-6 w-6 shrink-0 accent-action'
  return (
    <fieldset className="flex flex-col gap-3">
      <legend className="mb-2 text-sm font-bold">{t.consentTitle}</legend>
      <label className={row}>
        <input
          type="checkbox"
          className={box}
          checked={account}
          disabled={disabled}
          onChange={(event) => onAccount(event.target.checked)}
        />
        <span>{t.consentAccount}</span>
      </label>
      <label className={row}>
        <input
          type="checkbox"
          className={box}
          checked={play}
          disabled={disabled}
          onChange={(event) => onPlay(event.target.checked)}
        />
        <span>{t.consentPlay}</span>
      </label>
    </fieldset>
  )
}
