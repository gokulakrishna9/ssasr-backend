# Requirements Document: One Application and the Page Layout Editor

## Introduction

Today the site runs as two containers next to MySQL: the `ssasr-unified` nginx serves the React app and proxies `/api/` to `ssasr-backend` (spec `ssasr-backend`, Requirement 11.9 and decision D8). This spec changes that and adds the first Phase 2 feature:

- **Part A: one application.** The React app moves into `ssasr-backend`, and `ssasr-unified` stays only as a reference. The WebFlux backend serves the React app: a request that is not for the API or the Actuator gets a file of the website build, or `index.html` so React Router can render the route. Backend and website are built into one Docker image without nginx. Because the site and the API now share one address, the browser is told to accept content and requests from this site only.
- **Part B: the page layout editor.** Moved here from "Phase 2" item 1 of the `ssasr-backend` requirements. An Editor arranges the Sections of a Tab on an MUI `Grid`, sets their widths and card style, and chooses the look of the tab bar. A Section can also be a configurable component (a carousel, a video, a table from Excel or a PDF viewer), and new component types (for example a chart) can be added later through one registry. Word documents can be imported as rich text. Excel and Word files are converted in the Editor's browser.

- **Header, footer and left navigation.** Editors add text labels and images to the header and footer, and Visitors can collapse the left navigation.

Editing the menu entries of the header and left navigation (Phase 2 items 2 and 3) stays in the `ssasr-backend` requirements and is not part of this spec.

## What This Spec Changes in Earlier Requirements

| Earlier requirement | Change |
|---|---|
| `ssasr-backend` D8 (backend next to nginx, which proxies `/api`) | Replaced by D9 to D11. |
| `ssasr-backend` 1.1 (no dependency on `ssasr-unified`) | Still true, and stricter: the website source is part of `ssasr-backend` (`web/`), and nothing reads `ssasr-unified` any more. `mvn verify` still needs no Node. |
| `ssasr-backend` 10 (the Frontend is `ssasr-unified`) | The Frontend is `ssasr-backend/web`, and the criteria of `ssasr-backend` Requirement 10 apply there. |
| `ssasr-backend` 11.1 (CORS from `SSASR_ALLOWED_ORIGINS`) | In the `prod` profile no other origin is allowed (Requirement 4). The `dev` profile keeps the Vite origins. |
| `ssasr-backend` 11.9 (`nginx.conf` proxies `/api/`) | Replaced by Requirements 2 to 7. The `Dockerfile` stays multi-stage, non-root, port 8080. |
| `ssasr-backend` 8 (Media are images up to 5 MB) | Media can also be videos (Requirement 12) and PDF files (Requirement 13). The image rules do not change. |
| `ssasr-backend` Phase 2 item 1 | Moved here as Part B. |
| `ssasr-backend` 2, 5 and 6 (pages nest under any parent; GROUP pages; navigation tree of any depth) | The menu has two levels; third-level Pages become Tabs (Requirement 17). GROUP Pages remain allowed at the top level only. |
| `ssasr/REQUIREMENTS.md` Part 1 Requirements 4 and 5, Part 4 (sub-page routes under each BioPhoton section, nested menus) | The 54 sub-pages become Tabs of the 12 section pages, with redirects from their old addresses (Requirement 17). Their text and components do not change. |
| `ssasr/REQUIREMENTS.md` Part 1 (project location, Docker and nginx deployment, Kiro configuration of `ssasr-unified`) | Superseded by Part A. Parts 1 to 4 still describe what the website shows and how it looks, now for the code in `web/`. |

## Decisions

Owner answers of 2026-12-29 are marked "owner".

| # | Decision | Value |
|---|---|---|
| D9 | Where the website code lives | `ssasr-backend/web/`, copied from `ssasr-unified`. `ssasr-unified` only gets a README note and is otherwise kept unchanged as a reference: no new work, no deployment (owner, Q1, confirmed 2026-12-29). |
| D10 | Who serves the website | The Backend serves the files of the production build of `web/` and the SPA fallback. No nginx in the image or the compose file. TLS is still ended in front of the container (host nginx, Caddy or a load balancer), because the refresh cookie is `Secure`. |
| D11 | One image | One multi-stage `Dockerfile` in `ssasr-backend`: a Node stage builds `web/`, a Maven stage builds the jar, and the run stage holds the JRE, the jar and the website files. |
| D12 | Where the files live in the image | Outside the jar, in a directory named by `SSASR_WEB_DIR`. The jar is the same with or without a website. |
| D13 | Base path | The website is served at `/` only. |
| D14 | Same site only | The browser may load scripts, styles, fonts, images and media and send API requests only to this site (owner, Q4). Links to other sites stay ordinary links. |
| D15 | Layout model | A Tab's Sections flow left to right on a 12-column MUI `Grid` and wrap to the next row. Each Section has a Width per Breakpoint, all editable including phones (owner, Q7). A Section can start a new row. Every Section in a row has the same height. |
| D16 | Styling | Only named styles from fixed lists that the theme defines: four Card_Styles and three Tab_Styles (owner, Q3). No free CSS, colours or fonts. |
| D17 | Defaults | A Section with no layout settings is full width, starts its own row and is `PLAIN`, as Sections look today. New and existing Sections start `PLAIN` (owner, Q3). |
| D18 | Built-in layout pages | Editors set the layout of these pages by hand in the editor (owner, Q5). The 4 interleaved pages keep their built-in layout (owner, Q6). |
| D19 | Components | A Section is either rich text or a component of a registered type with a validated configuration. Types are defined in code; Editors only fill in their settings. |
| D20 | Carousels | One `CAROUSEL` Component_Type with a few pre-configured Carousel_Presets that the Editor chooses from (owner, Q8). |
| D21 | Videos | Videos are uploaded to this site's Media library and shown with a `VIDEO` Component_Type. Nothing is loaded from `ssasr.org`. Until a video is uploaded, its place shows a "video missing" notice (owner, Q9). |
| D22 | Git history of the move | Not kept: the move is one commit that names the source commit (owner, Q10). |
| D23 | Video size | At most 200 MB per video (owner, Q11). |
| D24 | Carousel presets | `HERO`, `GALLERY`, `CARDS` and `THUMBNAILS` (owner, Q12). |
| D25 | Office files and PDF | Excel files become table data (JSON) and Word files become rich text, both converted in the Editor's browser. The Backend validates the result as it validates every other change. PDF files are stored in the Media library and shown in a viewer Component on the page. |
| D26 | Limits and originals | PDF files up to 20 MB (owner, Q13). The original Excel and Word files are not kept, only the converted content (owner, Q14). Images in a Word file are uploaded as uncleared Media, and the Editor places them in the text by hand (owner, Q15). |
| D27 | Header and footer | One header and one footer for the whole website (owner, Q17). Each has an editable Logo and Title (owner, Q18) and a few extra text labels and images, with fixed styles and sizes. An EDITOR may publish (owner, Q16). Today's logo and site name are the fallback; today's contact details and related sites stay in code. |
| D28 | Left navigation | On `md` and wider screens the left navigation hides completely, leaving a button that opens it again; the choice is kept in the browser. On phones it is a panel that opens from a button (owner, Q19). |
| D29 | Navigation depth | The menu has two levels only: header menu items, and under each one a flat left navigation. A left-navigation item has no sub-items. What were sub-menus are Tabs of the page (owner, 2026-12-29). |
| D30 | Sub-pages as Tabs | Header menu items are links only, with no dropdowns (owner, Q20). Old sub-page addresses are redirected by the website, not the server (owner, Q21). A Tab keeps its former sub-page's title (owner, Q22). |

## Glossary

The terms of the `ssasr-backend` glossary (Backend, Visitor, Editor, Admin, Page, Tab, Section, Media, Problem_Response, Claim_List) apply. In addition:

- **Frontend**: The React application in `ssasr-backend/web/`, including its admin area.
- **Website_Build**: The output of `npm run build` in `web/` (`index.html`, `assets/`, `ssasr-images/` and the other files of `public/`).
- **Reserved_Path**: A path that is `/api` or `/actuator` or starts with `/api/` or `/actuator/`. It is never answered with the website.
- **Breakpoint**: One of the MUI breakpoints `xs` (phones), `sm` (tablets), `md` (small desktops) and `lg` (1200 px and wider).
- **Width**: The number of the 12 grid columns a Section takes at a Breakpoint, from 1 to 12.
- **Card_Style**: The named look of a Section: `PLAIN` (no card, as today), `RAISED` (a card with a shadow on a background that differs from the page), `OUTLINED` (a card with a border) or `TINTED` (a card with a light theme colour).
- **Tab_Style**: The named look of a Page's tab bar: `STANDARD` (the MUI `Tabs` bar above the content, as today), `PILLS` (rounded buttons above the content) or `SIDE` (a vertical bar left of the content on `md` and wider).
- **Component**: A Section that shows a configurable React part instead of rich text, for example a carousel.
- **Component_Type**: A named kind of Component (for example `CAROUSEL`) with a configuration schema in the Backend and a renderer and settings form in the Frontend.
- **Component_Registry**: The one list of Component_Types on each side (Backend and Frontend).
- **Carousel_Preset**: A named, pre-configured look and behaviour of a carousel, defined in code: `HERO` (one wide slide at a time with the caption over the image, autoplay on, as on the home page), `GALLERY` (several slides side by side, as the BioPhoton Embla carousel), `CARDS` (one slide at a time with the caption below the image, autoplay off) and `THUMBNAILS` (one large slide with a row of small images to pick from).
- **Video**: A Media record that holds an uploaded video file instead of an image.
- **Document**: A Media record that holds an uploaded PDF file.
- **Table_Data**: The JSON form of one Excel or CSV sheet: a list of columns (name and kind: text, number, date or yes/no) and a list of rows of plain values. A `DATA_TABLE` Component shows it, and a later chart Component can read the same form.
- **Media_Key**: An optional unique name on a Media record (for example `lab-tour`) that built-in page code uses to find an uploaded file.
- **Extra_Item**: A text label or an image that an Editor adds to the header or footer, next to its Logo and Title.
- **Header_Menu_Item**: A top-level Page of a Site's menu, shown in the header.
- **Left_Nav_Item**: A child Page of a Header_Menu_Item, shown in the left navigation. It has no children.
- **Text_Style**: The named look of a text label: `TITLE`, `SUBTITLE` or `SMALL`, defined by the theme.
- **Built_In_Layout_Page**: A page that shows its built-in layout and text instead of its Sections: today the 26 pages in `builtInLayoutPaths` and the 4 in `interleavedPaths` of `src/cms/builtInLayout.ts`.

## Part A: One Application

### Requirement 1: Move the Website into ssasr-backend

**User Story:** As the site owner, I want the website and the backend in one project, so that one repository builds and describes the whole site.

#### Acceptance Criteria

1. THE website source of `ssasr-unified` (`src/`, `public/`, `assets/`, `scripts/`, `index.html`, `package.json`, `package-lock.json`, `tsconfig.json`, `vite.config.ts`, `LICENSE`) SHALL be copied to `ssasr-backend/web/` from the commit `36aaa3b` of `ssasr-unified` or a later one that the owner names, in one commit whose message names that source commit. The git history of `ssasr-unified` SHALL NOT be carried over (D22).
2. THE nginx files of `ssasr-unified` (`Dockerfile`, `nginx.conf`, `security-headers.conf`, `.dockerignore`) SHALL NOT be moved. Local files that are not source (`ssasr-unified.tar`, `layout-report*.json`, `home.html`) SHALL NOT be moved.
3. IN `web/`, `npm test`, `npm run build` (with `tsc --noEmit`), `npm run layout:check` and `node scripts/cms-parity.mjs` SHALL pass as they do in `ssasr-unified` today.
4. `ssasr-unified` SHALL get only a note at the top of its README that it is a reference copy and that the website now lives in `ssasr-backend/web`. No other file of `ssasr-unified` SHALL change.
5. THE seed generator (`tools/seed-generator`) SHALL read `web/` instead of `../ssasr/ssasr-unified`. The generated seed files SHALL NOT be regenerated or edited as part of the move.
6. THE `ssasr-backend` `.gitignore` SHALL exclude `web/node_modules/`, `web/dist/` and the layout and parity reports.

### Requirement 2: Serve the Website from the Backend

**User Story:** As a Visitor, I want the website to load from the same server as its content, so that the site needs only one application.

#### Acceptance Criteria

1. WHEN a `GET` or `HEAD` request for a path that is not a Reserved_Path names a file of the Website_Build, THE Backend SHALL answer 200 with that file and the content type for its extension.
2. WHEN a `GET` or `HEAD` request for a path that is not a Reserved_Path and not under `/assets/` or `/ssasr-images/` names no file, THE Backend SHALL answer 200 with `index.html`, so that React Router renders the route, including its not-found page.
3. WHEN a request under `/assets/` or `/ssasr-images/` names no file, THE Backend SHALL answer 404 and SHALL NOT answer with `index.html`.
4. WHEN a request for a Reserved_Path matches no endpoint, THE Backend SHALL answer as today (404 Problem_Response for `/api`), and SHALL NOT answer with `index.html`.
5. THE Backend SHALL refuse any method other than `GET` and `HEAD` on website paths (405 or 404), and SHALL NOT need a login for them. The `/admin` screens are website paths; their data stays protected by the admin API.
6. THE Backend SHALL resolve a request path only inside `SSASR_WEB_DIR`. A path with `..`, an encoded slash or backslash, or a link that leaves the directory SHALL be answered with 404 (or 400), never with a file outside it.
7. THE Backend SHALL NOT serve a directory listing, and SHALL answer `/` with `index.html`.
8. THE Backend SHALL serve the files without blocking an event-loop thread.

### Requirement 3: Caching and Compression

**User Story:** As a Visitor, I want pages to load fast and to show a new release at once, so that I neither wait nor see an old version.

#### Acceptance Criteria

1. THE Backend SHALL send `Cache-Control: public, max-age=31536000, immutable` for files under `/assets/` except `/assets/images/`, because their names contain a content hash.
2. THE Backend SHALL send `Cache-Control: public, max-age=604800` for files under `/assets/images/` and `/ssasr-images/`, because their names are not hashed.
3. THE Backend SHALL send `Cache-Control: no-cache` with `index.html`, including every SPA fallback, so that a new release is picked up on the next visit.
4. THE Backend SHALL send `ETag` or `Last-Modified` with the files of the Website_Build and SHALL answer a matching conditional request with 304. `index.html` is the exception: it carries a new nonce in every response (Requirement 4.3), so it is always sent in full.
5. THE Backend SHALL compress text responses of at least 1 KB (HTML, CSS, JavaScript, JSON, SVG) when the client accepts it, and SHALL NOT compress images that are already compressed.
6. THE caching rules of the API (`no-store` on admin and auth, ETags on public pages and navigation) SHALL NOT change.

### Requirement 4: Same Site Only

**User Story:** As the site owner, I want browsers to accept content and requests from this site only, so that injected or foreign content cannot run and other sites cannot use the API.

#### Acceptance Criteria

1. THE Backend SHALL send a `Content-Security-Policy` with every website response that allows scripts, styles, fonts, images, media and connections only from the site itself (`'self'`), with `object-src 'none'`, `base-uri 'self'`, `form-action 'self'` and `frame-ancestors 'self'`.
2. THE policy SHALL NOT allow `'unsafe-eval'` or `'unsafe-inline'` for scripts. The JSON-LD block in `index.html` is data and SHALL stay a non-executable `application/ld+json` block.
3. THE styles that MUI (Emotion) writes at run time SHALL be allowed with a nonce that the Backend creates for each `index.html` response. IF a library needs inline style attributes, THEN only `style-src-attr 'unsafe-inline'` MAY be added, and the design SHALL name the library.
4. THE policy MAY allow `data:` and `blob:` for images only, because the admin screens show uploaded images as blob URLs, and MAY allow `worker-src 'self' blob:` for the PDF viewer and the file converters of Requirement 13. The policy SHALL NOT be relaxed in any other way for them.
5. THE website SHALL load nothing from another site. Today the only such resource is the lab tour video (`https://ssasr.org/wp-content/uploads/videos/Final-Lab Tour with Audio.mp4` in `src/data/videos.ts`); its address SHALL be removed, and the video SHALL be handled as Requirement 12 describes.
6. IN the `prod` profile, THE Backend SHALL allow no cross-origin API access: it SHALL send no `Access-Control-Allow-Origin` header and SHALL refuse to start when `SSASR_ALLOWED_ORIGINS` is not empty.
7. THE Backend SHALL refuse with 403 every API request that changes data (`POST`, `PUT`, `PATCH`, `DELETE`) and carries an `Origin` header of another origin or `Sec-Fetch-Site: cross-site`.
8. THE Backend SHALL also send on every website response `X-Content-Type-Options: nosniff`, `X-Frame-Options: SAMEORIGIN`, `Referrer-Policy: strict-origin-when-cross-origin` and `Permissions-Policy: camera=(), microphone=(), geolocation=()`, and `Strict-Transport-Security` in the `prod` profile.
9. THE Backend SHALL NOT reveal its server software or version in a header or an error page.
10. THE `dev` profile and the Vite dev server MAY relax the policy for hot reloading. The relaxation SHALL NOT reach the `prod` profile.

### Requirement 5: Configuration and Start-Up

**User Story:** As a developer, I want the backend to run with or without the website files, so that API work and tests need no website build.

#### Acceptance Criteria

1. THE Backend SHALL read the website directory from `SSASR_WEB_DIR`.
2. IF `SSASR_WEB_DIR` is not set, or the directory has no `index.html`, THEN THE Backend SHALL start, serve the API as today, answer website paths with 404, and log one warning at start-up.
3. THE Docker image SHALL set `SSASR_WEB_DIR` to the directory that holds the Website_Build.
4. THE development set-up SHALL keep working: `npm start` in `web/` with its `/api` proxy to `http://localhost:8080`, and `mvn spring-boot:run` without a website.
5. THE Website_Build in the image SHALL use the same-origin API (`VITE_API_BASE_URL` unset, so `/api/v1`) and the CMS switched on.

### Requirement 6: Health and Operations

**User Story:** As the site owner, I want health checks that keep working, so that the container is restarted only when it is really broken.

#### Acceptance Criteria

1. THE image health check SHALL use `/actuator/health/liveness`, as the backend image does today.
2. THE Backend SHALL answer `GET /healthz` with 200 and a short text body without login, so that a load balancer or monitor set up for the nginx image keeps working (owner, Q2).
3. THE request log SHALL record website requests with method, path, status and time, like API requests, and SHALL NOT log query strings.
4. WHILE the database is down, THE Backend SHALL keep serving the website files, so that every page shows its built-in content.

### Requirement 7: One Docker Image and Its Compose File

**User Story:** As the site owner, I want to build and run the whole site as one image next to MySQL, so that deployment has fewer parts.

#### Acceptance Criteria

1. THE `ssasr-backend` `Dockerfile` SHALL build in stages: Node 22 runs `npm ci` and `npm run build` in `web/`; Maven builds the jar; the run stage holds only the JRE, the jar and the Website_Build, runs as a non-root user and listens on port 8080.
2. `docker build .` in `ssasr-backend` SHALL be enough; no other folder is needed.
3. THE Node stage SHALL keep the optional `extra_ca` build secret of today's `ssasr-unified` Dockerfile, so the image can be built behind a proxy that re-signs HTTPS. The certificate SHALL NOT be stored in the image.
4. THE image build SHALL NOT run the test suites; they run with `mvn verify` and `npm test`.
5. THE run stage SHALL NOT contain Node, npm, the website source or `node_modules`.
6. `docker-compose.site.yml` SHALL start MySQL and the one application container, with only the application port on the host (default `127.0.0.1:8080`), and SHALL keep the settings of today (`prod` profile, required `SSASR_JWT_SECRET`, volumes for the database and the images). `SSASR_ALLOWED_ORIGINS` SHALL be removed from it.
7. THE `ssasr-backend` README SHALL describe the build and the first start with the new image, and SHALL keep the note that the database and the image directory are backed up together.

## Part B: Page Layout Editor

### Requirement 8: Layout Data

**User Story:** As an Editor, I want the layout of a Tab saved with its Sections, so that the website shows it the same way every time.

#### Acceptance Criteria

1. THE Backend SHALL store for each Section a Width for each Breakpoint (`xs`, `sm`, `md`, `lg`), a "starts a new row" flag and a Card_Style, through a new Flyway migration.
2. THE migration SHALL give every existing Section the defaults of D17 (Width 12 at every Breakpoint, new row, `PLAIN`), so that no page changes its look.
3. THE Backend SHALL store for each Page a Tab_Style, with `STANDARD` as the default for existing Pages.
4. WHEN a Section is created or updated with layout fields, THE Backend SHALL accept a Width only from 1 to 12, and a Card_Style and a Tab_Style only from their lists, and SHALL answer anything else with 400 and the failing fields.
5. A layout change SHALL follow the rules of every other change: the `version` field (409 on a stale version), the roles of the `ssasr-backend` spec (an EDITOR may change layout), an audit row, and an update of `page.updated_at`.
6. THE public page API SHALL return the layout fields of each visible Section and the Page's Tab_Style. A field that has its default value MAY be left out.
7. THE layout fields SHALL NOT hold free text, CSS, class names or colours.

### Requirement 9: Layout on the Website

**User Story:** As a Visitor, I want sections set side by side and in cards where the Editor chose it, so that a page reads well on every screen.

#### Acceptance Criteria

1. THE Frontend SHALL render the Sections of each Tab placement (TOP and BOTTOM) in an MUI `Grid` container, each Section as a `Grid` item with its Width per Breakpoint.
2. WHEN a Section starts a new row, THE Frontend SHALL begin a new row before it.
3. THE Frontend SHALL give every Section in one row the same height.
4. THE Frontend SHALL draw a Section with its Card_Style from the theme. `RAISED` SHALL look raised against the page background (shadow and a different background colour).
5. THE Frontend SHALL draw the tab bar in the Page's Tab_Style. On screens narrower than `md`, `SIDE` SHALL fall back to `STANDARD`.
6. THE code-driven parts of a page SHALL stay where the page component puts them, between the TOP and the BOTTOM Sections, as today.
7. WHILE the Backend does not answer, THE Frontend SHALL show the built-in content as today (`ssasr-backend` Requirement 10.3).
8. THE pages SHALL keep passing `npm run layout:check` at 1920 x 1080 with the seeded backend, and SHALL show no horizontal scroll from 320 px to 1920 px wide.

### Requirement 10: Layout Editor in the Admin Screens

**User Story:** As an Editor, I want to set section widths and styles where I edit the sections, and see the result at once, so that I need no developer to change a layout.

#### Acceptance Criteria

1. THE page editor SHALL show for each Section a drop-down for its Width at each Breakpoint, a "Start a new row" switch and a drop-down for its Card_Style, saved with the Section's Save.
2. THE page editor SHALL show a drop-down for the Page's Tab_Style, saved with the page fields.
3. THE preview SHALL show the layout with unsaved changes, SHALL let the Editor switch between phone, tablet and desktop width, and at desktop width SHALL mark where a 1920 x 1080 screen ends.
4. THE page editor SHALL keep reordering by drag and drop and by keyboard, and the order SHALL be the order in which Sections flow through the grid.
5. THE layout controls SHALL be labelled and usable with the keyboard alone, like the other admin controls.
6. WHEN a Section has the default layout, THE page editor SHALL show its controls with the default values, not empty.

### Requirement 11: Configurable Components

**User Story:** As an Editor, I want to place configurable parts such as a carousel on a page, and as a developer I want to add new kinds (for example a chart) in one place, so that pages can grow without page-specific code.

#### Acceptance Criteria

1. A Section SHALL be either rich text (as today) or a Component. A Component Section has a Component_Type and a configuration instead of a rich-text body, and has a heading, visibility, placement, order and layout like every Section.
2. THE Backend SHALL keep one Component_Registry: for each Component_Type, its name and a configuration schema (allowed fields, their types, required fields, lengths, number ranges and list sizes). Adding a type SHALL need one registry entry, its tests, and no database migration.
3. WHEN a Component Section is created or updated, THE Backend SHALL validate its configuration against the schema of its type, and SHALL answer an unknown type, an unknown field, a wrong type or a value out of range with 400 and the path of the failing field.
4. A configuration SHALL NOT hold HTML, scripts, CSS or class names. Text fields SHALL be plain text. Images SHALL be referenced by Media id only. A link SHALL follow the link rules of the rich text (`https`, `http`, `mailto`, `tel` or a path starting with `/`).
5. A configuration SHALL be at most 256 KB (the request limit of the API), and the Backend SHALL store the validated form, never the request text, as it does for rich text.
6. THE rules for images in rich text SHALL apply to Components: an uncleared or missing image is left out of the public answer, and a page cannot be published while an image in a Component lacks alt text.
7. THE claim check SHALL cover the text fields of Components, and publishing a page with warnings SHALL need the same confirmation as today.
8. THE Frontend SHALL keep one Component_Registry: for each Component_Type, a renderer for the website and a settings form for the page editor. Adding a type SHALL need one registry entry, its renderer, its form and their tests.
9. THE page editor SHALL offer "Add component" with the list of registered types, and SHALL show the settings form of the chosen type. The preview SHALL show the Component with unsaved settings.
10. WHEN the Frontend meets a Component_Type it does not know, or a Component fails to render, THE Frontend SHALL leave that Section out and SHALL show the rest of the page.
11. A Component SHALL work under the policy of Requirement 4: no `eval`, no inline scripts, nothing loaded from another site.
12. THIS spec SHALL deliver four Component_Types: `CAROUSEL` (criteria 13 to 16), `VIDEO` (Requirement 12), `DATA_TABLE` and `PDF` (Requirement 13).
13. A `CAROUSEL` configuration SHALL hold a Carousel_Preset and 1 to 20 slides. Each slide is an image from the Media library with optional caption and optional link. Alt text comes from the Media record.
14. EACH Carousel_Preset SHALL set the look and behaviour in code (slides per view, image shape, caption position, arrows and dots, autoplay and its interval). The Editor SHALL be able to change only autoplay on or off and, where the preset autoplays, the interval from 3 to 15 seconds. Adding a preset SHALL need one entry in the Frontend and one in the Backend schema.
15. THE `HERO` and `GALLERY` presets SHALL look like today's home page hero carousel and BioPhoton (Embla) carousel, reusing their components.
16. EVERY carousel SHALL stop autoplay when the visitor asks for reduced motion, SHALL have a pause control while it autoplays, and SHALL be operable with the keyboard.

### Requirement 12: Videos

**User Story:** As an Editor, I want to upload videos to this site and place them on pages, so that the site shows them without depending on another site.

#### Acceptance Criteria

1. THE Media library SHALL accept video uploads in MP4 and WebM, up to a size set by `SSASR_VIDEO_MAX_MB` (default 200 MB, open question Q11). Image uploads keep their 5 MB limit.
2. THE Backend SHALL decide the video format from the file's bytes, not from its name or the declared type, and SHALL refuse any other format with 400.
3. THE Backend SHALL write an upload to disk as it arrives, without holding the whole file in memory, and SHALL remove a partial file when the upload fails or is too large.
4. A Video SHALL have a title (required before publishing, the counterpart of an image's alt text), an optional description, an optional poster image from the Media library, and the copyright clearance of images: only an ADMIN clears it, and an uncleared Video is not served to Visitors.
5. THE public media address SHALL serve a cleared Video with its content type and SHALL support byte-range requests (`Range`, 206, `Accept-Ranges`), so that browsers can seek and play before the whole file is loaded.
6. A `VIDEO` Component SHALL reference one Video by Media id, and MAY set autoplay (always muted) and loop. It SHALL show the browser's player controls and SHALL use the poster image when one is set.
7. WHEN a `VIDEO` Component's Video is missing or not cleared, THE website SHALL show a "Video missing" notice in its place, with the title when known, and SHALL show the rest of the page.
8. A Media record MAY have a Media_Key, unique among Media records, that an ADMIN sets. THE public API SHALL give the public address of the cleared Media with a given Media_Key, and 404 when there is none.
9. THE built-in pages that show the lab tour video today (Home and Gallery, from `src/data/videos.ts`) SHALL look it up by the Media_Key `lab-tour`. WHILE no cleared Video has that key, THEY SHALL show the "Video missing" notice in the player's place.
10. THE videos and PDF files share the image volume, and the backup note (database and media files together) SHALL say that it covers them too.

### Requirement 13: Excel, Word and PDF Files

**User Story:** As an Editor, I want to bring tables from Excel, text from Word and PDF documents onto pages, so that I do not retype content that already exists.

#### Acceptance Criteria

1. THE page editor SHALL let an Editor import an Excel workbook (`.xlsx`) or a CSV file. THE conversion SHALL run in the Editor's browser, and the file SHALL NOT be sent to the Backend or kept (owner, Q14).
2. WHEN a workbook has more than one sheet, THE page editor SHALL let the Editor choose the sheet. THE Editor SHALL choose whether the first row holds the column names.
3. THE conversion SHALL turn the sheet into Table_Data: cell values as calculated in the file (formulas are not recalculated), numbers as numbers, dates as ISO dates (`YYYY-MM-DD`), yes/no as booleans, everything else as plain text. Formatting, colours, comments, images, charts and macros SHALL be dropped. A merged cell SHALL keep its value in its first cell only.
4. THE page editor SHALL show the converted table and a list of what was dropped before the Editor saves it as a `DATA_TABLE` Component. A file over the limits (at most 2,000 rows, 50 columns and 256 KB of Table_Data) SHALL be refused with a message that names the limit.
5. THE Backend SHALL validate Table_Data like every Component configuration: only the allowed value kinds, the same number of cells in every row, plain text only, and the limits of criterion 4.
6. A `DATA_TABLE` Component SHALL show the data as an accessible table (column headers marked as headers) that scrolls sideways inside its card on narrow screens, so that the page itself does not scroll sideways. THE Editor MAY set a caption and which columns are shown.
7. THE page editor SHALL let an Editor import a Word document (`.docx`) into a Section. THE conversion SHALL run in the Editor's browser into the rich-text format of the `ssasr-backend` spec, and the file SHALL NOT be sent to the Backend.
8. THE Word conversion SHALL keep paragraphs, headings (Word level 1 and 2 become level 3, deeper levels become level 4), bold, italic, underline, lists, tables and links with the allowed schemes. Everything else (fonts, colours, text boxes, comments, tracked changes, footnotes, fields) SHALL be dropped, and links with other schemes SHALL become plain text.
9. WHEN a Word document contains images, THE page editor SHALL upload each one to the Media library as a new uncleared image, and SHALL NOT place it in the text. THE import result SHALL list the uploaded images, so that the Editor places them by hand with the image control of the editor. An image over the image size limit or in a format the Media library refuses SHALL be skipped and listed (owner, Q15).
10. THE page editor SHALL show the converted text in the rich-text editor, with a list of what was dropped, and SHALL save nothing until the Editor presses Save. THE Editor SHALL choose whether the text replaces the Section's text, is added at the end, or is split into one new Section per Word heading of level 1.
11. THE Backend SHALL validate imported text like any other rich text (the `ssasr-backend` rich-text rules and the 256 KB limit), and the claim check SHALL apply on save and publish as it does today.
12. THE Media library SHALL accept PDF files up to 20 MB (owner, Q13). THE Backend SHALL decide the format from the file's bytes and refuse anything that is not a PDF with 400.
13. A Document SHALL have a title (required before publishing), and the copyright clearance of images: only an ADMIN clears it, and an uncleared Document is not served to Visitors.
14. THE public media address SHALL serve a cleared Document as `application/pdf` with byte-range support, and SHALL serve it so that scripts in the PDF cannot run with the site's origin.
15. A `PDF` Component SHALL reference one Document by Media id and SHALL show it inside the page with page-by-page navigation, zoom and a download link, on desktop and phone browsers. THE viewer SHALL run under the policy of Requirement 4, SHALL NOT run scripts in the PDF, and SHALL load the file only from this site.
16. WHEN a `PDF` Component's Document is missing or not cleared, THE website SHALL show a "Document missing" notice in its place, and SHALL show the rest of the page.
17. THE converters and the PDF viewer SHALL be loaded only when they are used, so that the public pages without a PDF do not download them.
18. THE Media library SHALL show the kind of each item (image, video, PDF) and SHALL let the Editor filter by kind.

### Requirement 14: Built-In Layout Pages

**User Story:** As the site owner, I want Editors to move the pages that still use their built-in layout to their Sections by hand, so that Editors can change those pages too.

#### Acceptance Criteria

1. THE Backend SHALL store for each Page whether it uses its built-in layout. The migration SHALL set it for the 30 Built_In_Layout_Pages and clear it for all other Pages.
2. THE Frontend SHALL take this setting from the public page API instead of the lists in `builtInLayout.ts`. The lists SHALL remain only as the fallback while the Backend does not answer.
3. WHILE a Page uses its built-in layout, THE page editor SHALL let Editors edit the layout and text of its Sections, and the preview SHALL show the page drawn from its Sections.
4. ONLY an ADMIN SHALL switch the built-in layout off or on, with a confirmation, and the change SHALL be audited.
5. THE Backend SHALL refuse to switch off the built-in layout of the 4 interleaved pages (`/`, `/biophoton`, `/biophoton/researchers/research-scholars`, `/biophoton/researchers/directory`) (owner, Q6).
6. THE seed text SHALL NOT be reworded, and the generated seed files SHALL NOT be edited by hand, as in the `ssasr-backend` spec.

### Requirement 15: Header and Footer Content

**User Story:** As an Editor, I want to change the logo and title of the site header and footer, and add text labels and images to them, so that I can change the site's branding and notices without a developer.

#### Acceptance Criteria

1. THE Backend SHALL store one header and one footer for the whole website; there is one website, whose menu links to all its Pages, including the BioPhoton Pages (owner, Q17).
2. THE header SHALL have a Logo and a Title, and so SHALL the footer. A Logo is an image from the Media library (by Media id) with a Height from a fixed list (`SMALL`, `MEDIUM`, `LARGE`). A Title is plain text of at most 120 characters. Both link to the home page (owner, Q18).
3. THE header and the footer SHALL each also hold an ordered list of Extra_Items: a text label (plain text of at most 120 characters with a Text_Style from `TITLE`, `SUBTITLE`, `SMALL`) or an image (by Media id, with a Height), each with an optional link (the link rules of the rich text), at most 4 in the header and 6 in the footer (owner, D-1; it was 12). No HTML, CSS or colours (D16).
4. THE header SHALL show the Logo and the Title where today's logo is, and its Extra_Items before the menu. THE footer SHALL show its Logo, Title and Extra_Items in one row above today's contact and related-site columns.
5. THE Logo, the Title and each Extra_Item SHALL each be shown or hidden. An image uses the alt text of its Media record.
6. A change SHALL follow the rules of every other change: the `version` field (409 on a stale version), an EDITOR may change everything and an ADMIN may delete Extra_Items, an audit row, and the claim check on the texts.
7. THE header and footer SHALL be a draft until published, and an EDITOR may publish (owner, Q16). THE public API SHALL serve only the published version, and publishing SHALL need the same checks as a Page: alt text for every image, cleared images only, and the confirmation for claim warnings.
8. THE public API SHALL serve the published header and footer in one response with an `ETag`, and SHALL leave out an image whose Media is missing or uncleared.
9. WHEN a Logo or a Title is not published, missing or hidden, THE website SHALL show today's logo and site name in its place; WHILE the Backend does not answer, it SHALL show today's header and footer. Nothing changes until an Editor publishes.
10. THE admin screens SHALL have a "Header and footer" screen: edit the Logo and the Title of each, add, edit, hide, reorder (drag and drop and keyboard) and delete Extra_Items, pick images with the Media picker, and preview the header and footer at phone, tablet and desktop width with unsaved changes.
11. ON phone and tablet widths, THE header SHALL keep one row and its menu button: the Logo and Title scale down, the Title MAY be shortened with an ellipsis, and Extra_Items move into the menu drawer. THE footer SHALL wrap its row.
12. THE header and footer SHALL keep the layout rules of today: the 1920 x 1080 layout check passes, and the page shows no horizontal scroll from 320 px to 1920 px wide. With a published footer (owner, D-1): on desktop the footer row is one line, with long texts cut with an ellipsis; the footer may be at most 200 px high instead of 120 px; and a page may be taller than its budget by what the footer grew over today's 108 px.
13. THE menu entries are not edited here; they follow Requirement 17 and the `ssasr-backend` spec.

### Requirement 16: Collapsible Left Navigation

**User Story:** As a Visitor, I want to hide the left navigation and bring it back, so that I have more room for the page content.

#### Acceptance Criteria

1. ON screens of width `md` and wider, THE left navigation SHALL have a button that hides it completely, and the page content SHALL take the freed width. WHILE it is hidden, a small button at the left edge of the content SHALL open it again (owner, Q19).
2. THE collapse and expand buttons SHALL be labelled ("Hide section navigation", "Show section navigation"), SHALL be usable with the keyboard, and SHALL report their state with `aria-expanded`.
3. THE website SHALL remember the choice in the browser for the visit and later visits (local storage, no cookie, no data sent to the Backend), and SHALL start expanded for a first visit.
4. ON screens narrower than `md`, THE left navigation SHALL be closed by default and SHALL open as a panel from a "Section navigation" button, and SHALL close after the Visitor picks a page, with the Escape key, or by tapping outside it.
5. THE left navigation SHALL be a flat list of the pages under the current header item (Requirement 17). It SHALL keep today's keyboard keys for moving between entries (Up, Down, Home, End); the keys that open and close groups are removed with the groups.
6. THE collapse SHALL be animated only when the Visitor does not ask for reduced motion.
7. THE pages SHALL pass the 1920 x 1080 layout check with the left navigation expanded, and the layout check SHALL also measure each page with it collapsed.

### Requirement 17: Navigation Depth and Sub-Menus as Tabs

**User Story:** As a Visitor, I want a short, simple menu, so that I find a page in two steps: a header item, then an item in the left navigation, and the parts of that page in its tabs.

#### Acceptance Criteria

1. THE website menu SHALL have two levels: Header_Menu_Items (the top-level Pages) and, under each one, Left_Nav_Items (its child Pages). A Left_Nav_Item SHALL have no child Pages (D29).
2. THE Backend SHALL refuse with 400 a create or update that gives a Page a parent which itself has a parent, with the message "Sub-menus are tabs: add a tab to <parent title> instead." A move that would leave a Page with grandchildren SHALL be refused in the same way.
3. THE header SHALL show each Header_Menu_Item as a link to its Page, without nested dropdowns (owner, Q20). On phones, the menu drawer SHALL list the Header_Menu_Items only.
4. THE left navigation SHALL list the Left_Nav_Items of the Header_Menu_Item that the current Page belongs to, as one flat list. A Header_Menu_Item without children SHALL show no left navigation.
5. THE content that is a third menu level today SHALL become Tabs: each of the 54 Pages under the 12 BioPhoton section Pages (for example `/biophoton/about/history` under `/biophoton/about`) SHALL become a Tab of its parent, in the menu order, with the Page's menu label as the Tab title, the last segment of its path as the Tab slug, and its Sections, built-in content and code-driven parts unchanged.
6. EACH of the 12 section Pages (today GROUP Pages that open their first sub-page) SHALL become a CONTENT Page that shows its Tabs, with its first Tab selected by default.
7. THE conversion SHALL be a repeatable step of the Backend that runs at start-up after the seed: it converts each third-level Page that still exists, changes nothing that is already converted, keeps the text that Editors changed, writes an audit row per converted Page, and reports what it did in the log. THE generated seed files SHALL NOT be edited by hand or regenerated for it.
8. EACH Tab SHALL keep the title of the Page it was made from (owner, Q22), and the website SHALL use it in the browser title while the Tab is selected ("<Tab title> | <site name>"). The search-engine description is the Page's.
9. EVERY old address of a converted Page SHALL lead to its Tab (`/biophoton/about/history` to `/biophoton/about?tab=history`) through a redirect in the website (owner, Q21), for links inside the site, typed addresses and bookmarks. Links in rich text and component settings to old addresses SHALL keep working through it.
10. THE built-in layout setting of Requirement 14 SHALL apply to a Tab made from a Built_In_Layout_Page: such a Tab shows the built-in page component until an ADMIN switches it off, and the 4 interleaved pages keep their built-in layout as Tabs.
11. WHILE the Backend does not answer, THE website SHALL show the same structure from its built-in data: the section Page with its Tabs, each Tab showing the built-in content of the former sub-page.
12. THE public navigation API SHALL return two levels only, and THE page API SHALL return each Tab's title, slug, former page title and built-in layout setting.
13. THE layout check and the parity check SHALL measure each Tab of each Page (`?tab=<slug>`) instead of the old sub-page addresses, with the same budgets as the sub-page had.
14. THE main site (ssasr.org pages) already has two levels and SHALL NOT change.

## Part C: Tests and Configuration

### Requirement 18: Testing

**User Story:** As a developer, I want automated tests for the new parts, so that the move to one application and the layout editor do not break the site.

#### Acceptance Criteria

1. THE Backend SHALL have integration tests for: a file of the build with its content type; the SPA fallback for a deep link and for `/admin/pages`; 404 for a missing `/assets/` file and for an unknown `/api` path; `HEAD`; a refused `POST` to a website path; path traversal attempts; the cache headers of each kind of file; 304 on a conditional request; compression; the security headers and the policy with a new nonce per response; a refused cross-site `POST`; the `prod` start-up refusal with `SSASR_ALLOWED_ORIGINS` set; start-up without `SSASR_WEB_DIR`.
2. THE Backend SHALL have a property test: for any request path, the answer is a file inside `SSASR_WEB_DIR`, `index.html`, or a 4xx, never a file outside the directory.
3. THE Backend SHALL have tests for the layout fields (defaults after the migration, accepted and refused values, 409 on a stale version, the audit row, the public output), for the built-in layout setting (ADMIN only, the 4 pages refused), and a property test for Component validation: any configuration built from the schema is accepted, and any change outside it is refused with its path.
4. THE Backend SHALL have tests for Videos: MP4 and WebM accepted from their bytes, other files refused, an upload over the limit refused without a partial file left behind, an uncleared Video not served, range requests (206 with the right bytes, 416 for a range outside the file), the Media_Key lookup and its uniqueness.
5. THE Backend SHALL have tests for the header and footer: the Logo, Title and Extra_Items accepted and refused, limits, 409 on a stale version, roles (EDITOR edits and publishes, ADMIN deletes Extra_Items), audit, claim warnings, draft and published, the public answer with its `ETag`, and a missing or uncleared image left out.
6. THE Frontend SHALL have Vitest tests for the header and footer (Logo and Title shown, hidden and falling back to today's logo and site name, each Extra_Item kind, Text_Style and Height, the phone and tablet behaviour, the fallback while the Backend does not answer) and for the left navigation (hide and open with mouse and keyboard, `aria-expanded`, the remembered choice, the phone panel opening and closing, the flat list keys).
7. THE Backend SHALL have tests for the navigation depth: a third level refused on create, update and move; the conversion on a seeded database (54 Tabs under 12 CONTENT Pages, Sections and Editor changes kept, audit rows) and a second run that changes nothing; the two-level navigation answer. A property test SHALL check that for any sequence of page creates and moves, no Page ever has a grandparent.
8. THE Frontend SHALL have Vitest tests for the flat left navigation, the header links without dropdowns, the Tab title in the browser title, the built-in Tabs while the Backend does not answer, and the redirect of all 54 old addresses to their Tabs.
9. THE Backend SHALL have tests for Documents (PDF accepted from its bytes, other files refused, the 20 MB limit, an uncleared Document not served, range requests, the response headers that keep PDF scripts from running) and for Table_Data validation, including a property test: any Table_Data within the limits is accepted, and any table with a wrong value kind, uneven rows or over a limit is refused with its path.
10. THE Frontend SHALL have Vitest tests for the Excel and CSV conversion (value kinds, dates, formulas as their values, merged cells, header row, sheet choice, limits, dropped parts), for the Word conversion (each kept element, heading levels, dropped elements, link schemes, embedded images uploaded uncleared and listed but not placed in the text, the three ways to insert), and for the `DATA_TABLE` and `PDF` renderers with their missing-file notices. The test files SHALL be small sample workbooks and documents kept in the repository.
11. THE Frontend SHALL have Vitest tests for the grid (Widths per Breakpoint, new rows, equal height, each Card_Style and Tab_Style, the `SIDE` fallback), the layout controls and the preview, the Component_Registry (unknown type and render failure leave the Section out), each Carousel_Preset with its renderer and form, the `VIDEO` renderer and form, and the "Video missing" notice on a `VIDEO` Component and on the Home and Gallery pages.
12. A browser test SHALL load every route of the production build from the Backend with the `prod` policy and SHALL fail on any policy violation reported by the browser.
13. THE image SHALL have a smoke test that builds it, starts it with MySQL, and checks `/`, a deep link, a hashed asset, `/api/v1/navigation`, `/healthz` and `/actuator/health/liveness`. It runs on request, not in `mvn verify`.
14. `mvn verify`, `npm test`, `npm run build` and `npm run layout:check` SHALL keep passing, with the coverage rule of `ssasr-backend` task 15.1 extended to the new backend packages.

### Requirement 19: Kiro Configuration

**User Story:** As a developer using Kiro, I want the steering to describe the new set-up, so that later work follows it.

#### Acceptance Criteria

1. THE `ssasr-backend` steering (`project-structure.md`) SHALL describe `web/`, the website serving, `SSASR_WEB_DIR`, the image build, the policy of Requirement 4, the layout fields and the two Component_Registries, including how to add a Component_Type.
2. THE steering of `ssasr-unified` (`project-structure.md`, `fixes-workflow.md`, `open-decisions.md`, `biophoton-project-notes.md`) SHALL be moved to `ssasr-backend/.kiro/steering/` and SHALL apply only to files under `web/`, so that the backend conventions and the website conventions stay apart. `open-decisions.md` is the exception: it stays included in every session, because it asks for a reminder at the start of each session. The owner's open content decisions (Q1 to Q13 of `open-decisions.md`) SHALL move unchanged.
3. THE specs of `ssasr-unified` SHALL stay where they are as reference, and the moved steering SHALL point to them.
4. THE spec SHALL gain `design.md` and `tasks.md` after these requirements are approved.
5. THE combined `ssasr/REQUIREMENTS.md` SHALL get a pointer to this spec, once it is approved.

## Out of Scope

- Editing the menu entries of the header and the left navigation, and left-nav items under header items (`ssasr-backend` Phase 2 items 2 and 3). Header and footer labels and images (Requirement 15) and collapsing the left navigation (Requirement 16) are in scope.
- Editing today's footer contact details and related-site links; they stay in code.
- Free styling: custom colours, fonts, spacing, CSS or class names.
- Resizing Sections by dragging their edges, and placing a Section at a free position.
- Changing the code-driven parts of pages (gallery, researcher directory, forms, today's carousels on fixed pages). Component Sections are new parts that Editors add.
- Any Component_Type other than `CAROUSEL`, `VIDEO`, `DATA_TABLE` and `PDF` (the last two come from Requirement 13). A chart, for example, is added later through the Component_Registry.
- Video processing: no transcoding, no generated posters or thumbnails, no adaptive streaming (HLS or DASH), no subtitles track upload.
- Old Office formats (`.xls`, `.doc`), PowerPoint, OpenDocument files, and conversion on the server.
- Editing a PDF, extracting its text, or making it searchable; text recognition in scanned files.
- Keeping a live link to the Excel or Word file: an import is a one-time copy, and a changed file is imported again.
- Serving the website under a base path other than `/`.
- TLS inside the container.

## Open Questions for the Owner

None. Questions Q1 to Q22 are answered and recorded in "Decisions" and in the requirements.
