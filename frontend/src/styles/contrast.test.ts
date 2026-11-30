import { describe, expect, it } from 'vitest'

// WCAG 2.2 contrast ratio (relative luminance, sRGB). The token values come from tokens.css itself, so changing a
// token that breaks a pair in use fails this test (responsive + accessibility polish, design section 2).
type Rgb = [number, number, number]

// tokens.css is read as plain text with Node's fs: Vitest returns an empty string for CSS imports (`?raw` too), and
// the project has no @types/node, so the module is fetched through process.getBuiltinModule with a local type.
type NodeFs = { readFileSync: (path: URL, encoding: 'utf8') => string }
const nodeProcess = (
  globalThis as unknown as {
    process: { getBuiltinModule: (id: 'node:fs') => NodeFs }
  }
).process
const tokensCss = nodeProcess
  .getBuiltinModule('node:fs')
  .readFileSync(new URL('./tokens.css', import.meta.url), 'utf8')

function token(name: string): Rgb {
  const match = new RegExp(`--color-${name}: *#([0-9a-fA-F]{6})`).exec(
    tokensCss,
  )
  if (!match) throw new Error(`token ${name} not found in tokens.css`)
  const hex = match[1]
  return [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16)) as Rgb
}

function channel(value: number): number {
  const c = value / 255
  return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
}

function luminance([r, g, b]: Rgb): number {
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
}

function ratio(a: Rgb, b: Rgb): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (hi + 0.05) / (lo + 0.05)
}

// A foreground with opacity (Tailwind `border-ink/55`) painted over a background.
function over(foreground: Rgb, alpha: number, background: Rgb): Rgb {
  return foreground.map((value, i) =>
    Math.round(alpha * value + (1 - alpha) * background[i]),
  ) as Rgb
}

const WHITE: Rgb = [255, 255, 255]
const TEXT = 4.5
const LARGE_OR_NON_TEXT = 3.0

// Input and choice borders use `border-ink/<this>` (non-text contrast needs 3:1 against the surface).
const BORDER_ALPHA = 0.55

describe('colour contrast of the design tokens', () => {
  const pairs: [string, Rgb, Rgb][] = [
    ['ink on background', token('ink'), token('background')],
    ['ink on surface', token('ink'), token('surface')],
    ['white on action', WHITE, token('action')],
    ['action on surface', token('action'), token('surface')],
    ['action on background', token('action'), token('background')],
    ['action on highlight', token('action'), token('highlight')],
    ['action-dark on highlight', token('action-dark'), token('highlight')],
    ['ink on highlight', token('ink'), token('highlight')],
    ['ink on accent', token('ink'), token('accent')],
    ['white on error', WHITE, token('error')],
    ['error on surface', token('error'), token('surface')],
    ['error on error-soft', token('error'), token('error-soft')],
    ['error on background', token('error'), token('background')],
    ['muted on surface', token('muted'), token('surface')],
    ['white on muted', WHITE, token('muted')],
    ['subtle on surface', token('subtle'), token('surface')],
    ['subtle on background', token('subtle'), token('background')],
    ['subtle on disabled', token('subtle'), token('disabled')],
    ['white on action-dark', WHITE, token('action-dark')],
  ]

  it.each(pairs)('%s reaches 4.5:1 for text', (_name, fg, bg) => {
    expect(ratio(fg, bg)).toBeGreaterThanOrEqual(TEXT)
  })

  it('accentOnActionReachesTheLargeTextMinimumOnly', () => {
    const value = ratio(token('accent'), token('action'))

    expect(value).toBeGreaterThanOrEqual(LARGE_OR_NON_TEXT)
    expect(value).toBeLessThan(TEXT)
  })

  it('accentOnSurfaceIsNotUsableAsText', () => {
    expect(ratio(token('accent'), token('surface'))).toBeLessThan(
      LARGE_OR_NON_TEXT,
    )
  })

  it('inputBorderReachesTheNonTextMinimumOnSurfaceAndBackground', () => {
    const ink = token('ink')
    const onSurface = over(ink, BORDER_ALPHA, token('surface'))
    const onBackground = over(ink, BORDER_ALPHA, token('background'))

    expect(ratio(onSurface, token('surface'))).toBeGreaterThanOrEqual(
      LARGE_OR_NON_TEXT,
    )
    expect(ratio(onBackground, token('background'))).toBeGreaterThanOrEqual(
      LARGE_OR_NON_TEXT,
    )
  })

  it('focusOutlineActionOnBackgroundReachesTheNonTextMinimum', () => {
    expect(ratio(token('action'), token('background'))).toBeGreaterThanOrEqual(
      LARGE_OR_NON_TEXT,
    )
  })
})
