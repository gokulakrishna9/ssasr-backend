# ssasr-backend

Content management backend for the SSASR website. It stores pages, tabs, sections (rich text) and images in MySQL, and serves them together with the React app in `web/` (copied from `../ssasr/ssasr-unified`, which is now a reference copy). Editors manage the content through the `/admin` screens of that app. For work on the website itself, run `npm start` in `web/`; its dev server forwards `/api` to the backend on port 8080.

Java 21, Spring Boot 4.2 (WebFlux), Spring Data R2DBC, MySQL 8.4, Flyway.

The specs are in `.kiro/specs/ssasr-backend/` and `.kiro/specs/ssasr-single-image-and-layout/` (`requirements.md`, `design.md`, `tasks.md`). The project conventions are in `.kiro/steering/project-structure.md`; the website's are in `.kiro/steering/web-project-structure.md`.

## Status

Both specs are built. `ssasr-backend`: the database, rich text, sign-in and users, images, the admin and public API for pages, tabs and sections, the seed, and the `/admin` screens. `ssasr-single-image-and-layout`: one image that serves the website and the API (see "Deploy and first start"), section layout on a 12-column grid, a two-level menu with former sub-pages as tabs, the collapsible left navigation, component sections (carousel, video, table from Excel or CSV, PDF), Word import, videos and PDF files in the media library (see "Media kinds"), and the editable header and footer (see "Header and footer").

## Run it locally

You need Java 21, Maven 3.9 and Docker.

1. Create the settings file and set the two database passwords:
   ```
   copy .env.example .env
   ```
   Edit `.env`. It is not committed.
2. Start the database:
   ```
   docker compose up mysql
   ```
3. In a second terminal, run the backend with the `dev` profile. PowerShell:
   ```
   $env:SSASR_DB_PASSWORD = "<the value from .env>"
   mvn spring-boot:run "-Dspring-boot.run.profiles=dev"
   ```
   Or run both containers: `docker compose up --build`.
4. Check it: `http://localhost:8080/actuator/health` answers `{"status":"UP",...}`. In the `dev` profile the API description is at `http://localhost:8080/api/v1/openapi.json` and the browsable page at `http://localhost:8080/api/v1/docs`.

The `dev` profile accepts browser requests from the Vite dev server (`http://localhost:5173`) and preview (`http://localhost:4173`).

## Commands

| Command | What it does |
|---|---|
| `mvn verify` | Compile, run all tests (the database tests start MySQL 8.4 with Docker), build `target/ssasr-backend.jar`, write the coverage report to `target/site/jacoco`. Fails when line coverage of the `page`, `auth`, `richtext`, `site`, `component` or `chrome` package is under 80% |
| `mvn verify -Pvuln-check` | The same, plus the dependency vulnerability check: writes the SBOM of the runtime dependencies (`target/classes/META-INF/sbom/application.cdx.json`) and checks it with OSV-Scanner (Docker image `ghcr.io/google/osv-scanner`) against osv.dev. Any known vulnerability fails the build unless `osv-scanner.toml` lists it with a reason. Needs network access. Run it before each release |
| `mvn spring-boot:run` | Run the application (set the profile and the database variables as above) |
| `docker compose up --build` | MySQL and the backend in containers |

If Maven stops on certificate errors (corporate proxy), use the system certificate store and do not turn certificate checks off. PowerShell:
```
$env:MAVEN_OPTS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```
The website's checks run in `web/` (Node; behind such a proxy set `$env:NODE_OPTIONS = "--use-system-ca"`):
| Command | What it does |
|---|---|
| `npx tsc --noEmit`, `npm test`, `npm run build` | Type check, unit tests (Vitest), production build into `web/dist` |
| `npm run layout:check` | Loads every page in Chrome at seven screen sizes and checks the height budgets, the header, the footer, the left navigation (open and hidden) and that nothing scrolls sideways. Needs a build |
| `npm run layout:check:chrome` | The same with the largest header and footer an Editor can publish, from a stub of `/api/v1/site-chrome` |
| `node scripts/csp-check.mjs` | Loads every page from a running backend that serves `web/dist` and fails on any Content-Security-Policy violation |
| `npm audit` | Known vulnerabilities in the website's packages; the accepted ones are listed under "Dependency checks" |

## Settings (environment variables)

A variable marked "required" has no default: the application does not start without it.

| Variable | Meaning | Default |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` (readable logs, API docs page, development secret) or `prod` (JSON logs, strict checks). The Docker image sets `prod`. | none |
| `SSASR_DB_R2DBC_URL` | R2DBC URL of the database, for example `r2dbc:mysql://db:3306/ssasr?sslMode=verify_identity`. Use TLS to the database where the host allows it. | required (`dev`: local MySQL) |
| `SSASR_DB_JDBC_URL` | The same database as a JDBC URL, used only by Flyway at start-up. | required (`dev`: local MySQL) |
| `SSASR_DB_USER` | Database account. It needs only table rights on its own database (no `DROP DATABASE`, no `GRANT`). | required (`dev`: `ssasr`) |
| `SSASR_DB_PASSWORD` | Password of that account. | required |
| `SSASR_JWT_SECRET` | Secret that signs access tokens. At least 32 bytes. `prod` refuses to start with a shorter one or the development default. | `dev`: a development value |
| `SSASR_IMAGE_DIR` | Directory for uploaded files: images, videos and PDF documents. | `./data/images` (Docker: `/data/images`) |
| `SSASR_VIDEO_MAX_MB` | Largest video an Editor can upload, in MB. A TLS proxy in front must allow request bodies above it (see "TLS proxy"). | `200` |
| `SSASR_ALLOWED_ORIGINS` | Comma-separated browser origins allowed to call the API from another origin. Only for development (the Vite servers). Must be empty in `prod`: the backend serves the website and the API on one origin, and `prod` refuses to start otherwise. | empty (`dev`: the two Vite ports) |
| `SSASR_BOOTSTRAP_ADMIN_EMAIL`, `SSASR_BOOTSTRAP_ADMIN_PASSWORD` | Create the first ADMIN when the user table is empty. See the next section. | empty |
| `SSASR_SEED` | `true` loads the website's current text (80 pages, 266 sections, 19 images) at start-up. Only what is missing is created; an existing page or image is never changed, so it is safe to leave on. See "Seed". | `false` |
| `SSASR_WEB_DIR` | Folder of the website build (`web/dist`) that the backend serves. Set by the Docker image (`/app/web`). Without it, or without a usable `index.html`, only the API is served. | empty (API only) |
| `SSASR_WEB_BIND`, `SSASR_WEB_PORT` | Only for `docker-compose.site.yml`: the host address and port of the site. Use `0.0.0.0` only when nothing else on the host terminates TLS in front of it. | `127.0.0.1`, `8080` |

Other settings are under `ssasr.*` in `src/main/resources/application.yml`: token lifetimes (`jwt.access-ttl` 15 minutes, `jwt.refresh-ttl` 7 days), the login lock (`login.max-failures` 5, `login.lock-minutes` 15), `security.bcrypt-strength` (12; the prod profile refuses less than 10), `security.secure-cookies` (true; only the dev profile turns it off) and the claim-term list.

## Create the first ADMIN

Set `SSASR_BOOTSTRAP_ADMIN_EMAIL` and `SSASR_BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters) before the first start. When the user table is empty, the backend creates that account and requires a password change at the first login. If the variables are not set, no account is created and a warning is logged. Remove the password from the environment after the first login.

Sign in with it, and the response says `mustChangePassword: true`. Until `POST /api/v1/auth/change-password` succeeds, every `/api/v1/admin` call is answered with 403 and `"code": "PASSWORD_CHANGE_REQUIRED"`. The same applies to every user an ADMIN creates or resets: the screen shows a generated 16-character password once.

## Sign-in API

| Call | What it does |
|---|---|
| `POST /api/v1/auth/login` `{email, password}` | Returns `{accessToken, tokenType, expiresIn, mustChangePassword, user}` and sets the refresh cookie. A wrong password, an unknown email and a deactivated account all answer 401 with the same text. The fifth wrong password in a row locks the email for 15 minutes (429 with `Retry-After`); an email with no account is locked the same way. |
| `POST /api/v1/auth/refresh` | Reads the cookie, returns a new access token and a new cookie. A refresh token works once; presenting a used one ends every session of that user. |
| `POST /api/v1/auth/logout` | Revokes the cookie's token and clears the cookie. Always 204. |
| `POST /api/v1/auth/change-password` `{currentPassword, newPassword}` | Needs the access token. New password: 12 to 72 bytes, different from the old one. Ends the other sessions and returns a new token pair. |
| `GET/POST /api/v1/admin/users`, `PATCH /api/v1/admin/users/{id}` | ADMIN only. List, create (generated one-time password), change name, role or active flag, reset the password. The last active ADMIN cannot be removed. |

The access token goes in `Authorization: Bearer ...` and lasts 15 minutes. The refresh token is an `HttpOnly`, `SameSite=Strict` cookie limited to `/api/v1/auth`, so script cannot read it and it is sent nowhere else.
## Behaviour that is already in place

- Every request gets a correlation ID. A valid `X-Request-Id` (8 to 64 letters, digits or hyphens) is kept, otherwise a UUID is generated. It is returned in the `X-Request-Id` header, shown in every error body as `correlationId`, and written into each log line of the request.
- Errors are `application/problem+json` (RFC 9457). A 500 never contains a stack trace, class name or SQL. Validation errors (400) list the failing fields. A JSON request body over 320 KB is answered with 413 (`spring.http.codecs.max-in-memory-size`: room for a 256 KB component configuration). Video and PDF uploads are raw bodies with their own limits.
- Every response has `X-Content-Type-Options: nosniff`. Paths under `/api/v1/auth` and `/api/v1/admin` are `Cache-Control: no-store`. In `prod`, `Strict-Transport-Security` is sent.
- `GET /actuator/health` (with the database state), `/actuator/health/liveness` and `/readiness` are open. `/actuator/metrics` and `/actuator/info` need an ADMIN token.
- Shutdown is graceful: in-flight requests get up to 30 seconds.

## Media kinds

The media library holds three kinds of file. The backend decides the kind and format from the file's first bytes, never from its name or the browser's content type.

| Kind | Formats | Limit | Upload |
|---|---|---|---|
| Image | JPEG, PNG, GIF, WebP | 5 MB | `POST /api/v1/admin/media` (multipart) |
| Video | MP4, WebM | `SSASR_VIDEO_MAX_MB` (200 MB) | `POST /api/v1/admin/media/files?name=<file name>` (the raw file as the body, streamed to disk; a file over the limit is refused with 413 and nothing is kept) |
| Document | PDF | 20 MB | the same as videos |

- Every upload starts not cleared for copyright. Only an ADMIN clears it. Visitors never get an uncleared file: a page shows "Video missing" or "Document missing" in its place, and an uncleared image is left out.
- `GET /api/v1/media/{id}` serves a cleared file and answers `Range` requests (206), so videos can seek and large PDFs load in parts. A PDF is sent as a download (`Content-Disposition: attachment`) with `Content-Security-Policy: default-src 'none'; sandbox`; the page's PDF viewer reads it with pdf.js.
- Images need alt text, and videos and documents need a title, before a page that uses them can be published.
- An ADMIN can give a file a key (`PUT /api/v1/admin/media/{id}/key`). Built-in pages find a file by its key through `GET /api/v1/media/key/{key}`: the Home and Gallery pages show the video with the key `lab-tour`.
- Excel, CSV and Word files are not stored: the admin screens read them in the browser and save only the table or the text.

## Header and footer

Editors change the logo, the title and up to 4 extra items of the header, and the logo, the title and up to 6 extra items of the footer, under "Header and footer" in `/admin`. An extra item is a short text or an image, with an optional link. Changes are a draft until an EDITOR or ADMIN publishes them; publishing needs cleared images with alt text, and a confirmation when a text holds a claim term. Only an ADMIN can delete an item that is published.

The website reads the published version from `GET /api/v1/site-chrome`. Whatever is not published, is hidden, or cannot be loaded shows as the built-in header and footer.

## Dependency checks

`mvn verify -Pvuln-check` checks the backend's runtime dependencies (see "Commands"). Where an antivirus or proxy re-signs HTTPS, OSV-Scanner in its container cannot reach osv.dev ("certificate signed by unknown authority"). Then export that root certificate as PEM (it is public, not a secret), run `mvn verify -Pvuln-check` once to write the SBOM, and run the scan by hand with the certificate:
```
docker run --rm -e SSL_CERT_FILE=/ca/ca.pem -v "<path to ca.pem>:/ca/ca.pem:ro" -v "${PWD}:/src:ro" ghcr.io/google/osv-scanner:v2.8.1 scan source --config /src/osv-scanner.toml -L /src/target/classes/META-INF/sbom/application.cdx.json
```

`npm audit` in `web/` checks the website's packages. The findings below are accepted until the upgrades listed with them are done; each needs a major version and is a task of its own.

| Package | Used for | Why it is accepted for now | Fixed by |
|---|---|---|---|
| `vite`, `esbuild`, `vite-node` | Build and the development server | Not part of the built website. The findings concern the development and preview servers, which are run only on a developer's machine and must not be exposed to a network. | Vite 8 |
| `vitest`, `@vitest/mocker`, `tinypool` | Unit tests | Not part of the built website; run only on a developer's machine, without the Vitest UI server. | Vitest 5 |
| `jsdom`, `parse5` | The browser stand-in of the unit tests | Not part of the built website; it parses only the test files' own HTML. | jsdom 31 |
| `react-router`, `react-router-dom` | Page routing in the browser | Shipped to visitors. The open redirects need a backslash, a tab or another space character in a link; the backend refuses such links in rich text, components and the header and footer, and the website's own links are fixed paths. The SSR finding does not apply (the site renders in the browser only). The ReDoS finding concerns very long paths a visitor types in their own browser. | React Router 7 |


The database and the media directory belong together: a page can refer to a file, and a file without its database row is lost. The directory holds every uploaded file: images, videos and PDF documents. Back both up at the same time. With Docker, back up the `mysql-data` and `images` volumes; videos make the `images` volume large (up to 200 MB per video).

## Deploy and first start

One Docker image holds the whole site: the `Dockerfile` builds the website in `web/` with Node, the backend with Maven, and runs the jar with the website files as a non-root user on port 8080 in the `prod` profile. The backend serves the website and the API on one origin, so the browser needs no cross-origin access; there is no nginx. `docker-compose.site.yml` runs MySQL and this one container; only the container has a host port. See the spec `.kiro/specs/ssasr-single-image-and-layout`.

1. Create `.env` (`copy .env.example .env`) and set:
   - `SSASR_DB_PASSWORD`, `SSASR_DB_ROOT_PASSWORD`: long random values.
   - `SSASR_JWT_SECRET`: at least 32 random bytes. The `prod` profile refuses to start with a shorter value or the development default.
   - `SSASR_BOOTSTRAP_ADMIN_EMAIL`, `SSASR_BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters): the first ADMIN.
   - `SSASR_SEED=true`: loads the website's current text.
   - Leave `SSASR_ALLOWED_ORIGINS` unset: the `prod` profile refuses to start when it lists an origin.
2. Build and start:
   ```
   docker compose -f docker-compose.yml -f docker-compose.site.yml up -d --build
   ```
   The image is named `ssasr-site`. Behind a proxy or antivirus that re-signs HTTPS (for example Norton's "Web/Mail Shield"), build it first with its root certificate (PEM, exported from the Windows certificate store) as a build secret: `docker build --secret id=extra_ca,src=path\to\ca.pem -t ssasr-site .` (the certificate is not stored in the image). The backend waits for MySQL, runs the migrations, creates the ADMIN and loads the seed. Follow it with `docker compose -f docker-compose.yml -f docker-compose.site.yml logs -f backend`.
3. Open `http://localhost:8080` (the website) and `http://localhost:8080/admin`. Sign in with the bootstrap account; the admin screens ask for a new password first.
4. Remove `SSASR_BOOTSTRAP_ADMIN_PASSWORD` from `.env`. `SSASR_SEED` can stay on (a second run changes nothing) or be removed. Apply the change with the same `up -d` command.

Back up the `mysql-data` and `images` volumes together (see "Backups").

### TLS proxy

On a server, put TLS in front of the container (a host nginx, Caddy or a load balancer) and keep `SSASR_WEB_BIND` at `127.0.0.1`, so that only the proxy reaches the port. The refresh cookie is `Secure`: browsers send it over plain http only to `localhost`, so without TLS the admin session is not kept.

The proxy must pass the public host and scheme. The `prod` profile trusts `X-Forwarded-Proto` and `X-Forwarded-Host` (`server.forward-headers-strategy: framework`); the backend compares them with the browser's `Origin` and refuses data-changing API requests from other sites with 403 (`CROSS_SITE_REQUEST`). Without these headers every sign-in through the proxy is refused.

- nginx: `proxy_set_header Host $host; proxy_set_header X-Forwarded-Proto $scheme; proxy_set_header X-Forwarded-Host $host; client_max_body_size 210m; proxy_request_buffering off;` The body size must be above `SSASR_VIDEO_MAX_MB` (200 MB by default), or video uploads stop at the proxy; with request buffering off, nginx passes the upload on as it arrives instead of storing it first.
- Caddy: `reverse_proxy 127.0.0.1:8080` sends `X-Forwarded-Proto` and `X-Forwarded-Host` by default.

If the database is down, the website still loads: the backend serves the website files without the database, and every page shows its built-in content.

## Seed

The files in `src/main/resources/seed` (`pages.json`, `media.json`, `routes.json`, `media/`) hold today's website text. They are written by `tools/seed-generator`, which renders every route of `ssasr-unified` in Chrome (see `tools/seed-generator/README.md`); never edit them by hand. `tools/seed-generator/seed-report.md` lists, for every page, what became a Section and what was left out because it is code-driven.

To load it, start the backend with `SSASR_SEED=true`. Pages are created PUBLISHED, so the public API serves the same text as the website. A second start changes nothing, and a page or image that an Editor changed is never overwritten.
