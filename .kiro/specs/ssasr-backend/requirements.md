# Requirements Document: SSASR Content Management Backend

## Introduction

`ssasr-unified` (in `paid_projects/ssasr`) is a React 18, MUI 5 and TypeScript website with no backend. Its text is written into TypeScript files (`src/data/*.ts`) and page components (`src/pages/**`). Changing a word needs a code change and a deployment.

This spec describes `ssasr-backend`, a Spring WebFlux and MySQL service, and an admin interface in the React app. Together they let a logged-in editor create, read, update and delete the website's pages. The model is simple:

- A **page** has a title, a URL path and a place in the menu. A page can also be a menu group or a menu link without text.
- A page has an ordered list of **tabs**. A page always has at least one tab.
- Each tab has an ordered list of **sections**.
- Each section has a heading and a **rich-text body** that the editor writes in a rich-text editor (TipTap).

The first database content is built from the existing `ssasr-unified` pages, so the site looks the same after the switch.

## Decisions Assumed in This Document

| # | Decision | Assumed value |
|---|---|---|
| D1 | Location | `paid_projects/ssasr-backend`, next to `ssasr`. The React admin screens are added inside `ssasr-unified`. |
| D2 | Stack | Java 21, Maven, Spring Boot 4.2.x (Spring Framework 7, supported until 2027-12-31), Spring WebFlux, Spring Security 7 (reactive), Spring Data R2DBC with MySQL 8.4, Flyway for migrations. Boot 3.5 was not used because its open-source support ended on 2026-06-30. |
| D3 | Rich-text editor | TipTap (MIT licence, core only; no paid "Pro" extensions), with `mui-tiptap` for MUI styling. |
| D4 | Rich-text storage | The TipTap JSON document, stored in MySQL as text, validated by the backend. The backend never stores or returns HTML. |
| D5 | Authentication | Local accounts in MySQL, JWT access tokens. No single sign-on. |
| D6 | Scope of editable content | Page title, meta description, menu entry and the tabs and their rich-text sections. Interactive parts that are code, not text (the image gallery, the researcher directory and cards, the feedback and enquiry forms, publication lists, carousels, tables built from data files) stay in React and appear on the page where the code puts them. Open question Q2. |
| D7 | Public access | Reading published pages needs no login. |
| D8 | Hosting | The backend runs in Docker next to the existing nginx, which proxies `/api` to it. |

## Glossary

- **Backend**: The `ssasr-backend` application.
- **Frontend**: The `ssasr-unified` React application, including its admin area.
- **Visitor**: A person viewing the public website, not logged in.
- **Editor**: A logged-in user with the EDITOR role. **Admin**: a logged-in user with the ADMIN role.
- **Site**: One of the two menu trees in the app: MAIN (the ssasr.org pages) or BIOPHOTON (the research site under `/biophoton`).
- **Page**: A record with a path, title and ordered Tabs.
- **Tab**: A named group of Sections on a Page. A Page whose only visible Tab is one shows no tab bar.
- **Section**: One heading and one rich-text body on a Page.
- **Rich_Text**: A TipTap JSON document.
- **Media**: An uploaded image file with its description and copyright status.
- **Published**: A Page state in which Visitors can see it. The other states are DRAFT and ARCHIVED.
- **Claim_List**: The terms that need documented evidence before they appear in visitor text: diagnostic, clinical, commercial, validated, patent, breakthrough, revolutionary, AI-powered, non-invasive, early detection, investor return, guaranteed.
- **Problem_Response**: An error body in the RFC 9457 `application/problem+json` format.

## Requirements

### Requirement 1: Project Setup

**User Story:** As a developer, I want a standard, self-contained backend project, so that I can build, test and run it with one command.

#### Acceptance Criteria

1. THE Backend SHALL be a Maven project in `paid_projects/ssasr-backend` with its own `pom.xml`, `Dockerfile`, `README.md` and `.kiro/` folder, and SHALL NOT depend on any file in `ssasr/ssasr-unified` at build time or run time.
2. THE Backend SHALL use the stack in decision D2, annotated controllers returning `Mono` and `Flux`, and SHALL make no blocking database call on an event-loop thread.
3. THE Backend SHALL be organised in packages by feature (`auth`, `page`, `media`, `common`).
4. THE Backend SHALL read every environment-specific setting (database URL and credentials, JWT secret, allowed origins, image directory) from environment variables, and SHALL hold no secret in source control.
5. THE Backend SHALL provide a `docker-compose.yml` that starts MySQL 8.4 and the Backend for local development.
6. WHEN `mvn verify` is run, THE Backend SHALL compile, run all tests and produce a runnable jar.

### Requirement 2: Database Schema

**User Story:** As a developer, I want a versioned schema that matches the site's structure, so that every environment has the same tables.

#### Acceptance Criteria

1. THE Backend SHALL create and change the schema only through Flyway migrations (`src/main/resources/db/migration/V<n>__<name>.sql`), using InnoDB, `utf8mb4` and `DATETIME(3)` columns in UTC.
2. THE schema SHALL contain at least these tables:

| Table | Purpose | Main columns |
|---|---|---|
| `app_user` | Login accounts | id, email (unique), password_hash, display_name, role (ADMIN, EDITOR), active, must_change_password, failed_logins, locked_until, created_at |
| `refresh_token` | Login sessions | id, user_id, token_hash, expires_at, revoked_at |
| `page` | One website page or menu node | id, site (MAIN, BIOPHOTON; a label for filtering), path (full URL path, unique), kind (CONTENT, GROUP, LINK), link_target, parent_id (menu parent), title, menu_label, show_in_menu, sort_order, meta_description, state (DRAFT, PUBLISHED, ARCHIVED), version, created_at, updated_at, updated_by |
| `page_tab` | One tab of a page | id, page_id, slug (unique within the page), title, sort_order, visible, has_code_content, version, created_at, updated_at, updated_by |
| `page_section` | One section of a tab | id, tab_id, placement (TOP, BOTTOM), sort_order, heading (nullable), body (Rich_Text JSON), visible, version, created_at, updated_at, updated_by |
| `media` | Uploaded images | id, file_name, content_type, size_bytes, width, height, alt_text, caption, credit, copyright_cleared, copyright_note, created_at, created_by |
| `section_media` | Which Media a Section uses | section_id, media_id |
| `audit_log` | Who changed what | id, user_id, action, entity_type, entity_id, detail, created_at |

3. THE schema SHALL enforce foreign keys (a tab belongs to a page, a section belongs to a tab, a page's parent is a page) and unique keys (user email, page path, tab slug within a page), and SHALL index `page.state`, `page.parent_id`, `page_tab.page_id, sort_order` and `page_section.tab_id, sort_order`.
4. THE Backend SHALL fail to start when Flyway cannot bring the schema up to date.
5. WHEN a Page is deleted, THE Backend SHALL delete its Tabs and their Sections in the same transaction. WHEN a Tab is deleted, THE Backend SHALL delete its Sections in the same transaction.

### Requirement 3: Initial Data from ssasr-unified

**User Story:** As the site owner, I want the database to start with today's website text, so that nothing has to be retyped.

#### Acceptance Criteria

1. THE Backend SHALL provide a one-time seed that creates a CONTENT Page for every route of `ssasr-unified`: the 12 main-app pages (Home, About, Members, Research Projects, Research Team, Publications, Current Research and its 3 sub-pages, Gallery, Contact) and the BioPhoton home page with its 54 sub-pages, 67 routes in all (README, "Layout check"). It SHALL also create one GROUP Page for each of the 12 BioPhoton section roots, which have no text and redirect to their first sub-page, and one LINK Page for the Research menu item that duplicates `/current-research`, 80 Pages in all.
2. THE seed SHALL take the Page `title`, `menu_label`, `sort_order` and parent from `src/data/navigation.ts` and `src/data/biophoton/navigation.ts`, and the `meta_description` from `src/data/pageMeta.ts`.
3. THE seed SHALL give each CONTENT Page one Tab (slug `main`, title "Main"), and SHALL create each Section in that Tab from the text of the page: one Section for each `ContentSection` heading and paragraph group, and for each block of text in the data files and page components, in the order in which they appear on the page. Paragraphs SHALL become paragraphs of the Rich_Text; lists, bold and links SHALL be kept.
4. THE seed SHALL be generated by a script in the Backend project that renders each route of `ssasr-unified` in a browser and reads the result (page text sits in components as well as in data files), and SHALL write a report that lists, for each page, the number of sections created and any text that could not be converted. The seed SHALL NOT invent or rewrite wording.
5. THE seed SHALL set every Page and Section state to PUBLISHED when it reproduces text that is live today, so that the site is unchanged, and SHALL NOT overwrite a Page or Section that an Editor has changed if it is run again.
6. THE seed SHALL create a Media record for every image in `public/ssasr-images` and `assets/images` that a seeded Section uses, with its `alt` text and `copyright_cleared` value taken from the data files (`copyrightCleared`), and SHALL copy the files to the image directory.
7. THE seed SHALL keep text that the owner has not yet approved (the open decisions in `.kiro/steering/open-decisions.md`) exactly as it is today.
8. THE seed SHALL leave the structured, code-driven parts of a page (decision D6) out of the Sections, SHALL set `has_code_content` on the Tab that holds them, and SHALL list those parts in the report, one line for each page and component.

### Requirement 4: Authentication and Roles

**User Story:** As the site owner, I want only authorised staff to change the site.

#### Acceptance Criteria

1. THE Backend SHALL provide `POST /api/v1/auth/login` (email and password) that returns a 15-minute JWT access token in the response body and a 7-day refresh token in an `HttpOnly`, `SameSite=Strict` cookie limited to `/api/v1/auth`, for an active account, `POST /api/v1/auth/refresh` and `POST /api/v1/auth/logout`. A refresh token SHALL work once and SHALL stop working after logout.
2. IF the email or password is wrong, THEN THE Backend SHALL return HTTP 401 with the same message in both cases.
3. WHEN 5 consecutive logins fail for one email, THE Backend SHALL refuse that email for 15 minutes with HTTP 429.
4. THE Backend SHALL store passwords only as BCrypt or Argon2 hashes and SHALL require at least 12 characters.
5. THE Backend SHALL define two roles. ADMIN can do everything, including managing users and deleting Pages, Tabs, Sections and Media. EDITOR can create and edit Pages, Tabs, Sections and Media, and publish and archive Pages, but cannot delete them or manage users.
6. WHEN a request to `/api/v1/admin/**` has no valid token, THE Backend SHALL return HTTP 401. WHEN the role is not allowed, THE Backend SHALL return HTTP 403.
7. THE Backend SHALL provide user management for ADMIN: create a user, list users, change role, deactivate, and reset a password (`/api/v1/admin/users`).
8. WHEN the user table is empty at start-up, THE Backend SHALL create one ADMIN from `SSASR_BOOTSTRAP_ADMIN_EMAIL` and `SSASR_BOOTSTRAP_ADMIN_PASSWORD` and SHALL require a password change at first login. IF those variables are unset, THEN THE Backend SHALL create no user and log a warning.
9. THE Backend SHALL record in `audit_log` every login, failed login, user change, and every create, update, publish, archive and delete of a Page, Tab, Section or Media.

### Requirement 5: Public Page API

**User Story:** As a Visitor, I want the website to show the current published text.

#### Acceptance Criteria

1. THE Backend SHALL provide `GET /api/v1/pages?path={path}` that returns one Published Page with its visible Tabs in order, each with its `slug`, `title` and its visible Sections in order (TOP before BOTTOM), each with `heading` and `body`. A Tab with no visible Section is still returned if it has `has_code_content`, and is otherwise left out. For a GROUP Page it SHALL return the path of its first Published child as `redirectTo`, and SHALL return 404 when it has none. It SHALL NOT serve a LINK Page as a page.
2. THE Backend SHALL provide `GET /api/v1/navigation` that returns the Published Pages with `show_in_menu` as one tree by `parent_id`, in `sort_order`, with `menu_label`, `kind`, `path` and (for LINK) `linkTarget`. A Published Page below an unpublished parent SHALL NOT be shown.
3. THE Backend SHALL return HTTP 404 for a path whose Page is DRAFT or ARCHIVED, or that does not exist, and SHALL NOT reveal which of these applies.
4. THE Backend SHALL NOT include `updated_by`, audit data or any hidden Tab or hidden Section in a public response.
5. THE Backend SHALL send `ETag` and `Cache-Control: public, max-age=60` headers on these endpoints and SHALL answer a matching `If-None-Match` with HTTP 304.
6. THE Backend SHALL return Media URLs for images used in a Section only for Media whose `copyright_cleared` is true. A Section that refers to an uncleared image SHALL be returned with the image node removed.

### Requirement 6: Admin API for Pages and Sections (CRUD)

**User Story:** As an Editor, I want to create, edit, reorder and remove pages and their sections.

#### Acceptance Criteria

1. THE Backend SHALL provide for ADMIN and EDITOR, under `/api/v1/admin`:
   - `GET /pages` (filter by site, state and `q` on title; paged) and `GET /pages/{id}` with all its Tabs and Sections, including hidden ones.
   - `POST /pages` and `PUT /pages/{id}` for title, path, parent, menu label, `show_in_menu`, sort order and meta description.
   - `POST /pages/{id}/publish`, `/archive` and `/unpublish`.
   - `POST /pages/{id}/tabs`, `PUT /tabs/{id}`, and `PUT /pages/{id}/tabs/order` (reorder in one call).
   - `POST /tabs/{id}/sections`, `PUT /sections/{id}`, and `PUT /tabs/{id}/sections/order` (reorder in one call).
2. THE Backend SHALL provide `DELETE /pages/{id}`, `DELETE /tabs/{id}` and `DELETE /sections/{id}` for ADMIN only. A Page SHALL always keep at least one Tab: deleting its last Tab SHALL fail with HTTP 409. Creating a CONTENT Page SHALL create its first Tab (slug `main`).
3. THE Backend SHALL accept a Page path of lower-case letters, digits and hyphens in segments separated by `/`, at most 200 characters, and SHALL reject a duplicate path with HTTP 409.
4. THE Backend SHALL refuse to archive or delete a Page that has Published child Pages, with HTTP 409.
5. THE Backend SHALL allow these state changes: DRAFT to PUBLISHED, PUBLISHED to DRAFT or ARCHIVED, ARCHIVED to DRAFT. Any other change SHALL fail with HTTP 409.
6. THE Backend SHALL use optimistic locking on Pages, Tabs and Sections: an update that carries an out-of-date `version` SHALL fail with HTTP 409 and SHALL NOT overwrite the newer change.
7. THE Backend SHALL validate every request with Bean Validation (title 1 to 200 characters, heading 0 to 200, meta description at most 300, tab title 1 to 100 characters, tab slug of lower-case letters, digits and hyphens, at most 10 Tabs per Page, at most 50 Sections per Tab) and SHALL answer an invalid request with HTTP 400 and a Problem_Response that names each failing field.
8. WHEN a saved or published Page contains a term from the Claim_List in its title, headings or section text, THE Backend SHALL accept the save and return a `warnings` list that names the term and where it is. Publishing a Page that has warnings SHALL need the request flag `acknowledgeClaims=true`.
9. THE Backend SHALL return list endpoints as pages (`page`, `size` with default 20 and maximum 100, `totalElements`, `items`).

### Requirement 7: Rich-Text Content Rules

**User Story:** As the site owner, I want section text to be safe, so that no editor can break the site or add harmful content.

#### Acceptance Criteria

1. THE Backend SHALL accept a Section body only as TipTap JSON (`{"type":"doc","content":[...]}`) of at most 200 KB.
2. THE Backend SHALL accept only these node types: `paragraph`, `heading` (levels 3 and 4 only, because the Section heading is level 2 and the Page title is level 1), `bulletList`, `orderedList`, `listItem`, `blockquote`, `horizontalRule`, `hardBreak`, `table`, `tableRow`, `tableHeader`, `tableCell`, `image`, and `text`. It SHALL accept only these marks: `bold`, `italic`, `underline`, `link`.
3. THE Backend SHALL accept a `link` only when its address is `https:`, `http:`, `mailto:`, `tel:` or a path that starts with `/`, and SHALL reject `javascript:` and `data:` addresses.
4. THE Backend SHALL accept an `image` node only with a `mediaId` that refers to an existing Media record, and SHALL reject any image node that carries a free URL.
5. THE Backend SHALL reject a body with any other node, mark or attribute with HTTP 400 and a Problem_Response that names the first failing node path.
6. THE Backend SHALL NOT store or return HTML at any point.
7. THE Backend rules SHALL be defined in one place, so that a later release can add node types (for example math, chemical formula, molecule drawing) by adding to the list and to the editor.

### Requirement 8: Media

**User Story:** As an Editor, I want to upload images and use them in sections, with a record of who owns them.

#### Acceptance Criteria

1. THE Backend SHALL provide `POST /api/v1/admin/media` (multipart upload) for JPEG, PNG, WebP and GIF files of at most 5 MB. It SHALL check the file signature, read the image size, and store the file under a generated name in the directory set by `SSASR_IMAGE_DIR`, never using a client-supplied file name or path.
2. THE Backend SHALL create every uploaded Media with `copyright_cleared=false`. Only an ADMIN SHALL set it to true, and the change SHALL be audited.
3. THE Backend SHALL require `alt_text` (at most 300 characters) before a Page that uses the image can be published.
4. THE Backend SHALL provide `GET /api/v1/media/{id}` for Visitors that serves the file with `Content-Type`, `Cache-Control` and `ETag` headers, and SHALL return 404 when the Media is not cleared.
5. THE Backend SHALL provide `GET /api/v1/admin/media` (paged), `GET /api/v1/admin/media/{id}/file` (any image, so Editors can see uncleared images), `PUT /api/v1/admin/media/{id}` for the description fields, and `DELETE` for ADMIN. A Media record used by a Section SHALL NOT be deleted (HTTP 409).
6. THE Backend SHALL send `Content-Disposition: inline`, `X-Content-Type-Options: nosniff` and the stored content type, so that an uploaded file cannot run as a script.

### Requirement 9: React Admin Interface

**User Story:** As an Editor, I want a simple screen to manage pages and sections, so that I never touch code.

#### Acceptance Criteria

1. THE Frontend SHALL add an admin area under `/admin` built with MUI and the existing theme. It SHALL NOT appear in the public menu and SHALL carry `noindex`.
2. THE Frontend SHALL provide a login page. It SHALL keep the access token in memory, refresh it before it expires, and send the user to the login page on a 401.
3. THE Frontend SHALL provide a **Pages** screen: a table of Pages with Site, path, title, state and last change, with search and filters, and buttons to create a Page, edit, publish, archive and (for ADMIN) delete it.
4. THE Frontend SHALL provide a **Page editor** screen with fields for title, path, parent, menu label, menu visibility and meta description, and a bar of Tabs. The Editor SHALL be able to add, rename, hide, reorder and (ADMIN) delete Tabs. Each Tab shows an ordered list of Sections. Each Section shows its heading and a TipTap editor for its body. The Editor SHALL be able to add, remove (ADMIN: delete), hide and reorder Sections by drag and drop or by up and down buttons.
5. THE rich-text editor SHALL offer: headings (levels 3 and 4), bold, italic, underline, bulleted and numbered lists, quote, link, table, horizontal rule, and image insertion from the Media library, and SHALL offer nothing the Backend rejects (Requirement 7.2).
6. THE Frontend SHALL provide a **Media** screen: upload, list with thumbnails, edit description, and (ADMIN) set the copyright flag and delete.
7. THE Frontend SHALL provide a **Users** screen for ADMIN (Requirement 4.7).
8. THE Frontend SHALL show a preview of the Page as a Visitor sees it, including draft Sections, from the Page editor.
9. WHEN the Backend answers 400, THE Frontend SHALL show each error beside its field. WHEN it answers 409 because of a stale version, THE Frontend SHALL tell the Editor that someone else changed the Page and offer to reload it, without losing the Editor's text.
10. WHEN a save returns `warnings` for Claim_List terms, THE Frontend SHALL show them before publishing and require the Editor to confirm.
11. THE Frontend SHALL warn the Editor before leaving a screen that has unsaved changes.
12. THE admin screens SHALL be keyboard-operable and use labelled controls.

### Requirement 10: Public Frontend Reads Content from the Backend

**User Story:** As a Visitor, I want the website to look the same while its text now comes from the database.

#### Acceptance Criteria

1. THE Frontend SHALL read the menu from `GET /api/v1/navigation` and the Page text from `GET /api/v1/pages`, and SHALL show the Tabs of a Page with a MUI `Tabs` bar when it has more than one visible Tab (the selected Tab is kept in the `?tab=` query parameter), and SHALL render each Section heading with the existing `SectionTitle` or `ContentSection` styling and each body with a read-only rich-text renderer built on the same MUI typography as today.
2. THE Frontend SHALL read the API base URL from `VITE_API_BASE_URL` (default `/api/v1`), and the Vite dev server SHALL proxy `/api` to `http://localhost:8080`.
3. THE Frontend SHALL keep the existing static data and page components as a fallback, and SHALL use them if the Backend does not answer within 5 seconds.
4. THE Frontend SHALL show the existing not-found page for a 404 from the Backend.
5. THE Frontend SHALL keep `npx tsc --noEmit` and `npm test` passing and SHALL keep the 1920 x 1080 layout rules (`npm run layout:check`) passing.
6. THE Frontend SHALL keep the document title and description (`DocumentMeta`) from the Page `title` and `meta_description`.

### Requirement 11: Security and Operations

**User Story:** As the site owner, I want the system to resist common attacks and be easy to run.

#### Acceptance Criteria

1. THE Backend SHALL allow cross-origin requests only from the origins in `SSASR_ALLOWED_ORIGINS` and SHALL NOT use a wildcard origin in the `prod` profile.
2. THE Backend SHALL use parameterised queries only.
3. THE Backend SHALL send `X-Content-Type-Options: nosniff` on every response, `Cache-Control: no-store` on admin and auth responses, and `Strict-Transport-Security` in the `prod` profile.
4. THE Backend SHALL fail to start in the `prod` profile when the JWT secret is shorter than 32 bytes or is the development default.
5. THE Backend SHALL NOT log passwords, tokens or Rich_Text bodies, and SHALL give each request a correlation ID that it returns in `X-Request-Id` and writes in each log line.
6. THE Backend SHALL return unexpected errors as HTTP 500 with a Problem_Response that has the correlation ID and no stack trace or SQL.
7. THE Backend SHALL publish an OpenAPI description at `/api/v1/openapi.json` and a browsable page in the `dev` profile only.
8. THE Backend SHALL provide `GET /actuator/health` (including database state) without login and no other Actuator endpoint without an ADMIN token.
9. THE Backend SHALL provide a multi-stage `Dockerfile` that runs the jar as a non-root user on port 8080, and the `ssasr-unified` `nginx.conf` SHALL proxy `/api/` to it.
10. THE Backend SHALL shut down gracefully, finishing in-flight requests for up to 30 seconds.
11. THE documentation SHALL state that the database and the image directory are backed up together.

### Requirement 12: Testing

**User Story:** As a developer, I want automated tests, so that I can change the system without breaking it.

#### Acceptance Criteria

1. THE Backend SHALL have unit tests (JUnit 5, `StepVerifier`) for the Rich_Text validator (every allowed and rejected node, mark and link address), the Page state changes, path validation and the Claim_List check.
2. THE Backend SHALL have integration tests with `WebTestClient` and a MySQL 8.4 Testcontainers instance for every endpoint, including the 400, 401, 403, 404, 409 and 429 outcomes.
3. THE Backend SHALL have a test for each of these: a DRAFT Page is not served to a Visitor; an uncleared image is not served and is removed from a public Section; an EDITOR cannot delete or manage users; a stale `version` is rejected; a Page cannot lose its last Tab; a hidden Tab is not served; a `javascript:` link is rejected; Flyway migrates an empty database to the current schema.
4. THE seed SHALL have a test that runs it on an empty database and checks that 80 Pages exist (67 CONTENT, 12 GROUP, 1 LINK), that every route in `ssasr-unified` has a CONTENT Page, and that running it twice changes nothing.
5. THE Backend SHALL enforce at least 80% line coverage on the `page`, `auth` and rich-text validation classes.
6. THE Frontend additions SHALL have Vitest tests for the API client, the login and token refresh, the rich-text renderer, the fallback to static data, and the mapping of 400 and 409 responses.

### Requirement 13: Kiro Configuration

**User Story:** As a developer using Kiro, I want the backend project to carry its own steering and notes.

#### Acceptance Criteria

1. THE Backend project SHALL have `.kiro/steering/project-structure.md` (always included) that states the stack, the package layout, the commands (`mvn verify`, `mvn spring-boot:run`, `docker compose up`) and these conventions.
2. THE `README.md` SHALL list every environment variable with its meaning and default, and explain how to create the first Admin.
3. THE spec SHALL gain `design.md` and `tasks.md` after the requirements are approved.
4. THE combined `ssasr/REQUIREMENTS.md` SHALL get a Part 5 that points to this spec, once it is approved.

## Phase 2 (Planned, Not Part of This Release)

Recorded here so the Phase 1 design leaves room for it. These items are not requirements yet. They get their own requirements when Phase 2 starts.

1. **Page layout editor and styler (React).** The layout and styling of Tabs and of the Sections inside each Tab are designed in Phase 2. An Editor arranges the Sections of a Tab on a simple MUI `Grid`.
   - A drop-down on each Section sets its width (for example a number of the 12 grid columns, per breakpoint).
   - All Sections in one row have the same height.
   - Each Section's content is shown in a raised ("3D") card whose look differs from the page background.
2. **Header and left-navigation editor.** An Editor edits the header menu and the left navigation.
3. **Left-nav items under header items.** The UI lets an Editor add left-navigation items under a header item, so that each header item owns its own left-navigation items. Each item links to a Page. The left navigation shown on a Page is the list of items under the header item that the Page belongs to.

Phase 1 leaves room for this as follows (design guidance, not a Phase 1 requirement):
- `page_section` may later gain row, column-width and card-style fields, and `page_tab` may gain layout settings. Phase 1 renders the Sections of a Tab in order, one per row, so no data is lost when these fields are added.
- The `page` table already has `parent_id`, `menu_label`, `show_in_menu` and `sort_order`. Phase 2 may replace these with separate menu tables.

## Out of Scope for This Release

- Storing form submissions (the Contact feedback form and the two BioPhoton enquiry forms still do nothing or open the mail program). A later release can add a `submission` table, an email notification and an Editor inbox.
- Editing the structured, code-driven parts of pages (decision D6): the gallery, researcher cards and directory, publication lists, carousels, and the layout of the home page.
- Math, chemical-formula, molecule-drawing and image-editing nodes in the editor (Requirement 7.7 keeps the door open).
- Version history of sections with restore, and scheduled publishing.
- Single sign-on and two-factor authentication.
- Multi-language content.
- Full-text search across the site.

## Open Questions for the Owner

| # | Question | Assumed answer |
|---|---|---|
| Q1 | The seed copies text but not layout (columns, cards, hero carousel). Is it acceptable that the editor controls text and order, while the visual layout stays as designed in code? | Yes |
| Q2 | Several pages are mostly code-driven (Gallery, Research Team, Publications, Researchers, Facilities, forms). Do you want these managed as data tables later (separate CRUD screens), or are they to stay in code? | Stay in code for now |
| Q3 | Should the form submissions (feedback, collaboration, funding) be part of this release? | No, next release |
| Q4 | Who is the first Admin, and who are the Editors? | Not decided |
| Q5 | Where will the backend and MySQL run (the current Docker host, a cloud VM, managed MySQL)? | Docker on the host of the current site |
| Q6 | Should editors have a "preview before publish" only, or also a review step by a second person? | Preview only |
