# SSASR Backend: Project Structure

Spring WebFlux and MySQL service that stores the SSASR website's pages, tabs, sections and images, and serves them to the React app in `web/` (copied from `../ssasr/ssasr-unified`, which is now a reference copy). Editors manage content through the `/admin` screens of that React app.

The spec is in `.kiro/specs/ssasr-backend/` (`requirements.md`, `design.md`, `tasks.md`). Read it before changing behaviour. If code and spec disagree, tell the owner and update the spec, not only the code.

## Model

A **page** has **tabs**, a tab has **sections**, a section has a heading and a rich-text body (TipTap JSON). A page can also be a menu `GROUP` (no text, redirects to its first child) or a menu `LINK`. A page with one visible tab shows no tab bar. Layout and styling of tabs and sections are Phase 2 and are not built here.

## Stack

Java 21, Maven 3.9, Spring Boot 4.2.x (Spring Framework 7, Spring Security 7, Jackson 3 in package `tools.jackson`), Spring WebFlux (annotated controllers returning `Mono` and `Flux`), Spring Security (reactive) with HS256 JWT, Spring Data R2DBC with `io.asyncer:r2dbc-mysql`, MySQL 8.4, Flyway (JDBC, at start-up only, through `spring-boot-starter-flyway`). Tests: JUnit 6 (managed by Boot), `StepVerifier`, `WebTestClient` (`@AutoConfigureWebTestClient` from `org.springframework.boot.webtestclient.autoconfigure`), Testcontainers 2 (`testcontainers-mysql`, package `org.testcontainers.mysql`), jqwik 1.10.

## Commands

Run from this folder.

| Command | Purpose |
|---|---|
| `mvn verify` | Compile, run all tests, build the jar; fails under 80% line coverage on `page`, `auth`, `richtext` |
| `mvn verify -Pvuln-check` | Also check the runtime dependencies for known vulnerabilities (OSV-Scanner in Docker, needs network); exceptions with reasons go in `osv-scanner.toml` |
| `mvn spring-boot:run` | Run with the `dev` profile (needs MySQL, for example from `docker compose up mysql`) |
| `docker compose up` | MySQL 8.4 and the backend for local development |

If Maven fails on certificates (corporate proxy), use the system trust store (`-Djavax.net.ssl.trustStoreType=Windows-ROOT`). Never disable certificate checks.

## Layout

```
src/main/java/com/ssasr/cms/
  common/    configuration properties, security headers, CORS, correlation-ID filter, error handler, paging
  auth/      login, refresh, users, JWT, bootstrap admin, security config
  page/      pages, tabs, sections, navigation, state machine, claim scanner, public and admin controllers
  richtext/  RichTextSchema (the one allow-list), validator, text extractor, public body assembler
  media/     upload, image sniffer, storage interface and local-disk storage, public and admin controllers
  audit/     audit log service
  seed/      SeedRunner and the seed model
src/main/resources/
  db/migration/   Flyway scripts V<n>__<name>.sql
  seed/           generated pages.json, media.json, media/ (do not edit by hand)
  application.yml, application-dev.yml, application-prod.yml
tools/seed-generator/   Node and Playwright script that renders web/ and writes the seed files and report
```

Each feature package holds its controller, service, repository, entity and DTO classes. Controllers only map and validate. Services hold the rules.

## Conventions

- API paths start with `/api/v1`. Admin paths start with `/api/v1/admin` and need a JWT. Errors are RFC 9457 `ProblemDetail` with a correlation ID and no stack trace or SQL.
- No blocking calls on an event-loop thread. BCrypt and file-system work run on `Schedulers.boundedElastic()` or use non-blocking APIs.
- Schema changes only through new Flyway scripts. Never edit a migration that has been applied. No automatic schema generation.
- Entities are mutable classes with `LocalDateTime` fields in UTC and a `Long version` (`@Version`) where the API uses optimistic locking. Services set timestamps from the injected `Clock` (`Times.now(clock)`). A failed `CHECK` (for example invalid JSON in a section body) surfaces as `DataAccessResourceFailureException` and ends as a 500; duplicate keys and broken foreign keys are `DataIntegrityViolationException` and end as 409.
- Access rules live in `auth/SecurityConfig`. Endpoints go under `/api/v1/admin` (needs a token, and no pending password change). An endpoint outside it is open to everyone: add it to the public list in `EndpointSecurityTest` on purpose, and only as `GET` for content. Every `DELETE`, copyright change and `/admin/users` handler needs `@PreAuthorize("hasRole('ADMIN')")` (the test checks it). Get the signed-in user with `@AuthenticationPrincipal Jwt jwt` and `CurrentUser.of(jwt)`.
- API tests extend `ApiTest` (a `MutableClock` to move time, `newUser`, `login`, `refresh`, `authed`). Send cookies with `WebTestClient...cookie(name, value)`: the mock transport ignores a raw `Cookie` header. The slice tests use `@WebBasicsTest` and `TestTokens` to build good and broken JWTs.
- Section bodies: write with `RichTextService.validate(body)` and store `Valid.json()`, never the request text; read with `PublicBodyAssembler` (it removes images that are not cleared). To allow a new node type, change `RichTextSchema`, then the editor and the renderer in `web/`, then regenerate `src/test/resources/richtext/editor-output.json` from the real editor so the validator test covers it. Claim terms are whole words (`patents` does not match `patent`); the list is the `ssasr.claim-terms` setting.
- Audit: call `AuditService.record(userId, action, entityType, entityId, detail)` for every change that Requirement 4.9 lists. Mask emails with `EmailMasker`. Never put a password, token or body in `detail`.
- Database tests extend `MySqlIntegrationTest` (shared MySQL 8.4 container, Flyway schema, tables emptied before each test) and build data with `Fixtures`. A test that starts its own application must pass its settings as command-line arguments, because application.yml overrides builder defaults.
- Parameterised queries only. No SQL built by joining strings.
- Update requests carry `version`. A stale version returns 409 and never overwrites.
- Images: a file name comes only from the service (32 hex characters plus extension) and LocalDiskMediaStorage refuses any other name. Never build a path from client text. The format is decided by ImageSniffer from the bytes. Never put the stored file name in a response; use MediaResponse. A public image URL exists only for cleared images, and a change to alt text or clearance touches `page.updated_at` of the pages that use it.
- Seed: `src/main/resources/seed/*` is generated by `tools/seed-generator` and is never edited by hand. To change what is seeded, change `tools/seed-generator/code-driven.json` and run the generator again. The importer (`SeedService`) only creates what is missing and must never change an existing page or image.
- Every create, update, publish, archive and delete of a page, tab, section or media writes an audit row. Audit `detail` and logs never hold passwords, tokens, rich-text bodies or full email addresses.
- Configuration comes from environment variables (`SSASR_*`). Commit no secret. The `prod` profile refuses to start with a JWT secret under 32 bytes or the development default.
- Web-layer tests use the `@WebBasicsTest` meta-annotation in `src/test/java/com/ssasr/cms/common` (a `@WebFluxTest` that imports the security frame, properties and clock, with no database). It does not scan `@ConfigurationProperties`, so `PropertiesConfig` is imported explicitly. A CORS test must give `WebTestClient` an absolute base URL (`mutate().baseUrl("http://localhost")`), or Spring reports the origin as malformed. Property tests carry the comment `// Feature: ssasr-backend, Property N: <title>`.

## Content rules

- **Rich text.** Section bodies are TipTap JSON only. The backend never stores or returns HTML. `RichTextSchema` is the single list of allowed nodes, marks and attributes. Headings are levels 3 and 4 only (the section heading is level 2, the page title is level 1). Links may use `https`, `http`, `mailto`, `tel` or a path starting with `/`. Image nodes carry only a `mediaId`. To allow a new node type, add it to `RichTextSchema`, to the editor in `web/src/admin/editor`, and to the renderer in `web/src/cms/richtext`, with tests for all three.
- **Claim control.** These terms need documented evidence before they appear in visitor text: diagnostic, clinical, commercial, validated, patent, breakthrough, revolutionary, AI-powered, non-invasive, early detection, investor return, guaranteed. The backend does not block them. It returns warnings on save, and publishing a page with warnings needs `acknowledgeClaims=true`. Do not add such wording to seed data, tests or examples.
- **Images.** Every upload starts with `copyright_cleared=false`. Only an ADMIN can clear it. An uncleared image is never served to Visitors and is removed from public section bodies. A page cannot be published while an image in it lacks alt text.
- **Public reads** return only PUBLISHED pages, visible tabs and visible sections, and never `updated_by`, `version`, audit data or internal notes. A DRAFT, ARCHIVED, LINK or unknown path returns 404 with no hint which.
- **Seed text** is reproduced exactly as rendered by the website (`web/`, before that `ssasr-unified`). Never reword it. Items marked "verify" in the source data (for example ORCID values) and the open decisions in `.kiro/steering/open-decisions.md` are not changed by any task here. The seed never overwrites a page an Editor has changed.

## Relationship to the website (web/)

- The website lives in `web/`, copied from `ssasr-unified` `36aaa3b`. `ssasr-unified` is a reference copy only: no changes there. The Maven build and `mvn verify` do not read `web/`; the seed generator renders it and does not change it.
- Website work is done in `web/` and follows `web-project-structure.md` and `web-fixes-workflow.md` (included for files under `web/`). Do not apply the backend conventions to the website or the other way round.
- The browser sees one origin: nginx serves the React app and proxies `/api/` to this service.
- Reading requirement documents and images in any project folder goes through the `tools` project (`tools\.venv\Scripts\python tools\read_docs.py <file>`).

## Working rules

- Do not commit or push unless the owner asks. One commit per top-level task when asked.
- Do not build or redeploy Docker images for the owner unless asked.
- Keep changes to what the task asks. Note anything else as a new item for the owner.
- The layout editor and styler (with tab layout) and the move to one application image are in `.kiro/specs/ssasr-single-image-and-layout` (requirements only, not yet approved). The header and left-nav editor is still Phase 2 and has its own spec later. Do not start either from here.
