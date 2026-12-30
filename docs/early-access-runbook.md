# Early access runbook (Phase 3b)

Operating procedure for the pre-launch early-access page: going public (D-41), launch day (D-40) and cleanup (D-42).
Decisions: `docs/IMPLEMENTATION_PLAN.md` § Decisions, D-39 … D-43.

> **Status:** implemented in Phase 3b: application settings, invitation command, jobs, and the deployment files in
> `deploy/` (compose, nginx, backup).

Key dates (D-43): public opening **Tuesday 2026-12-15**, `Europe/Warsaw` (moved from 2026-12-11 on 2026-12-11).

---

## 1. Configuration

| Variable | Prod value | Meaning |
|---|---|---|
| `EARLY_ACCESS_ENABLED` | `true` until launch day | Logged-out visitors to `/` see the early-access page; sign-ups accepted (D-39) |
| `EARLY_ACCESS_LAUNCH_DATE` | `2026-12-15` | Opening day. Confirmed addresses are deleted after it (D-42). Accounts created until its end get `early_access = true` (D-44). The invitation command refuses to run before it (D-40) |
| `EARLY_ACCESS_INVITE_RATE` | `60` | Invitations delivered per minute (keep below the email provider's limit) |
| `CONTACT_EMAIL` | `pomoc@wishka.pl` (E) | Footer address |
| `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET_KEY` | Cloudflare prod widget | Bot protection on the sign-up form |
| `APP_BASE_URL` | `https://wishka.pl` | Every link in the emails |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | from OVH (C), `no-reply@` account | Real delivery (D-29) |

Changing a variable: edit `.env` on the VPS, then `docker compose -f deploy/docker-compose.prod.yml up -d backend`.

---

## 2. Going public before Phase 8 (D-41: slim deploy)

> **Superseded (2026-12-28):** deploy with [`deployment.md`](deployment.md). This section stays for its
> decisions (§2.1) and history; its steps assume the early-access page is on.

Goal: `https://wishka.pl` serves the current app with the early-access page on, sends real email, and is backed up.
Everything else in Phase 8 (account deletion, guest cleanup, hardening beyond the basics, full runbook) stays in Phase 8.

### 2.0 First production deploy: checklist

Tick these off in order; details are in the subsections. Status as of 2026-12-11.

**Accounts and external services**
- [ ] VPS at mikr.us with its own public IPv4, ports 80/443 open (A, §2.2).
- [ ] Mailbox `no-reply@wishka.pl` created in OVH as its **own account**, not an alias of `pomoc@` (C). Until then the
      prepared `deploy/.env` logs in as `pomoc@wishka.pl`: replace `MAIL_USERNAME` / `MAIL_PASSWORD` with the
      `no-reply@` credentials. OVH also tends to refuse a `From` that differs from the login account.
- [ ] Mailbox `pomoc@wishka.pl` exists (E).
- [ ] Turnstile widget for `wishka.pl` (Managed), site key + secret key copied (F).
- [ ] Read-only GHCR token (`read:packages`) for `docker login` (D-28).
- [ ] Privacy policy approved, data controller filled in (D).

**DNS and email (§2.3)**
- [ ] `A`/`AAAA` for `wishka.pl` and `www.wishka.pl` → VPS IP.
- [ ] DKIM on in OVH, exactly one SPF with `include:mx.ovh.com`, DMARC `p=none`.

**Configuration: `deploy/.env`**
- [ ] Prepared locally (git-ignored, `chmod 600`) from `deploy/.env.example`; mail values already filled in from the
      local `.env.prod`. Note: nothing in the app reads `.env.prod`; it is only a local place for the credentials.
      Dev reads `/.env.dev`, prod reads `deploy/.env` on the server.
- [ ] Mail: `MAIL_HOST=ssl0.ovh.net`, `MAIL_PORT=587` (STARTTLS, set in `application-prod.yml`). The OVH panel lists only
      465 (SSL/TLS), but 587 works too (both answered `220` on 2026-12-11). Don't use 465 without switching the prod
      config to `mail.smtp.ssl.enable=true`: plain SMTP on 465 fails with `Got bad greeting ... [EOF]`.
- [ ] Still empty, required before start:
  - `APP_VERSION`: release version, e.g. `0.10.0` (compose refuses to start without it);
  - `DB_PASSWORD`: `openssl rand -base64 33` (compose refuses to start without it);
  - `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET_KEY`: the backend refuses to start in prod with an empty secret.
- [ ] `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` stay empty (H).
- [ ] `EARLY_ACCESS_INVITE_RATE` well below the OVH hourly sending limit (the example has `3`).
- [ ] Copy to the server: `scp deploy/.env <user>@<vps>:/opt/wishka/deploy/.env`, then `chmod 600` there.

**On the server**
- [ ] `nc -vz ssl0.ovh.net 587` succeeds from the VPS (C).
- [ ] Registry login, `dc pull` (§2.4.2).
- [ ] First certificate with `NGINX_CONFIG=bootstrap`, then back to `tls` (§2.4.3).
- [ ] `dc up -d`, `dc ps` shows `backend` and `postgres` healthy (§2.4.4–5).
- [ ] Smoke test passed, incl. `dkim=pass`/`spf=pass`/`dmarc=pass` and mail-tester ≥ 9/10 (§2.5).
- [ ] First backup file present the next day (`docs/backup-runbook.md`).

**Local dev stays on Mailpit**: `/.env.dev` keeps `MAIL_HOST=localhost`, `MAIL_PORT=1025`, no credentials. For a one-off
real-delivery test from dev, put the OVH values in `.env.dev` with `MAIL_PORT=587` and
`spring.mail.properties.mail.smtp.{auth,starttls.enable,starttls.required}=true`, then switch back (real recipients,
counts against the OVH limit).

### 2.1 Decisions (made 2026-12-06)

| # | Decision | Chosen | Still to do |
|---|---|---|---|
| A | **Server** | One VPS with everything in one `docker-compose` (nginx + frontend, backend, Postgres), at **mikr.us** (the author already runs a micro server there; its new plans are comparable to Hetzner/OVH, which had no EU capacity). Located in an EU country | Name mikr.us and the server's country in the privacy policy (it is a data processor). Confirm the plan has its own public IPv4 with ports 80/443 (needed for nginx + Let's Encrypt). Size: 2 vCPU / 4 GB RAM / 40 GB disk minimum, Ubuntu LTS. **Changed 2026-12-30:** mikr.us has no own IPv4; the family test runs on the existing 2 GB server behind a Cloudflare Tunnel (ADR 0002) |
| B | **DNS** | Domain bought at OVH; records edited in the OVH panel. No Cloudflare proxy (**changed 2026-12-30** for the family test: ADR 0002) | §2.3 |
| C | **Transactional email** (D-29) | **OVH mail** (changed 2026-12-09 from EmailLabs): SMTP of the existing Zimbra on OVH, data in the EU. App mail from `no-reply@wishka.pl` | `no-reply@wishka.pl` as its own account (not an alias of `pomoc@`, whose credentials would then sit in `.env`), DKIM on (§2.3), SMTP credentials in `.env`. Check the hourly sending limit and set `EARLY_ACCESS_INVITE_RATE` well below it. Check the VPS can reach port 587 (`nc -vz <MAIL_HOST> 587`) |
| D | **Privacy policy** (PL + EN) | Claude writes a draft, the author approves it | Author supplies the data controller (name, contact). Processors: hosting company (A), OVH (mail), Cloudflare Turnstile |
| E | **Contact address** | `pomoc@wishka.pl`, a mailbox on OVH (human mail stays on OVH) | Create the mailbox; `CONTACT_EMAIL=pomoc@wishka.pl` |
| F | **Turnstile** | Existing Cloudflare account; widget for `wishka.pl` in Managed mode | Dashboard → Turnstile → Add widget → hostname `wishka.pl`, mode Managed → copy site key and secret key into `.env` on the server only |
| G | **Image version** | Pinned `APP_VERSION=<release version>`, e.g. `0.10.0` (changed 2026-12-28 from the TeamCity build number, which differs between the two images) | Rollback = previous version (§2.6) |
| H | **Google login** | Off in prod for now: `GOOGLE_*` variables stay empty, the button doesn't show | Later: add `https://wishka.pl/login/oauth2/code/google` to the OAuth client and set the variables |

### 2.2 Prepare the VPS (once)
1. Create a non-root user with `sudo`, SSH key login only, disable password login.
2. Firewall: allow 22, 80, 443 only (`ufw allow OpenSSH`, `ufw allow 80,443/tcp`, `ufw enable`).
3. Install Docker Engine and the Compose plugin from Docker's official repository.
4. Create `/opt/wishka` and copy the repo's `deploy/` folder there (only that folder is needed on the server).

### 2.3 DNS and email records
1. `A` (and `AAAA` if the VPS has IPv6) for `wishka.pl` and `www.wishka.pl` → VPS IP. Wait until
   `dig +short wishka.pl` returns it.
2. OVH mail (decision C): enable **DKIM** for `wishka.pl` in the OVH panel and check there is exactly one **SPF** record
   and that it includes OVH (`include:mx.ovh.com`).
3. **DMARC**: `_dmarc.wishka.pl TXT "v=DMARC1; p=none; rua=mailto:<your address>"` (move to `quarantine` after a few
   clean weeks, Phase 8 checklist).

### 2.4 Configure and start
All commands run in `/opt/wishka/deploy` on the server. `dc` below means `docker compose -f docker-compose.prod.yml`.
1. `cp .env.example .env && chmod 600 .env`, then fill in: `APP_VERSION`, `DB_PASSWORD` (`openssl rand -base64 33`),
   `MAIL_HOST=ssl0.ovh.net` / `MAIL_USERNAME` / `MAIL_PASSWORD` of the OVH `no-reply@` account (`MAIL_PORT=587` is
   preset), `TURNSTILE_SITE_KEY` / `TURNSTILE_SECRET_KEY`. Or copy the `deploy/.env` prepared locally (§2.0).
   The rest already has the production values (`pomoc@wishka.pl`, launch date 2026-12-15, Google off).
2. Registry login with the **read-only** token (D-28):
   `echo "$TOKEN" | docker login ghcr.io -u madmatts --password-stdin`, then `dc pull`.
3. First certificate (once):
   1. In `.env` set `NGINX_CONFIG=bootstrap`, then `dc up -d nginx` (serves only the Let's Encrypt challenge).
   2. `dc run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot -d wishka.pl -d www.wishka.pl --email pomoc@wishka.pl --agree-tos --no-eff-email`
   3. Set `NGINX_CONFIG=tls` back in `.env`.
4. `dc up -d`. Services: `nginx` (TLS, `www` → apex, HTTP → HTTPS, `/api` proxy, security headers), `frontend`,
   `backend`, `postgres`, `certbot` (renewal every 12 h; nginx reloads every 6 h), `backup` (daily at 03:00).
5. `dc ps`: `backend` and `postgres` are `healthy` after about a minute.

Backups (schedule, checks, manual backup, restore): `docs/backup-runbook.md`.

### 2.5 Smoke test (before telling anyone)
1. `https://wishka.pl` loads with a valid certificate; `https://www.wishka.pl` redirects to it; `http://` redirects to `https://`.
2. Logged out, `/` shows the early-access page in PL; the EN switch works; the privacy policy link opens the real text.
3. Sign up with your own address → the confirmation email arrives (inbox, not spam), Polish, links point to `https://wishka.pl`.
   Check the headers: `dkim=pass`, `spf=pass`, `dmarc=pass`. Score at mail-tester.com ≥ 9/10.
4. Confirm → "Jesteś na liście!". Sign up again → same "check your inbox" page, no second email.
5. Log in with your account → the app works as in dev.
6. `docker compose logs backend | grep -i error` is clean; the first `backup` file appears the next day.
7. Access logs are files per day (UTC) in the `nginx-logs` volume, not in `docker compose logs`:
   `dc exec nginx tail -f /var/log/wishka-nginx/access-$(date -u +%F).log`. The `log-cleanup` service deletes them
   after 14 days (privacy policy). Other container logs are capped at 3 × 10 MB per service.

### 2.6 Rollback
Set `APP_VERSION` back to the previous version and run `up -d`. Migrations are forward-only: a release with a new
migration can't be rolled back without restoring the backup.

---

## 3. While early access runs

Sign-up counts (read-only):

```bash
docker compose -f docker-compose.prod.yml exec postgres \
  psql -U wishka -d wishka -c "select status, count(*) from early_access_signups group by status;"
```

Nothing else to do: unconfirmed addresses are deleted automatically when their 48 h link expires (D-42), and those
people can simply sign up again.

---

## 4. Launch day — sending the invitations (D-40)

On **2026-12-15** (the command refuses to run earlier).

1. **Check the release.** The version live on the VPS is the one invitees should see. Registration works
   (`/register?src=early` opens the form).
2. **Close sign-ups.** In `.env` set `EARLY_ACCESS_ENABLED=false`, then
   `docker compose -f docker-compose.prod.yml up -d backend`. Logged-out visitors to `/` now see the login page.
3. **Dry run** (counts only, sends nothing):
   ```bash
   docker compose -f docker-compose.prod.yml run --rm --no-deps backend \
     --spring.main.web-application-type=none \
     --app.early-access.send-invitations=true \
     --app.early-access.dry-run=true
   ```
   The output says how many `CONFIRMED` addresses will be invited, and how long delivery will take at
   `EARLY_ACCESS_INVITE_RATE`.
4. **Real run:** the same command without the `dry-run` line. It queues the emails in the outbox, marks the addresses
   `INVITED` and exits. The running backend delivers them over the next minutes.
5. **Follow delivery:**
   ```bash
   docker compose -f docker-compose.prod.yml exec postgres psql -U wishka -d wishka -c \
     "select status, count(*) from outbox_events where type = 'EARLY_ACCESS_INVITATION' group by status;"
   ```
   Done when nothing is left pending. `FAILED` rows: check `docker compose logs backend` and the provider's dashboard;
   the dispatcher has already retried them.
6. **Late confirmations.** Someone who clicked a confirm link after step 4 is `CONFIRMED` but not invited. Run step 4
   again in the evening: it queues only those.

If something goes wrong in step 4, stop it with `Ctrl+C`: the command works in one transaction per batch, and a rerun
picks up only what wasn't queued.

---

## 5. After launch (D-42)

- At 00:15 on 2026-12-12 the retention job deletes every remaining early-access address (unconfirmed ones are
  already gone, 48 h after sign-up).
- It keeps only `CONFIRMED` addresses that were never invited and logs a `WARN` about them every day. If you see that
  warning, run §4 step 4. They are deleted the next night.
- Check that the table is empty:
  ```bash
  docker compose -f docker-compose.prod.yml exec postgres \
    psql -U wishka -d wishka -c "select count(*) from early_access_signups;"
  ```
- Invitation emails stay in `outbox_events` until the outbox purge (30 days, Phase 8). Until Phase 8 ships, delete them
  by hand after 30 days:
  `delete from outbox_events where type like 'EARLY_ACCESS_%' and created_at < now() - interval '30 days';`
- Unsubscribe links in sent emails keep working after the deletion (they always show "Wypisaliśmy Cię").
- From 2026-12-12 (Warsaw time) new accounts get `early_access = false`. Accounts created until the end of
  2026-12-15 keep `true` for good (D-44). Count them:
  `select count(*) from users where early_access;`
- Don't change `EARLY_ACCESS_LAUNCH_DATE` after launch: it decides which new accounts get the flag.
