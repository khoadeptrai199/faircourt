// Takes the game code out of text a visitor pasted into the "Got a game link?" box (F26 design section 5).
// The text is untrusted: only a code is returned, and the caller navigates to its own route /g/<code>, so no
// pasted text can send the visitor to another site (no open redirect). Pure: the site origin is a parameter.

// Code column is VARCHAR(20); the exact generator alphabet and length are not checked here, so a future change
// of the code format keeps working. A wrong code ends on the public page's "Game not found".
const CODE = /^[A-Za-z0-9]{1,20}$/
// /g/<code>, optionally followed by "/" or "/join" (the join link goes to the public page, design D-2).
const GAME_PATH = /^\/g\/([A-Za-z0-9]{1,20})(?:\/(?:join\/?)?)?$/

function codeFromLink(word: string, origin: URL): string | null {
  let url: URL
  try {
    url = new URL(word, origin)
  } catch {
    return null
  }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') return null
  if (url.origin !== origin.origin) return null
  // A link with a user name or password is never a link the app produced.
  if (url.username !== '' || url.password !== '') return null
  const match = GAME_PATH.exec(url.pathname)
  return match ? match[1].toUpperCase() : null
}

// Returns the upper-cased game code, or null when the text is not a code or a link to a game of this site.
export function parseGameLink(input: string, origin: string): string | null {
  const text = input.trim()
  if (text === '') return null
  if (CODE.test(text)) return text.toUpperCase()

  let site: URL
  try {
    site = new URL(origin)
  } catch {
    return null
  }
  // A chat message may hold the link among other words: the first link of this site wins (design D-1).
  for (const word of text.split(/\s+/)) {
    const code = codeFromLink(word, site)
    if (code !== null) return code
  }
  return null
}
