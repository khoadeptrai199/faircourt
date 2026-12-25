import { copy } from '../copy/en'
import type { GameVisibility } from '../api/types'

// The three "Who can find this game" levels in the order they are shown (Game visibility design section 7).
export type VisibilityOption = {
  level: GameVisibility
  label: string
  hint: string
}

const t = copy.visibility

export const VISIBILITY_OPTIONS: readonly VisibilityOption[] = [
  { level: 'LINK_ONLY', label: t.linkOnly, hint: t.linkOnlyHint },
  { level: 'SIGNED_IN', label: t.signedIn, hint: t.signedInHint },
  { level: 'EVERYONE', label: t.everyone, hint: t.everyoneHint },
]

// Without a venue from the list a game can only be "Link only" (the server refuses the other two).
export function allowedLevels(venueFromList: boolean): GameVisibility[] {
  return venueFromList ? ['LINK_ONLY', 'SIGNED_IN', 'EVERYONE'] : ['LINK_ONLY']
}
