---
inclusion: fileMatch
fileMatchPattern: "web/**"
---

# Website (web/): Project Structure

> Moved from `ssasr-unified/.kiro/steering` on 2026-12-29 with the website (`ssasr-backend/web`, copied from `ssasr-unified` `36aaa3b`). Paths are relative to `ssasr-backend`. The specs it names stay in `../ssasr/ssasr-unified/.kiro/specs/` as reference.

One React app that merges the former `ssasr-main` (WordPress conversion of ssasr.org) and `ssasr-biophoton` (research, collaboration and funding site).

## Stack

React 18, MUI 5, react-router-dom 6 (`createBrowserRouter`), Vite 5, Vitest 2, TypeScript (strict). Embla Carousel for carousels. No JavaScript source files.

## Scripts

Run from `web/`.

| Command | Purpose |
|---|---|
| `npm start` | Vite dev server |
| `npm run build` | `tsc --noEmit` then `vite build` |
| `npm test` | `vitest --run` (all tests, one config) |

## Layout

```
web/src/
  data/                 plain data, no JSX (main-app content)
    biophoton/          BioPhoton content: navigation, news, researchers, publications, facilities, ...
  components/           reusable components (main app)
    biophoton/          BioPhoton components (PageShell, ResearcherCard, EvidenceMaturityLabel, ...)
  pages/                one component per route (main app)
    biophoton/          BioPhoton pages; BiophotonHomePage plus 52 sub-pages
  router/               routes.tsx, biophotonRoutes.tsx (routes built from data/biophoton/navigation.ts)
  theme/theme.ts        the single MUI theme
  __tests__/biophoton/  tests ported from the BioPhoton project
web/public/ssasr-images/    BioPhoton photographs (served at /ssasr-images/...)
web/assets/images/          main-app photographs (served by the siteImages Vite plugin)
```

## URLs

- Main-app URLs are unchanged (`/`, `/about`, `/members`, `/research-projects`, `/research-team`, `/publications`, `/current-research`, `/gallery`, `/contact`, and the three Current Research sub-pages).
- BioPhoton pages live under `/biophoton`. The home page is `/biophoton`; sub-pages are `/biophoton/<section>/<page>`; a section root redirects to its first sub-page.
- `/about`, `/research-projects`, `/publications`, `/contact` stay on the main-app pages.

## Conventions

- Adding a BioPhoton page: add an item to `web/src/data/biophoton/navigation.ts` and a matching `web/src/pages/biophoton/<Component>.tsx`. The route and the menu entry follow from the data. A missing component throws when routes are built, and a test covers it.
- Components under `components/` receive content through props and never import from `data/`. BioPhoton pages never import other pages.
- Use the shared theme (`web/src/theme/theme.ts`). Do not add a second theme or hard-code the old BioPhoton colours.
- Page headings use `PageTitle` (via `PageShell` for BioPhoton pages) and `SectionTitle`.
- Images carry a `copyrightCleared` flag in the BioPhoton data. Only cleared images are rendered.

## Content rules (claim control)

These terms (the Claim_List) need documented evidence before they appear in visitor text: diagnostic, clinical, commercial, validated, patent, breakthrough, revolutionary, AI-powered, non-invasive, early detection, investor return, guaranteed. "Breakthrough" and "revolutionary" are avoided, and outcomes are never guaranteed. `web/src/__tests__/claims.sourceScan.test.ts` enforces this: a new use needs an entry with its reason or source in `web/src/__tests__/claims.allowList.ts`. Do not imply translation readiness before validation is documented. Technology pages carry an Evidence Maturity label (scale 1 to 8). Items marked "verify" in the data (for example ORCID values) are for the content owner to confirm and must not be changed by code tasks.

## More context

Legacy notes from the BioPhoton project are in `.kiro/steering/web-biophoton-project-notes.md` (manual inclusion). Requirements: `../ssasr/ssasr-unified/.kiro/specs/ssasr-unified-site/requirements.md`. The combined requirements document is `../ssasr/REQUIREMENTS.md`. The backend conventions are in `project-structure.md` of this folder; do not apply them to `web/`, or these to the backend.

There is no Dockerfile or nginx here: the backend serves the website, and the image is built from `ssasr-backend` (spec `.kiro/specs/ssasr-single-image-and-layout`).
