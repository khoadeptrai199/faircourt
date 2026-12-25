import { describe, expect, it } from 'vitest'
import { VISIBILITY_OPTIONS, allowedLevels } from './visibility'

describe('visibility options', () => {
  it('are in order with the approved labels and hints', () => {
    expect(VISIBILITY_OPTIONS).toEqual([
      {
        level: 'LINK_ONLY',
        label: 'Link only',
        hint: 'Not shown in Find a game. Only people you send the link to can open it.',
      },
      {
        level: 'SIGNED_IN',
        label: 'Signed-in players',
        hint: 'Shown in Find a game to people signed in to FairCourt. Anyone with the link can still open it.',
      },
      {
        level: 'EVERYONE',
        label: 'Everyone',
        hint: 'Shown in Find a game to everyone, without signing in.',
      },
    ])
  })

  it('allow only Link only without a venue from the list', () => {
    expect(allowedLevels(false)).toEqual(['LINK_ONLY'])
  })

  it('allow all three levels with a venue from the list', () => {
    expect(allowedLevels(true)).toEqual(['LINK_ONLY', 'SIGNED_IN', 'EVERYONE'])
  })
})
