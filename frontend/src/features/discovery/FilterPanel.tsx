import type { ReactNode } from 'react'
import type { MatchFormat } from '../../api/types'
import { copy } from '../../copy/en'
import { formatVndRange } from '../../lib/money'
import {
  KM_CHOICES,
  PRICE_CHOICES,
  START_TIMES,
  vietnamDay,
  type Filter,
} from './filters'

const t = copy.discovery

export type LocationState = 'off' | 'asking' | 'on' | 'denied'

const SELECT_CLASS =
  'min-h-12 w-full rounded-xl border-2 border-ink/55 bg-surface px-3 text-base text-ink focus-visible:border-action focus-visible:outline-3 focus-visible:outline-offset-1 focus-visible:outline-action/40 disabled:cursor-not-allowed disabled:opacity-60'
const CHIP_CLASS =
  'inline-flex min-h-11 items-center justify-center rounded-xl border-2 px-4 text-base font-extrabold focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action'

// Filters of the Find a game page. Every change goes up as a new Filter; the page keeps it in the URL.
export default function FilterPanel({
  filter,
  areas,
  location,
  onChange,
  onUseLocation,
}: {
  filter: Filter
  areas: string[]
  location: LocationState
  onChange: (next: Filter) => void
  onUseLocation: () => void
}) {
  const today = vietnamDay(0)
  const tomorrow = vietnamDay(1)
  const lastDay = vietnamDay(13)
  const set = (patch: Partial<Filter>) => onChange({ ...filter, ...patch })
  // A day chip toggles: pressing the active one goes back to "no day". Clearing the day clears the start time.
  const pickDay = (day: string) =>
    filter.date === day ? set({ date: '', from: '' }) : set({ date: day })
  const chip = (day: string, label: string) => (
    <button
      type="button"
      aria-pressed={filter.date === day}
      onClick={() => pickDay(day)}
      className={`${CHIP_CLASS} ${filter.date === day ? 'border-action bg-action text-white' : 'border-ink/55 bg-surface text-ink'}`}
    >
      {label}
    </button>
  )
  const formats: [MatchFormat | '', string][] = [
    ['', t.any],
    ['SINGLES', t.singles],
    ['DOUBLES', t.doubles],
  ]

  return (
    <div className="flex flex-col gap-5">
      <Group legend={t.day}>
        <div className="flex flex-wrap gap-2">
          {chip(today, t.today)}
          {chip(tomorrow, t.tomorrow)}
        </div>
        <div className="mt-2 flex flex-col gap-1.5">
          <label htmlFor="fd-day" className="text-sm font-bold">
            {t.pickDay}
          </label>
          <input
            id="fd-day"
            type="date"
            min={today}
            max={lastDay}
            value={filter.date}
            onChange={(e) =>
              e.target.value === ''
                ? set({ date: '', from: '' })
                : set({ date: e.target.value })
            }
            // Chrome does not match :focus-visible while focus is inside a date input's parts, so use :focus here.
            className={`${SELECT_CLASS} focus:border-action focus:outline-3 focus:outline-offset-1 focus:outline-action/40`}
          />
        </div>
      </Group>

      <div className="flex flex-col gap-1.5">
        <label htmlFor="fd-from" className="text-sm font-bold">
          {t.startsAfter}
        </label>
        <select
          id="fd-from"
          value={filter.from}
          // The server needs a day with a start time: choosing a time without a day means "today".
          onChange={(e) =>
            set({
              from: e.target.value,
              date: e.target.value && !filter.date ? today : filter.date,
            })
          }
          className={SELECT_CLASS}
        >
          <option value="">{t.anyTime}</option>
          {START_TIMES.map((time) => (
            <option key={time} value={time}>
              {time}
            </option>
          ))}
        </select>
      </div>

      {areas.length > 0 && (
        <Group legend={t.area}>
          <div className="flex flex-col">
            {areas.map((area) => (
              <label
                key={area}
                className="flex min-h-11 cursor-pointer items-center gap-3 text-base"
              >
                <input
                  type="checkbox"
                  checked={filter.areas.includes(area)}
                  onChange={(e) =>
                    set({
                      areas: e.target.checked
                        ? [...filter.areas, area]
                        : filter.areas.filter((a) => a !== area),
                    })
                  }
                  className="h-5 w-5 shrink-0 accent-action focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-action"
                />
                {area}
              </label>
            ))}
          </div>
        </Group>
      )}

      <Group legend={t.format}>
        <div className="flex flex-wrap gap-2">
          {formats.map(([value, label]) => (
            <label key={value} className="relative flex-1">
              <input
                type="radio"
                name="fd-format"
                checked={filter.format === value}
                onChange={() => set({ format: value })}
                className="peer sr-only"
              />
              <span className="flex min-h-11 min-w-16 cursor-pointer items-center justify-center rounded-xl border-2 border-ink/55 bg-surface px-3 text-base font-extrabold peer-checked:border-action peer-checked:bg-action peer-checked:text-white peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-action">
                {label}
              </span>
            </label>
          ))}
        </div>
      </Group>

      <div className="flex flex-col gap-1.5">
        <label htmlFor="fd-price" className="text-sm font-bold">
          {t.maxPrice}
        </label>
        <select
          id="fd-price"
          value={filter.maxPriceVnd ?? ''}
          onChange={(e) =>
            set({
              maxPriceVnd:
                e.target.value === '' ? null : Number(e.target.value),
            })
          }
          className={SELECT_CLASS}
        >
          <option value="">{t.anyPrice}</option>
          {PRICE_CHOICES.map((price) => (
            <option key={price} value={price}>
              {formatVndRange({ minVnd: price, maxVnd: price })}
            </option>
          ))}
        </select>
      </div>

      <div className="flex flex-col gap-1.5">
        <label htmlFor="fd-km" className="text-sm font-bold">
          {t.distance}
        </label>
        <select
          id="fd-km"
          value={filter.maxKm ?? ''}
          disabled={location !== 'on'}
          onChange={(e) =>
            set({
              maxKm: e.target.value === '' ? null : Number(e.target.value),
            })
          }
          className={SELECT_CLASS}
        >
          <option value="">{t.anyDistance}</option>
          {KM_CHOICES.map((km) => (
            <option key={km} value={km}>
              {t.withinKm(km)}
            </option>
          ))}
        </select>
        <button
          type="button"
          onClick={onUseLocation}
          disabled={location === 'asking' || location === 'on'}
          aria-describedby="fd-location-hint"
          className={`${CHIP_CLASS} mt-1 border-ink bg-surface text-ink hover:bg-highlight disabled:cursor-not-allowed disabled:border-ink/20 disabled:text-muted`}
        >
          {t.useLocation}
        </button>
        <p id="fd-location-hint" className="text-sm text-subtle">
          {t.locationHint}
        </p>
        {location === 'denied' && (
          <p role="status" className="text-sm font-bold">
            {t.locationDenied}
          </p>
        )}
      </div>
    </div>
  )
}

function Group({ legend, children }: { legend: string; children: ReactNode }) {
  return (
    <fieldset className="min-w-0">
      <legend className="mb-1.5 text-sm font-bold">{legend}</legend>
      {children}
    </fieldset>
  )
}
