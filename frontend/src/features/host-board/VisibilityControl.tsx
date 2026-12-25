import { useCallback, useEffect, useState } from 'react'
import { setVisibility } from '../../api/host'
import type { GameVisibility } from '../../api/types'
import Button from '../../components/Button'
import ConfirmDialog from '../../components/ConfirmDialog'
import { copy } from '../../copy/en'
import { useMutation } from '../../hooks/useMutation'
import { VISIBILITY_OPTIONS } from '../../lib/visibility'

const t = copy.visibility

// "Who can find this game" on the host board (Game visibility design section 7): one button per level, the current one
// pressed (bold with a heavier border, not colour alone). "Everyone" asks first; the other two save at once.
export default function VisibilityControl({
  gameId,
  current,
  open,
  onChanged,
}: {
  gameId: string
  current: GameVisibility
  open: boolean
  onChanged: () => void
}) {
  const [asking, setAsking] = useState(false)
  const save = useCallback(
    (visibility: GameVisibility) => setVisibility({ gameId, visibility }),
    [gameId],
  )
  const change = useMutation(save)
  const status = change.status
  // After a change, or after a 409 (the game closed meanwhile), the board is read again.
  useEffect(() => {
    if (status === 'success' || status === 'conflict') onChanged()
  }, [status, onChanged])

  const choose = (level: GameVisibility) => {
    if (level === current) return
    if (level === 'EVERYONE') setAsking(true)
    else void change.run(level)
  }

  return (
    <div className="mt-1 flex flex-col gap-2">
      <p id={`vis-label-${gameId}`} className="text-base font-bold">
        {t.label}
      </p>
      <div
        role="group"
        aria-labelledby={`vis-label-${gameId}`}
        className="flex flex-col gap-2 md:flex-row md:flex-wrap"
      >
        {VISIBILITY_OPTIONS.map((option) => {
          const pressed = option.level === current
          return (
            <Button
              key={option.level}
              variant="secondary"
              aria-pressed={pressed}
              disabled={status === 'saving' || !open}
              onClick={() => choose(option.level)}
              emphasized={pressed}
            >
              {option.label}
            </Button>
          )
        })}
      </div>
      {status === 'error' && (
        <p role="alert" className="text-base font-bold text-highlight">
          {copy.common.errorTitle}
        </p>
      )}
      <ConfirmDialog
        open={asking}
        title={t.confirmTitle}
        body={t.confirmBody}
        confirmLabel={t.confirmAction}
        cancelLabel={t.confirmCancel}
        onConfirm={() => {
          setAsking(false)
          void change.run('EVERYONE')
        }}
        onCancel={() => setAsking(false)}
      />
    </div>
  )
}
