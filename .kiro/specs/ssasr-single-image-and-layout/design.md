# Design Document: One Application and the Page Layout Editor

## Overview

This design implements `requirements.md` of this spec (Requirements 1 to 16, decisions D9 to D26). It builds on the `ssasr-backend` spec and its as-built notes; names such as `SecurityHeadersFilter`, `RichTextValidator`, `PublicBodyAssembler`, `ClaimScanner`, `section_media`, `CmsSections` and `PagePreview` refer to code that exists today.

The work falls into three parts that can be built one after the other:

1. **One application** (Part A). Copy the website into `web/`, let the Backend serve it with the same-site policy, and build one image.
2. **Layout** (Part B, Requirements 8 to 10 and 14). Grid layout, card and tab styles, the built-in layout setting.
3. **Components and files** (Part B, Requirements 11 to 13). The component registries, the four types, video and PDF upload, and the Word and Excel import.

Part 1 changes no behaviour a Visitor sees, except that the lab tour video shows "Video missing" until it is uploaded (Requirement 12.9). Part 2 changes nothing until an Editor changes a layout, because every default is today's look (D17). Part 3 adds new things only.

## Architecture

### Before and after

```
Before:  browser -> TLS proxy -> nginx (ssasr-unified image) -- /api/ --> backend (ssasr-backend image) -> MySQL
                                   \-- website files

After:   browser -> TLS proxy -> app (ssasr-backend image: WebFlux + website files in /app/web) -> MySQL
```

The TLS proxy stays outside the container (D10). It must pass `Host` and `X-Forwarded-Proto`, because the cross-site check and HSTS depend on the public origin (see "Same site only").

### Repository layout after the copy

```
ssasr-backend/
  src/                      backend (unchanged layout; new packages below)
  web/                      the website, copied from ssasr-unified 36aaa3b (Requirement 1)
    src/ public/ assets/ scripts/ index.html package.json package-lock.json tsconfig.json vite.config.ts LICENSE
  tools/seed-generator/     reads ../../web instead of ../../../ssasr/ssasr-unified
  Dockerfile                three stages: web, build, run
  docker-compose.yml        development: MySQL and the backend (no website)
  docker-compose.site.yml   the site: MySQL and the one app
  .kiro/steering/           backend steering, plus the website steering moved from ssasr-unified
```

New backend packages, following the existing package-by-feature rule:

| Package | Holds |
|---|---|
| `com.ssasr.cms.site` | `WebsiteProperties`, `WebsiteFiles`, `IndexHtml`, `WebsiteRouter`, `WebsiteHeadersFilter`, `CrossSiteWriteFilter` |
| `com.ssasr.cms.component` | `ComponentType`, `ComponentRegistry`, `ConfigSchema` and its field specs, `ComponentValidator`, `PublicComponentAssembler`, and one class per type (`CarouselComponent`, `VideoComponent`, `DataTableComponent`, `PdfComponent`) |
| `com.ssasr.cms.media` (extended) | `MediaKind`, `FileSniffer` (video and PDF), `StreamingUpload`, the key lookup |
| `com.ssasr.cms.page` (extended) | `SectionLayout`, `CardStyle`, `TabStyle`, `BuiltInLayout` |

## Part A: One Application

### Copying the website (Requirement 1)

One commit adds `web/` with the files of Requirement 1.1 from `ssasr-unified` at `36aaa3b`, with the message "Copy the website from ssasr-unified 36aaa3b". Line endings stay as they are in that repository (CRLF in the working tree through `core.autocrlf`). No other change goes into that commit, so the copy can be compared file by file with the source.

Changes that follow in their own commits:

- `vite.config.ts`: `html.cspNonce: '__CSP_NONCE__'` (see below). The dev proxy to `http://localhost:8080` stays.
- `scripts/layout-check.mjs` and `scripts/cms-parity.mjs` keep their arguments; their default output files move to `web/` and are ignored.
- `tools/seed-generator`: the path to the website becomes `../../web`. The generator is not run.
- `.gitignore` of `ssasr-backend`: `web/node_modules/`, `web/dist/`, `web/layout-report*.json`, `web/cms-parity*.json`, `web/test-results/`.
- `ssasr-unified/README.md`: a first paragraph that says the folder is a reference copy and the site lives in `ssasr-backend/web` since that commit. Committed in the `ssasr-unified` repository; nothing else there changes.

### Serving the website (Requirement 2)

**Routing.** WebFlux checks `RouterFunctionMapping` (order -1) before the annotated controllers (order 0). A catch-all router would therefore hide the API. `WebsiteRouter` avoids this with a predicate: it matches only `GET` and `HEAD`, and only paths that are not Reserved_Paths:

```java
RequestPredicate website = RequestPredicates.method(HttpMethod.GET).or(RequestPredicates.method(HttpMethod.HEAD))
    .and(request -> !Reserved.isReserved(request.requestPath().pathWithinApplication().value()));
```

`Reserved.isReserved` is true for `/api`, `/api/...`, `/actuator` and `/actuator/...`. Springdoc (`/api/v1/openapi.json`, `/api/v1/docs`) and `/webjars/**` are reached as today: `/webjars/**` is listed as reserved as well, because springdoc serves its page from there in the `dev` profile. `GET /healthz` is a separate route that answers `ok\n` as `text/plain` with `Cache-Control: no-store`.

A `POST` (or any other method) to a website path matches no route and no controller, so WebFlux answers 404 (Requirement 2.5). `SecurityConfig` already ends with `anyExchange().permitAll()`, so website paths need no change there.

**Resolving a file** (`WebsiteFiles`, Requirement 2.6):

1. Take the decoded path within the application. Refuse (404) when the raw path contains `%2f`, `%5c`, `%00` or a backslash, or when any segment is `..` or `.`, or empty except the trailing one.
2. Map `/` and paths ending in `/` to no file (they fall back to `index.html`).
3. `root.resolve(relative).normalize()`; refuse when the result does not start with `root`.
4. If the file exists, take `toRealPath()` and refuse when it does not start with `root.toRealPath()` (a link that leaves the directory). Only regular files are served; directories never are (Requirement 2.7).

The checks are pure string and path operations; `Files.exists` and `toRealPath` run on `Schedulers.boundedElastic()` (Requirement 2.8). The answer is a `FileSystemResource` written by Spring's `ResourceHttpMessageWriter`, which uses zero-copy file transfer on Netty and does not block.

**Fallback** (Requirements 2.2 and 2.3). When no file is found: under `/assets/` or `/ssasr-images/`, answer 404; otherwise answer `index.html` with 200.

**`index.html`** (`IndexHtml`). Read once at start-up into a string. Vite writes the placeholder `__CSP_NONCE__` into the nonce attribute of every `<script>`, `<link rel="modulepreload">`, `<link rel="stylesheet">` and `<style>` it emits, and into `<meta property="csp-nonce" nonce="__CSP_NONCE__">` (Vite `html.cspNonce`, available since Vite 5.2; the project has 5.4). Each response replaces every placeholder with a new nonce: 16 bytes from `SecureRandom`, Base64. Start-up fails when `index.html` has no placeholder, so a build without the setting cannot go live without its styles.

**As built (task 2).**

- `com.ssasr.cms.site`: `WebsitePaths` (pure path rules: raw-path checks, decoded segment checks, the asset folders, the cache rule), `IndexHtml` (template and nonce), `WebsiteFiles` (start-up check, look-ups on `boundedElastic`, `isIndex` so `/index.html` and, on Windows, `/INDEX.HTML` are always rendered and never sent as the raw template), `WebsiteRouter` (`/healthz` and the website route). Segments that end in a dot or a space, and `:`, are refused as well, because Windows would open another file for them.
- Spring Security's request firewall answers many malformed paths with 400 before the router sees them (`..`, `./`, `//`, `%2F`, `%5C`, `%00`, CR/LF). The router's own checks answer the rest with 404. Requirement 2.6 allows both; the tests accept both and check that neither returns a file or the page. The property test drives the router without the firewall, so it tests the website checks on their own.
- `index.html` needs the nonce placeholder, or the backend serves the API only. Until task 3.1 sets `html.cspNonce`, the real `web/dist` is therefore not served; the tests use a small build with the placeholder (`TestWebsite`).
- A symbolic link that leads out of the folder is treated as missing. The test for it is skipped where the account may not create links (Windows without developer mode); the check itself (`toRealPath` inside the folder) does not depend on it.
- Until task 3.2, website responses carry Spring Security's default `X-Frame-Options: DENY`; task 3.2 sets `SAMEORIGIN` and the policy.
- Compression and `HEAD` are checked on a real Netty server (`WebsiteServerTest`), because the `@WebFluxTest` client does not go through the server.

### Caching and compression (Requirement 3)

| Path | `Cache-Control` | Validators |
|---|---|---|
| `/assets/images/**`, `/ssasr-images/**` | `public, max-age=604800` | `ETag` and `Last-Modified` |
| `/assets/**` (other) | `public, max-age=31536000, immutable` | `ETag` and `Last-Modified` |
| other files (`favicon`, `robots.txt`, ...) | `public, max-age=3600` | `ETag` and `Last-Modified` |
| `index.html` and every fallback | `no-cache` | none (new nonce each time) |

The ETag is `"<size>-<last-modified millis>"`; the files in the image never change, so this is stable. `ServerRequest.checkNotModified(lastModified, etag)` answers 304.

Compression uses Spring Boot's Netty support: `server.compression.enabled: true`, `min-response-size: 1KB`, `mime-types: text/html, text/css, text/javascript, application/javascript, application/json, application/problem+json, image/svg+xml, text/plain`. Images, videos and PDF files are not in the list, so ranges on them are never compressed.

### Same site only (Requirement 4)

**Headers.** `WebsiteHeadersFilter` sets on every response to a non-reserved path (files, fallback, `/healthz`):

```
Content-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self' 'nonce-<n>'; img-src 'self' data: blob:;
  font-src 'self'; connect-src 'self'; media-src 'self'; worker-src 'self' blob:; frame-src 'none'; object-src 'none';
  base-uri 'self'; form-action 'self'; frame-ancestors 'self'
X-Content-Type-Options: nosniff
X-Frame-Options: SAMEORIGIN
Referrer-Policy: strict-origin-when-cross-origin
Permissions-Policy: camera=(), microphone=(), geolocation=()
```

`'nonce-<n>'` is present only on `index.html` responses (the same nonce as in the page). HSTS is added by the existing `SecurityHeadersFilter`, which already covers every path in `prod`. Netty sends no `Server` header, and the error pages are the existing Problem_Responses, which name no software (Requirement 4.9).

**MUI styles.** Emotion writes `<style>` elements at run time. `web/src/theme/emotionCache.ts` reads the nonce from `document.querySelector('meta[property="csp-nonce"]')?.nonce` (the `nonce` property, because browsers hide the attribute value) and creates the cache with `createCache({ key: 'css', nonce, prepend: true })`. `main.tsx` wraps `App` in `CacheProvider`. In tests and in the Vite dev server the nonce is empty and Emotion works as today.

React sets `style` props through the CSSOM, which the policy allows. A library that writes `style` attributes with `setAttribute` or HTML strings would be blocked; the browser test (Requirement 18.12) finds such cases. The fallback of Requirement 4.3 (`style-src-attr 'unsafe-inline'`) is added only then, with the library named in this document.

**The lab tour video** (Requirement 4.5). `src/data/videos.ts` loses its `ssasr.org` address; the entry gets `mediaKey: 'lab-tour'` instead (see "Videos").

**API from this site only** (Requirements 4.6 and 4.7):

- `ProdSettingsGuard` also refuses to start when `ssasr.allowed-origins` is not empty in `prod`. `corsConfigurationSource` registers no configuration when the list is empty, so no `Access-Control-Allow-Origin` header is ever sent in `prod`.
- `CrossSiteWriteFilter` (a `WebFilter` right after `CorrelationIdFilter`) runs for `POST`, `PUT`, `PATCH` and `DELETE` under `/api/`. It answers 403 with a Problem_Response (`"code": "CROSS_SITE_REQUEST"`) when `Sec-Fetch-Site` is `cross-site`, or when an `Origin` header is present and is neither the request's own origin nor in `allowed-origins` (the `dev` Vite origins). The literal `Origin: null` is refused too. A request without `Origin` and `Sec-Fetch-Site` (curl, tests) passes; it cannot come from another site's page in a current browser.
- The request's own origin is scheme, host and port as the browser sees them. Behind the TLS proxy the container sees `http`, so `prod` sets `server.forward-headers-strategy: framework`, and Spring applies `X-Forwarded-Proto` and `X-Forwarded-Host`. This is safe because the container port is bound to `127.0.0.1` and only the proxy reaches it; the README says so, with the two header lines for nginx and Caddy.

**Development** (Requirement 4.10). The Vite dev server sends no policy, and the `dev` profile keeps the Vite origins for CORS. The policy exists only where the Backend serves the website, which in practice is the image.

**As built (task 3).**

- Vite writes the placeholder into four tags of `dist/index.html`: the module script, the stylesheet link, `<meta property="csp-nonce">`, and the JSON-LD block (harmless: it is data, and `script-src` has no nonce, so the nonce gives it nothing). `web/src/theme/emotionCache.ts` reads the nonce from the meta tag and `main.tsx` wraps the app in `CacheProvider`; `@emotion/cache` is now a direct dependency (it was only transitive).
- The browser check found one kind of violation: Vite inlines files under 4 KB as `data:` URIs, which included eight Fontsource font subsets, blocked by `font-src 'self'`. `build.assetsInlineLimit` now never inlines fonts; the policy is unchanged. No library needed inline `style` attributes, so the fallback of Requirement 4.3 (`style-src-attr 'unsafe-inline'`) is not used.
- `X-Frame-Options: SAMEORIGIN` is set in Spring Security for every response (it would otherwise send `DENY` and could win over the website filter), and again by `WebsiteHeadersFilter` on website responses.
- `CrossSiteWriteFilter` runs right after `CorrelationIdFilter`. A listed development origin passes before the `Sec-Fetch-Site` check, because `localhost:5173` to `localhost:8080` is same-site, not cross-site, but other tools may report it differently. In `prod` the list is empty (the guard refuses anything else), so only the request's own origin passes.
- `docker-compose.site.yml` keeps the service name `backend` from `docker-compose.yml` (it extends that file), now with `image: ssasr-site` and the host port; there is no separate `app` service.
- `web/scripts/csp-check.mjs` was run against the prod jar with a throwaway MySQL and a generated ADMIN (removed afterwards): 73 pages (every public route, the not-found page, sign-in, and signed in: pages, media, users and the page editor with TipTap), no violations. Without `SSASR_CSP_EMAIL` and `SSASR_CSP_PASSWORD` it checks the public pages and the sign-in page only.
- `/favicon.ico` is not in the build, so it gets the SPA page, as it did with nginx. Adding a favicon is a content change for the owner.

### Configuration and start-up (Requirements 5 and 6)

`SsasrProperties` gains `web.dir` (`SSASR_WEB_DIR`, no default). `WebsiteFiles` checks it at start-up:

- not set: log one warning "No website directory (SSASR_WEB_DIR); serving the API only", and website paths answer 404;
- set, with `index.html`: serve;
- set, without `index.html`, or `index.html` without the nonce placeholder: log a warning and serve the API only. (Failing the start would take the API down for a packaging mistake; the image smoke test catches it instead.)

The website code reads no database, so it keeps working while MySQL is down (Requirement 6.4). `RequestLogFilter` already logs method, path, status and time without the query string, and website requests pass through it like API requests (Requirement 6.3).

### The image (Requirement 7)

```dockerfile
# syntax=docker/dockerfile:1
FROM node:22-alpine AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN --mount=type=secret,id=extra_ca,target=/tmp/extra-ca.pem \
    if [ -s /tmp/extra-ca.pem ]; then export NODE_EXTRA_CA_CERTS=/tmp/extra-ca.pem; fi; npm ci
COPY web/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build          # as today
...

FROM eclipse-temurin:21-jre                          # as today, plus:
COPY --from=web --chown=ssasr:ssasr /web/dist /app/web
ENV SSASR_WEB_DIR=/app/web
```

`npm run build` runs `tsc --noEmit` and `vite build`, as today; tests are not run (Requirement 7.4). The run stage receives only `dist/` (Requirement 7.5). `.dockerignore` excludes `web/node_modules`, `web/dist`, `target`, `tools/seed-generator/node_modules`, `.git` and the reports, so the build context stays small.

`docker-compose.site.yml` becomes MySQL plus one service `app` (`build: .`, image `ssasr-site`, `127.0.0.1:8080:8080` by default, `SSASR_WEB_BIND` and `SSASR_WEB_PORT` kept, `SSASR_ALLOWED_ORIGINS` removed, `media` volume at `/data/images`). `docker-compose.yml` for development is unchanged.

## Part B: Layout

### Data (Requirement 8)

Migration `V5__layout.sql`:

```sql
ALTER TABLE page_section
  ADD COLUMN w_xs TINYINT NOT NULL DEFAULT 12, ADD COLUMN w_sm TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN w_md TINYINT NOT NULL DEFAULT 12, ADD COLUMN w_lg TINYINT NOT NULL DEFAULT 12,
  ADD COLUMN new_row BOOLEAN NOT NULL DEFAULT TRUE,
  ADD COLUMN card_style ENUM('PLAIN','RAISED','OUTLINED','TINTED') NOT NULL DEFAULT 'PLAIN',
  ADD CONSTRAINT ck_section_widths CHECK (w_xs BETWEEN 1 AND 12 AND w_sm BETWEEN 1 AND 12
                                         AND w_md BETWEEN 1 AND 12 AND w_lg BETWEEN 1 AND 12);
ALTER TABLE page
  ADD COLUMN tab_style ENUM('STANDARD','PILLS','SIDE') NOT NULL DEFAULT 'STANDARD',
  ADD COLUMN built_in_layout BOOLEAN NOT NULL DEFAULT FALSE;
```

The defaults are D17, so every existing Section and Page keeps its look (Requirement 8.2 and 8.3).

**API.** Admin and public section views gain `layout: { xs, sm, md, lg, newRow, cardStyle }`. Create and update requests accept an optional `layout`; on update, a missing `layout` keeps the stored one, so today's admin screens and tests keep working. The page view gains `tabStyle` and `builtInLayout`; `UpdatePageRequest` gains an optional `tabStyle`. Bean validation checks 1 to 12, and the enums refuse unknown names, so a wrong value is a 400 with the field (Requirement 8.4). Version checks, audit (`detail` names the changed fields, for example "layout"), and `pages.touch` are the existing code paths (Requirement 8.5). The public view leaves `layout` out when all fields have their defaults (Requirement 8.6).

**As built (task 5).**

- `SectionLayout` (record with bean validation: 1 to 12, `newRow` and `cardStyle` required when a layout is sent) is stored in six columns of `page_section`; `SectionView` always carries it, `PublicSection` only when it is not `SectionLayout.DEFAULT`. On update a missing `layout` keeps the stored one, a sent one is compared with the stored one, and the audit detail names `layout`. `UpdatePageRequest.tabStyle` is optional in the same way. A wrong width or a missing field is a 400 with `layout.<field>` in `errors`; an unknown enum name is a 400 from the JSON reader.
- "PLAIN, no card, as today": today every section is already a `ContentCard` (the theme's card), so `PLAIN` keeps exactly that card, and `RAISED`, `OUTLINED` and `TINTED` change its shadow, border or surface (`web/src/cms/layout/cardStyles.ts`). The raised surface is a light tint of the secondary colour, so it always differs from the page background.
- `SectionGrid` draws a list whose sections all have the default layout as before (no grid), so every existing page keeps its measured height; only a list with at least one non-default layout becomes a grid. Each placement (TOP, BOTTOM) is its own grid. The cells carry `data-section-cell` and `data-card-style`, the line breaks `data-row-break`, for tests.
- `CmsPageRoute` now asks the API for every path while the CMS is on, and the answer's `builtInLayout` decides. A path in `builtInLayoutPaths` shows its built-in page at once (no skeleton) while it asks, and also when the answer is a 404 or does not come; any page the answer marks built-in shows its built-in page without the CMS context, so its components show their built-in text.
- The migration V6 is a Flyway Java migration in `src/main/java/db/migration`, next to the SQL migrations on the classpath. The seed sets the flag for CONTENT pages in the list. `SchemaTest` now expects six migrations.
- Admin: `LayoutControls` (four width selects labelled "Width on phones" to "Width on large desktops" with values such as "6 of 12 (half)", the card style select, the "Start a new row" switch) in each section; "Tab bar style" in the page fields for CONTENT pages; `BuiltInLayoutPanel` replaces the old notice (it follows `page.builtInLayout`, not the path).
- The preview frame is 375, 768 or 1920 px wide, scaled to fit the dialog. At desktop width the site header and the section navigation are grey boxes of their budgeted size (`LAYOUT.headerBudget` 140 px, `LEFT_NAV.width` 240 px), because the real ones follow the window's breakpoints, not the frame; the dashed line is at 1080 px. The layout check remains the exact measure.

### The built-in layout setting (Requirement 14)

`page.BuiltInLayout` holds the two path lists that today live only in `web/src/cms/builtInLayout.ts`: the 26 built-in layout paths and the 4 interleaved paths. One Java list serves two writers:

- `V6__built_in_layout.java`, a Flyway Java migration, sets `built_in_layout = TRUE` for the 30 paths that exist. On an empty database it changes nothing.
- `SeedService` sets the flag when it creates a page whose path is in the list. This covers a database that is seeded after the migration, which is the normal first start.

A test reads `web/src/cms/builtInLayout.ts` and fails when its two lists differ from `BuiltInLayout`, so the copies cannot drift.

`PUT /api/v1/admin/pages/{id}/built-in-layout` with `{ version, enabled }` is ADMIN only (`@PreAuthorize("hasRole('ADMIN')")`, the existing rule for sensitive changes). It answers 409 with "This page mixes text and code-driven parts and keeps its built-in layout." for the 4 interleaved paths (Requirement 14.5), and writes an audit row.

**Frontend.** `CmsPageRoute` today skips the request for listed paths. It now asks the API for every path while the CMS is on. For a listed path it shows the built-in page at once and switches to the Sections only when the answer says `builtInLayout: false`; for other paths it behaves as today. While the Backend does not answer, the code lists decide (Requirement 14.2). The admin page editor shows the switch to ADMINs with a confirmation dialog, and disabled with the reason on the 4 interleaved pages; Editors see the current setting as text.

### Rendering (Requirement 9)

`web/src/cms/layout/SectionGrid.tsx` replaces the plain lists in `CmsSections` and `CmsTabSections`:

```tsx
<Grid container spacing={3} alignItems="stretch">
  {sections.map((s) => [
    s.layout.newRow && index > 0 && <Box key={`r${s.id}`} sx={{ flexBasis: '100%', height: 0 }} aria-hidden />,
    <Grid item key={s.id} xs={w(s,'xs')} sm={w(s,'sm')} md={w(s,'md')} lg={w(s,'lg')} sx={{ display: 'flex' }}>
      <SectionFrame cardStyle={s.layout.cardStyle}><CmsSection section={s} /></SectionFrame>
    </Grid>,
  ])}
</Grid>
```

- A row break is a zero-height item that takes the full width, so the next Section starts a new line (Requirement 9.2).
- Grid items are flex children that stretch, and `SectionFrame` fills the item (`flex: 1`), so every Section in a line has the line's height (Requirement 9.3).
- With all defaults (width 12, new row, `PLAIN`), the output is one full-width Section per row without a frame, which is today's look; the layout check proves it.
- `SectionFrame` maps Card_Styles to theme values in `web/src/cms/layout/cardStyles.ts`: `PLAIN` renders the children only; `RAISED` is a `Paper` with elevation 4 and a surface colour `theme.palette.cms.raisedSurface` that differs from the page background; `OUTLINED` is a `Paper` with `variant="outlined"`; `TINTED` uses `alpha(primary.main, 0.06)`. Padding is the same for the three cards. A Vitest test checks that `raisedSurface` differs from `background.default`.
- `TabBar` replaces the inline `Tabs` of `CmsTabSections`: `STANDARD` is today's bar; `PILLS` is the same MUI `Tabs` (keeping its keyboard and ARIA behaviour) with the indicator hidden and rounded, filled selected tabs; `SIDE` puts a vertical `Tabs` and the content in two columns from `md` up, and falls back to `STANDARD` below `md` through `useMediaQuery` (Requirement 9.5).
- Code-driven parts stay where the page components put them, because `CmsSections` keeps its TOP and BOTTOM props (Requirement 9.6).

### Editor and preview (Requirement 10)

`SectionEditor` gains a "Layout" area under the text with four width selects (Phone, Tablet, Small desktop, Large desktop; values 1 to 12 shown as "12 of 12 (full width)", "6 of 12 (half)", and so on), a "Start a new row" switch and a Card style select. They are part of the Section draft and are saved with the Section's Save (Requirement 10.1). `PageForm` gains a Tab style select (Requirement 10.2). All are MUI form controls with labels, so the existing keyboard and screen reader behaviour applies (Requirement 10.5).

`PagePreview` gets a width switch: Phone (375 px), Tablet (768 px), Desktop (1920 px). Because MUI breakpoints follow the browser window, not a box, the preview passes the chosen Breakpoint through `LayoutPreviewContext`; `SectionGrid` then uses that Breakpoint's width as `xs`, so the preview shows the chosen screen whatever the admin window size. The desktop preview renders the page inside the public `PageLayout` (header and left navigation, made `inert`) at 1920 px width, scaled down to fit the dialog, and draws a dashed line at 1080 px with the label "End of a 1920 x 1080 screen" (Requirement 10.3).

Reordering keeps `@dnd-kit` and the keyboard controls; the order is the grid flow order (Requirement 10.4).

## Part B: Components and Files

### Component sections (Requirement 11)

Migration `V7__components.sql`:

```sql
ALTER TABLE page_section
  ADD COLUMN kind ENUM('TEXT','COMPONENT') NOT NULL DEFAULT 'TEXT',
  ADD COLUMN component_type VARCHAR(40) NULL,
  ADD COLUMN component_config MEDIUMTEXT NULL,
  MODIFY body MEDIUMTEXT NULL,
  DROP CHECK ck_section_body,
  ADD CONSTRAINT ck_section_content CHECK (
    (kind = 'TEXT' AND body IS NOT NULL AND JSON_VALID(body) AND component_type IS NULL AND component_config IS NULL)
    OR (kind = 'COMPONENT' AND body IS NULL AND component_type IS NOT NULL AND JSON_VALID(component_config)));
```

A Section's kind is fixed at creation; an update that tries to change it is a 400. `component_type` is not an enum in the database, so a new type needs no migration (Requirement 11.2).

**Backend registry.** `ComponentType` is an interface with `name()`, `schema()` and an optional `check(ObjectNode)` for rules the schema cannot express. Each type is a Spring bean; `ComponentRegistry` collects them and fails the start on a duplicate name. `ConfigSchema` is a small, closed vocabulary:

| Field spec | Accepts | Notes |
|---|---|---|
| `text(max)` | a string without control characters, at most `max` characters | `visible()` marks text a Visitor reads; it goes to the claim check |
| `integer(min, max)`, `bool()`, `oneOf(...)` | numbers in range, booleans, names from a list | |
| `isoDate()` | `YYYY-MM-DD` that is a real date | |
| `link()` | the rich-text link rule (`https`, `http`, `mailto`, `tel`, `/path`) | reuses the check of `RichTextSchema` |
| `media(kind, onMissing)` | a Media id (a positive integer) | `onMissing` is `DROP_ITEM` (leave the list item out) or `NULL` (keep the field, show the missing notice) |
| `object(fields...)` | an object with exactly these fields; unknown fields refused | `required()` and `optional()` per field |
| `list(spec, min, max)` | a list of items of one spec | |
| `cells(...)` | a list of plain values (string, number, boolean, null) | used by Table_Data only |

`ComponentValidator` walks the configuration against the schema and returns the same result shape as `RichTextValidator`: valid (normalised JSON, referenced Media ids, visible texts) or invalid (JSON path such as `slides[3].caption` and a message). The service rejects configurations over 256 KB before parsing, stores only the normalised JSON (Requirement 11.5), and keeps `section_media` in step with the referenced ids, as it does for rich text. A property test generates configurations from each schema and mutates them (Requirement 18.3).

**Public output.** `PublicComponentAssembler` loads the referenced Media in one query and replaces each `media` field: a cleared item becomes `{ id, kind, src: "/api/v1/media/<id>", alt | title, width, height, poster? }`; a missing or uncleared one is removed (`DROP_ITEM`) or becomes `null` (`NULL`) (Requirement 11.6). Publishing checks alt text for referenced images and a title for referenced Videos and Documents, next to the existing rich-text check. The claim check scans the visible texts with the existing `ClaimScanner` (Requirement 11.7).

**API.** Create: `POST /api/v1/admin/tabs/{tabId}/sections` with `component: { type, config }` instead of `body`. Update: `component.config` with `version`. Views carry `kind` and `component`. Public: `{ kind: "COMPONENT", component: { type, config } }` with the assembled config.

**Frontend registry.** `web/src/cms/components/registry.ts`:

```ts
interface ComponentEntry<C> {
  type: string;                                   // the backend name
  label: string;                                  // shown in "Add component"
  Renderer: LazyExoticComponent<ComponentType<{ config: C }>>;
  Form: LazyExoticComponent<ComponentType<{ value: C; onChange: (c: C) => void }>>;
  defaultConfig: () => C;
}
```

`CmsSection` renders a Component Section through `ComponentSection`, which looks the type up, wraps the renderer in `Suspense` and an error boundary, and renders nothing for an unknown type or a render error (Requirement 11.10). Renderers and forms are separate lazy chunks; forms load only in the admin area (Requirement 13.17). The page editor's "Add section" menu lists "Text", the registered types, "Import Word document" and "Import Excel or CSV" (Requirement 11.9). The preview uses the same renderers with the draft config.

**Adding a type later** (for example a chart reading Table_Data): one `ComponentType` bean with its schema and tests, one registry entry with renderer, form and tests. The steering describes these steps (Requirement 19.1).

### Carousel (Requirement 11.13 to 11.16)

Schema: `object(preset: oneOf(HERO, GALLERY, CARDS, THUMBNAILS), autoplay: bool, intervalSeconds: integer(3, 15) optional, slides: list(object(image: media(IMAGE, DROP_ITEM), caption: text(300).visible() optional, link: link() optional), 1, 20))`. `check` refuses `intervalSeconds` on presets that never autoplay.

`web/src/cms/components/carousel/presets.ts` defines each preset in one place:

| Preset | Built on | Slides per view | Caption | Autoplay default |
|---|---|---|---|---|
| `HERO` | `HeroCarousel` | 1, wide | over the image | on, 5 s |
| `GALLERY` | `EmblaCarousel` (`slideBasis` 33% from `md`, 100% below) | 3 / 1 | below | on, 5 s |
| `CARDS` | `EmblaCarousel` (`slideBasis` 100%) | 1 | below | off |
| `THUMBNAILS` | `EmblaCarousel` with a second Embla row of thumbnails | 1 + strip | below | off |

`HeroCarousel` already leaves out autoplay for `prefers-reduced-motion` and stops it on hover and focus (`embla-carousel-autoplay` with `stopOnMouseEnter` and `stopOnFocusIn`); the Embla-based presets get the same autoplay options. The renderer adds a visible Pause/Play button whenever autoplay is on, arrow buttons with labels, and `aria-roledescription="carousel"` and slide labels ("Slide 2 of 5") (Requirement 11.16). The form edits the preset, autoplay, interval and slides (picked with the existing `MediaPickerDialog`, ordered with `@dnd-kit`).

**As built (task 8).**
- The migration is `V8__components.sql` (V7 is the tab migration of task 6). `SchemaTest` expects eight migrations.
- Package `com.ssasr.cms.component`: `ConfigSchema` (the field specs of the table; `text(n).visible()` sets `shown`), `MediaKind` (from the content type until media records carry a kind, task 9), `ComponentType`, `ComponentRegistry` (a duplicate or badly formed name stops the start), `ComponentValidator` (pure; paths such as `slides[3].caption`), `ComponentService` (256 KB, one media query, errors on `component.config.<path>` and `component.type`), `PublicComponentAssembler` and `CarouselComponent`. `LinkTargets` is now public, so component links use the rich-text rule.
- Normalising: fields in schema order, text and links stripped. An optional field that is null or blank text, which is what an empty form field sends, is left out for any spec. A required field that is blank is "is required".
- The carousel's rule: `intervalSeconds` is refused unless `autoplay` is on, instead of "on presets that never autoplay". Every preset may autoplay; only the default differs.
- Public form: a media field becomes `{id, kind, src, alt, credit, width, height}`. A list that falls below its minimum after `DROP_ITEM` (a carousel whose images are all uncleared) drops what holds it, so the section is left out. A text section's public JSON is unchanged: `kind` and `component` appear only on component sections.
- Section API: `CreateSectionRequest` takes `body` or `component` (exactly one, else 400 on `body`). On update, a text section refuses `component` and a component section refuses `body` (400 on `kind`), and a different `component.type` is a 400 on `component.type`. Audit details: "tab 5 TOP component CAROUSEL" and "changed component". The claim check of component texts goes through `ClaimScanner.scanTexts` and the new `SectionClaims`, which `PageService` and `SectionService` share. Media of component sections are in `section_media`, so the existing alt-text publish check, the media-in-use rule and the cache tag cover them.
- JSON request limit: the old key `spring.codec.max-in-memory-size` does not exist in Spring Boot 4, so the default 256 KB applied. It is now `spring.http.codecs.max-in-memory-size: 320KB`, room for a 256 KB configuration plus the section's other fields; rich-text bodies keep their 200 KB limit in the validator.
- Website: `web/src/cms/components/registry.ts` entries also have `toPreview` (media ids to references for the admin preview) and `ready` (enables Save). `ComponentSection` renders the lazy renderer in `Suspense`; `ComponentErrorBoundary` wraps the whole card in `CmsSection`, so a failing renderer leaves out the heading too; `SectionGrid` filters sections of unknown types before laying out. `ComponentImage` draws a component's images; the preview provides an image fetched with the Editor's sign-in, outlined when not cleared. `subtitleSection` never takes a component section.
- The carousel renderer (`cms/components/carousel/CarouselRenderer.tsx`) uses `embla-carousel-react` and `embla-carousel-autoplay` directly, like `HeroCarousel` and `EmblaCarousel`. Those two are left unchanged for the built-in pages, because they have no captions per slide, no links and no pause button. The thumbnails are a scrollable row of buttons, not a second Embla. The gallery's dots say "Go to page 2 of 3", because one position holds several slides.
- Admin: "Add section" is a menu of "Text" and the registered types; a component type opens a dialog with its form first, because the backend stores only a complete configuration. "Import Word document" and "Import Excel or CSV" join the menu with task 10. A section of a type the editor does not know can be moved, hidden or deleted. Forms are in `web/src/admin/components/`, loaded only in the admin area.

### Videos (Requirement 12)

**Media table** (`V8__media_kinds.sql`):

```sql
ALTER TABLE media
  ADD COLUMN kind ENUM('IMAGE','VIDEO','DOCUMENT') NOT NULL DEFAULT 'IMAGE',
  MODIFY size_bytes BIGINT NOT NULL,
  ADD COLUMN title VARCHAR(200) NULL,
  ADD COLUMN description VARCHAR(1000) NULL,
  ADD COLUMN poster_media_id BIGINT NULL,
  ADD COLUMN media_key VARCHAR(60) NULL,
  ADD UNIQUE KEY uk_media_key (media_key),
  ADD CONSTRAINT fk_media_poster FOREIGN KEY (poster_media_id) REFERENCES media(id) ON DELETE SET NULL;
```

**Upload.** Images keep the multipart endpoint and its limits. Videos and PDF files use a streaming endpoint, because the multipart reader keeps a part within `max-disk-usage-per-part` (6 MB) and a 200 MB part should not be buffered:

`POST /api/v1/admin/media/files?name=<original name>` with the raw file as the body and `Content-Type` set by the browser.

`StreamingUpload` (in `media`):

1. Reads the first chunk and asks `FileSniffer` for the kind: MP4 when bytes 4 to 7 are `ftyp`; WebM when the file starts with the EBML header `1A 45 DF A3` and the header's DocType is `webm`; PDF when it starts with `%PDF-`. Anything else, including an image on this endpoint, is a 400 (Requirements 12.2 and 13.12).
2. Takes the limit of that kind (`ssasr.media.video-max-mb` 200 from `SSASR_VIDEO_MAX_MB`, `ssasr.media.document-max-mb` 20). A `Content-Length` over the limit is refused with 413 before reading.
3. Writes the stream with `DataBufferUtils.write` to `.upload-<uuid>` in the media directory, counting bytes; over the limit it cancels, deletes the file and answers 413. Any error deletes the file too (Requirement 12.3).
4. Moves the file atomically to its generated name (`<32 hex>.mp4`, `.webm` or `.pdf`; `LocalDiskMediaStorage` accepts these extensions), and inserts the Media row with `kind`, size, content type from the sniffer and `copyright_cleared = false`.

The browser sends the file with `XMLHttpRequest`, which reports upload progress; the admin token goes in the `Authorization` header as for every call.

**Serving.** The existing `GET /api/v1/media/{id}` serves every kind. Spring's `ResourceHttpMessageWriter` answers `Range` requests with 206 and ranges of the file, 416 for an unsatisfiable range, and sends `Accept-Ranges: bytes` (Requirement 12.5). Videos keep `Content-Disposition: inline` and the sandbox policy of image files. Uncleared or missing files remain 404.

**Key lookup** (Requirement 12.8). `PUT /api/v1/admin/media/{id}/key` with `{ version, key }` (ADMIN only; key `[a-z0-9-]{1,60}` or null; a taken key is 409). `GET /api/v1/media/key/{key}` answers `{ id, kind, src, title, poster }` for a cleared item, 404 otherwise, with `Cache-Control: public, max-age=300` so that a newly keyed video appears within minutes.

**Frontend.** `VideoPlayer` takes `media: { src, title, poster? } | null`. `MissingFileNotice` (shared with PDF) shows an icon, "Video missing" or "Document missing" and the title when known, at the size the player would have. `useMediaByKey('lab-tour')` feeds the player on the Home and Gallery pages; while it loads, the notice's place is held so the page does not jump; on 404 or no answer, the notice shows (Requirement 12.9). The `VIDEO` Component's schema is `object(video: media(VIDEO, NULL), autoplay: bool, loop: bool)`; autoplay sets `muted` and `playsInline` (Requirement 12.6).

**As built (task 9).**
- The migration is `V9__media_kinds.sql` (V8 is the component migration of task 8). `SchemaTest` expects nine migrations, the foreign key `fk_media_poster` and the unique key `uk_media_key`.
- `MediaKind` moved from the component package to `media` and is stored in `media.kind`; components read it instead of guessing from the content type. `Media.sizeBytes` and `MediaResponse.sizeBytes` are `long`.
- The limits are their own properties class, `media.MediaLimits` (`ssasr.media.video-max-mb` from `SSASR_VIDEO_MAX_MB`, default 200; `document-max-mb` 20), registered next to `SsasrProperties`, so the hand-built settings objects of the tests did not change. `docker-compose.yml` passes `SSASR_VIDEO_MAX_MB` through.
- `StreamingUpload` writes through `MediaStorage.writeUpload` to `<stem>.upload` (32 hex characters; never a served name) and keeps the leading 64 bytes as they pass. With the first 64 bytes, or at the end of a shorter file, `FileSniffer` decides the format; from then on the limit of that kind applies, and before that the larger of the two. A `Content-Length` over the larger limit is refused before the body is read, and one over the kind's limit as soon as the kind is known. Any error removes the upload file; a cancel removes it too. `keepUpload` moves it with `ATOMIC_MOVE` to `<stem>.<ext>`.
- Ranges come from Spring's resource writer without extra code: 206 with `Content-Range`, 416, `Accept-Ranges: bytes` (tested in `VideoApiTest`).
- `PUT /api/v1/admin/media/{id}` replaces `title`, `description` and `posterMediaId` too; a poster must be an image, and only a video has one (400 on `posterMediaId`). A change of title or poster moves the cache tag of the pages that use the file. Publishing asks for alt text on images and a title on videos and documents ("Video 7 has no title").
- Keys: `findByMediaKey` checks first, and the unique key catches a race (both 409). `GET /api/v1/media/key/{key}` is on the public list of `EndpointSecurityTest`; a key in the wrong form is 404.
- The public form of a component's media field also has `title`, and a video's `poster` when the poster is cleared too; the posters come in a second query.
- Website: `VideoPlayer` takes `media` (or `src` as before), `loading` holds the player's place, and `showTitle={false}` is for video sections. `MissingFileNotice` is shared with the PDF viewer of task 10. `useMediaByKey` asks once per key per visit and answers `missing` without a backend; `KeyedVideo` is used on Home and Gallery. `VideoRenderer` draws its video through `ComponentVideoProvider`, so the preview shows "Not cleared" in place of a video visitors would not see.
- Admin: `UploadArea` sends images to the multipart upload (5 MB checked before sending) and videos and PDF files to `POST /admin/media/files` with `uploadWithProgress` (XMLHttpRequest, no timeout, one retry after a refresh). `MediaPickerDialog` and `MediaGrid` take a `kind`; the Media screen has a kind filter. `MediaThumb` does not download a video for its card. The edit dialog plays an uncleared video only after "Play here", because it is downloaded with the sign-in.
- README: the nginx example now has `client_max_body_size 210m; proxy_request_buffering off;` (it had 6 MB, which would stop every video), the JSON limit note says 320 KB, and the backup note names videos and PDF files.

### Excel, Word and PDF (Requirement 13)

**Libraries** (all admin-only lazy chunks except the PDF viewer, which is a lazy public chunk):

| Purpose | Library | Licence | Why |
|---|---|---|---|
| `.xlsx` | `read-excel-file` (6.x) | MIT | Reads `.xlsx` in the browser to plain values; formulas give their stored results; dates from cell formats; small. SheetJS was not chosen because its current versions are not published to the npm registry and the registry version is old. |
| CSV | `papaparse` (5.x) | MIT | Robust CSV parsing in the browser. |
| `.docx` | `mammoth` (1.13.x) | BSD-2-Clause | Converts by meaning (headings, lists, tables), not by look, which matches the allow-list. |
| PDF | `pdfjs-dist` (current 6.x) | Apache-2.0 | Renders in a canvas on desktop and phone; the browsers' own viewers do not show PDFs inline on most phones. |

Versions are checked against the vulnerability database when they are added (`npm audit` and OSV-Scanner on `web/package-lock.json`).

**Excel and CSV to Table_Data** (`web/src/admin/importers/sheet.ts`):

1. `.xlsx`: read the sheet names, let the Editor choose, read that sheet. CSV: parse all cells as text.
2. Header row: the Editor's choice; without it the columns are named "Column 1", "Column 2", and so on.
3. Column kind: look at the non-empty cells of a column. All numbers: `number`; all dates (from `.xlsx`) or all `YYYY-MM-DD` strings (CSV): `date`; all booleans or `TRUE`/`FALSE`: `boolean`; otherwise `text`, and every cell is written as its text.
4. Values: numbers as JSON numbers (finite only), dates as `YYYY-MM-DD`, booleans as JSON booleans, empty cells as `null`, text as a string of at most 1,000 characters (longer is cut and listed). Merged cells: the library returns the value in the first cell only (Requirement 13.3).
5. Limits: 2,000 rows, 50 columns, 256 KB of JSON (Requirement 13.4). Over a limit, the import stops with a message naming it.

The dialog shows the table, the column kinds, and "Not imported: formatting, colours, comments, images, charts and macros" plus any cut texts, then creates a `DATA_TABLE` Section.

`DATA_TABLE` schema: `object(caption: text(300).visible() optional, columns: list(object(name: text(200).visible(), kind: oneOf(text, number, date, boolean), shown: bool), 1, 50), rows: list(cells(), 0, 2000))`, and `check` makes every row as long as `columns` and every cell match its column's kind (Requirement 13.5). Text cells are visible texts for the claim check.

The renderer is an MUI `Table` with `<th scope="col">` headers inside a `Box` with `overflowX: auto`, `role="region"`, `tabIndex={0}` and the caption as its label, so a keyboard user can scroll it and the page itself does not scroll sideways (Requirement 13.6). Numbers and dates are formatted with `Intl` in `en-IN`. The form lets the Editor change the caption and the shown columns, and import a new file to replace the data.

**Word to rich text** (`web/src/admin/importers/word.ts`):

1. `mammoth.convertToHtml({ arrayBuffer }, options)` with a style map: Heading 1 to `h3.word-h1`, Title and Heading 2 to `h3`, Heading 3 to 6 to `h4`, underline to `u`. The image handler collects each image's bytes and content type and emits no `<img>` (Requirement 13.9).
2. The HTML is parsed with `DOMParser` (never inserted into the page) and turned into the editor's document with TipTap's `generateJSON(html, extensions)`, using the same extension list as the editor (`web/src/admin/editor/extensions.ts`). The schema of those extensions is the allow-list, so anything outside it is dropped, and the link extension's existing scheme check turns other links into text (Requirement 13.8).
3. The dropped list combines mammoth's messages (unknown styles, unsupported elements) with a count of elements in the HTML that did not survive, by kind.
4. Insert modes (Requirement 13.10): replace the Section's text, append to it, or split before each `h3.word-h1` into new Sections, each with that heading as its Section heading. The result goes into the editor as a draft; nothing is saved until Save.
5. The collected images are uploaded one by one through the existing image upload (uncleared); those that fail (too large, refused format) are listed. The result lists the uploaded images with thumbnails and a hint to place them with the image button (Requirement 13.9).

The Backend sees ordinary rich text and validates it as always (Requirement 13.11).

**PDF files.** Uploaded through the streaming endpoint (Document, 20 MB). Served by `GET /api/v1/media/{id}` with `Content-Type: application/pdf`, `Content-Disposition: attachment; filename="<title>.pdf"` and `Content-Security-Policy: default-src 'none'; sandbox`, so opening the file address downloads it, and a PDF opened in a browser tab runs in a sandbox without the site's origin (Requirement 13.14). The viewer fetches the bytes and is not affected by these headers.

`PDF` Component schema: `object(document: media(DOCUMENT, NULL), height: oneOf(SHORT, MEDIUM, TALL))`. `PdfViewer` (lazy) uses `pdfjs-dist` with `isEvalSupported: false`; it uses the core library only (no viewer application), so no PDF scripts run, and the worker is a hashed file of the build (`new URL('pdfjs-dist/build/pdf.worker.min.mjs', import.meta.url)`), which `worker-src 'self'` allows. It renders the current page to a canvas at the device pixel ratio with the text layer for selection and screen readers, and has Previous/Next, "Page 3 of 12", zoom in, zoom out, fit width, and a download link (Requirement 13.15). A missing or uncleared Document shows `MissingFileNotice` (Requirement 13.16).

**Media library** (Requirement 13.18). `MediaScreen` shows a kind chip on each item and a kind filter; the upload area sends images to the multipart endpoint and videos and PDF files to the streaming one, with progress. The edit dialog shows title and description for Videos and Documents, a poster picker for Videos, and the key field for ADMINs.

**As built (task 10).**
- Versions: `read-excel-file` 9.3.35 (9.x is the current line; the table above said 6.x), `papaparse` 5.7.2, `mammoth` 1.13.1, `pdfjs-dist` 6.5.438; for tests `jszip` 3.10.1 builds the sample files in `web/src/admin/importers/__fixtures__/samples.ts`. Licences as in the table. `npm audit` reports nothing for these packages; its findings are in packages that were there before (vite, vitest, jsdom, react-router, ws, tinypool) and were left as they are.
- `.xlsx` files are read with `read-excel-file/universal-single-thread`, which needs no web worker of its own. The file never leaves the browser.
- Tests run in Node, where mammoth's Node build wants a file path or a `Buffer`. `vite.config.ts` points `mammoth` at `mammoth/mammoth.browser.js` for tests only; the website build already takes the browser build through the package's `browser` field.
- pdf.js 6 has no `isEvalSupported` option. Its builds contain no `new Function(`, so the policy needs no change. The worker comes from `pdfjs-dist/build/pdf.worker.min.mjs?url`, a hashed file of the build. Spring serves `.mjs` as `text/javascript`, which module workers need. `getDocument` gets `enableXfa: false` and `withCredentials: false`. The viewer accepts only addresses starting with `/`.
- The PDF component types (`cms/components/pdf/types.ts`) are separate from the viewer, so the admin preview shows a document card without loading pdf.js. The viewer and pdf.js are one lazy 493 KB chunk, plus the 1.2 MB worker file. `read-excel-file`, `papaparse` and `mammoth` are lazy admin chunks. None of them is in the entry file (Requirement 13.17).
- Public PDF headers: `Content-Disposition: attachment; filename="<title>.pdf"`. Characters that are not allowed in file names are replaced by spaces. Without a title the name is `document-<id>.pdf`, and names that are not ASCII are sent UTF-8 encoded (`filename*`). The response also has `Content-Security-Policy: default-src 'none'; sandbox`. Images and videos keep `inline`.
- `ConfigSchema.Cells` gained `.visible()`, so the text cells of a table go to the claim check. `DataTableComponent.check` reports `rows[r]` for a row of the wrong length and `rows[r][c]` for a cell of the wrong kind.
- Word: the style map lists both "Heading 1" and "heading 1" (Word stores built-in names in lower case). Footnotes and endnotes, and their numbers in the text, are removed and counted. The dialog previews the converted text and offers replace, append or split in a Section, and one Section or one per heading 1 under "Add section". Images go through the multipart upload only if the library takes their format and they are at most 5 MB. After the import, the Editor sees a note listing the uploaded file names, and another listing the images that were not uploaded. The design asked for thumbnails; the note gives the file names only, and the images are found by name in the media library and the image picker.


### Header and footer (Requirement 15)

There is one header and one footer for the whole website (owner, Q17). Migration `V9__site_chrome.sql`:

```sql
CREATE TABLE site_chrome (               -- two rows: the draft and the published copy
  state ENUM('DRAFT','PUBLISHED') NOT NULL PRIMARY KEY,
  content MEDIUMTEXT NOT NULL,           -- validated JSON, see below
  version BIGINT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL,
  updated_by BIGINT NULL,
  CONSTRAINT ck_chrome_content CHECK (JSON_VALID(content)),
  CONSTRAINT fk_chrome_user FOREIGN KEY (updated_by) REFERENCES app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
```

The content is small and is always edited and published as a whole, so it is one JSON document checked by a `ConfigSchema` from the component package:

```
part   = object(logo: object(image: media(IMAGE, NULL), height: oneOf(SMALL, MEDIUM, LARGE), visible: bool) optional,
                title: object(text: text(120).visible(), visible: bool) optional,
                extras: list(object(id, visible: bool, item), 0, max))
content = object(header: part with max 4, footer: part with max 6)   -- footer 6 (owner, D-1; was 12)
item   = text:  object(kind: "TEXT", text: text(120).visible(), style: oneOf(TITLE, SUBTITLE, SMALL), link: link() optional)
       | image: object(kind: "IMAGE", image: media(IMAGE, DROP_ITEM), height: oneOf(SMALL, MEDIUM, LARGE), link: link() optional)
```

`ConfigSchema` gains `variant(field, Map<String, Spec>)` for the two item kinds. `id` is a short client-made string used for ordering and React keys. The Logo and the Title link to `/` (Requirement 15.2), so they have no link field.

**API** (package `chrome`):

- `GET /api/v1/admin/site-chrome`: the draft (created from the published copy, or empty, on first read), its `version`, the claim warnings, and whether it differs from the published copy.
- `PUT /api/v1/admin/site-chrome` with `{ version, content }`: saves the draft. EDITOR or ADMIN. Removing an Extra_Item that is published needs ADMIN ("ADMIN deletes", Requirement 15.6); an EDITOR may remove one added since the last publish, and may change or hide the Logo and Title.
- `POST /api/v1/admin/site-chrome/publish` with `{ version, acknowledgeClaims }`: EDITOR or ADMIN (owner, Q16). Copies the draft to the published row in one transaction, with the Page publish checks (alt text, cleared images, claims).
- `GET /api/v1/site-chrome`: the published content, assembled like component configs (an uncleared or missing image is left out, or becomes `null` for a Logo), with an `ETag` from `updated_at` and `Cache-Control: no-cache`.

Every change writes an audit row with entity type `SITE_CHROME`.

**Frontend.** `useSiteChrome()` loads `/api/v1/site-chrome` once per visit with the CMS client (5 s timeout, as for pages).

- `SiteHeader` gets `logo`, `title` and `extras`. A published, visible Logo replaces today's logo image; otherwise today's `/assets/images/logo.png` shows. A published, visible Title shows next to the logo; otherwise today's site name (`societyInfo.name`) is used as before (Requirement 15.9). Logo heights map to theme values (`SMALL` 32 px, `MEDIUM` 48 px, `LARGE` 64 px at `lg`) and scale down below `lg` with the logo's existing rule (F-004). Extra_Items sit before the menu.
- Below `md`, the Title is cut with an ellipsis, the Logo uses its `SMALL` height, and Extra_Items move into the menu drawer after the menu entries, so the header keeps one row (Requirement 15.11).
- `SiteFooter` gets the same three parts and shows them in a wrapping `Stack` above today's columns; without published content it renders as today.
- The layout check runs once more against a stub that serves a test header and footer (a `LARGE` Logo, a 120-character Title, four header and six footer Extra_Items) and must pass (Requirement 15.12).

**Admin.** A "Header and footer" item in the admin menu opens `SiteChromeScreen` with two panels. Each panel has the Logo (Media picker, height, show switch), the Title (text, show switch) and a sortable list of Extra_Items (`@dnd-kit`, keyboard as in the section list) with "Add text" and "Add image". Save, Publish and a preview that renders the real `SiteHeader` and `SiteFooter` with the draft at phone, tablet and desktop width, using the approach of `PagePreview` (Requirement 15.10).

**As built (task 11).**
- The migration is `V10__site_chrome.sql` (V9 holds the media kinds of task 9). The table has no rows at first. The backend creates the draft when the admin screen first reads it, as a copy of the published row or empty, and creates the published row on the first publish. Before that, the public answer is `{"header":{"extras":[]},"footer":{"extras":[]}}`.
- `ConfigSchema.variant(field, when(name, fields...)...)` adds the two item kinds. Each case is an object whose first field is the kind with its one allowed name. The validator, the media and text walks and `PublicComponentAssembler` all follow the case a value names. `ComponentConfigPropertyTest` now covers a list of variants.
- `chrome.SiteChromeSchema` implements `ComponentType`, so the component validator and the public assembler check it. It is not a bean and is not in the component registry. Its `check` makes item ids `[A-Za-z0-9_-]{1,40}` and unique within a part, and keeps the Title and text labels on one line. Errors come back as `content.<path>`, for example `content.header.extras[1].text`.
- Deleting a published item needs an ADMIN (403 for an EDITOR). An item counts as deleted when it is in the published copy and in the current draft but not in the new content, so an EDITOR's save after an ADMIN's delete is not refused. Hiding an item is a change, not a delete. The admin answer lists `publishedItemIds` (`header/<id>`), so the screen disables Delete for an EDITOR.
- Publish checks only what visitors would see: shown Logos and shown image items must exist, be cleared and have alt text (errors at `header.logo.image` and so on). Claim warnings come from the shown Title and shown text items, with the text's path as `field`. Audit rows use entity type `SITE_CHROME` with no entity id; `detail` names what each part holds, never the texts.
- Public answer: hidden parts are left out and the `visible` flags removed. A Logo whose image is missing or uncleared is left out (the website shows its own logo), and an image item without a showable image is dropped. The `ETag` is a hash of the answer, so it also moves when an image is cleared or loses its clearance. `Cache-Control: no-cache`.
- Website: `cms/api/siteChrome.ts` and `useSiteChrome` ask once per visit; a failed request is not kept. `SiteHeader` and `SiteFooter` take `chrome`; `PageLayout` passes the two parts. `components/SiteChromeParts.tsx` draws the items (`ChromeItemView`, `FooterChromeRow`); images go through `ComponentImage`, so the preview shows unsaved and uncleared images. The header's menu now has `flex: 1 0 auto`, so the Title and the items shrink first; with no published content the header measures as before (layout check 469 of 469). Logo heights: SMALL 32, MEDIUM 48, LARGE 64 px from `lg`, at most 48 px below it, and 32 px at the header breakpoint and below, where the items move into the menu drawer.
- Admin: "Header and footer" in the admin menu opens `admin/chrome/SiteChromeScreen.tsx` with one `ChromePartEditor` per part. Items reorder by drag and drop, by keyboard on the drag handle, and by arrow buttons. The preview uses `PagePreview`'s `ScaledFrame` and `PreviewComponentImage`, and renders the real `SiteHeader` with a `collapsed` setting for phone and tablet. The footer preview shows the new row and a placeholder for today's columns, because those columns follow the browser window's breakpoints.
- `layout-check.mjs --chrome test` (`npm run layout:check:chrome`) serves the largest header and footer an Editor can publish through a stub of `/api/v1/site-chrome` and checks that they are drawn. The header passes everywhere and no page scrolls sideways (a wide logo with a long footer title used to push 10 px past a 375 px screen; the footer's home link now wraps). The footer did not fit its 120 px budget with any published row. The owner chose option A of decision D-1 (2026-12-31): the footer takes 6 items; on desktop (wider than 1024 px) `FooterChromeRow` is one line with `overflow: hidden`, the Title and text items end with an ellipsis, and each item is at most 320 px wide; at 1024 px and below it wraps. With `--chrome test` the check allows a 200 px footer, adds what the footer grew over 108 px to each page's height budget, and fails a footer row of more than one line on desktop. The preview passes its screen size to the row as `collapsed`.


### Collapsible left navigation (Requirement 16)

All in `web/src/components`:

- `PageLayout` holds `navCollapsed` from `useStoredState('ssasr.leftnav.collapsed', false)`, a small hook over `localStorage` that ignores storage errors (private browsing) and listens to the `storage` event so other tabs follow (Requirement 16.3).
- From `md` up, `LeftNav` renders inside `LeftNavFrame`. Open, the frame has today's width and a button at its top ("Hide section navigation", `aria-expanded="true"`, `aria-controls` the nav list). Hidden, the frame takes no width and the nav list is not rendered, so it is out of the tab order; a small sticky button at the left edge of the content ("Show section navigation", `aria-expanded="false"`) opens it again (owner, Q19). The width changes with a CSS transition that is switched off for `prefers-reduced-motion` (Requirement 16.6). The content column is `flex: 1`, so it takes the freed width (Requirement 16.1).
- Below `md`, the frame is not shown. A "Section navigation" button above the page title opens an MUI `Drawer` (`anchor="left"`) with the same `LeftNav`. The drawer closes on a link click (`onNavigate`), Escape and a tap on the backdrop, and returns focus to the button (Requirement 16.4). MUI's `Drawer` traps focus while open.
- `LeftNav` becomes a flat list (Requirement 17.4): the group rendering, `Collapse` and the Left and Right keys are removed; Up, Down, Home and End stay (Requirement 16.5).
- `scripts/layout-check.mjs` gains a `--leftnav collapsed` pass that sets the storage key before each load. The assertions apply to the expanded pass as today; the collapsed pass must show no horizontal overflow and no page taller than its expanded height (Requirement 16.7).

**As built (task 7).**
- Breakpoint: the panel shows wider than the header breakpoint (1024 px, `HEADER_COLLAPSE_QUERY`), not from `md` (900 px). Between 900 and 1024 px the header is already the phone drawer, and the layout check has always asserted no left navigation at 1024 px and below. The "Section navigation" button and its drawer take over at the same width.
- `LeftNavFrame` is in `web/src/components/LeftNavFrame.tsx`, with `SectionNavDrawer` for small screens. The hide button ("Hide section navigation", a chevron) sits on the heading row of `LeftNav` through its new `toolbar` prop, so the panel gets no taller. `LeftNav` also gained `listId` (the target of `aria-controls`) and `onNavigate` (the drawer closes on a link). The frame clips with `overflow: clip`, because `hidden` would make it a scroll container and stop the panel from sticking.
- Hidden, the panel is not rendered. The open button ("Show section navigation") is in a sticky box of zero width at the left edge of the content, below the header. After a click, focus moves to the button that undoes it. The stored value is `"true"` or `"false"` under `ssasr.leftnav.collapsed`; `web/src/utils/useStoredState.ts` ignores storage errors and follows the `storage` event.
- With the panel hidden, two pages get taller, because an image that fills a column grows with the freed width: Featured Research (1145 to 1201 px at 1920 x 1080) and Collaborate > Academic (1257 to 1324 px). Both are Extended pages and stay within 2160 px. The collapsed pass therefore checks the same height budgets as the expanded pass, plus no horizontal overflow, the hidden panel and the open button. It lists the pages that get taller instead of failing them. `npm run layout:check` includes the pass. The expanded pass also checks the hide button on big screens and the "Section navigation" button on small ones.
- Tests: Node 22+ has its own `localStorage` global, which is undefined without `--localstorage-file` and hides jsdom's. `src/setupTests.ts` installs an in-memory one when storage is not usable.

### Navigation depth and sub-menus as tabs (Requirement 17)

Today the BioPhoton site has three levels: "BioPhoton Research" (`/biophoton`, in the header), 12 section GROUP Pages (`/biophoton/about`, ...) and 54 sub-pages under them. After the change: `/biophoton` is the Header_Menu_Item, the 12 sections are its Left_Nav_Items, and each section Page shows its former sub-pages as Tabs. The main site already has two levels.

**Data.** Migration `V10__tab_pages.sql`:

```sql
ALTER TABLE page_tab
  ADD COLUMN page_title VARCHAR(200) NULL,          -- title of the sub-page this Tab was made from
  ADD COLUMN built_in_layout BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN legacy_path VARCHAR(200) NULL,         -- the old address; keeps the seed from recreating the sub-page
  ADD UNIQUE KEY uk_tab_legacy_path (legacy_path);
```

`page_title` is the former sub-page's title (owner, Q22) and is editable in the Tab editor; when empty, the Tab title is used. The description for search engines is the Page's. The built-in layout setting of Requirement 14 moves to the Tab for converted Pages; a Page's `built_in_layout` stays for Pages that were never sub-pages.

**Depth rule** (Requirement 17.2). `PageService.create` and `update` load the new parent: if it has a parent, 400 with the message of the requirement on the field `parentId`. A Page that has children cannot be moved under any parent. `GROUP` is accepted only for a Page without a parent. `NavigationDepthPropertyTest` runs random sequences of creates and moves against the service rules.

**Conversion** (`page.NavigationFlattener`, Requirement 17.5 to 17.7). An `ApplicationRunner` ordered after `SeedRunner`. It selects Pages that have a grandparent, ordered by parent and `sort_order`, and converts each in its own transaction:

1. On the parent, create one Tab per Tab of the sub-page: for the usual single Tab, slug = last path segment, title = the sub-page's menu label (cut to 100), `page_title`, `has_code_content` and `built_in_layout` from the sub-page, `legacy_path` = its path. A sub-page that an Editor gave several Tabs gives several Tabs, slugs `<segment>-<tab slug>`, titles `<menu label>: <tab title>`; only the first carries `legacy_path`. A slug already taken on the parent gets `-2`, `-3`.
2. Move the Sections to the new Tab (`UPDATE page_section SET tab_id = ?`), so Editors' text, layout and versions are kept, and `section_media` stays valid.
3. Rewrite nothing in bodies; old links work through the redirect (Requirement 17.9).
4. Delete the sub-page (its now empty Tabs go with it by cascade). Audit: one row per sub-page, action `UPDATE` on the parent with detail "tab from <old path>".
5. When the parent is a GROUP, it becomes CONTENT, keeps its `PUBLISHED` state, and its empty seed Tab (if any) is removed so the first former sub-page is the first Tab (Requirement 17.6).

A second run finds no Page with a grandparent and does nothing. `SeedService` must not recreate the sub-pages on a later start: it skips any seed path that is a `legacy_path` of a Tab. The generated seed files do not change.

**Redirects** (Requirement 17.9, owner Q21). Only the website redirects. Its built-in data (`legacyRedirects`) gets the 54 old addresses, generated from `data/biophoton/navigation.ts`, each as a route that renders `<Navigate replace to="/parent?tab=slug">`. A typed address or bookmark reaches the Backend, gets `index.html` through the normal fallback, and React Router redirects. The Backend keeps `legacy_path` only so that the seed does not recreate converted sub-pages.

**API** (Requirement 17.12). `NavigationService` returns two levels: top-level Pages and their children. The public Tab view gains `pageTitle` and `builtInLayout`.

**Website.**

- Built-in data: `data/biophoton/navigation.ts` keeps its sections and sub-items as the source of the fallback; `createBiophotonRoutes` builds one route per section, rendering `BuiltInTabsPage` (the sub-items as Tabs, each showing its existing page component), plus redirects from the old sub-page addresses (Requirement 17.11).
- `web/src/cms/builtInTabs.ts` maps `section path` and `tab slug` to the page component, so that a CMS Tab with `builtInLayout` shows the same component (Requirement 17.10). The 26 and 4 path lists of `builtInLayout.ts` are rewritten as `path?tab=slug` keys where they named sub-pages; `BuiltInLayoutListsTest` (Requirement 14) follows.
- `CmsTabSections` and `TabBar` select the Tab from `?tab=`, and `DocumentMeta` sets the browser title to "<pageTitle or Tab title> | <site name>" while a Tab other than the Page's own is selected; the description stays the Page's (Requirement 17.8).
- `SiteHeader` renders each top-level item as a link; nested dropdowns and the nested drawer entries are removed (Requirement 17.3, Q20). `findSection` returns the top-level item of the current path, and `LeftNav` lists its children flat.
- `scripts/layout-inventory.json` keys the 54 sub-page budgets by `path?tab=slug`; `layout-check.mjs` and `cms-parity.mjs` take their route lists from it (Requirement 17.13).

**As built (task 6).**
- The migration is `V7__tab_pages.sql` (V5 and V6 were the next free numbers when task 5 was built; the "V10" above was a guess). `SchemaTest` expects seven migrations.
- The depth rule is the pure `DepthRule.refusal(...)`, used by `PageService.checkDepth`. It runs on create, and on update only when the parent changes, so a deep tree from before the conversion stays editable until it is converted.
- `NavigationFlattener` is an `ApplicationRunner` with `@Order(3)` (the seed is `@Order(2)`). It logs one line when it converts something and nothing when there is nothing to do. The seed skips a path that is the `legacy_path` of a Tab.
- Public Tabs carry `pageTitle` and `builtInLayout`. `PUT /api/v1/admin/tabs/{id}/built-in-layout` is ADMIN only and refuses (409) the two interleaved Tabs. `UpdateTabRequest.pageTitle` is optional: when it is missing, the stored value stays; when it is empty, the value is cleared.
- Website: `cms/builtInTabs.ts` holds the page-module registry (moved from `biophotonRoutes.tsx`, which re-exports `findBiophotonPage`). `cms/BuiltInTabsPage.tsx` gives each built-in page component a CMS page with just its Tab, titled with the Tab's `pageTitle`. The components and `PageShell` therefore work unchanged. A Tab that an Editor added has no component and shows its Sections in a `PageShell`.
- `PageShell` draws the Tab bar (`TabBarSlotProvider` in `CmsContext`) under the title bar, in place of the content's top padding. On these pages `TabBar` is `dense` (40 px tabs, 8 px below), so each Tab adds about 16 px. With the standard bar (+48 px), 7 of the 54 Tabs went over their sub-page's budget by 6 to 29 px. The section pages always use a horizontal bar: `SIDE` is drawn as `STANDARD` there.
- `CmsPageRoute` has a `tabsPage` prop. A section page that the backend still has as a GROUP shows its built-in Tabs instead of redirecting to a child, which would loop through the old-address redirect. `mapNavigation` keeps two levels.
- Browser title: `DocumentMeta` passes `?tab=` to `resolve`. `pageMeta` lists each section page (with its first Tab's title) and each Tab by `path?tab=slug`, with today's sub-page wording ("History – About | SSASR") and the section page's description. With a CMS answer, a Tab with a `pageTitle` that the website does not know gets "<pageTitle> | SSASR".
- Admin: the Tab dialog has a "Browser title" field (`pageTitle`). `TabBuiltInLayoutPanel` is the built-in switch of Requirement 14 for a Tab made from a sub-page; `BuiltInLayoutPanel` now wraps one switch component for pages and Tabs.
- The 54 redirects are `tabRedirects()` in `legacyRedirects.ts`, generated from `data/biophoton/navigation.ts`. The researcher profiles stay at `/biophoton/researchers/<id>`, and the left navigation marks Researchers on them.

## Testing

| Requirement | Tests |
|---|---|
| 1 | `npm test`, `npm run build`, `npm run layout:check`, `cms-parity` in `web/`; a script compares `web/` with `ssasr-unified` at `36aaa3b` for the copy commit |
| 2, 3, 6 | `WebsiteRouterTest` (WebTestClient on a temporary `SSASR_WEB_DIR`): file and content type, deep link and `/admin/pages` fallback, `/assets/missing.js` 404, unknown `/api` 404 Problem_Response, `HEAD`, `POST` 404, cache headers per kind, 304, gzip, `/healthz`, start-up without the setting; `WebsitePathPropertyTest` (any path: a file inside the directory, `index.html`, or 4xx) |
| 4 | Header and policy tests with a new nonce per response; `CrossSiteWriteFilterTest`; `ProdSettingsGuardTest` for a non-empty origin list; the browser test below |
| 7 | `scripts/image-smoke.ps1` (on request): build, start with MySQL, check `/`, a deep link, a hashed asset, `/api/v1/navigation`, `/healthz`, `/actuator/health/liveness` |
| 8, 14 | Migration defaults; layout values accepted and refused; 409; audit; public output without defaults; built-in layout ADMIN only and the 4 pages refused; `BuiltInLayoutListsTest` against `builtInLayout.ts` |
| 11 | `ComponentSchemaPropertyTest` per type (generated valid configs pass; one mutation fails with its path); assembler: cleared, uncleared, missing per `onMissing`; publish checks; claim warnings from component text |
| 12, 13 (backend) | Sniffer cases; limits with no partial file left; uncleared not served; range 206 and 416; key lookup and uniqueness; PDF headers; Table_Data property test |
| 9, 10, 11 to 13 (frontend) | Vitest: grid widths, rows, equal height (computed styles), Card_Styles, Tab_Styles and `SIDE` fallback; layout controls and preview breakpoints; registry unknown type and error boundary; each carousel preset; `VIDEO`, `DATA_TABLE`, `PDF` renderers and missing notices; sheet and Word importers against small sample files in `web/src/admin/importers/__fixtures__/` |
| 15 | Backend: schema accepted and refused values, limits, 409, roles (EDITOR edits, ADMIN removes published items; EDITOR publishes), audit, claims, publish checks, public answer and `ETag`, image left out. Frontend: each item kind, style and height, areas, logo replaced by a visible LEFT item, hidden items, fallback, drawer behaviour below `md`, preview; the layout check with the test items |
| 16 | Vitest: collapse and expand with mouse and keyboard, `aria-expanded`, stored choice and storage errors, drawer open and close (link, Escape, backdrop) with focus return, flat list with Up, Down, Home and End; the collapsed pass of the layout check |
| 17 | Backend: depth refused on create, update and move; `NavigationDepthPropertyTest`; `NavigationFlattenerTest` on the seeded database (54 Tabs, 12 CONTENT Pages, Sections and an Editor's change kept, audit rows), second run unchanged, a later seed run does not recreate sub-pages; two-level navigation. Frontend: flat left navigation, header links without dropdowns, Tab title in the browser title, `BuiltInTabsPage` fallback, the 54 website redirects |
| 4.1 to 4.4 (browser) | `web/scripts/csp-check.mjs`: Playwright with the installed Chrome loads every route and `/admin` from the Backend serving `web/dist` with the `prod` policy, and fails on any `securitypolicyviolation` event or console report |

The coverage rule of `ssasr-backend` task 15.1 is extended to `site` and `component` (Requirement 18.14).

## Kiro Configuration (Requirement 19)

The four steering files of `ssasr-unified` move to `ssasr-backend/.kiro/steering/` with a `web-` prefix:

| File | Inclusion |
|---|---|
| `web-project-structure.md`, `web-fixes-workflow.md` | `fileMatch`, `fileMatchPattern: "web/**"` |
| `web-biophoton-project-notes.md` | `manual`, as today |
| `open-decisions.md` | always (no front matter), so the session reminder keeps working |

Paths inside them change from `src/...` to `web/src/...`, and their references to specs point to `../ssasr/ssasr-unified/.kiro/specs/...`, which stay in place as reference. The backend `project-structure.md` gains the sections of Requirement 19.1. The workspace steering of `paid_projects` (which lists the projects) is the owner's file; the final report suggests the change instead of making it.

## Order of Work and Rollback

1. Copy the website (one commit), then the follow-up commits of "Copying the website". Nothing changes for Visitors.
2. Website serving, headers, cross-site filter, image and compose file. Check with the smoke test and the browser test. Deploy.
3. Layout data, rendering, editor and the built-in layout setting.
4. Component registries and `CAROUSEL`.
5. Media kinds, streaming upload, `VIDEO`, the lab tour key.
6. `DATA_TABLE`, Word import, `PDF`.
7. Collapsible left navigation (frontend only; it can also be done right after step 1).
8. Header and footer items (needs the schema vocabulary of step 4).
9. Navigation depth and the conversion of sub-pages to Tabs. It touches the header, the left navigation, the routes and the layout inventory, so it is best done right after step 3 (layout) and before the left navigation work of step 7, which then builds on the flat list.

Rollback after step 2: the previous backend image and the `ssasr-unified` nginx image can still be built from their commits and run with the old `docker-compose.site.yml`. The new migrations only add columns with defaults, so the older backend still reads the database (it ignores the new columns), except that Component Sections and new media kinds created after the upgrade would not show there.

## Alternatives Considered

| Choice | Chosen | Not chosen, and why |
|---|---|---|
| Serving the files | Router with a predicate, files from `SSASR_WEB_DIR` | nginx in the same image (two processes in one container); website inside the jar (`mvn verify` would need Node, and the jar would change with every text fix of the website) |
| `index.html` nonce | Placeholder written by Vite, replaced per response | Hashes of inline styles (Emotion's styles are not known at build time); `'unsafe-inline'` for styles (weakens the policy the owner asked for) |
| Large uploads | Streaming raw body | Multipart (the reader keeps parts within a disk limit set for images, and two limits per part type are not possible) |
| Component data | One JSON column checked by a schema in code | One table per type (a migration for every new type) |
| PDF display | `pdfjs-dist` in a canvas | `<iframe>` or `<object>` with the browser viewer (no inline display on most phones; needs `frame-src` or `object-src`) |
| Conversion | In the browser (owner, D25) | On the server (more attack surface for file parsers; the owner preferred the browser) |
| Built-in layout list | One Java list, a Java migration, the seed and a test against the TS list | Only the TS list (the Backend could not refuse the 4 pages); only SQL (a database seeded after the migration would miss the flag) |
