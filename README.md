# Wishka

Wishlists for family and friends: collect things you'd like, group them into lists, share them with your circles or a
link, and let others reserve gifts **without the recipient finding out**. Production: <https://wishka.pl>.

- Business rules and working agreements: [`.claude/CLAUDE.md`](.claude/CLAUDE.md)
- Phased plan and decisions: [`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md)
- Production: [`docs/deployment.md`](docs/deployment.md) · Backups: [`docs/backup-runbook.md`](docs/backup-runbook.md) · Email domain: [`docs/email-domain-checklist.md`](docs/email-domain-checklist.md)
- CI (TeamCity) setup: [`docs/ci.md`](docs/ci.md) · Design hand-off: [`docs/design/README.md`](docs/design/README.md)

## Repository

```
backend/    Spring Boot 4.2, Java 25, Maven (package pl.wishka)
frontend/   Vue 3.5 + TypeScript + Vite 8 + Tailwind 4 PWA
deploy/     production compose, nginx, backups (Phase 8)
docs/       plan, ADRs, design hand-off, CI
```

## Prerequisites

- JDK 25, Node.js 26 (`nvm use` reads `frontend/.nvmrc`), Docker (for Testcontainers).
- The existing dev containers: `dev-postgres` (PostgreSQL 17, database/user `wishka`) and `dev-mailpit`
  (SMTP `127.0.0.1:1025`, UI <http://127.0.0.1:8025>). This repo does not start its own copies.

## Run locally

```bash
cp .env.example .env.dev          # then set DB_PASSWORD etc. (.env.dev is git-ignored)

# Backend on :8080 (profile "dev" reads ../.env.dev; Flyway migrates the wishka database on start)
cd backend && ./mvnw spring-boot:run

# Frontend on :5173 (proxies /api to :8080)
cd frontend && npm install && npm run dev
```

Check: <http://localhost:5173> opens the Wishka login page. `curl -H 'Accept-Language: en'
localhost:8080/api/public/ping` answers in English.

### Accounts and email (Phase 1)

- Register at <http://localhost:5173/register>. The verification email lands in **Mailpit** (<http://127.0.0.1:8025>),
  in the language you used. Password-reset emails go there too.
- **Google login** is optional: set `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` in `.env.dev` (OAuth client of type
  "Web application", redirect URI `http://localhost:5173/login/oauth2/code/google`). Without them the button is
  hidden.
- Sessions are HttpOnly cookies (`WISHKA_SESSION`, Spring Session JDBC); the SPA echoes the `XSRF-TOKEN` cookie in
  `X-XSRF-TOKEN` on every state-changing request.

### Items (Phase 2)

- <http://localhost:5173/items>: paste a product link (desktop field, or "Wklej link ze schowka" on mobile). The
  backend reads the shop page, copies the photo to `IMAGE_STORAGE_PATH` (default `backend/data/images`, as JPEG) and
  pre-fills the form. Shops that block automated reading (Allegro, sometimes Media Expert and Komputronik) end on the
  same form with the link kept. Details: [`docs/scraper-report.md`](docs/scraper-report.md).
- Re-run the scraping spike against real shops: `cd backend && ./mvnw test -Dtest=ScrapingSpike
  -Dtest.excludedGroups=none` (never part of a normal build).

### Notifications, push and the installed app (Phase 7)

- Push needs a VAPID key pair in `.env.dev`: `npx web-push generate-vapid-keys`, then `VAPID_PUBLIC_KEY`,
  `VAPID_PRIVATE_KEY` and `VAPID_SUBJECT` (see `.env.example`). Without it everything else works.
- The service worker exists only in the production build: `cd frontend && npm run build && npm run preview`, then
  <http://localhost:4173> (proxies `/api` like the dev server). `npm run dev` has no push, install or offline mode.
- On a phone, HTTPS is required. With the preview running, start `cloudflared tunnel --url http://localhost:4173`
  and open the address it prints. The tunnel is public while it runs.
- App icons are drawn from the logo by `node scripts/make-icons.mjs` (in `frontend/`).

No local database at hand? `TestWishkaApplication` (backend test sources) starts the backend against a throwaway
Testcontainers PostgreSQL.

## Tests and checks

| Where | Command | What |
|---|---|---|
| backend | `./mvnw test` | unit tests, i18n key parity, ArchUnit module rules |
| backend | `./mvnw verify` | + integration tests (`*IT`, PostgreSQL 17 via Testcontainers, GreenMail SMTP on port 3025) + Spotless check |
| backend | `./mvnw spotless:apply` | format Java code (palantir-java-format) |
| frontend | `npm run lint` | oxlint + ESLint, incl. "no raw text" and "missing i18n key" rules |
| frontend | `npm run type-check` | vue-tsc |
| frontend | `npm run test:unit` | Vitest (incl. PL/EN parity, backend error codes translated) |
| frontend | `npm run test:e2e` | Playwright (first run: `npx playwright install chromium`). Service worker tests run only against the build: `npm run build && CI=1 npm run test:e2e` |
| frontend | `npm run build` | type-check + production build |

## i18n rule of thumb

Every user-facing text is a key in **both** `pl` and `en` (backend `i18n/messages_*.properties`, frontend
`src/locales/*.json`) in the same commit. The brand name is never written into translations: backend texts use
`{appName}`, frontend texts use `@:app.name`. The build fails otherwise.
