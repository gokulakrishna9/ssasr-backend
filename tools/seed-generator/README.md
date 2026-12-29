# Seed generator

Renders every route of the website in `web/` (copied from `ssasr-unified`) in Chrome and writes the CMS seed:

| Output | What it is |
|---|---|
| `src/main/resources/seed/pages.json` | every page with its Tab and Sections (TipTap JSON) |
| `src/main/resources/seed/media.json` and `seed/media/` | the images the Sections use, named by the hash of their content |
| `src/main/resources/seed/routes.json` | the routes of the app (the seed tests check each one has a page) |
| `tools/seed-generator/seed-report.md` | for every page: Sections created, code-driven parts left out, interleaved text, text not covered, notes. **Read this first.** |

The website in `web/` is only read. The app is built into `%TEMP%\ssasr-seed-dist` with its CMS client switched off (`VITE_CMS_ENABLED=false`) and served from there with `vite preview` on port 4180; the browser also refuses every `/api` request. So the generator always reads the built-in pages, even while a backend is running.

## Run it

```
cd tools/seed-generator
npm install
npm run generate                     # all routes (builds the app first)
npm run generate -- --no-build       # reuse the build from the last run
npm run generate -- --pilot          # five pilot pages, written to tools/seed-generator/pilot/
npm run generate -- --only /about,/contact --out some/folder
npm test                             # unit tests of the rules, and of the page reader in real Chrome
```

On Windows behind a proxy that re-signs HTTPS, set `NODE_OPTIONS=--use-system-ca` first.

## How a page is read

1. The page is loaded at 1920x1080 with reduced motion. Everything inside `<main>` is looked at, except the title bar, the breadcrumb and hidden elements.
2. The content is cut into **atoms**. A card (`[data-content-card]`, MUI Card, Paper or Alert) or a leaf `<section>` is one atom. Headings, paragraphs and lists between cards are loose atoms.
3. An atom that is or contains a **code-driven part** is left out as a whole and listed in the report. The parts are the selectors in `code-driven.json`: carousel, gallery, dialog, form control, researcher card (avatar), tabs, chart or media, button. Tables are not code-driven: they become TipTap tables. The code-driven parts stay in React (decision D6).
4. Every other atom is converted to TipTap JSON: paragraphs, headings, bullet and ordered lists, tables, quotes, rules, images, hard breaks, and the marks bold, italic, underline and link. Whitespace is collapsed as a browser collapses it. **Text is never reworded.** A link whose address is not allowed loses the link and keeps its text; an unknown element keeps its text. Both are listed under "Notes".
5. `lib/sections.mjs` cuts atoms into Sections: a card is one Section, loose atoms in a row are one block, and a Section starts at each `h1`/`h2` (which becomes the Section heading). A block that starts with an `h3` to `h6` (a card title) uses it as the heading. Other `h3` stay level 3 and `h4` to `h6` become level 4. A heading-only Section gets one empty paragraph.
6. Placement: Sections before the first code-driven part are TOP, after the last are BOTTOM. Text **between** two code-driven parts is put in BOTTOM and listed as interleaved.
7. Text that no atom covered (and that is not inside a listed code-driven part) is listed as "not covered". It should be empty.

## Changing the result

Edit `code-driven.json` (selectors, in the order the report names them) and run the generator again. **Never edit `pages.json` or `seed-report.md` by hand.**

## Images

An image is mapped to a Media record by its file in `public/ssasr-images` or `assets/images`. Alt text is the one on the page. Caption, credit, `copyrightCleared` and the note come from the data files of `ssasr-unified` when the image is described there; an image that the data files do not describe is **not cleared**. Not cleared images are not shown to Visitors until an ADMIN clears them.

## Importing

`SeedRunner` (backend) reads these files at start-up when `SSASR_SEED=true`. It creates only what is missing and never changes an existing page. See the design document, "Seed Generation".