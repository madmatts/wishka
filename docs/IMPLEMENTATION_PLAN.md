# Implementation Plan — Wishka MVP

Status: all MVP phases (0 to 8, with 3b and 4b) done and accepted (`0.10.0` on `main`). Next: deploy `0.10.0` and check the Phase 8 criteria 2 to 4 on the server, then the roadmap (CLAUDE.md §12).
Source of truth for business rules: `.claude/CLAUDE.md` (referred to below as CLAUDE.md).
This plan only orders the work; when the two disagree, CLAUDE.md wins and this plan gets fixed.

**Design (D-19):** UI follows the Claude Design designs you provide (format: see `docs/design/README.md`), produced from `docs/design/designer-prompts.md`
(Package N ↔ Phase N). The frontend part of a phase starts only once its design package is available. If it isn't, I'll
stop and ask rather than invent UI.

**Design views (Claude Design):** https://claude.ai/artifact/BKtrXHFfLMcvHwjvz3LzzL#page-d6d2d7123fd5. This link is the
Claude Design canvas with the screens of the app (one canvas page per package/phase). Read it before starting a phase's
frontend.

Each phase ends with: green `./mvnw verify` + `npm run lint && npm run type-check && npm run test:unit && npm run build`,
updated `.env.example`, updated docs, conventional commits, a summary, and **a "go" from you before the next phase**.

---

## 0. Versions (checked 2026-11-25 against the official registries)

Checked against Maven Central metadata, the npm registry `latest` dist-tag and the Adoptium / Node.js release indexes,
not from memory.

| Component | Version | Notes |
|---|---|---|
| Java (LTS) | **25** | Latest LTS (27 is the newest non-LTS). Local JDK: 25.0.5.1 ✔ |
| Spring Boot | **4.2.0** (GA) | Starter parent; Spring Framework 7 / Spring Security 7 through the BOM |
| Flyway | 12.11 (Boot BOM) | Latest release is 13.13. We keep the BOM version (ADR 0001) |
| Testcontainers | 2.0.5 | Managed by the Boot BOM |
| ArchUnit (junit5) | 1.5.1 | |
| Jsoup | 1.24.1 | |
| Web Push (Java) | `nl.martijndwars:web-push` 5.1.2 | Chosen (D-17) |
| PostgreSQL | **17** | Dev: container `dev-postgres` (`postgres:17-alpine`, `127.0.0.1:5432`, network `dev_network`). Resolved D-1 |
| Vue | **3.5.46** | |
| Vite | **8.3.8** | Needs Node `^20.19 \|\| >=22.12` |
| Tailwind CSS | **4.3.5** | Through `@tailwindcss/vite` 4.3.5 (no PostCSS config needed) |
| vite-plugin-pwa | **2.0.0** | Peer: vite ≤ 8 ✔, workbox 7.4 |
| @vitejs/plugin-vue | 6.0.11 | |
| vue-i18n | 11.4.23 | |
| Pinia | 4.1.0 | |
| Vue Router | 5.5.1 | |
| TypeScript | **6.0.3** (pinned `~6.0`) | `latest` is 7.0.2 (native Go compiler). Not used, per D-16 |
| Vitest | 5.1.2 | |
| Playwright | 1.65.1 | |
| Node.js | **26 LTS** | Pinned with `.nvmrc` + `engines`. TeamCity agent (currently Node 22 via NodeSource) and local machine (currently 20.20.2) get upgraded. Resolved D-15 |

The exact versions get pinned in `pom.xml` / `package.json` in Phase 0, and Phase 0 records them in `docs/adr/0001-stack-versions.md`.

---

## 1. Cross-cutting conventions (apply to every phase)

**API namespaces.** These namespaces are what keeps owner data and giver data apart:

| Prefix | Audience | May contain reservation data? |
|---|---|---|
| `/api/auth/**` | anonymous / auth flows | no |
| `/api/me/**` | **owner** (own items, lists, circles, profile, prefs) | **never** |
| `/api/shared/**` | logged-in giver (lists shared with me via a circle) | yes, giver DTOs |
| `/api/public/**` | anonymous link visitor (read-only, D-45) | "reserved" only, no names |
| `/api/reservations/**` | the giver's *own* reservations ("My reservations") | yes, about others' items only |
| `/api/notifications/**`, `/api/push/**` | recipient's own inbox and devices | only events addressed to the recipient |

**Backend package layout (per feature):** `<feature>/{domain, application, web, infrastructure}`. Controllers →
application services → repositories. Each feature exposes a small `api` package (facade service + events + DTOs)
for other features. ArchUnit enforces that rule. DTOs are Java `record`s. Errors use `ProblemDetail` (RFC 9457) with
`code` (e.g. `ITEM_NOT_FOUND`) + `params`. The frontend translates the code.

**i18n gate:** a test fails the build if `messages_pl.properties` ≠ `messages_en.properties` key sets, if
`pl.json` ≠ `en.json` key sets, or if an email template exists for only one locale. ESLint `@intlify/vue-i18n/no-raw-text`
is set to `error`.

**Versioning:** backend (`backend/pom.xml`) and frontend (`frontend/package.json` + lock, via
`npm version <x.y.z> --no-git-tag-version`) share the same number, one minor step per phase in execution order
(Phase 2 → `0.2.0`, Phase 3b → `0.3.0`, then +1 per phase). The phase branch starts with backend `<next>-SNAPSHOT` and
frontend `<next>` (npm has no snapshots). **Every pull request to `main` carries a fixed version**: the backend drops
`-SNAPSHOT` in the PR itself, before the merge, so `main` never holds a SNAPSHOT. Docker images are
tagged with this version (`docs/ci.md` §1.5), so production changes only after the number goes up in both files; a fix
between phases raises the patch number (`0.10.1`).

**Migration naming:** `V{n}__{phase}_{description}.sql`, e.g. `V3__p1_users.sql`. Applied migrations are never edited.

**Test data:** a fixture builder (`TestData.user()...`) shared by integration tests. Every integration test runs against
Testcontainers PostgreSQL 17, so it never touches your dev DB.

---

## Phase 0 — Scaffolding

**Goal:** an empty but complete skeleton that builds, tests and ships through TeamCity to Nexus, with i18n and
architecture rules in place before any feature code exists.

### Scope
**Infra / repo**
- Monorepo: `/backend`, `/frontend`, `/deploy` (empty placeholder), `/docs` (`adr/`, this plan). No `.teamcity/` (D-36).
- `.editorconfig`, `.gitignore` (incl. `.env`, `/data`), root `README.md` (how to run locally).
- `.env.example` documenting every variable: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`,
  `APP_NAME` (=`Wishka`), `APP_BASE_URL` (dev `http://localhost:5173`, prod `https://wishka.pl`), `IMAGE_STORAGE_PATH`, `GOOGLE_CLIENT_ID/SECRET` (placeholder for Phase 1),
  `TURNSTILE_*`, `VAPID_*` (placeholders, marked "phase N").
- Dev connects to the **existing** containers from `~/Dev/dev-infra` (no duplicates): `dev-postgres` at
  `127.0.0.1:5432` (database `wishka`, created with a documented `psql` one-liner) and `dev-mailpit`
  (SMTP `127.0.0.1:1025`, UI `http://127.0.0.1:8025`). From containers on `dev_network`, use hostnames `dev-postgres` / `dev-mailpit`.
- `docker-compose.dev.yml` is **not** added (no duplicates).

**Backend**
- Maven project (`./mvnw`), Boot 4.2 parent, Java 25 toolchain, `spring-boot-starter-{web,validation,data-jpa,security,
  thymeleaf,mail,actuator,oauth2-client}`, `spring-session-jdbc`, Flyway + `flyway-database-postgresql`, springdoc-openapi.
- `application.yml` + profiles `dev`, `test`, `prod`; every secret comes from env.
- `MessageSource` (`messages`, default `pl`, fallback off), `LocaleResolver` (user → `Accept-Language` → `pl`).
- Global `@RestControllerAdvice` → `ProblemDetail` with `code` + `params`; Bean Validation errors mapped to codes.
- Flyway `V1__p0_baseline.sql` (extensions: `citext`, `pgcrypto`; schema comment).
- Spotless (palantir-java-format) + Maven Enforcer (Java 25, no SNAPSHOTs).
- Testcontainers base class `AbstractIntegrationTest` (`@ServiceConnection` PostgreSQL 17, container reuse locally).
- ArchUnit `ModuleRulesTest`: no package cycles between features; feature X may only use `Y.api..`; controllers don't touch
  repositories; entities never leave `application` (no `@Entity` in `web`). The spoiler rules come in Phase 5/6
  and appear as **disabled placeholders** now.
- `GET /actuator/health`, `GET /api/public/ping` (returns a localized message to prove i18n wiring).

**Frontend**
- Vite 8 + Vue 3.5 + TS + Pinia + Vue Router + vue-i18n + Tailwind 4 (`@tailwindcss/vite`).
- `src/locales/pl.json`, `en.json`, locale bootstrap (profile → browser → `pl`), `Intl` formatters for money/date
  (default currency PLN).
- `src/api/http.ts`: fetch wrapper with `credentials: 'include'`, CSRF header from the `XSRF-TOKEN` cookie, ProblemDetail
  → translated toast via a global `useToast` store.
- ESLint (flat config, vue + ts + vue-i18n plugin), Prettier, Vitest + Vue Test Utils, Playwright installed (one smoke test).
- Vite dev proxy `/api`, `/oauth2`, `/login` → `localhost:8080`, so the session cookie is same-origin.

**TeamCity** (project and the `Backend` / `Frontend` build configurations already created in the UI; steps added in
Phase 0. Configured **in the TeamCity UI** per D-36. The exact steps and parameters are documented in `docs/ci.md`, so you apply them yourself)
- `Backend`: `./mvnw -B verify` (JDK `env.JDK_25`), test reports, then build image `wishka-backend`.
  `Frontend`: `npm ci`, lint, type-check, test:unit, build, then build image `wishka-frontend` (nginx + `dist`).
  Each pushes its image to Nexus `localhost:8082/wishka-*:<version>-<build number>` on every build, and on `main` also to
  `ghcr.io/madmatts/wishka-*:<version>` (D-28; tags changed 2026-12-28, `docs/ci.md` §1.5). VCS trigger on all branches.
- Secrets as TeamCity Password parameters: `env.GHCR_USER`, `env.GHCR_TOKEN`, Nexus credentials. Never in the repo.
- Maven: `settings.xml` mirror → `http://nexus:8081/repository/maven-public/` (agent is on `teamcity-net`). Credentials
  come from the TeamCity "Maven Settings" upload (`nexus-releases` server id), never from the repo. npm: per D-14.
- Docker images: hosted Nexus repo `docker-private` on port 8082 (to be created, D-14). **Push to `localhost:8082`,
  not `nexus:8082`**: the agent drives the *host* Docker daemon through the socket, and the host can't resolve `nexus`.
  `localhost` registries are trusted as insecure by default.
- JDK: build uses `env.JDK_25` from the agent image.
- `docs/ci.md`: the agent has `/var/run/docker.sock` mounted and runs privileged, so Testcontainers works. Containers it starts
  are siblings on the host, so set `TESTCONTAINERS_HOST_OVERRIDE` to the host gateway (or attach them to `dev_network`). This gets
  verified with the first green build. Also documents Node/JDK versions required on the agent.

### Flyway migrations
- `V1__p0_baseline.sql`
- `V2__p0_spring_session.sql` (moved here from Phase 1: Spring Session's cleanup job needs the tables as soon as the app starts)

### API endpoints
- `GET /actuator/health`, `GET /api/public/ping`, `GET /v3/api-docs` (dev only)

### i18n keys
- `common.*` (app name, generic errors), `errors.VALIDATION_FAILED`, `errors.INTERNAL`, `errors.NOT_FOUND`.

### Tests
- Context loads against Testcontainers PG17 with Flyway applied.
- `ProblemDetailAdviceTest` (code + params, localized `detail`).
- `I18nKeyParityTest` (backend), `locales.spec.ts` (frontend parity), `ModuleRulesTest`.
- Vitest: `http.ts` CSRF header + error mapping. Playwright smoke: the app loads in PL and switches to EN.

### Acceptance criteria (manual)
1. `./mvnw verify` passes locally. `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` starts against your Postgres,
   and `flyway_schema_history` shows V1.
2. `npm run dev` → the page shows a Polish placeholder. Switching to EN changes the text and nothing stays hard-coded.
3. `curl -H 'Accept-Language: en' localhost:8080/api/public/ping` returns English, `pl` returns Polish.
4. TeamCity runs all three builds green; images appear in Nexus.
5. Removing one key from `en.json` makes the frontend build fail.

### Risks / open questions
- Testcontainers networking from the containerized agent (see `docs/ci.md`).
- Requires the D-14 Nexus repositories and the D-15 agent upgrade before the TeamCity part can go green.

---

## Phase 1 — Auth and notification foundation

**Goal:** people can create accounts and log in with email/password or Google. The outbox + email pipeline exists and
delivers localized emails to Mailpit.

### Scope
**Backend**
- `User` (email `citext` unique, display_name, password_hash nullable, locale, email_verified_at, created_at),
  `UserAuthProvider` (provider, subject).
- Spring Security: form-less JSON login (`POST /api/auth/login`), Spring Session JDBC, cookie `HttpOnly; Secure (prod);
  SameSite=Lax`, `CookieCsrfTokenRepository` (SPA pattern), 401/403 as ProblemDetail, session fixation protection,
  Argon2/BCrypt password encoder, login throttling: per-IP in memory, per-email in DB (D-10).
- Registration → `EmailVerificationToken` (hashed, 24 h) → verification email. Unverified users can log in but see a
  "verify your email" banner, **cannot share/reserve/invite**, and may create at most **5 items** (D-6).
- Password reset: request (always returns 202, no account enumeration) → token (hashed, 1 h) → confirm.
- Google OAuth2 login: links to an existing account when the Google email is verified and matches (D-5; after linking, Google alone is enough to log in), otherwise creates a user
  (locale from `Accept-Language`). Success redirects to frontend.
- `PATCH /api/me` (display name, locale).
- **Notification foundation (`notification` module):**
  - `OutboxEvent` (id, type, recipient ref (user id or guest email + locale), payload jsonb, dedup_key unique,
    status, attempts, next_attempt_at, created_at, processed_at).
  - `NotificationPublisher.publish(event)` writes in the caller's transaction (`MANDATORY` propagation).
  - `OutboxDispatcher` `@Scheduled` (fixed delay ~2 s), `SELECT … FOR UPDATE SKIP LOCKED` batch, exponential backoff,
    max attempts → `FAILED`. Idempotency: per (event, channel) delivery row `NotificationDelivery` unique.
  - `NotificationChannel` SPI; `EmailChannel` (Thymeleaf `templates/email/{type}_{locale}.html` + subject from
    `MessageSource`, rendered in **recipient's locale**). `InAppChannel` and `WebPushChannel` come in Phase 7.
  - Account emails (verification, password reset) are **mandatory** events: they skip preferences.

**Frontend**
- Views: Register, Login (with "Continue with Google"), VerifyEmail (token from URL), ForgotPassword, ResetPassword,
  Profile (display name, language).
- `useAuth` store (Pinia: session user), router guards (`requiresAuth`, `guestOnly`).
- **App shell** (D-19): responsive layout (desktop sidebar / mobile bottom nav, top bar, toasts, verify banner) built from
  the **design Package 1** screens, together with the design tokens → Tailwind 4 `@theme`.

### Flyway migrations
- `V3__p1_users.sql` (users, user_auth_providers, email_verification_tokens, password_reset_tokens)
- `V4__p1_outbox.sql` (outbox_events, notification_deliveries)

### API endpoints
- `GET /api/auth/csrf` (initializes the token cookie)
- `POST /api/auth/register`, `POST /api/auth/verify-email`, `POST /api/auth/verify-email/resend`
- `POST /api/auth/login`, `POST /api/auth/logout`
- `POST /api/auth/password-reset/request`, `POST /api/auth/password-reset/confirm`
- `GET /oauth2/authorization/google`, `GET /login/oauth2/code/google` (Spring)
- `GET /api/me`, `PATCH /api/me`

### i18n keys
- `auth.*` (forms, validation, banners), `profile.*`, `errors.EMAIL_TAKEN`, `errors.INVALID_CREDENTIALS`,
  `errors.TOKEN_INVALID_OR_EXPIRED`, `errors.EMAIL_NOT_VERIFIED`, `errors.TOO_MANY_REQUESTS`;
  backend `email.verify.*`, `email.passwordReset.*`, `email.common.footer`.

### Tests
- Registration → outbox row in same tx → dispatcher sends → mail arrives (GreenMail in tests) in PL and EN.
- Rollback of registration → no outbox row. Dispatcher retry/backoff, idempotency (two dispatcher runs → one email).
- Login/logout, CSRF required on POST, session cookie flags, password reset no-enumeration, expired tokens.
- OAuth: `oauth2Login()` mock → new user / linked user.
- ArchUnit: only `notification` touches outbox tables.

### Implementation notes (done 2026-11-27)
- Extra endpoints: `POST /api/auth/password-reset/check` (the reset page shows the account and the expired state before
  typing, design P1-reset), `PUT/DELETE /api/me/password`, `DELETE /api/me/providers/google` (D-38),
  `GET /api/public/auth/config` (Google button only when configured). `GET /api/me` returns `linkedLogins` with the
  Google email (design P1-profile).
- Frontend routes follow the design links: `/verify?token=`, `/reset?token=`, `/welcome` (check your inbox),
  `/auth/complete` (after Google). Sections of later phases show a "coming soon" placeholder in the shell.
- Registration logs the user in immediately (unverified, D-6). Sessions last 30 days of inactivity.
- One-time tokens are `VARCHAR(64)` SHA-256 hashes. Raw tokens exist only in the email, and the outbox payload is
  wiped once delivered.
- Password strength meter: a small explicit heuristic instead of zxcvbn (the design mentioned it only as an example).
  The server enforces the 10-character minimum.
- Design tokens and component classes come from the hand-off `wishka.css` (`frontend/src/assets/design/`). Icons:
  Lucide (`@lucide/vue`). Font: Plus Jakarta Sans, self-hosted (`@fontsource-variable`).
- Not yet built: the item-limit, share-limit and reserve-limit screens (Phases 2, 5, 6) and the account deletion
  entry (Phase 8).

### Acceptance criteria (manual)
1. Register in PL → Mailpit shows a **Polish** verification email. Register with UI in EN → English email.
2. The verification link opens the app, the banner disappears.
3. Logging in sets an `HttpOnly` session cookie. A POST without the CSRF header gets 403 with a translated toast.
4. "Forgot password" for an unknown email shows the same message as for a known one. Reset works for a known one.
5. "Continue with Google" works (needs Google client credentials in `.env`).
6. Changing the language in Profile persists after logout/login.

### Risks / open questions
- Google OAuth redirect URIs for dev (`http://localhost:5173` via proxy) and prod. You need to create the OAuth client.
- Google OAuth client must be created by you (dev + prod redirect URIs).

---

## Phase 2 — Item pool and scraping

**Goal:** paste a shop URL → see a pre-filled preview → edit → save an item with a locally stored image. Manage
statuses and the archive.

### Step 2a — Scraping spike (first, before any extractor code) ✅ done 2026-11-29
- Throwaway CLI/test harness (`backend/src/test/.../ScrapingSpike`, `@Tag("spike")`, excluded from CI) fetches 3–5
  real product URLs per shop: **Allegro, Amazon.pl, x-kom, Komputronik, Media Expert, Rossmann**. Each fetch goes through the
  same SSRF-safe client and realistic headers.
- Record per shop in `docs/scraper-report.md`: HTTP status, blocking (403/captcha/JS challenge), presence of JSON-LD
  `Product`, OG tags, price/currency/image/name availability, needed headers, recommended strategy (generic / per-shop
  / not supported / needs headless → ADR).
- **Stop and show you the report** before 2b (a checkpoint inside the phase).

### Step 2b — Implementation
**Backend**
- `common.http.SafeHttpClient`: http/https only, ports 80/443 only (D-18), DNS resolve → reject loopback, private (10/8,
  172.16/12, 192.168/16), link-local (169.254/16 incl. metadata), CGNAT 100.64/10, multicast, `0.0.0.0/8`, IPv6
  `::1`, `fc00::/7`, `fe80::/10`, IPv4-mapped IPv6. **Connect to the validated IP** (pinning, so no DNS rebinding),
  re-validate on every redirect, max 3 redirects, total budget ~5 s, max body 2 MB (HTML) / 5 MB (image), per-user
  rate limit.
- `scraping`: `ProductExtractor` SPI, `GenericExtractor` (JSON-LD Product → OpenGraph → `<title>`/meta),
  per-shop extractors **only where the report justifies them**, `ProductData` record. Prices are normalized
  (`1 299,00 zł` → 1299.00 PLN).
- `item`: `Item` entity per CLAUDE.md (+ `updated_at`, `version`), statuses, soft delete (`DELETED` hidden everywhere
  except "archive"? see D-8), archive = status ≠ ACTIVE.
- Images: `ImageService` downloads through the SafeHttpClient, validates the real type by magic bytes (JPEG/PNG/WebP/GIF→
  re-encode), resizes to max 800 px with WebP output, stores at `${IMAGE_STORAGE_PATH}/{uuid}.webp`, strips EXIF. Manual
  upload is also allowed (same pipeline). Serving: random UUID names, no auth, `Cache-Control: immutable` (D-9).
- Preview flow: `POST /api/me/items/preview` returns data + a temporary image id. Saving binds it. A cleanup job removes
  orphaned temp images after 24 h.
- `Item` **does not know about reservations** (module boundary). Status changes / edits / deletes publish
  `ItemChanged`, `ItemStatusChanged`, `ItemDeleted` application events; Phase 6 consumes them.

**Frontend**
- Items pool view (card grid desktop / list mobile), filters (active / archive), add-item flow: URL → preview →
  edit form → save. Manual entry without a URL. Edit, change status, delete (with confirm).
- Price/currency formatting by locale. Priority badge.

### Flyway migrations
- `V5__p2_items.sql` (items, item_images or image columns, indexes on owner+status)

### API endpoints
- `POST /api/me/items/preview` `{url}` → `ItemPreviewDto`
- `POST /api/me/images` (multipart manual upload)
- `GET /api/me/items?status=ACTIVE|ARCHIVE`, `POST /api/me/items`, `GET/PUT/DELETE /api/me/items/{id}`
- `PATCH /api/me/items/{id}/status` `{status}`
- `GET /api/images/{uuid}.webp`

### i18n keys
- `items.*` (list, form, statuses, priorities, archive), `scraping.*` (preview, partial data notice),
  `errors.URL_NOT_ALLOWED`, `errors.SCRAPE_FAILED`, `errors.SCRAPE_TIMEOUT`, `errors.IMAGE_INVALID`,
  `errors.ITEM_NOT_FOUND`, `errors.RATE_LIMITED`.

### Tests
- **SSRF suite**: `127.0.0.1`, `localhost`, `[::1]`, `169.254.169.254`, `10.x`, decimal/octal IP forms, DNS name
  resolving to private IP, redirect from public → private, >3 redirects, `file://`, `gopher://`, oversized body,
  slow-loris timeout. Uses WireMock + a custom DNS resolver stub.
- Extractor tests on **saved HTML fixtures** from the spike (no live network in CI).
- Image pipeline: wrong content type, polyglot file, huge dimensions (decompression bomb guard).
- Item CRUD authorization: user A cannot read/edit user B's items (404, not 403).
- Owner spoiler baseline test registered for every item endpoint (passes trivially now; becomes meaningful in Phase 6).

### Implementation notes (done 2026-11-29)
- **2a:** the spike and its report (`docs/scraper-report.md`) were reviewed and R1–R6 accepted. The default outbound
  User-Agent is the honest `WishkaBot/0.1 (+https://wishka.pl)` (`HTTP_USER_AGENT`).
- `common.http.SafeHttpClient` is built on Apache HttpClient 5 with its own `DnsResolver`, which checks every resolved
  address and makes the connection go to exactly the checked IPs. Ambiguous numeric hosts (`0177.0.0.1`,
  `2130706433`) are refused outright. The SSRF suite uses the JDK `HttpServer` plus a fake DNS instead of WireMock
  (no extra dependency).
- Extractors: `GenericExtractor`, `XKomExtractor` (image `{SEO}` fix), `AmazonExtractor` (core price block only). Bot
  protection gives the outcome `BLOCKED`, and `allegro.pl` is never fetched (`app.scraping.blocked-hosts`).
  Pages are paced to one request per shop every 3 s, and results are cached for 1 h.
- The preview always answers 200 with `outcome` = `FOUND | PARTIAL | NOT_FOUND | BLOCKED | UNAVAILABLE` plus the
  `missing` fields. Only refused URLs are errors (`400 URL_NOT_ALLOWED`). There is no separate `SCRAPE_FAILED` /
  `SCRAPE_TIMEOUT` error code: they are outcomes, because the user always continues on the form.
- **Images are stored as JPEG, not WebP:** the JDK has no WebP encoder, and a native one isn't worth it at 800 px.
  TwelveMonkeys reads WebP input. Files are `${IMAGE_STORAGE_PATH}/{uuid}.jpg`, served at `/api/images/{uuid}.jpg`
  with `Cache-Control: public, max-age=1y, immutable`. Orphans (abandoned previews, replaced photos) are deleted
  after 24 h.
- Events: `ItemChanged(significant)` and `ItemStatusChanged(from, to)`; `DELETED` is a status, so there is no separate
  `ItemDeleted`.
- The list response carries `activeCount`/`archiveCount` for the tabs and the sidebar count. Unverified accounts may
  keep 5 non-deleted items (D-6, `ITEM_LIMIT_REACHED` → design limit sheet).
- Frontend: `/items`, `/items/new` (`?url=`, `?manual=1`, `?source=share` for the Phase 7 share target),
  `/items/:id` (mobile read view, desktop inline edit), `/items/:id/edit` (mobile). Sub-pages get a back button and
  no bottom navigation. The "add to lists" checkboxes and list badges from the designs come in Phase 3.
- Polish prices follow CLDR: four-digit amounts are not grouped (`1299,00 zł`), five-digit ones are (`12 999,00 zł`).

### Acceptance criteria (manual)
1. `docs/scraper-report.md` exists and you've reviewed it.
2. Pasting a product URL from each supported shop pre-fills name/price/image (or shows a clear "fill in manually" notice
   for blocked shops).
3. Pasting `http://127.0.0.1:8080/actuator` or `http://169.254.169.254/` shows a translated "URL not allowed" error.
4. The image lives in `IMAGE_STORAGE_PATH` as WebP. The item card doesn't hotlink (check the Network tab).
5. Marking an item "bought by me" moves it to the archive. Restoring it returns it to the pool.

### Risks / open questions
- Allegro/Amazon/Media Expert likely block plain HTTP (Cloudflare/Akamai). A headless browser needs an ADR + container (CLAUDE.md §6).
  Per D-11 those shops become manual entry only in MVP (no headless browser, no Allegro API yet).
- Legal/ToS of scraping for a public product: revisit before public launch.

---

## Phase 3 — Wishlists

**Goal:** lists are named selections from the pool, with an optional occasion/date and a revocable share token.

### Scope
- Backend: `Wishlist`, `WishlistItem` (unique (wishlist_id, item_id), position). Add/remove/reorder items. An item can
  be on many lists. Share token = 32 random bytes base64url (stored as-is so the owner can copy it again, D-12), generate / revoke / regenerate
  (regenerate = revoke + new). Deleting a list doesn't delete items. Items with status ≠ ACTIVE are hidden from list
  views for givers (D-8). The owner sees them in the archive, including `DELETED` with Restore.
- Frontend: lists overview, list detail (owner view), "add from pool" picker, inline "new item → add to this list",
  share-link panel (copy, revoke, regenerate, with a warning that old links stop working).

### Flyway migrations
- `V7__p3_wishlists.sql` (wishlists, wishlist_items)

### API endpoints
- `GET/POST /api/me/wishlists`, `GET/PUT/DELETE /api/me/wishlists/{id}`
- `PUT /api/me/wishlists/{id}/items` (ordered id list), `POST/DELETE /api/me/wishlists/{id}/items/{itemId}`
- `POST /api/me/wishlists/{id}/share-link` (generate or regenerate), `DELETE /api/me/wishlists/{id}/share-link`

### i18n keys
- `wishlists.*` (form, occasion types, empty states, share link panel), `errors.WISHLIST_NOT_FOUND`.

### Tests
- Ownership/authorization, item on multiple lists, revoke → old token 404 (public endpoint arrives in Phase 5. Tested
  then; here the token rotation is tested at service level).
- Owner spoiler test registered for every new endpoint.

### Implementation notes (done 2026-12-12)
- **Design:** canvas page *P3 · Listy* (21 artboards: `P3-lists-*`, `P3-list-*`, `P3-listform-*`, `P3-share-*`).
  The "share with circles" placeholder and the circles row of "Who can see this list" are left out until Phase 5;
  the item cards on the list don't show the badges of the other lists an item is on (needs a membership API, later).
- **Module boundary:** `wishlist` reads items only through `item.api.OwnerItems` (+ `OwnerItemResponse`, moved to
  `item.api`, the same JSON as `/api/me/items`). No SQL join across modules.
- **`PUT /api/me/wishlists/{id}/items`** sets the visible selection *and* its order in one call (missing items are
  added, visible items left out are removed); the picker and reorder both use it. `POST`/`DELETE …/items/{itemId}`
  are idempotent. Adding an archived item → `ITEM_NOT_ACTIVE` (409); someone else's item → `ITEM_NOT_FOUND`.
- **Archived items (D-8):** their `wishlist_items` row stays, they are hidden from list views and counts, and come back
  on the list when restored (after the visible items if the list was reordered meanwhile).
- **D-6:** unverified accounts may have at most 5 lists (`app.wishlists.max-lists-unverified`,
  `WISHLIST_LIMIT_REACHED`) and can't create a public link (`EMAIL_NOT_VERIFIED`).
- **Share link:** `APP_BASE_URL/l/{token}` (the public page itself comes in Phase 5). Regenerate = new token, the old
  one is gone at once. Revoke is idempotent.
- **Overview order:** newest list first. Countdown "za N dni" from the local calendar date; past dates say so.
- **UI:** desktop creates/edits a list in a modal, mobile on its own page (`/lists/new`, `/lists/:id/edit`). "New item"
  on a list opens the add-item flow with `?list=<id>` and puts the saved item on that list.
- No new environment variables.

### Acceptance criteria (manual)
1. Create "Birthday 2027" with a date, add 3 items from the pool, reorder them.
2. The same item appears on two lists. Editing it once changes it on both.
3. Generate a link, regenerate it: the URL changes. Revoke: the panel shows "no link".

### Risks / open questions
- Occasion = enum `BIRTHDAY, NAME_DAY, CHRISTMAS, WEDDING, BABY, OTHER` + optional free-text label (D-13). The list date is
  also the default reservation due date (D-37).

---

## Phase 3b — Early access (pre-launch sign-up)

**Goal:** a public pre-launch page at `wishka.pl` where people leave their email to get an invitation before Wishka opens
to everyone. Double opt-in, one invitation email on launch day (planned **2026-12-15**, D-43), and every address is
deleted after the launch date (D-42). Accounts created during the early-access period are marked (D-44).

**Order:** Phase 3b runs **right after Phase 2, before Phase 3**, so sign-ups can be collected on the public site as
soon as possible until 2026-12-15. After the slim deploy, every accepted phase is deployed the same way, so as much
as possible is live on 2026-12-15, when Wishka opens to users (D-43).

**Design:** canvas page *P3b · Wczesny dostęp* (13 artboards): `P3b-earlyaccess-{default,loading,error,servererror,en}-mobile`,
`P3b-earlyaccess-{sent,confirmed,expired,unsubscribed}-mobile`, `P3b-earlyaccess-{default,sent}-desktop`,
`P3b-email-confirm-desktop`, `P3b-email-invite-desktop`. No designer prompt in `designer-prompts.md` (the design came first).

Decisions for this phase: **D-39 … D-44** (see Decisions). Operations (going public, launch day, cleanup):
`docs/early-access-runbook.md`.

**Configuration (new)**
- `EARLY_ACCESS_ENABLED` (`true`/`false`): shows the early-access page and accepts sign-ups (D-39).
- `EARLY_ACCESS_LAUNCH_DATE` (ISO date, prod `2026-12-15`): the public opening day, interpreted in `Europe/Warsaw`.
  Drives retention (D-42), the account flag (D-44) and guards the invitation command (D-40). Not shown in the UI (the copy says "przed
  świętami", D-43).
- `CONTACT_EMAIL` (footer address, `pomoc@wishka.pl`), `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET_KEY`.

### Scope
**Backend (new `earlyaccess` module, same layering + ArchUnit rules as the others)**
- `EarlyAccessSignup`: email (`citext` unique), locale (`pl`/`en`, from the UI language switch), status `PENDING`,
  `CONFIRMED`, `INVITED`, confirm token hash + `confirm_expires_at` (**48 h**, per design), unsubscribe token hash,
  `consent_at`, `created_at`, `confirmed_at`, `invited_at`. No name, no IP stored.
- Sign-up (`POST /api/public/early-access`): email, consent (must be `true`), locale, Turnstile token →
  - new email → `PENDING` + outbox `EARLY_ACCESS_CONFIRMATION_REQUEST` (guest recipient: email + locale);
  - existing `PENDING` → new confirm token, email re-sent (counts toward the rate limit);
  - existing `CONFIRMED` → nothing changes, no email.
  The response is always the same `202` ("check your inbox"), so the endpoint doesn't reveal who has signed up
  (design: "Jeśli ten adres był już zapisany, nic się nie zmieni").
- "Send again" on the "check your inbox" page repeats the sign-up (same rules, same response); no separate endpoint.
- Confirm (`POST /api/public/early-access/confirm` `{token}`): `PENDING` → `CONFIRMED`. Single-use. Expired or
  unknown → `TOKEN_INVALID_OR_EXPIRED` (the "link wygasł" page with "Zapisz się ponownie").
- Unsubscribe (`POST /api/public/early-access/unsubscribe` `{token}`): hard-deletes the row. Idempotent: an unknown
  token (row already deleted) still returns success, so the page always says "Wypisaliśmy Cię".
- Turnstile: server-side verification service in `common/security` (`TURNSTILE_SECRET_KEY`, Cloudflare test keys in
  dev and tests). Built here. (Phase 6 guest reservations were dropped by D-45, so early access is its only user for now.)
- Rate limits (D-10): per IP in memory (`IpRateLimiter`, e.g. 10/h) and per email in the existing `email_rate_limits`
  table (e.g. 3 confirmation emails per 24 h). Over the limit → the same `202`, no email (no enumeration).
- **Retention (D-42):**
  - `PENDING` rows are deleted as soon as their 48 h confirm link expires (hourly job). Signing up again starts over.
  - `CONFIRMED` / `INVITED` rows are kept until the end of `EARLY_ACCESS_LAUNCH_DATE`. A daily job (00:15
    `Europe/Warsaw`) deletes them once that day has passed, **except** `CONFIRMED` rows that were never invited:
    those stay and the job logs a `WARN` every day until the invitation command has run, so nobody loses an
    invitation silently.
  - Unsubscribe deletes immediately, whatever the date.
- **Early-access account flag (D-44):** `users.early_access` (boolean, not null). Registration (email/password and
  Google) sets it to `true` when the account is created before the end of `EARLY_ACCESS_LAUNCH_DATE`
  (`Europe/Warsaw`), otherwise `false`. It never changes afterwards and doesn't depend on the sign-up list.
  The migration sets it to `true` for all existing accounts. `auth` asks the `earlyaccess` api facade
  (`isEarlyAccessPeriod(Instant)`) instead of reading its config. `GET /api/me` returns `earlyAccess`; no UI yet
  (a future "early access" badge is out of MVP scope).
- **Launch invitations (D-40):** a one-off command (`app.early-access.send-invitations=true`, started as a
  separate short-lived backend container without a web server) writes one `EARLY_ACCESS_INVITATION` outbox event per
  `CONFIRMED` row, marks it `INVITED`, and exits. The running backend's dispatcher delivers the emails, staggered
  through `next_attempt_at` (`EARLY_ACCESS_INVITE_RATE`, default 60/min) so the email provider's limits hold. It
  refuses to run before `EARLY_ACCESS_LAUNCH_DATE` (override `app.early-access.allow-before-launch=true` for
  tests), supports `app.early-access.dry-run=true` (prints the count only), and is idempotent: a second run
  queues only addresses confirmed since the first one.
- Both emails are **mandatory** events (no preferences: the recipients have no account), Thymeleaf templates per
  locale on the Package 1 base layout. The invitation email carries `List-Unsubscribe` +
  `List-Unsubscribe-Post: List-Unsubscribe=One-Click` (RFC 8058) pointing at the unsubscribe endpoint.
  Links are built from `APP_BASE_URL`: `/early/confirm?token=`, `/early/unsubscribe?token=`,
  `/register?src=early`.

**Frontend**
- Public route `/early` (no app shell, own header with logo + PL/EN switch, footer on desktop), shown at `/` to
  logged-out visitors while `EARLY_ACCESS_ENABLED=true` (D-39). States from the design: default, submitting,
  validation errors (incomplete email, consent not ticked), server error banner with retry (the form keeps the
  typed address), "check your inbox" with resend.
- `/early/confirm?token=` → "Jesteś na liście!" or "Ten link już wygasł". `/early/unsubscribe?token=` → "Wypisaliśmy
  Cię" with "zapisz mnie ponownie".
- "Poleć Wishka rodzinie": Web Share API with the landing URL (`APP_BASE_URL`), falling back to copy-to-clipboard
  with a toast. No referral tracking.
- The language switch changes the UI locale and is sent as the sign-up locale (emails go out in that language).
- Desktop aside: a decorative phone mockup with a giver's view of a list (list header + three item cards on the
  Phase 2/5 `gift-item` styles) and the caption "Podgląd aplikacji". Static, `inert` and `aria-hidden` (fix `0.4.1`,
  after the canvas replaced the loose cards with the mockup).
- Footer contact address from config (backend `CONTACT_EMAIL`, served by the early-access config endpoint), not a literal.

**Slim deploy (D-41, pulled forward from Phase 8)**
- `deploy/docker-compose.prod.yml` (`nginx`, `frontend`, `backend`, `postgres`, `certbot`, `backup`),
  `deploy/.env.example`, nginx HTTP-bootstrap and TLS configs (`www` → apex, HTTP → HTTPS, `/api` proxy, CSP allowing
  Turnstile), daily `pg_dump` with the D-27 retention.
- Privacy policy text in `PrivacyView` (PL/EN), supplied or approved by you.
- Procedure and open choices: `docs/early-access-runbook.md` § 2.

### Flyway migrations
- `V6__p3b_early_access.sql` (early_access_signups; `users.early_access` with backfill `true`). Phase 3b runs before
  Phase 3, so it takes `V6` and the later planned migrations move up by one (none of them exist yet).

### API endpoints
- `POST /api/public/early-access` (sign-up; also "send again")
- `POST /api/public/early-access/confirm` `{token}`, `POST /api/public/early-access/unsubscribe` `{token}`
  (also accepts the RFC 8058 one-click `POST` from mail clients)
- `GET /api/public/early-access/config` → `enabled`, `turnstileSiteKey`, `contactEmail`

### i18n keys
- `earlyAccess.*` (hero, benefits, form, consent, states, share),
  `errors.CAPTCHA_FAILED` (first used here, reused in Phase 6); backend
  `email.earlyAccessConfirm.*`, `email.earlyAccessInvite.*`. The brand stays `{appName}`. The time-bound copy
  ("Pierwsze zaproszenia — przed świętami") lives only in the dictionaries so it can change without code.

### Tests
- Sign-up → outbox row in the same tx → confirmation email in PL and EN (GreenMail). Confirm → `CONFIRMED`.
- Enumeration: new / pending / confirmed / rate-limited email all get an identical response; confirmed gets no email.
- Expired and reused confirm tokens; hourly job deletes expired `PENDING` rows and re-sign-up then starts over; unsubscribe deletes the row and is
  idempotent; invitation command: refuses before the launch date, dry run sends nothing, two runs → one email per
  address; retention job (fixed `Clock`): nothing confirmed deleted on the launch date, everything except uninvited
  `CONFIRMED` rows deleted the day after, `WARN` logged for those.
- Account flag (fixed `Clock`): registered at 23:59 on the launch date (Warsaw) → `true`; at 00:00 the next day →
  `false`; same for Google sign-up; `GET /api/me` returns it.
- Missing consent → 400 `VALIDATION_FAILED` on `consent`. Turnstile failure → `CAPTCHA_FAILED` (Cloudflare "always fails" test key).
- Invitation email has the `List-Unsubscribe` headers. ArchUnit: `earlyaccess` doesn't touch other modules' repositories.
- Frontend: form validation, state transitions, share fallback; Playwright: sign-up → Mailpit link → confirmed page.

### Implementation notes (2026-12-05)
- Links use `?token=` like the Phase 1 pages: `/early/confirm?token=`, `/early/unsubscribe?token=`, and the RFC 8058
  target `POST /api/public/early-access/unsubscribe/one-click?token=` (CSRF-exempt; the token authorizes it).
- The unsubscribe token is issued by the invitation run (its raw value exists only in that email). The confirmation
  email has no unsubscribe link: ignoring it is enough, and the address is deleted after 48 h.
- The account flag is decided in `auth` (registration and Google sign-up) through `earlyaccess.api.EarlyAccessPeriod`:
  letting `user` call `earlyaccess` would create a module cycle (`user` → `earlyaccess` → `notification` → `user`).
- `EmailRateLimiter` moved from `auth` to `common.ratelimit` (shared by both modules).
- Outbox events can carry `notBefore` (`NotificationEvent`), which spreads the invitations at `EARLY_ACCESS_INVITE_RATE`.
- Turnstile: `CloudflareTurnstileVerifier`; skipped when no secret is set (dev), required by the `prod` profile.
  The widget renders only when the site key is configured.
- Invitation email: the unsubscribe link sits in the footer of the shared email layout, not under the button as in the
  design; the mail client's own unsubscribe button comes from the `List-Unsubscribe` headers.
- Versions: backend `0.3.0-SNAPSHOT`, frontend `0.3.0`.
- Slim deploy files in `deploy/`: `docker-compose.prod.yml`, `nginx/{bootstrap,tls}` templates (`SERVER_NAME` from
  `.env`), `backup/backup.sh`, `.env.example`. Hosting: mikr.us VPS (runbook §2.1).
- Still open in this phase: the privacy policy text, a Playwright E2E for the sign-up → Mailpit → confirm flow.

### Acceptance criteria (manual)
1. Logged out, `http://localhost:5173/` shows the early-access page (flag on). With the flag off it redirects to login as before.
2. Sign up in EN → Mailpit shows an English confirmation email. The link opens "You're on the list!".
3. Signing up again with the same address shows the same "check your inbox" page and sends no new email once confirmed.
4. A confirm link older than 48 h shows the expired page.
5. Following `docs/early-access-runbook.md` § Launch day with a past `EARLY_ACCESS_LAUNCH_DATE`: the dry run shows the
   count, the real run sends one email per confirmed address, a second run sends nothing. The unsubscribe link in it
   shows "Wypisaliśmy Cię".
6. The day after the launch date the table is empty (check with the SQL in the runbook).
7. An account registered now has `earlyAccess: true` in `GET /api/me`; with `EARLY_ACCESS_LAUNCH_DATE` set to
   yesterday a new account gets `false`.

### Risks / open questions
- The page only matters once it is public at `https://wishka.pl` with real email delivery. That pulls part of Phase 8
  forward ("slim deploy", D-41): prod compose (nginx + TLS + backend + postgres + backup), the transactional email
  provider (D-29) with SPF/DKIM/DMARC, Turnstile prod keys and the privacy policy text (the consent links to it).
  Steps and the decisions still open: `docs/early-access-runbook.md`.
- **Timeline (D-43):** 6 days from today (2026-12-05) to 2026-12-11, then moved to 2026-12-15. Priority: Phase 3b + slim deploy first (sign-ups
  start collecting), then as many of Phases 3–8 as get accepted, each deployed on acceptance. The invitation goes out
  on 2026-12-15 with whatever is live then. The per-phase acceptance gate (CLAUDE.md §11) still applies.
- The design uses the same token in the confirm and unsubscribe links (mock data). The implementation uses two
  separate tokens.

---

## Phase 4 — Circles and invitations

**Goal:** owners build private audiences of registered users through email invitations.

### Scope
- Backend: `Circle` (max 5 per owner, enforced in service + DB-level check via trigger or count lock), `CircleMember`,
  `Invitation` (token hashed, 7-day expiry (D-4), statuses). Only the owner invites. Inviting an existing member returns a
  "already a member" error. Re-inviting a pending email reuses/refreshes the invitation. Invitation expiry job.
- Accept flow: link → `GET /api/public/invitations/{token}` (circle name + inviter display name only) → if logged in
  accept/decline with **any** logged-in account (D-3: we invite a person, not an address. The token is a single-use bearer secret) → if no account, register (email prefilled)
  → after verification, auto-return to the accept screen.
- Members: the owner can remove members. A member can leave a circle (D-4). Members of the same circle can see each other
  (`GET /api/shared/circles/{id}/members`).
- Notifications (through Phase 1 outbox, email now, in-app/push added in Phase 7): `CIRCLE_INVITATION_RECEIVED` (to
  invitee email, in invitee's locale if a user, otherwise the inviter's locale or `pl`), `CIRCLE_INVITATION_ACCEPTED` (to owner).
- Frontend: Circles view (owner), circle detail with members + pending invitations (revoke/resend), "Circles I'm in"
  view, invitation landing page.

### Flyway migrations
- `V8__p4_circles.sql` (circles, circle_members, invitations)

### API endpoints
- `GET/POST /api/me/circles`, `GET/PUT/DELETE /api/me/circles/{id}`
- `GET /api/me/circles/{id}/members`, `DELETE /api/me/circles/{id}/members/{userId}`
- `POST /api/me/circles/{id}/invitations`, `DELETE /api/me/circles/{id}/invitations/{invId}`,
  `POST /api/me/circles/{id}/invitations/{invId}/resend`
- `GET /api/public/invitations/{token}`, `POST /api/invitations/{token}/accept`, `POST /api/invitations/{token}/decline`
- `GET /api/shared/circles` (circles I'm a member of), `GET /api/shared/circles/{id}/members`,
  `DELETE /api/shared/circles/{id}/membership` (leave)

### i18n keys
- `circles.*`, `invitations.*`, `email.invitation.*`, `email.invitationAccepted.*`, `errors.CIRCLE_LIMIT_REACHED`,
  `errors.ALREADY_MEMBER`, `errors.INVITATION_INVALID`, `errors.CANNOT_JOIN_OWN_CIRCLE`.

### Tests
- 6th circle rejected (including the concurrent creation race). One-directional: a member of my circle gets 404 on my
  `/api/me/**` resources. Invitation token single-use/expiry. Register-from-invitation flow end-to-end.
- Outbox: invitation email in invitee locale (PL/EN), accepted email to owner.

### Implementation notes (2026-12-20, awaiting acceptance)
- **Module `circle`** (`domain`, `application`, `web`), talks to `user.api` and `notification.api` only. `UserAccounts`
  gained `findAllById` for member names.
- **Limit of 5:** checked in `CircleService` (friendly `CIRCLE_LIMIT_REACHED`, 403, `params.max`), guaranteed by the
  `circles_enforce_limit` trigger in `V8` (advisory lock per owner, SQLSTATE `WK001` mapped back to the same error). Test:
  8 parallel creates at 4 circles → exactly one succeeds.
- **Invitations:** token hashed (D-12), 7 days (D-4), link `APP_BASE_URL/invite/{token}`. Up to 10 addresses per request,
  all or nothing (`ALREADY_MEMBER` with `params.email`, `CANNOT_JOIN_OWN_CIRCLE` for the owner's own address). Re-inviting
  an address with an open invitation (pending, expired or declined) refreshes that row: new link, new 7 days. Resend =
  new link, the old one stops working. Revoke deletes the row, so the link reads as `INVITATION_INVALID` (404). Accepted
  and declined links answer `INVITATION_USED` (409), expired ones `INVITATION_EXPIRED` (410). Accept locks the row, so a
  link can't be used twice by parallel requests.
- **Limit on invitation emails:** 30 per owner per day (`circle-invitations`, counted in `email_rate_limits`), then
  `TOO_MANY_REQUESTS`. Invitation emails need a confirmed address (D-6: `EMAIL_NOT_VERIFIED`).
- **Accepting needs a confirmed email address** (read from "after verification, auto-return to the accept screen");
  declining doesn't. Registration takes an optional `returnPath` (only `/invite/<token>` is accepted), the verification
  link carries it as `next=`, and the verify page offers "Back to the invitation".
- **Owner view:** members with email and, when they joined with another address, "invited x, joined as y" (D-3).
  Pending and expired invitations are listed; **declined ones aren't shown** to the owner (open question below).
- **Member view (`/api/shared/circles`):** display names only, never emails. Non-members get 404.
- **Silent actions (D-4):** removing a member, leaving, deleting a circle, declining: nobody is notified.
- **Emails:** `CIRCLE_INVITATION_RECEIVED` (invitee's account locale if the address is registered, else the inviter's),
  `CIRCLE_INVITATION_ACCEPTED` to the owner (marked non-mandatory, so it follows preferences once Phase 7 adds them).
- **Job:** hourly, pending invitations past expiry → `EXPIRED`; declined/expired invitations are deleted 30 days after
  their expiry (they hold a non-user's address, §10).
- **UI:** "Circles" with two tabs (`/circles`, `/circles?tab=member`), circle detail `/circles/:id`, invitation page
  `/invite/:token` (public). Member row: a direct "remove from circle" button instead of the design's options menu,
  since it is the only action. The design's "Shared: <lists>" line comes with list shares in Phase 5.
- No new environment variables.

### Acceptance criteria (manual)
1. Create 5 circles. The 6th shows a translated limit error.
2. Invite an email with no account → Mailpit shows the invitation → register from it → after verifying, you're a member.
3. Invite an existing user → they accept → the owner gets "invitation accepted" in Mailpit.
4. Decline / expired / revoked links show proper messages.

### Risks / open questions
- A forwarded invitation link lets whoever opens it first join (accepted trade-off of D-3). Mitigated by single use, 7-day
  expiry, the owner seeing "invited X, joined as Y" plus an "accepted" notification, and member removal.
- ❓ Should the owner see declined invitations (e.g. "declined" badge)? Built: hidden, the address can be invited again.
- ✅ Accepting requires a confirmed email address: confirmed 2026-12-21 and extended by D-45 / Phase 4b (an unconfirmed
  account claims the invitation and joins automatically after confirming).

---

## Phase 4b — Account required: full membership after email confirmation (D-45)

**Goal:** nobody uses Wishka socially without an account. Registering **and** confirming the email is what makes a person
a full circle member who may later reserve and react. Closes the Phase 4 risks around anonymous viewers and forwarded
invitation links. Decided 2026-12-21 (D-45), Phase 4 was already on `main` (`0.5.0`).

### Scope
- **Claim on accept.** `POST /api/invitations/{token}/accept` by a logged-in account with an **unconfirmed** email no
  longer fails with `EMAIL_NOT_VERIFIED`: it *claims* the invitation for that account (`claimed_by_user_id`,
  `claimed_at`) and answers `pendingVerification: true`. From then on nobody else can accept or decline the link
  (`INVITATION_USED`); the claimer can still decline. A confirmed account joins at once, as before.
- **Automatic join after confirmation.** The `user` module publishes `EmailVerified(userId)` (`user.api`) whenever an
  account goes from unconfirmed to confirmed (verification link, password reset, Google linking). `circle` listens in
  the same transaction and turns every still-valid claim of that user into membership, with the usual
  `CIRCLE_INVITATION_ACCEPTED` email to the owner. A claim doesn't extend the 7 days: an invitation that expires before
  the email is confirmed expires as usual (the owner can resend; resend and re-invite clear the claim).
- **Landing page for people without a session.** `GET /api/public/invitations/{token}` returns the circle name, the
  inviter's name and a masked address hint (`an***@gmail.com`), **never the full address**. The full address is
  returned only to a logged-in viewer. The page asks to create an account or log in (registration no longer pre-fills
  the address). A logged-in viewer who claimed it sees "confirm your email and you'll join automatically" with a resend
  button; anyone else sees a claimed invitation as already used.
- **Owner view.** A claimed invitation shows "awaiting account confirmation" with the claimer's display name.
- **Rules recorded for later phases** (no code now, nothing to change yet): public links stay viewable without an
  account but are read-only (Phase 5, with a "create an account to reserve" call to action); **no guest reservations**,
  reserving needs a confirmed account (Phase 6); unconfirmed accounts can't reserve (D-6).

### Implementation steps
1. Docs: CLAUDE.md (no guest reservations, full member = account + confirmed email + accepted invitation) and this plan
   (D-45, Phases 5–8 adjusted).
2. `V9__p4b_invitation_claims.sql`: `claimed_by_user_id` (FK users, `ON DELETE SET NULL`), `claimed_at`, partial index on
   pending claims.
3. `user.api.EmailVerified` event, published by `UserAccountService.markEmailVerified` only on the actual transition.
4. `Invitation.claim/isClaimedByOther`, `renew` clears the claim; `CircleInvitationService.accept` claims or joins,
   `decline` respects the claim, `completeClaims(userId)` on `EmailVerified`, `view` masks the address for anonymous
   viewers and reports `claimedByYou`; owner view gets `claimedByName`.
5. Frontend: invitation page states (anonymous with hint, claim → awaiting confirmation with resend, claimed by someone
   else = used), "awaiting account confirmation" badge in circle detail, i18n PL/EN.
6. Tests: `CircleIT` (claim → verify → member + owner email, claim blocks others, claimer declines, claim expires,
   anonymous view without the address, Google/reset paths via the event), Vitest for the new states.
7. Release `0.6.0` (backend pom without `-SNAPSHOT`, frontend `npm version`).

### Flyway migrations
- `V9__p4b_invitation_claims.sql`

### API changes
- `GET /api/public/invitations/{token}`: `invitedEmail` only for a logged-in viewer (else `null`), new
  `invitedEmailHint`, `viewer.claimedByYou`.
- `POST /api/invitations/{token}/accept`: response gains `pendingVerification`.
- `GET /api/me/circles/{id}`: invitations gain `claimedByName` (null when not claimed).

### Implementation notes (2026-12-21, merged as `0.6.0`)
- All 7 steps above done. `EmailVerified` is a plain Spring application event: `UserAccountService.markEmailVerified`
  publishes it only on the unconfirmed → confirmed transition, and `CircleInvitationService.onEmailVerified`
  (`@EventListener`, same transaction) locks the user's pending claims and turns the valid ones into memberships. If
  that fails, the confirmation rolls back with it, so a confirmed account never misses its membership.
- A claim by another account makes the link read as `ACCEPTED` ("already used") to logged-in viewers. Anonymous viewers
  still see it as pending (we can't tell whether they are the claimer); accepting then answers `INVITATION_USED`.
- Masking: first 2 characters of the local part (1 if it has ≤ 2), `***`, then the full domain.
- `CircleIT` +3 tests (17): claim → confirm → member + owner email, claim blocks others, claimer declines, resend
  clears the claim, expired claim, several claims completed at once. Vitest: claimed and waiting states, masked hint,
  awaiting caption. Design deviations in `docs/design/README.md`.
- No new environment variables.

### Acceptance criteria (manual)
1. Invite an address with no account, open the link in a private window: circle and inviter are shown, the address only
   masked. Register → "Join" → "confirm your email". Open the confirmation email → you're a member, the owner gets
   "accepted" in Mailpit, the owner's circle detail shows the member.
2. Before confirming, open the same link logged in as someone else: it reads as already used.
3. The owner sees "awaiting account confirmation" next to the claimed invitation; resending it clears the claim.

### Risks / open questions
- A claim by an unconfirmed account holds the invitation until it expires. If it was the wrong person, the owner
  resends (new link, claim cleared) or revokes.

---

## Phase 5 — Sharing and giver views

**Goal:** owners share lists with circles. Givers see shared lists. Anyone with the link sees the public view. Owner/giver
separation becomes a hard rule here.

### Scope
- Backend: `ListShare` (wishlist_id, circle_id unique). Owner sets the set of circles per list. Access check:
  viewer is a member of ≥1 circle the list is shared with **and** not the owner.
- `sharing` module builds read models:
  - `OwnerListView` / `OwnerItemView` (in `sharing.web.owner` / `wishlist.web` packages): **no reservation types**.
  - `GiverListView` / `GiverItemView` (in `sharing.web.giver`): has `reservation` sub-object. Filled in Phase 6.
    For now it's always "available", but the DTO shape is final.
  - `PublicListView` / `PublicItemView`: has `reserved: boolean`, never names.
- `GET /api/public/lists/{token}`: **if the session user is the list owner → returns `OwnerListView` with
  `viewerIsOwner: true`** (a separate response type via a sealed interface + Jackson type info). The frontend renders the owner
  page with a hint "this is how your list looks… (no reservation info shown)".
- A giver who is also the owner of a *different* list sees normal giver views. Owner opening `/shared/lists/{ownId}` → 404.
- Frontend: "Share with circles" panel on the list. "Shared with me" view (lists grouped by owner), giver list view,
  public list view (no login required, language from browser, switcher). The public view is **read-only** (D-45): no
  reserve button for anonymous visitors, instead "Create an account to reserve" / "Log in", which return to the list
  (`returnPath` extended to `/l/<token>`).
- ArchUnit (enabled now): classes in `..web.owner..` and every controller mapped under `/api/me/**` must not depend on
  `reservation..` or any `*Giver*`/`*Public*` DTO.

### Flyway migrations
- `V10__p5_list_shares.sql` (V9 went to Phase 4b)

### API endpoints
- `PUT /api/me/wishlists/{id}/shares` `{circleIds[]}`, `GET /api/me/wishlists/{id}/shares`
- `GET /api/shared/lists`, `GET /api/shared/lists/{id}`
- `GET /api/public/lists/{token}`

### i18n keys
- `sharing.*`, `giver.*`, `public.*`, `errors.WISHLIST_NOT_FOUND` (from Phase 3; also used for "not shared with you", so nothing leaks).

### Tests
- Access matrix (owner / circle member / member of other circle / random user / anonymous) × (shared/unshared,
  token valid/revoked).
- Owner opening own token → owner DTO (assert JSON has no `reserved`, `reservation*` keys).
- Removing a circle share / removing a member revokes access immediately.
- Spoiler harness (see §Spoiler protection) gets wired here. It runs with the reservation table empty until Phase 6.

### Implementation notes (2026-12-21, accepted)
- Module `sharing` talks to the others only through new `api` types: `wishlist.api.Wishlists`, `item.api.GiftItems`
  (active items only, no private note), `circle.api.Circles`. The reverse need (the owner's list views say "shared with:
  Family") goes through `wishlist.api.WishlistAudience`, declared by `wishlist` and implemented by `sharing`: no cycle.
- `OwnerWishlistSummary` / `OwnerWishlistDetail` got `sharedWith: [{id, name}]`.
- `GET/PUT /api/me/wishlists/{id}/shares` returns every circle of the owner with a `shared` flag. PUT replaces the whole
  set. Sharing needs a confirmed email (D-6), taking shares away doesn't.
- Access is resolved on every request through `circle_members`, so removing a share, a member or a circle works at once.
  Deleting a list or a circle removes its shares (cascade).
- Public link: sealed `LinkView` = `OwnerLinkView {viewerIsOwner: true, list}` (built by the same code as
  `/api/me/wishlists/{id}`) or `PublicListView {viewerIsOwner: false, ...}`. The frontend sends the owner to
  `/lists/{id}?from=link`, the normal owner page with the hint.
- D-31 question ("Is this your list?"): no item is rendered until it is answered; Escape and the backdrop don't close it.
- `returnPath` accepts `/invite/<token>` and `/l/<token>`.
- Reservation states are in the DTOs and in the UI (`GiftCard`, `ReservationBadge`, "Available" filter), but everything
  is `AVAILABLE` until Phase 6. The filter shows up only when something is reserved.
- Spoiler protection wired: ArchUnit (owner controllers and, transitively, owner DTOs must not reach `reservation..`,
  `*Giver*` or `*Public*`), ESLint `app/owner-giver-separation`, and `SpoilerProtectionIT`. The latter reads the endpoint
  list from Spring and fails on an owner-readable GET that is neither checked nor excused. **Phase 6 fills in
  `everythingGiversCanDo`.**
- Fixed on the way: `@:app.name.` (followed by a full stop) rendered as "app.name."; such texts now use
  `@:{'app.name'}`. This also affected the early-access consent text.

### Acceptance criteria (manual)
1. Share a list with "Family". A family member sees it under "Shared with me". A non-member gets "not found".
2. Open the public link in a private window: items visible, language switchable, no login needed.
3. Open your own public link while logged in: you see your owner view with the hint, not the giver view.
4. Unshare → the member loses access on refresh.

### Risks / open questions
- D-7 resolved: no reserver identity in any giver/public view.
- The public page asks visitors to create an account to reserve, which works from Phase 6 on: release them together.

---

## Phase 6 — Reservations and conflicts

**Goal:** givers reserve items without the owner ever finding out. Only logged-in accounts with a confirmed email reserve
(D-45: no guest reservations). Conflicts reach only the reserver.

### Scope
**Backend (`reservation` module)**
- `Reservation` per CLAUDE.md + `fulfilled_at`, `cancelled_reason`. **Partial unique index**
  `ON reservations(item_id) WHERE status IN ('CONFIRMED', 'FULFILLED')`. That guarantees one active reservation per item
  across all lists (golden rule 3). Concurrency: the unique-violation → `RESERVATION_TAKEN`.
- **Reservations never write to the `items` row** (no `updated_at`/`version` bump). This is a spoiler requirement.
- Reserve: logged-in account with a **confirmed email** only (D-6, D-45), allowed only through a list the giver can see
  (circle or token). Owner can't reserve own item (the owner calling a giver endpoint on their own item is a 404, same
  as "not visible"). An anonymous link visitor gets the register/login call to action, never a reservation form.
- ~~Guest reserve~~ dropped by D-45 (2026-12-21): no guest endpoint, no `PENDING` state, no confirm/cancel tokens, no
  Turnstile on reservations. A per-user rate limit on reserve/cancel stays (D-10, per user id in the DB).
- **Due date (D-37):** every reservation has `due_at`. Chosen by the reserver. Otherwise the occasion date of the list
  it was reserved through (if set and in the future). Otherwise now + 7 days. The reserver can extend it to a specific date
  The reserver gets notified of the due date and reminded before it
  (`RESERVATION_DUE_SOON`). No action by `due_at` → reservation ends, the item is released, and the reserver gets
  `RESERVATION_EXPIRED`. Job `@Scheduled` every 5 min.
- Giver cancels own reservation. Giver marks it "Bought" → `FULFILLED` (no expiry, stays blocked). Owner marks item
  `RECEIVED_AS_GIFT` → a `CONFIRMED` reservation silently becomes `FULFILLED` (D-20).
- Giver/public views show only `available` / `reserved` / `reservedByYou`. **No reserver identity anywhere** (D-7).
- **Conflicts:**
  1. Giver ↔ reserver: `POST …/conflict-request` (optional message, length-limited) → `RESERVATION_CONFLICT_REQUEST`
     to the reserver (email now, in-app + push in Phase 7). Rate-limited per (requester, item).
  2. Owner changed the item: `reservation` listens to `ItemChanged / ItemStatusChanged / ItemDeleted` from `item`
     (published in the owner's transaction) and writes outbox events `RESERVED_ITEM_CHANGED / _BOUGHT / _DELETED`
     **to the reserver only**. Owner bought/deleted → reservation `CANCELLED` (reason). "Changed" fires only for
     name, URL, price or a substantial description change. Note/image/priority edits are silent (D-20).
  The conflict-request email shows the requester's display name + email (they consent by sending) with
  `Reply-To` = requester, so the reserver makes the first move (D-7).
- `My reservations` for givers: `GET /api/reservations` (items reserved by me, across owners).
- **Outbox recipient guard** (see Spoiler section): every reservation-category event is checked against the item owner
  before it's stored and again before delivery.

**Frontend**
- Giver list view: Reserve / Cancel / "Already reserved — ask the reserver" button (logged-in givers only, D-21), "reserved" / "reserved by you".
- Public list view: "Create an account to reserve" instead of a reserve button (D-45). Unconfirmed accounts see "confirm
  your email to reserve".
- "My reservations" view with item changes highlighted.

### Flyway migrations
- `V11__p6_reservations.sql` (reservations + partial unique index; V10 went to Phase 5). No rate-limit migration:
  `email_rate_limits` is reused with per-user keys.

### API endpoints
- `POST /api/shared/lists/{listId}/items/{itemId}/reservation` `{dueDate?}`
- `POST /api/shared/lists/{listId}/items/{itemId}/conflict-request`
- `POST /api/lists/{token}/items/{itemId}/reservation` (logged-in, confirmed account reserving through a public link; no
  anonymous endpoint, D-45)
- `POST /api/lists/{token}/items/{itemId}/conflict-request`
- `GET /api/reservations`, `POST /api/reservations/{id}/fulfilled`, `PATCH /api/reservations/{id}` `{dueDate}`,
  `DELETE /api/reservations/{id}` (the only way to cancel)

### i18n keys
- `reservations.*`, `conflicts.*`, `email.reservationConfirmed.*`,
  `email.reservationCancelled.*`, `email.reservationExpired.*`, `email.conflictRequest.*`, `email.reservedItemChanged.*`,
  `email.reservedItemBought.*`, `email.reservedItemDeleted.*`, `errors.RESERVATION_TAKEN`.

### Tests
- Race: 20 parallel reservations of the same item → exactly 1 succeeds. Same item via two lists → second fails.
- Anonymous and unconfirmed accounts can't reserve (401 / `EMAIL_NOT_VERIFIED`), via circle or link. Rate limit hit →
  429 with ProblemDetail.
- Identity test: no giver or public response ever contains a reserver's name/email (canary strings), D-7.
- Conflicts reach the reserver in their locale. **The owner gets nothing.**
- **Full spoiler regression suite across ALL item-returning endpoints and all notification channels** (see dedicated section).

### Implementation notes (2026-12-21, accepted 2026-12-22)
- Module directions: `sharing → reservation.api` (it owns the access check, so the reserve and ask endpoints live there)
  and `reservation → item/wishlist/user/notification .api`. Core modules never depend on `reservation` (ArchUnit).
- `FULFILLED` blocks the item too, so the partial unique index covers `CONFIRMED` and `FULFILLED`. The reserver can take
  "bought" back while the item is active.
- Owner marks "received" → `CONFIRMED` silently becomes `FULFILLED`; restoring the item reopens it. Owner bought/deleted
  → `CANCELLED` and an email; restoring the item doesn't bring the reservation back. If the reserver had already marked it
  bought, it stays `FULFILLED`, but they still get the email. Edits are reported only while `CONFIRMED`.
- "Substantial" description change = the words differ; case, punctuation and whitespace don't count.
- A due date is a calendar day in Europe/Warsaw and lasts until its end. The latest allowed is a year ahead, or the
  occasion if that is later. The reminder goes out at 9:00 the day before.
- Reserving locks the item row for share and the owner's changes are flushed before their events, so an edit can't slip
  past a simultaneous reservation.
- Limits: reserve/cancel 60 per hour per user; ask the reserver 3 per day per item and 20 per day per user.
- Asking also works through a public link (confirmed account).
- Recipient guard: a reservation event addressed to the item's owner is never stored or delivered. It throws in tests
  (`fail-on-spoiler`) and is dropped with an error log elsewhere.
- Frontend: `components/reservations/*` holds the dialogs shared by the circle list, item and public pages. All texts
  are under `reservations.*` (no separate `conflicts.*`). ESLint keeps them out of owner screens.
- Privacy policy: new section on circles, sharing and reservations, plus retention of unaccepted invitations. **The author
  should read it before release.**
- For Phase 8: once a reserver's account is deleted (`user_id` null), asking returns `ITEM_NOT_RESERVED` and nobody is
  notified.
- No new environment variables.

### Acceptance criteria (manual)
1. As family member B, reserve an item on A's shared list → B sees "reserved by you". C (same circle) sees only "reserved", no name.
2. As A (owner), open the list, the item, the pool, the archive and your own public link: **no hint anywhere**. In Mailpit
   there's nothing addressed to A.
3. In a private window via the link: the list is visible, but reserving asks to create an account. Register, confirm the
   email, come back to the list and reserve: the item shows "reserved by you", A still sees nothing.
4. An unconfirmed account can't reserve ("confirm your email").
5. C clicks "ask the reserver" → B gets an email. A gets nothing.
6. A edits the price of the reserved item → B gets "item changed". A marks it bought → B gets "owner bought it".

### Risks / open questions
- None open (Turnstile no longer needed here, D-45).

---

## Phase 7 — In-app notifications, Web Push and PWA

**Goal:** all MVP events reach people through all three channels with per-type preferences, and the app installs as a PWA.

### Scope
**Backend**
- `Notification` (recipient, type, payload: i18n key + params jsonb, read_at). `InAppChannel` writes them.
- `PushSubscription` (user, endpoint unique, p256dh, auth, user_agent, created_at, last_success_at). `WebPushChannel`
  with VAPID, payload text resolved in the recipient's locale, deletes subscription on 404/410.
- `NotificationPreference` (user, event_type, channel, enabled). Defaults: all on. Account emails are mandatory.
- All MVP event types wired to all 3 channels (`CIRCLE_INVITATION_RECEIVED/ACCEPTED`,
  `RESERVATION_CONFIRMED/CANCELLED/
  EXPIRED`, `RESERVATION_CONFLICT_REQUEST`, `RESERVED_ITEM_CHANGED/BOUGHT/DELETED`, `SHARED_LIST_ITEM_ADDED` (to circle
  members of lists the item was added to. One notification per list, sent ~15 min after the last addition, D-22).
**Frontend**
- Notification center (bell with unread count, list, mark read / all read, deep links).
- Preferences matrix (event type × channel).
- `vite-plugin-pwa` (`injectManifest` strategy: custom SW for `push` + `notificationclick`), manifest PL/EN
  (single manifest, name "Wishka", Polish description, D-23), icons, offline app-shell. **API responses are never cached by the SW**.
- Push opt-in UX: on iOS Safari not installed → install instructions (Share → Add to Home Screen), ask only when
  standalone. Permission is requested only after a user gesture.
- Clipboard paste button ("Paste link") on mobile home. Android **Web Share Target** (`share_target` in manifest →
  `/items/new?url=…`).
- Responsive polish: desktop sidebar + card grid, mobile bottom nav + large touch targets, a11y pass (labels, focus,
  contrast, axe check in Playwright).

### Flyway migrations
- `V12__p7_notifications.sql` (notifications, push_subscriptions, notification_preferences, shared_list_additions)

### API endpoints
- `GET /api/notifications?before=<id>`, `GET /api/notifications/unread-count`, `POST /api/notifications/{id}/read`,
  `POST /api/notifications/read-all`
- `GET /api/me/notification-preferences`, `PUT /api/me/notification-preferences`
- `GET /api/push/vapid-public-key`, `POST /api/push/subscriptions`, `DELETE /api/push/subscriptions`
- `GET /api/invitations/mine/{id}`, `POST /api/invitations/mine/{id}/accept|decline`

### i18n keys
- `notifications.*` (one title/body pair per event type), `preferences.*`, `pwa.*` (install guidance iOS/Android),
  `push.*` (backend payload texts).

### Tests
- Preference matrix honoured per channel. Mandatory emails ignore preferences.
- Push: mocked push service (WireMock) receives an encrypted payload. 410 → subscription removed.
- In-app notifications are only visible to their recipient.
- Spoiler suite extended: owner's notification center, push mock and inbox stay empty for every reservation/conflict
  scenario.
- Playwright: install banner logic (mocked `display-mode`), share target route.

### Implementation notes (2026-12-22, accepted 2026-12-27)
- **Dispatcher:** channels are independent (one failing doesn't hold back the others), each runs in a savepoint, and
  preferences are checked per channel. No row in `notification_preferences` = on.
- **In-app** stores only the listed parameters and a path, never links or tokens. An invitation therefore opens as
  `/invitations/{id}`, which works only for the account whose confirmed email was invited; unconfirmed accounts get
  the email only. `CIRCLE_INVITATION_RECEIVED` is no longer mandatory (the design has a switch for it).
- **Push** uses `web-push` for encryption and VAPID only. Requests go through `SafeHttpClient.post`, because the browser
  names the endpoint (golden rule 6). Its old crypto dependencies are replaced (`bcprov-jdk18on`, newer `jose4j`), its
  HTTP clients excluded. 404/410 removes the subscription; temporary errors are retried only if no browser got it.
  At most 10 browsers per user.
- **Shared devices (golden rule 1):** logout removes the push subscription, an endpoint belongs to whoever used it last,
  and a password change or reset stops push on every device (each registers again when the app opens).
- **New items on a shared list (D-22):** `wishlist` publishes `WishlistItemsAdded`; a job in `sharing` runs every minute
  and tells the members 15 minutes after the last addition. Who sees the list and what is on it is decided then. A list
  filled first and shared within those 15 minutes is announced too; sharing an older list isn't.
- **Service worker:** caches build files only. Pages come from the network first, so a deploy is seen at once; it doesn't
  replace a running version, so open tabs keep their files. Opened offline, the app shows "Jesteś offline".
- **Share target** goes to `/share`, which finds the link in `url`, `text` or `title` and opens `/items/new`.
- The bell refreshes every minute while the tab is visible, on return to the tab, and when a push arrives.
- axe runs on five pages in Playwright. One finding is excused: the avatar's initials in the account button.
- New variables: `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` (empty = no push).
- Moved to the Phase 8 scope: notification retention (D-46), other people's notifications that mention a deleted user
  (D-47), push services and stored notifications in the privacy policy.

### Acceptance criteria (manual)
1. Desktop Chrome: allow push → any event addressed to you (e.g. a conflict request) shows a system notification. Clicking opens the right page.
2. Android Chrome: install the app, share a link from a shop app → the add-item form opens pre-filled.
3. iPhone: Safari shows install guidance. After adding to home screen, push can be enabled and arrives.
4. Turn off "conflict request" push in preferences → only email + in-app arrive.
5. Resize the browser: sidebar ↔ bottom nav switch. Keyboard navigation works with visible focus.

### Risks / open questions
- iOS push needs HTTPS: tested through a Cloudflare Tunnel to the dev machine (D-24).
- None open.

---

## Phase 8 — Privacy and production

**Goal:** GDPR minimum and a reproducible production deployment on the VPS.

### Scope
- **Account deletion** (`DELETE /api/me`, re-auth with password or recent login): hard delete of personal data, the
  user's items/lists/circles/memberships/invitations/push subscriptions/notifications/sessions. Reservations they
  made: anonymised (`user_id` null) and **kept active** (D-25). If the deleted user owned items with active
  reservations, those reservers get a "list no longer exists" notification (D-25).
- **Every mention of the deleted user goes too (D-47)**, also from what other people have: their notifications naming
  the user (conflict request with name, email and message; circle invitation; accepted invitation; new items on a
  list), invitations sent to the user's address, an early-access sign-up, and outbox rows that name the user or are
  addressed to them, without waiting for the 30-day purge.
  - Notifications and outbox rows hold the name only as text, and two people can share a name. Each needs the id of the
    user it is about, written on publish. Existing rows are matched by email where they have one; those with only a name
    can't be matched safely, so the migration has to deal with them (e.g. delete them).
  - The "list no longer exists" notification (D-25) must not name the deleted owner.
  - The deletion confirmation email contains the address: its outbox row is removed as soon as it is sent.
  - Out of the app's reach: emails already delivered and push notifications already shown. Backups lose the data within
    30 days (D-27). The privacy policy says so.
- **Notification retention (D-46):** a daily job deletes notifications 14 days after they were read (`read_at`) and
  unread ones 90 days after they were created.
- **List shared with a circle (D-48):** its members get a notification (email, in-app, push, with a preference).
- Old outbox rows/deliveries purged (they contain emails) after 30 days. (No guest reservation data to clean up, D-45.)
- Privacy policy page (PL/EN, static Vue route, text supplied/approved by you). If Phase 3b goes public first (D-41),
  the text must exist then, because the early-access consent links to it. To add: push services (Google, Mozilla,
  Apple), stored notifications and their retention, account deletion in the app instead of by email.
- `deploy/docker-compose.prod.yml`: `nginx` (frontend static + `/api` proxy + `/api/images`), `backend`, `postgres:17`,
  `certbot` (Let's Encrypt, webroot renewal), `backup` (daily `pg_dump -Fc`, 7 daily / 4 weekly retention (max. 30 days),
  plus image volume tar) kept on the VPS only (no offsite copy in MVP, D-27).
- nginx: HTTP→HTTPS, HSTS, CSP (Turnstile + self), `Permissions-Policy`, gzip/brotli, SPA fallback, `client_max_body_size`.
- Backend prod hardening: `Secure` cookies, forwarded headers, actuator only `health` on internal port, structured
  JSON logs, no stack traces in ProblemDetail.
- `docs/deployment.md` runbook: VPS prerequisites, DNS, first deploy, `docker login ghcr.io` with a read-only
  (`read:packages`) token and `docker compose pull` of `ghcr.io/madmatts/wishka-*:${APP_VERSION}` (D-28), GHCR retention
  (keep the last N versions), env setup, cert issuance, restore-from-backup drill, upgrade procedure.
- `docs/email-domain-checklist.md`: provider choice (D-29), SPF, DKIM, DMARC (`p=none` → `quarantine`), return-path,
  testing with mail-tester.

### Flyway migrations
- `V14__p8_deleted_accounts.sql` (ids of accounts deleted in the last 35 days, to delete them again after a restore)
- `V13__p8_privacy.sql` (cascade/anonymisation helpers, the user a notification/outbox row is about, indexes for cleanup jobs)

### API endpoints
- `POST /api/me/reauthenticate` (password; a Google login counts too), valid for 10 minutes in this session
- `DELETE /api/me` (no data export in MVP, D-30); 403 `REAUTHENTICATION_REQUIRED` without the above

### i18n keys
- `privacy.*`, `account.delete.*`, `email.accountDeleted.*`.

### Tests
- Deletion removes all PII (query each table, JSON columns included, for the user's email/name afterwards). Reservations
  anonymised per D-25. Another user with the same display name keeps their notifications.
- Retention: read 14 days ago or unread for 90 days → deleted, newer ones stay.
- Cleanup job respects the grace period. Restore drill documented and executed once against a scratch DB.

### Implementation notes (2026-12-27, accepted 2026-12-27)
- `AccountDeleting` is published in the deleting transaction; each module removes what foreign keys don't: others'
  notifications and outbox rows (`mentions`, or the address), invitations, sign-ups, photos, email counters.
- Publishing a notification that names someone without `mentioning(id)` fails, so a new type can't forget it.
- `V13` deletes old in-app notifications and processed outbox rows that hold only a person's name: they can't be matched.
- A reserver gets one `RESERVED_LIST_GONE` per item, without the owner's or the list's name.
- `LIST_SHARED` goes only to members who couldn't see the list before.
- Deleted accounts that a restored backup brings back are deleted again on start (`docs/backup-runbook.md` §6). The
  database steps were rehearsed in a throwaway PostgreSQL on 2026-12-27.
- Already there from the slim deploy (D-41): compose, nginx with CSP/HSTS, certbot, backups, `Secure` cookies, JSON logs.
  Added: prod exposes only the `health` actuator endpoint; `VAPID_*` in `deploy/.env.example`.
- Fixed on the way: with a linked Google account the profile was wider than a phone screen; logging out could hang when
  the service worker could not be installed.
- Acceptance criteria 2 to 4 need the server: to be checked after deploying `0.10.0`.

### Acceptance criteria (manual)
1. Delete a test account → login fails, Mailpit gets a confirmation, DB has no rows with that email or name. Someone who
   had notifications from that person no longer sees them.
2. `docker compose -f deploy/docker-compose.prod.yml up -d` on the VPS serves HTTPS with a valid cert, `/api` works.
3. A backup file appears daily. Following the runbook restore works.
4. mail-tester.com score ≥ 9/10 for a verification email from the prod domain.

### Risks / open questions
- No offsite backup (D-27, accepted). Email provider: OVH mail (D-29).

---

## Spoiler protection test strategy

Golden rule 1 is enforced by **four independent layers**. A spoiler leak would have to get past all four.

### Layer 1 — Structure (compile time / ArchUnit)
- Owner DTOs live in `..web.owner..` packages and controllers under `/api/me/**`. ArchUnit rules:
  - classes in `..web.owner..` and any `@RestController` whose `@RequestMapping` starts with `/api/me` must not
    depend on `..reservation..` or on any `*Giver*` / `*Public*` DTO;
  - `item`, `wishlist`, `circle`, `user` modules must not depend on `reservation` (reservation depends on them, never
    the reverse);
  - no DTO class may have a field typed with a reservation type unless it lives in `..web.giver..` / `..web.publicview..`
    / `reservation.web..`.
- Owner and giver views are **separate record types**, never one record with nullable fields (CLAUDE.md rule).
- The public endpoint returns a sealed `PublicListResponse permits OwnerListView, PublicListView`. The owner branch is
  built by the same assembler as `/api/me/wishlists/{id}`.
- Frontend: separate TS types (`OwnerItem` vs `GiverItem`) and separate components. Owner components can't import giver types
  (ESLint `no-restricted-imports` by folder).

### Layer 2 — Reservation-invariance tests (API level, the main safety net)
`SpoilerProtectionIT` (Testcontainers):
1. Build a fixture: owner O with items on several lists, shared with circles and with a link. Use a deterministic clock.
2. **Snapshot** every owner-facing response (headers minus `Date`/`Set-Cookie`, plus body).
3. Apply every reservation-side mutation: user reservation (via circle and via link), cancel, expiry, fulfilled,
   conflict request type 1, and owner edits that trigger type 2. Reserver names/emails are **canary strings**
   (`ZZ_CANARY_RESERVER`, `canary-reserver@example.test`).
4. Re-run all owner requests. Assert:
   - **byte-identical bodies and same status codes** to the snapshot (catches flags, counts, ordering, `updatedAt`, ETags);
   - no canary string and no forbidden JSON key (`reserv*`, `reserved`, `conflict*`, `giver*`) anywhere in the body.
5. Owner **write** actions on reserved vs unreserved items (edit, status change, delete, remove from list, unshare,
   revoke link) must return identical status/body shapes, so no "this item is reserved" errors.

**Coverage enforcement:** the endpoint list isn't hand-maintained. The test reads
`RequestMappingHandlerMapping` and requires every GET under `/api/me/**`, `/api/public/**` (as owner), `/api/notifications/**`
to be either exercised by the suite or explicitly listed in an allowlist with a justification. A new endpoint without a spoiler
test **fails the build**. That covers the CLAUDE.md requirement "every endpoint returning items has a test".

### Layer 3 — Notification guard
- `OutboxRecipientGuard`: every event of category `RESERVATION` / `CONFLICT` carries `itemId`. On publish **and**
  again on dispatch, if the resolved recipient is the item owner (by user id), the event is dropped and logged as a security warning. The test suite configures the guard to throw.
- Tests for each event type × each channel: owner's GreenMail inbox empty, `notifications` table empty for owner,
  WireMock push endpoint received nothing for owner's subscriptions.
- `SHARED_LIST_ITEM_ADDED` never goes to the owner (they aren't a member of their own circle, and this gets asserted anyway).

### Layer 4 — E2E and transport
- Playwright scenario: B reserves, C sends a conflict request, A edits/buys. Then A's UI (pool, list, archive, own
  public link, notification center) is checked for canary text, and Mailpit API is queried for mail to A.
- HTTP: `Cache-Control: no-store` on all `/api/**`, `Vary: Cookie`. The service worker doesn't cache `/api/**` (a family
  sharing one tablet must not see a cached giver view after switching accounts). Logout clears Pinia stores.
- Residual risk: an owner who opens their own public link **logged out** (or from another account) could see
  "reserved". Mitigated by the public-link interstitial (D-31).

---

## Decisions (resolved 2026-11-26)

All decisions below are resolved unless marked ⏸ (postponed).

**Environment** (resolved 2026-11-26)
- **D-1 PostgreSQL** ✅ Use `dev-postgres` (`postgres:17-alpine`, `127.0.0.1:5432`, `dev_network`) from `~/Dev/dev-infra`.
- **D-2 Mailpit** ✅ Use `dev-mailpit` (SMTP `127.0.0.1:1025`, UI `http://127.0.0.1:8025`, `dev_network`).
- **D-14 Nexus** ✅ (taken from `~/Dev/team-city`) Maven through `maven-public`, credentials from the TeamCity-uploaded
  `settings.xml` (`nexus-releases` id). Backend JARs aren't deployed, only Docker images. **To create in Nexus before the
  Phase 0 CI step:** `docker-private` (docker hosted, HTTP 8082) and `npm-proxy` (npm proxy → registry.npmjs.org) +
  `npm-group`. Until `npm-proxy` exists, npm uses the public registry.
- **D-15 Node** ✅ Node 26 LTS everywhere. Agent: change `setup_22.x` → `setup_26.x` in `~/Dev/team-city/Dockerfile.agent`
  and rebuild. Local: upgrade from 20.20.2 (e.g. `nvm install 26`).
- **D-16 TypeScript** ✅ Pin TypeScript `~6.0` (6.0.3). No TS 7.
- **D-28 Getting images to the VPS** ✅ GHCR (private). TeamCity pushes from `main` with a `write:packages` token
  (created). The VPS pulls with a separate `read:packages` token. MinIO rejected (Community Edition archived Feb 2026,
  and it isn't a registry). Owner: `madmatts` → `ghcr.io/madmatts/wishka-*`.
- **D-36 TeamCity configuration source** ✅ TeamCity UI. Claude writes the step-by-step configuration (steps, parameters,
  triggers, Docker/GHCR login) into `docs/ci.md`, and you apply it in the UI. No Kotlin DSL in the repo.

**Code conventions**
- **D-32 Lombok** ✅ No Lombok. Modern Java instead: records for DTOs/events/value objects, explicit constructors
  for injection, hand-written accessors on JPA entities (no generated `equals`/`hashCode` on entities).
- **D-33 Project naming** ✅ Resolved in CLAUDE.md: brand **Wishka**, domain `wishka.pl`, `groupId`/base package
  `pl.wishka`, artifacts and images `wishka-backend` / `wishka-frontend`, DB `wishka`. Brand and domain come only from
  `APP_NAME` / `APP_BASE_URL` (i18n strings use a `{appName}` parameter). Sender from `MAIL_FROM` (address still to be
  supplied, needed by Phase 8; dev uses `no-reply@wishka.pl` towards Mailpit). No reason found to change the defaults.
- **D-34 Module boundaries** ✅ ArchUnit rules + custom outbox (as CLAUDE.md). Packages stay Modulith-compatible
  (one top-level package per feature, a public `api` subpackage, everything else internal), so Spring Modulith
  verification can be adopted later with a small change.

**Business rules**
- **D-3 Invitation acceptance** ✅ We invite a *person*, not an address. Anyone holding the (single-use, 7-day) link
  can accept with whatever account they use. The owner sees "invited `x`, joined as `y`" and gets the "accepted"
  notification. The owner can't accept an invitation to their own circle.
- **D-4 Invitations & membership** ✅ (1) Invitations expire after 7 days, and the owner can resend. (2) The owner can
  remove members (silently). (3) Members can leave. (4) Deleting a circle removes its list shares. Existing
  reservations stay, but every reservation gets a hard due date, see **D-37**.
- **D-5 Google linking** ✅ Auto-link when the Google-verified email matches. Afterwards Google alone is enough to log in
  (password optional, see D-38).
- **D-6 Unverified accounts** ✅ Can log in and create up to **5 items** and lists. Can't share, invite or reserve until
  the email is verified.
- **D-7 Reserver identity** ✅ Never shown to other givers or link visitors (only "reserved" / "reserved by you"). Contact
  goes through "Ask the reserver": Wishka emails the reserver (with the requester's name + email and Reply-To), and the
  reserver's email is exposed only if they reply. CLAUDE.md visibility rules updated accordingly.
- **D-8 Archived / deleted items** ✅ Givers and link visitors see only `ACTIVE` items. A reserver of a hidden item sees it
  in "My reservations" with the reason. The owner's archive includes `DELETED` items with Restore.
- **D-9 Image access** ✅ Served by unguessable random UUID name without auth (`Cache-Control: immutable`).
- **D-10 Rate limiting** ✅ Per-IP limits in memory (Bucket4j, reset on restart). Per-email limits counted in the DB.
- **D-11 Blocked shops** ✅ Shops the spike shows as blocked are **manual entry only** in MVP (link + manual name/price/photo).
  A headless browser or the Allegro API is reconsidered after MVP, and only with an ADR.
- **D-12 Share token storage** ✅ Share tokens stored as-is (re-copyable). All one-time tokens (verify, reset, invite,
  reservation confirm/cancel/manage) stored hashed.
- **D-13 Occasion** ✅ Enum (`BIRTHDAY, NAME_DAY, CHRISTMAS, WEDDING, BABY, OTHER`) + optional free-text label.
- **D-37 Reservation due date** ✅ Reserver sets it. Otherwise the list's occasion date (if set). Otherwise 7 days. The reserver is
  notified and reminded, and can extend to a chosen date. No action by the due date → reservation cancelled/released and
  the reserver is notified. Never visible to the owner.
- **D-38 Password after Google linking** ✅ The password keeps working alongside Google (no lock-in if Google access is lost).
  The profile allows setting or removing a password, but the last login method can't be removed.
- **D-20 Reservation end states** ✅ Reserver "Bought" → `FULFILLED`. Owner bought/deleted → `CANCELLED` + reserver notified.
  Owner "received as gift" → `CONFIRMED` silently becomes `FULFILLED`. "Item changed" only for name/URL/price/substantial
  description edits.
- **D-21 Guest conflict requests** ✅ Not in MVP. Only logged-in givers can "Ask the reserver". (Moot since D-45.)
- **D-22 New-item notifications** ✅ Bundled: one per list, ~15 min after the last addition.
- **D-23 PWA manifest** ✅ Single manifest: name/short_name "Wishka", Polish description. Per-locale manifests maybe later.
- **D-24 iPhone push testing** ✅ Cloudflare Tunnel to the dev machine during Phase 7.
- **D-25 Account deletion** ✅ (a) Reservations made by a deleted user stay active, anonymised. (b) When an owner deletes
  their account, holders of active reservations on their items are notified that the list no longer exists.
- **D-26 Guest data retention** ~~Guest name/email deleted 30 days after the reservation ends.~~ Superseded by D-45 (no guests).
- **D-27 Offsite backups** ✅ None in MVP: daily `pg_dump` + image archive stay on the VPS only. Accepted risk: losing the VPS
  loses the backups. Revisit before public launch.
  Retention (2026-12-09): 7 daily + 4 weekly, nothing older than 30 days (monthly tier dropped), so deleted personal
  data leaves the backups within 30 days; the privacy policy states it.
- **D-29 Transactional email provider** ✅ (2026-12-09, replaces EmailLabs chosen 2026-12-06) **OVH mail** (the
  domain's existing Zimbra on OVH) for app mail from `no-reply@wishka.pl`, sent over SMTP with its own account (not the
  `pomoc@wishka.pl` mailbox's credentials). OVH DKIM enabled for `wishka.pl`, OVH SPF. Enough at family scale; the
  per-account hourly sending limit caps `EARLY_ACCESS_INVITE_RATE`. Moving to a dedicated provider (e.g. EmailLabs)
  later changes only `.env` + DNS. The app only needs SMTP host/port/credentials + `MAIL_FROM` in `.env`. Other slim-deploy choices: runbook §2.1.
- **D-30 Data export** ✅ Postponed to the GDPR iteration before public launch.
- **D-31 Owner opening own link logged out** ✅ Public links show an interstitial "If this is your list, log in so you
  don't spoil the surprise" (Log in / Continue), remembered per device after dismissal.
- **D-35 Owner reserving via link** ✅ (Now: the owner's own account gets a 404 on a giver endpoint, D-45.) Blocked with the generic "item not available" error. No email is sent to the owner.

**Early access (Phase 3b)** (resolved 2026-12-05; D-41 details open in the runbook)
- **D-39 Early access vs. the app** ✅ (2026-12-05) Config flag `EARLY_ACCESS_ENABLED`. While it is on, logged-out
  visitors to `/` see the early-access page. Login, registration and share links keep working (the family uses
  Wishka already), but the page doesn't link to registration. No invitation codes or closed registration in MVP.
- **D-40 Sending the launch invitations** ✅ (2026-12-05) No admin UI: a one-off backend command queues the invitations
  through the outbox, throttled, guarded by the launch date, with a dry run. Step-by-step procedure in
  `docs/early-access-runbook.md` § Launch day.
- **D-41 Going public before Phase 8** ✅ approach / ❓ details (2026-12-05) "Slim deploy" ahead of Phase 8 (prod
  compose, TLS, backup, email provider, Turnstile, privacy policy). Instructions and the decisions still open
  (VPS, DNS, email provider = D-29, privacy policy content, contact mailbox, image tags) in
  `docs/early-access-runbook.md` § Going public. The rest of Phase 8 stays where it is.
- **D-42 Retention** ✅ (2026-12-05) Unconfirmed addresses are deleted when the 48 h confirm link expires. Confirmed
  addresses are kept until the end of the configured launch date (`EARLY_ACCESS_LAUNCH_DATE`, `Europe/Warsaw`), then
  deleted by a daily job. Uninvited confirmed addresses are not deleted until the invitation run (daily `WARN`).
  Unsubscribe = immediate hard delete.
- **D-43 Launch date** ✅ (2026-12-11) Public opening on **Tuesday 2026-12-15** (moved on 2026-12-11 from Friday 2026-12-11). The
  "przed świętami" copy stays. Until then: deploy as much as possible and collect early-access sign-ups (Phase 3b
  first, before Phase 3). From 2026-12-15 the features open to users.
- **D-44 Early-access account flag** ✅ (2026-12-05) `users.early_access = true` for every account created before the
  end of `EARLY_ACCESS_LAUNCH_DATE` (family accounts included), whatever the sign-up list says. Kept for future
  perks (e.g. an "early access" badge, not in MVP).

- **D-45 Account required** ✅ (2026-12-21) Wishka's social features need an account with a confirmed email. Registering
  and confirming the email is what makes someone a **full circle member** who can reserve and react. (1) No guest
  reservations: link visitors see the list read-only and are asked to create an account to reserve. (2) An unconfirmed
  account that accepts an invitation claims it; membership starts automatically once the email is confirmed (Phase 4b).
  (3) The invitation page shows people without a session only the circle, the inviter and a masked address.

- **D-46 Notification retention** ✅ (2026-12-27) A read notification is kept for 2 weeks after reading, an unread one
  for 90 days after it was created. Then they are deleted.
- **D-47 Deleted account leaves no mentions** ✅ (2026-12-27) Deleting an account removes every mention of the person,
  including other people's notifications with their name or email. Reservations stay anonymised (D-25).
- **D-48 Shared list notification** ✅ (2026-12-27) Sharing a list with a circle notifies the circle's members.
- **D-49 Family test on the existing mikr.us server** (2026-12-30) 1 vCPU / 2 GB, n8n stopped, reached through a
  Cloudflare Tunnel because mikr.us offers no own IPv4 (ADR 0002). Before a public launch: a VPS with its own IPv4.

**Plan structure**
- **D-19 UI from Claude Design** ✅ You provide designs per phase, made in Claude Design (light theme only in MVP).
  Hand-off format in `docs/design/README.md`. Prompts for the designer are in
  `docs/design/designer-prompts.md` (shared brief + Packages 1–8). The app shell and design tokens come with Package 1
  (Phase 1). Phase order unchanged.
  Deliberate differences from the canvas are listed in `docs/design/README.md` (§ Deviations from the canvas).
- **D-17 Web Push library** ✅ `nl.martijndwars:web-push` (you've used it successfully before).
- **D-18 Ports for scraping** ✅ Only 80/443. Other ports are rejected as `URL_NOT_ALLOWED`.
