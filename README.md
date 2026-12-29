# ssasr-backend

Content management backend for the SSASR website. It stores pages, tabs, sections (rich text) and images in MySQL and serves them to the React app in `../ssasr/ssasr-unified`. Editors manage the content through the `/admin` screens of that app.

Java 21, Spring Boot 4.2 (WebFlux), Spring Data R2DBC, MySQL 8.4, Flyway.

The spec is in `.kiro/specs/ssasr-backend/` (`requirements.md`, `design.md`, `tasks.md`). The project conventions are in `.kiro/steering/project-structure.md`.

## Status

Done: project set-up, the database layer, the rich-text rules, and authentication and user management (login, refresh tokens, roles, lock-out, forced password change, the first ADMIN, audit trail). Images (`/api/v1/admin/media`, public `/api/v1/media/{id}`) and the admin API for pages, tabs and sections (`/api/v1/admin/pages`, `/tabs`, `/sections`) are done. The public page and navigation API (`GET /api/v1/pages?path=`, `GET /api/v1/navigation`) is done too. The seed (see "Seed"), the website's use of the API, the `/admin` screens in `ssasr-unified`, and the one-origin deployment (see "Deploy and first start") are done.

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
| `mvn verify` | Compile, run all tests (the database tests start MySQL 8.4 with Docker), build `target/ssasr-backend.jar`, write the coverage report to `target/site/jacoco`. Fails when line coverage of the `page`, `auth` or `richtext` package is under 80% |
| `mvn verify -Pvuln-check` | The same, plus the dependency vulnerability check: writes the SBOM of the runtime dependencies (`target/classes/META-INF/sbom/application.cdx.json`) and checks it with OSV-Scanner (Docker image `ghcr.io/google/osv-scanner`) against osv.dev. Any known vulnerability fails the build unless `osv-scanner.toml` lists it with a reason. Needs network access. Run it before each release |
| `mvn spring-boot:run` | Run the application (set the profile and the database variables as above) |
| `docker compose up --build` | MySQL and the backend in containers |

If Maven stops on certificate errors (corporate proxy), use the system certificate store and do not turn certificate checks off. PowerShell:
```
$env:MAVEN_OPTS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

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
| `SSASR_IMAGE_DIR` | Directory for uploaded images. | `./data/images` (Docker: `/data/images`) |
| `SSASR_ALLOWED_ORIGINS` | Comma-separated browser origins allowed to call the API. Leave empty when the site and the API share one origin through nginx. No wildcards in `prod`. | empty (`dev`: the two Vite ports) |
| `SSASR_BOOTSTRAP_ADMIN_EMAIL`, `SSASR_BOOTSTRAP_ADMIN_PASSWORD` | Create the first ADMIN when the user table is empty. See the next section. | empty |
| `SSASR_SEED` | `true` loads the website's current text (80 pages, 266 sections, 19 images) at start-up. Only what is missing is created; an existing page or image is never changed, so it is safe to leave on. See "Seed". | `false` |
| `SSASR_WEB_BIND`, `SSASR_WEB_PORT` | Only for `docker-compose.site.yml`: the host address and port of the website. Use `0.0.0.0` only when nothing else on the host terminates TLS in front of it. | `127.0.0.1`, `8080` |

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
- Errors are `application/problem+json` (RFC 9457). A 500 never contains a stack trace, class name or SQL. Validation errors (400) list the failing fields. A request body over 256 KB is answered with 413.
- Every response has `X-Content-Type-Options: nosniff`. Paths under `/api/v1/auth` and `/api/v1/admin` are `Cache-Control: no-store`. In `prod`, `Strict-Transport-Security` is sent.
- `GET /actuator/health` (with the database state), `/actuator/health/liveness` and `/readiness` are open. `/actuator/metrics` and `/actuator/info` need an ADMIN token.
- Shutdown is graceful: in-flight requests get up to 30 seconds.

## Backups

The database and the image directory belong together: a page can refer to an image file, and an image file without its database row is lost. Back both up at the same time. With Docker, back up the `mysql-data` and `images` volumes.

## Deploy and first start

The Docker image (`Dockerfile`) runs as a non-root user on port 8080 with the `prod` profile. The nginx of `ssasr-unified` serves the website and proxies `/api/` to the backend, so the browser sees one origin and no cross-origin access is needed. `docker-compose.site.yml` runs the three containers this way: only the website has a host port; the backend and MySQL are reachable only inside the compose network. See the design document, "Deployment".

1. Create `.env` (`copy .env.example .env`) and set:
   - `SSASR_DB_PASSWORD`, `SSASR_DB_ROOT_PASSWORD`: long random values.
   - `SSASR_JWT_SECRET`: at least 32 random bytes. The `prod` profile refuses to start with a shorter value or the development default.
   - `SSASR_BOOTSTRAP_ADMIN_EMAIL`, `SSASR_BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters): the first ADMIN.
   - `SSASR_SEED=true`: loads the website's current text.
2. Start everything. `ssasr-unified` must be at `../ssasr/ssasr-unified`; its image is built as `ssasr-site-web`:
   ```
   docker compose -f docker-compose.yml -f docker-compose.site.yml up -d --build
   ```
   The backend waits for MySQL, runs the migrations, creates the ADMIN and loads the seed. Follow it with `docker compose -f docker-compose.yml -f docker-compose.site.yml logs -f backend`.
3. Open `http://localhost:8080` (the website) and `http://localhost:8080/admin`. Sign in with the bootstrap account; the admin screens ask for a new password first.
4. Remove `SSASR_BOOTSTRAP_ADMIN_PASSWORD` from `.env`. `SSASR_SEED` can stay on (a second run changes nothing) or be removed. Apply the change with the same `up -d` command.

On a server, put TLS in front of the web port (a host nginx, Caddy or a load balancer) and keep `SSASR_WEB_BIND` at `127.0.0.1` behind it. The refresh cookie is `Secure`: browsers send it over plain http only to `localhost`, so without TLS the admin session is not kept. Back up the `mysql-data` and `images` volumes together (see "Backups").

If the backend is down, the website still works: `/api` answers 502 and every page shows its built-in content. nginx starts without the backend too, because it looks the backend up at request time.

## Seed

The files in `src/main/resources/seed` (`pages.json`, `media.json`, `routes.json`, `media/`) hold today's website text. They are written by `tools/seed-generator`, which renders every route of `ssasr-unified` in Chrome (see `tools/seed-generator/README.md`); never edit them by hand. `tools/seed-generator/seed-report.md` lists, for every page, what became a Section and what was left out because it is code-driven.

To load it, start the backend with `SSASR_SEED=true`. Pages are created PUBLISHED, so the public API serves the same text as the website. A second start changes nothing, and a page or image that an Editor changed is never overwritten.
