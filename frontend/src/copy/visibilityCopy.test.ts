import { describe, expect, it } from 'vitest'
import { copy } from './en'

// Game visibility copy approved by the owner 2026-12-22 (design copy table): exact wording, character for character.
describe('game visibility copy', () => {
  it('uses the approved wording', () => {
    expect(copy.visibility).toEqual({
      label: 'Who can find this game',
      linkOnly: 'Link only',
      signedIn: 'Signed-in players',
      everyone: 'Everyone',
      linkOnlyHint:
        'Not shown in Find a game. Only people you send the link to can open it.',
      signedInHint:
        'Shown in Find a game to people signed in to FairCourt. Anyone with the link can still open it.',
      everyoneHint: 'Shown in Find a game to everyone, without signing in.',
      joinNote: 'You still approve every player who asks to join.',
      confirmTitle: 'Show this game to everyone?',
      confirmBody:
        'Anyone can find it in Find a game without signing in. They see the title, venue, time, courts, format and price.',
      confirmAction: 'Show to everyone',
      confirmCancel: copy.hostBoard.cancel,
    })
    expect(copy.visibility.confirmCancel).toBe('Cancel')
    expect(copy.createGame.listedNeedsVenue).toBe(
      'Pick a venue from the list to show this game in Find a game.',
    )
    expect(copy.discovery.signInHintLink + copy.discovery.signInHintRest).toBe(
      'Sign in to see more games.',
    )
  })

  it('no longer holds the old listing keys', () => {
    expect(copy.hostBoard).not.toHaveProperty('listed')
    expect(copy.hostBoard).not.toHaveProperty('listedOn')
    expect(copy.hostBoard).not.toHaveProperty('listedOff')
    expect(copy.createGame).not.toHaveProperty('listed')
    expect(copy.createGame).not.toHaveProperty('listedHint')
  })
})
