import { copy } from '../../copy/en'
import type { View } from './filters'

const t = copy.discovery

const BUTTON_CLASS =
  'inline-flex min-h-11 min-w-24 items-center justify-center rounded-xl border-2 px-4 text-base font-extrabold focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action'

// List or map of the same games (Game map design section 7); the choice lives in the URL with the filters.
export default function ViewSwitch({
  view,
  onChange,
}: {
  view: View
  onChange: (view: View) => void
}) {
  const options: [View, string][] = [
    ['list', t.viewList],
    ['map', t.viewMap],
  ]
  return (
    <div role="group" aria-label={t.viewLabel} className="flex gap-2">
      {options.map(([value, label]) => (
        <button
          key={value}
          type="button"
          aria-pressed={view === value}
          onClick={() => onChange(value)}
          className={`${BUTTON_CLASS} ${view === value ? 'border-action bg-action text-white' : 'border-ink/55 bg-surface text-ink hover:bg-highlight'}`}
        >
          {label}
        </button>
      ))}
    </div>
  )
}
