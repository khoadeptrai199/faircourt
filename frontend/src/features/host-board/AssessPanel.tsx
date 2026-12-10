import { useEffect, useId, useRef, useState } from 'react'
import type { HostBoardPlayer, RecordAssessment } from '../../api/types'
import Button from '../../components/Button'
import ErrorBanner from '../../components/ErrorBanner'
import { copy } from '../../copy/en'
import {
  BAND_OPTIONS,
  NOTE_MAX,
  STATUS_OPTIONS,
  buildAssessment,
  canSave,
  noteLength,
  type AssessStatus,
} from './assess'

const t = copy.hostBoard

// Host-only dialog to set one player's private level (blueprint section 4). Native <dialog> + showModal(): focus
// moves into the dialog, Escape cancels, and closing returns focus to the "Set level" button that opened it.
// Phones: a full-width sheet at the bottom; 768px+: a centered dialog, at most 480px.
export default function AssessPanel({
  player,
  saving,
  conflict,
  failed,
  error,
  onRetry,
  onSave,
  onCancel,
}: {
  player: HostBoardPlayer | null
  saving: boolean
  conflict: boolean
  failed: boolean
  error: unknown
  onRetry: () => void
  onSave: (body: RecordAssessment) => void
  onCancel: () => void
}) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const open = player !== null

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(event) => {
        // Escape must not drop a half-saved form while the request is running.
        if (saving) event.preventDefault()
        else onCancel()
      }}
      className="m-0 mt-auto w-full max-w-none rounded-t-[20px] border-2 border-ink bg-surface p-5 text-ink backdrop:bg-ink/40 md:m-auto md:w-[480px] md:rounded-[20px]"
    >
      {player && (
        <AssessForm
          key={player.attendanceId}
          player={player}
          titleId={titleId}
          saving={saving}
          conflict={conflict}
          failed={failed}
          error={error}
          onRetry={onRetry}
          onSave={onSave}
          onCancel={onCancel}
        />
      )}
    </dialog>
  )
}

function AssessForm({
  player,
  titleId,
  saving,
  conflict,
  failed,
  error,
  onRetry,
  onSave,
  onCancel,
}: {
  player: HostBoardPlayer
  titleId: string
  saving: boolean
  conflict: boolean
  failed: boolean
  error: unknown
  onRetry: () => void
  onSave: (body: RecordAssessment) => void
  onCancel: () => void
}) {
  const [band, setBand] = useState<number | null>(null)
  const [status, setStatus] = useState<AssessStatus | null>(null)
  const [note, setNote] = useState('')
  const noteId = useId()
  const hintId = useId()
  const length = noteLength(note)
  const ok = canSave(band, status, note)

  return (
    <form
      className="flex flex-col gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        if (ok && band !== null && status !== null && !saving) {
          onSave(buildAssessment(player.attendanceId, band, status, note))
        }
      }}
    >
      <h2 id={titleId} className="text-xl font-extrabold">
        {t.assessTitle(player.displayName)}
      </h2>

      <div
        role="radiogroup"
        aria-labelledby={titleId}
        className="flex flex-col gap-2"
      >
        {BAND_OPTIONS.map((option) => (
          <Choice
            key={option.value}
            name="band"
            label={option.label}
            checked={band === option.value}
            disabled={saving}
            onSelect={() => setBand(option.value)}
          />
        ))}
      </div>

      <div
        role="radiogroup"
        aria-label={t.statusLabel}
        className="flex flex-wrap gap-2"
      >
        {STATUS_OPTIONS.map((option) => (
          <Choice
            key={option.value}
            name="status"
            label={option.label}
            checked={status === option.value}
            disabled={saving}
            onSelect={() => setStatus(option.value)}
          />
        ))}
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor={noteId} className="text-base font-extrabold">
          {t.noteLabel}
        </label>
        <p id={hintId} className="text-sm text-muted">
          {t.noteHint}
        </p>
        <textarea
          id={noteId}
          value={note}
          rows={3}
          disabled={saving}
          aria-describedby={hintId}
          onChange={(event) => setNote(event.target.value)}
          className="min-h-11 rounded-xl border-2 border-ink/55 bg-surface p-2 text-base focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
        />
        <p
          className={`text-sm font-bold ${length > NOTE_MAX ? 'text-error' : 'text-muted'}`}
        >
          {t.noteCount(length)}
        </p>
      </div>

      {conflict && (
        <p role="status" className="text-base font-bold text-ink">
          {t.assessConflict}
        </p>
      )}

      {failed && <ErrorBanner error={error} onRetry={onRetry} />}

      <div className="flex flex-wrap justify-end gap-2">
        <Button variant="secondary" onClick={onCancel} disabled={saving}>
          {t.cancel}
        </Button>
        <Button type="submit" disabled={!ok || saving}>
          {saving ? t.saving : t.save}
        </Button>
      </div>
    </form>
  )
}

// One radio option as a large tappable label; the input stays a real radio for keyboard and screen readers.
function Choice({
  name,
  label,
  checked,
  disabled,
  onSelect,
}: {
  name: string
  label: string
  checked: boolean
  disabled: boolean
  onSelect: () => void
}) {
  return (
    <label
      className={`flex min-h-11 cursor-pointer items-center gap-2 rounded-xl border-2 px-3 text-base font-bold focus-within:outline-3 focus-within:outline-offset-2 focus-within:outline-action ${checked ? 'border-action bg-highlight' : 'border-ink/55 bg-surface'}`}
    >
      <input
        type="radio"
        name={name}
        checked={checked}
        disabled={disabled}
        onChange={onSelect}
        className="size-5 accent-action"
      />
      {label}
    </label>
  )
}
