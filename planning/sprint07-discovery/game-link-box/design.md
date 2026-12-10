# F26 design — Game link box

Status: `APPROVED` (2026-12-10, by owner: "duyệt thiết kế, viết kế hoạch"; D-1…D-4 taken as recommended)

> **Change 2026-12-10 (owner, after the build, UI only): the field is visible from the start.** There is no tap-to-open step: the "Got a game link?" card shows its heading, sentence, the field "Game link or code" and the "Open" button at all times. Everything below that talks about tapping the panel, an open/closed state, `aria-expanded`/`aria-controls`, or focus moving into the field on open is replaced by this: no toggle, no autofocus on page load (the home page must not steal focus or raise the phone keyboard), the heading is a plain `<h2>`. Parser, copy, safety rules and layout are unchanged. Test cases TC-07, TC-10, TC-11 are run without the tap step; "closed card" checks in TC-11 and TC-12 become "field visible from the start" and "no autofocus". Recorded in [implement.md](implement.md).

## 1. Summary

Now: the home page has a dark panel "Got a game link? Open the link from your host's message to see tonight's game and check in." It is text only. A visitor who copied the host's link has to paste it into the browser address bar by hand.

After: the panel is tappable. Tapping it opens a text box ("Game link or code"). The visitor pastes the link or the short code and taps "Open" (or presses Enter); the app goes to that game's public page `/g/CODE`. Text that is not a game link of this site shows an error and nothing happens.

Why it is safe: a pure helper takes only the **code** out of the pasted text. The app then navigates to its **own** route `/g/<code>`. The pasted text is never used as a destination, so another site, `javascript:` and similar cannot be opened (no open redirect).

Faster / slower / risk: no extra network request (the check is in the browser); the only new risk is a wrong parse, covered by the Vitest cases in §9.

Reused: `TextField`, `Button`, `useNavigate` (react-router), the existing public page "Game not found" state for a well-formed but unknown code. New: `frontend/src/lib/gameLink.ts` (+ test) and the open/close behaviour of the panel.

## 2. Blueprint references

- §3: "View public game page (time, venue, number of courts, basic status)": anyone with the link.
- §13: public code, e.g. `FRI7Q2K9`; the code opens only the read-only summary and never authenticates anyone.
- §16: route `/g/:publicCode`; 44px targets; real `<button>`/`<a>`, visible focus, labels.
- §17: "Phone layout works at 320px+".

Blueprint is silent on a paste box; it is a roadmap item (L-29, owner 2026-12-10), frontend only.

## 3. API contract

None. No route is added or changed. The paste box makes no request itself; the next page loads `GET /api/v1/public/games/{publicCode}` as it does today.

## 4. Data and transactions

None. No migration. Nothing is stored (no localStorage, no cookie); the pasted text lives only in the input while the panel is open.

## 5. Domain rules (what the helper accepts)

`parseGameLink(input: string, origin: string): string | null` returns the code or `null`.

1. Trim the input. Empty → `null`.
2. **Code only**: the whole trimmed input is one word of letters and digits, 1–20 characters (the column is `VARCHAR(20)`) → that word, upper-cased. It is not checked against the generator's exact alphabet or length, so a future change of the code format does not break the box; a wrong code ends on the public page's "Game not found".
3. **Link**: otherwise look for a word (split on whitespace) that is a link to a game of this site, and use the first one found (D-1):
   - a relative path (`/g/CODE`) or an absolute URL, resolved against the site origin;
   - the resolved origin must equal the site origin (so `https://other.site/g/CODE`, `//other.site/g/CODE`, `https://this.site@other.site/g/CODE` and `javascript:` are all rejected);
   - the path must be `/g/<code>` with an optional trailing `/` or `/join`; query string and `#` are ignored; `<code>` follows rule 2.
4. Several words with no link, or a link that is not a game page (`/login`, `/g/`, `/host/games/…`) → `null`.

Upper-casing: codes are generated in upper case (§13 example). Whether the public lookup is case-sensitive is **not verified**; the helper upper-cases so a code typed in lower case still works. Checked in `implement.md` before the case is promised.

Edge cases written as tests: leading/trailing spaces and line breaks, a message with text before and after the link, a link with `?utm=…`, `/g/CODE/join`, mixed case, a code with `0`/`O` (accepted by rule 2, not found later), 21 characters, empty, only spaces, foreign origin, userinfo trick, `javascript:alert(1)`, `data:` URL, `http://localhost:9091/g/ABC` when the site origin is `http://localhost:9091`.

## 6. Backend components

None.

## 7. Frontend

- Route: `/` (home), no new route. Data request: none.
- Components:
  - `features/home/HomePage.tsx`: the "link" `<section>` is split into a small component `GameLinkBox` in the same feature folder (`features/home/GameLinkBox.tsx`), same dark card and icon. The heading row becomes a real `<button type="button">` with `aria-expanded` and `aria-controls`; the closed state looks as it does today. (HomePage is already about 280 lines; the box has its own state, so it gets its own file.)
  - Open state: below the existing text, a `<form>` with `TextField` (label "Game link or code", `type="text"`, `inputMode="url"`, `autoCapitalize="off"`, `autoCorrect="off"`, `spellCheck={false}`, `autoComplete="off"`) and a `Button` "Open". On open, focus moves into the field. Tap on the heading again closes it and clears the text and error.
  - Error: `<p role="alert">` under the field, field gets `aria-invalid` and `aria-describedby`. Cleared when the text changes.
  - Submit: `parseGameLink(text, window.location.origin)`; code → `navigate('/g/' + encodeURIComponent(code))`; `null` → error, no navigation.
- New: `frontend/src/lib/gameLink.ts` (pure, no React) and `gameLink.test.ts` (Vitest, existing dev dependency, OD-08).
- States: closed / open / open with error. No loading state (no request); no saving state (navigation is immediate).
- Layout 320–767px: card stays one column; the form stacks (field full width, "Open" full width below it, ≥ 44px). 768px+: field and "Open" on one row next to the existing icon column. Long pasted text scrolls inside the field (an `<input>`), so it cannot widen the page (lesson from F25).
- Closed by default, so the home page looks as it does now until the visitor taps.

### Copy

Existing text is kept: heading "Got a game link?" and the sentence under it. The sentence is hard-coded in `HomePage.tsx` today; moving the two strings into `copy/en.ts` (same words) is part of this feature so the box does not add a second place for them.

| Key | Text | Source (§ quote) or NEW | Approved |
|---|---|---|---|
| `home.linkTitle` | Got a game link? | existing text (moved, unchanged) | yes (approved with Look and feel) |
| `home.linkBody` | Open the link from your host's message to see tonight's game and check in. | existing text (moved, unchanged) | yes (approved with Look and feel) |
| `home.linkLabel` | Game link or code | NEW | no |
| `home.linkOpen` | Open | NEW | no |
| `home.linkEmpty` | Paste the link or code from your host. | NEW | no |
| `home.linkInvalid` | This is not a link to a FairCourt game. | NEW | no |

No placeholder text is proposed (a placeholder example would be invented content and disappears when typing).

## 8. Security and privacy checklist

- [x] No identity, route, response, cookie or CORS change; no request made by the box
- [x] No open redirect: only a code leaves the helper; the destination is always `/g/<encoded code>` inside the app (tests: other origin, `//host`, userinfo trick, `javascript:`, `data:`)
- [x] Nothing stored: no localStorage, cookie or log of the pasted text
- [x] The public code never authenticates anyone (§3, §12); the box gives no more access than opening the link
- [x] No new dependency, route, file type or config (two source files + one test file + one component file)
- [ ] Browser check that no request is sent when the text is rejected (TC-08)

## 9. Test plan

| TC | Covers | Case (given / when / then) | Layer |
|---|---|---|---|
| TC-01 | AC-01 | Given origin `http://localhost:9091`, when the input is `http://localhost:9091/g/ABCD2345`, then the code `ABCD2345` | Vitest |
| TC-02 | AC-01 | Given the same origin, when the input is `/g/ABCD2345`, `/g/ABCD2345/`, `/g/ABCD2345/join`, `/g/ABCD2345?x=1#y`, then each gives `ABCD2345` | Vitest |
| TC-03 | AC-01 | Given a code alone: `ABCD2345`, `  abcd2345 \n`, then `ABCD2345` for both | Vitest |
| TC-04 | AC-01 (D-1) | Given a chat message `Join us tonight: http://localhost:9091/g/ABCD2345 see you!`, then `ABCD2345` | Vitest |
| TC-05 | AC-02 | Given `https://evil.example/g/ABCD2345`, `//evil.example/g/ABCD2345`, `http://localhost:9091@evil.example/g/ABCD2345`, `javascript:alert(1)`, `data:text/html,x`, then `null` for each | Vitest |
| TC-06 | AC-02 | Given `''`, `'   '`, `'hello there'`, `/login`, `/g/`, `/host/games/123`, a 21-character word, then `null` for each | Vitest |
| TC-07 | AC-01 | Given the home page in real Chrome, when the visitor taps "Got a game link?", types the demo game's public code (read from `docker compose logs playmatch-service`) and taps "Open", then the URL is `/g/<code>` and the public page shows the game | browser |
| TC-08 | AC-02 | Given the box is open, when `https://evil.example/g/X` is submitted, then the error text shows, the URL stays `/`, and the network log has no new request | browser |
| TC-09 | AC-02 | Given a well-formed but unknown code `ZZZZZZZZ`, when submitted, then `/g/ZZZZZZZZ` shows "Game not found" (existing state) | browser |
| TC-10 | AC-03 | Given the home page at 320, 375, 768, 1280 px, with the box open and a 300-character text pasted, then no horizontal scroll, "Open" and the field ≥ 44px high | browser |
| TC-11 | AC-03 | Given keyboard only: Tab to the heading button, Enter opens, focus is in the field, type, Enter submits, Esc is not needed; error is read by a screen reader (`role="alert"`); focus ring visible on every control | browser (manual check, assertions on `document.activeElement` and ARIA attributes) |
| TC-12 | AC-04 | Given the change, when the signed-out and signed-in home pages are re-checked, then "Find a game", "Games you host" and "How it works" are unchanged | browser |
| TC-13 | AC-04 | Given the change, when `bash scripts/precommit.sh` runs with the stack up, then `PIPELINE OK` | pipeline |
| TC-14 | AC-01 | Before relying on lower-case input, check whether `GET /public/games/{code in lower case}` finds the game; record the result in `implement.md` (decides whether upper-casing is needed or only harmless) | HTTP |

Oracle: TC-01…TC-06 from §5 of this design (agent-derived from the approved rules, to be confirmed at Gate 2); TC-07…TC-12 from the AC; TC-14 from the running service.

## 10. Open decisions and assumptions

| ID | Question | Options | Recommendation |
|---|---|---|---|
| D-1 (DECIDED (b), 2026-12-10) | What does the box accept? | (a) Only a clean link or a code alone. (b) Also a chat message that contains a link (the first link of this site in it is used; a message with no link is rejected) | (b): hosts often forward the whole message from Zalo or Messenger, and copying only the link on a phone is fiddly; the safety rule (same site origin, `/g/<code>` path) is the same |
| D-2 (DECIDED (a), 2026-12-10) | A pasted `/g/CODE/join` link goes to | (a) the public page `/g/CODE`. (b) the join page `/g/CODE/join` | (a): the public page shows the game and its state (closed, full of info) before check-in, and the Join button leads to the same place; the join page for a closed game would be a worse landing |
| D-3 (DECIDED approved as written, 2026-12-10) | Approve the four new strings and the move of the two existing strings into `copy/en.ts` (§7 Copy) | approve / change wording | approve as written |
| D-4 (DECIDED (a) S07, 2026-12-10) | Placement of this feature | (a) S07 Discovery, which reopens as `ACTIVE` until the feature is `DONE`, as F25 reopened S06 (the box is another way to find a game). (b) A new sprint S08 "Next steps" for L-29…L-40 | (a) for now; S08 is better to create once the second item of ROADMAP §4.1 starts |
| A-1 | Browser checks use a scratch script outside the repo, as in F25; results go to `implement.md` | — | — |
| A-2 | The site origin comes from `window.location.origin`. On staging and production the host's link has the same origin, so it works there without change; a link that uses another domain (for example a future short domain) is rejected until a decision adds it | — | — |

## 11. Out of scope

- Clipboard button ("Paste") or auto-read of the clipboard → not asked; needs a browser permission prompt and a new decision.
- QR code scan → not asked.
- Remembering recent links or codes → not asked (would store data).
- Joining straight from the box → the public page and Join flow stay as they are (F02, F04, F05).
- "Find a game needs an account" → L-30.
