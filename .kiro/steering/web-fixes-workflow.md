---
inclusion: fileMatch
fileMatchPattern: "web/**"
---

# Website Fixes and Small Changes: Workflow

> Moved from `ssasr-unified/.kiro/steering` on 2026-12-29 with the website (`ssasr-backend/web`, copied from `ssasr-unified` `36aaa3b`). Paths are relative to `ssasr-backend`. The specs it names stay in `../ssasr/ssasr-unified/.kiro/specs/` as reference.

The owner reports small changes and bug fixes as they go, in chat. They are logged in one running spec, not one spec per fix. Items F-001 to F-008 are in `../ssasr/ssasr-unified/.kiro/specs/ssasr-fixes/` (reference, not changed any more). New items go in `.kiro/specs/web-fixes/` of `ssasr-backend`, starting at F-009; create it with the same three files when the first new item comes.

## Logging an item

- Give each item the next ID (F-001, F-002, ...) and add it to the table and a section in `requirements.md`: type (bug or change), size, the owner's words, decisions taken, and acceptance criteria that a test or check can prove.
- Add its tasks to `tasks.md`. Add a note to `design.md` only for items that need more than a one-line explanation.
- When a request is ambiguous, pick the reading that changes the least, record it as a decision in the item, and tell the owner. Ask first only when the readings lead to clearly different results.

## Size decides the process

| Size | Example | Process |
|---|---|---|
| Small | Label, colour, spacing, typo, one broken link | Log it and fix it straight away |
| Medium | Several components, or a choice between options | Write a short note with options, wait for the owner to pick, then fix |
| Large | A new feature | Its own spec (requirements, design, tasks); the item links to it |

If a small item turns out bigger than it looked, stop and tell the owner before going further.

## Doing the work

- Bugs: reproduce first (a test, or a Playwright check in real Chrome when jsdom cannot show it), fix, and keep the test as a regression test.
- Change only what the item asks. Note anything else as a new item.
- Follow `web-project-structure.md` and the conventions of the earlier specs. Content and page text change only when the item asks for it.

## Checks

- Every item: `npx tsc --noEmit` and `npm test`.
- Layout changes (header, title bar, spacing, content length): `npm run build` and `npm run layout:check`. If the check needs an exception, ask the owner and record the reason in `web/scripts/layout-inventory.json`.
- Do not rebuild or redeploy Docker for fixes. The owner runs the app directly (`npm start` in `web/`, the Vite dev server) to see changes. Only touch Docker if the owner asks.

## Commits

Do not commit or push unless the owner asks. When asked, one commit per item with the ID in the message (for example `F-003: header labels and Research menu`), unless the owner asks for one commit per batch.
