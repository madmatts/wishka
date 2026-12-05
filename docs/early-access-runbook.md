# Early access runbook (Phase 3b)

Operating procedure for the pre-launch early-access page: going public (D-41), launch day (D-40) and cleanup (D-42).
Decisions: `docs/IMPLEMENTATION_PLAN.md` § Decisions, D-39 … D-43.

> **Status: planned procedure.** The commands, files and settings below are built in Phase 3b and the slim deploy.
> Names may change during implementation; this file is updated in the same commit when they do.

Key dates (D-43): public opening **Friday 2026-12-11**, `Europe/Warsaw`.

---

## 1. Configuration

| Variable | Prod value | Meaning |
|---|---|---|
| `EARLY_ACCESS_ENABLED` | `true` until launch day | Logged-out visitors to `/` see the early-access page; sign-ups accepted (D-39) |
| `EARLY_ACCESS_LAUNCH_DATE` | `2026-12-11` | Opening day. Confirmed addresses are deleted after it (D-42). Accounts created until its end get `early_access = true` (D-44). The invitation command refuses to run before it (D-40) |
| `EARLY_ACCESS_INVITE_RATE` | `60` | Invitations delivered per minute (keep below the email provider's limit) |
| `CONTACT_EMAIL` | `kontakt@wishka.pl` (to confirm, §2) | Footer address |
| `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET_KEY` | Cloudflare prod widget | Bot protection on the sign-up form |
| `APP_BASE_URL` | `https://wishka.pl` | Every link in the emails |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | from the email provider | Real delivery (D-29) |

Changing a variable: edit `.env` on the VPS, then `docker compose -f deploy/docker-compose.prod.yml up -d backend`.

---

## 2. Going public before Phase 8 (D-41: slim deploy)

Goal: `https://wishka.pl` serves the current app with the early-access page on, sends real email, and is backed up.
Everything else in Phase 8 (account deletion, guest cleanup, hardening beyond the basics, full runbook) stays in Phase 8.

### 2.1 Decisions to make first

| # | Decision | Options / what is needed | Recommendation |
|---|---|---|---|
| A | **VPS** | Provider, location, size. Already have one? | EU location (data stays in the EU), 2 vCPU / 4 GB RAM / 40 GB disk is enough for MVP. Ubuntu LTS |
| B | **DNS for `wishka.pl`** | Where the zone is managed (OVH?). Cloudflare proxy (orange cloud) or plain DNS | Keep DNS where it is, no proxy. Turnstile works without Cloudflare DNS |
| C | **Transactional email provider** (D-29, now needed) | EU data residency, DKIM on our own domain, SMTP access, enough free/paid volume for confirmations + invitations | Pick one provider that meets all four; app mail from `no-reply@wishka.pl`, human mail stays on OVH Zimbra |
| D | **Privacy policy text** (PL + EN) | Who is the data controller (name, contact), purpose (early-access invitation), legal basis (consent), retention (until the launch date, D-42), processors (VPS host, email provider, Cloudflare Turnstile), the person's rights, contact | You write or approve the text; Claude can prepare a draft from this list |
| E | **Contact mailbox** | Does `kontakt@wishka.pl` exist and is it read? | Create it on OVH Zimbra (shown in the footer) |
| F | **Turnstile** | Cloudflare account, widget for `wishka.pl` (Managed mode) | Prod keys only on the VPS; dev keeps Cloudflare's test keys |
| G | **Which image goes live** | `latest` or a pinned build number | Pin `APP_VERSION=<TeamCity build number>`; rollback = previous number |
| H | **Google login in prod** | Add `https://wishka.pl/login/oauth2/code/google` to the OAuth client, or leave Google off in prod for now | Add it; without the variables the button simply doesn't show |

### 2.2 Prepare the VPS (once)
1. Create a non-root user with `sudo`, SSH key login only, disable password login.
2. Firewall: allow 22, 80, 443 only (`ufw allow OpenSSH`, `ufw allow 80,443/tcp`, `ufw enable`).
3. Install Docker Engine and the Compose plugin from Docker's official repository.
4. Create `/opt/wishka` and copy the repo's `deploy/` folder there (only that folder is needed on the server).

### 2.3 DNS and email records
1. `A` (and `AAAA` if the VPS has IPv6) for `wishka.pl` and `www.wishka.pl` → VPS IP. Wait until
   `dig +short wishka.pl` returns it.
2. Email provider (decision C): add its domain verification, **DKIM** record(s), the **SPF** `include:` in the existing
   `wishka.pl` SPF record (one SPF record only, alongside OVH), and the return-path / bounce record if it uses one.
3. **DMARC**: `_dmarc.wishka.pl TXT "v=DMARC1; p=none; rua=mailto:<your address>"` (move to `quarantine` after a few
   clean weeks, Phase 8 checklist).

### 2.4 Configure and start
1. `cd /opt/wishka/deploy && cp .env.example .env && chmod 600 .env`, then fill in: `APP_BASE_URL=https://wishka.pl`,
   `APP_VERSION`, DB password (long random), `MAIL_*`, `TURNSTILE_*`, `CONTACT_EMAIL`, `EARLY_ACCESS_ENABLED=true`,
   `EARLY_ACCESS_LAUNCH_DATE=2026-12-11`, optionally `GOOGLE_*`.
2. Registry login with the **read-only** token (D-28):
   `echo "$TOKEN" | docker login ghcr.io -u madmatts --password-stdin`.
3. `docker compose -f docker-compose.prod.yml pull`.
4. TLS: start `nginx` with the HTTP-only bootstrap config, issue the certificate with `certbot` (webroot) for
   `wishka.pl` and `www.wishka.pl`, then switch nginx to the TLS config and reload. Renewal runs in the `certbot`
   container.
5. `docker compose -f docker-compose.prod.yml up -d`. Services: `nginx` (TLS, `www` → apex redirect, `/api` proxy),
   `frontend`, `backend`, `postgres`, `certbot`, `backup`.

### 2.5 Smoke test (before telling anyone)
1. `https://wishka.pl` loads with a valid certificate; `https://www.wishka.pl` redirects to it; `http://` redirects to `https://`.
2. Logged out, `/` shows the early-access page in PL; the EN switch works; the privacy policy link opens the real text.
3. Sign up with your own address → the confirmation email arrives (inbox, not spam), Polish, links point to `https://wishka.pl`.
   Check the headers: `dkim=pass`, `spf=pass`, `dmarc=pass`. Score at mail-tester.com ≥ 9/10.
4. Confirm → "Jesteś na liście!". Sign up again → same "check your inbox" page, no second email.
5. Log in with your account → the app works as in dev.
6. `docker compose logs backend | grep -i error` is clean; the first `backup` file appears the next day.

### 2.6 Rollback
Set `APP_VERSION` back to the previous build number and run `up -d`. Migrations are forward-only: a release with a new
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

On **2026-12-11** (the command refuses to run earlier).

1. **Check the release.** The version live on the VPS is the one invitees should see. Registration works
   (`/register?src=early` opens the form).
2. **Close sign-ups.** In `.env` set `EARLY_ACCESS_ENABLED=false`, then
   `docker compose -f docker-compose.prod.yml up -d backend`. Logged-out visitors to `/` now see the login page.
3. **Dry run** (counts only, sends nothing):
   ```bash
   docker compose -f docker-compose.prod.yml run --rm --no-deps backend \
     --spring.main.web-application-type=none \
     --wishka.early-access.send-invitations=true \
     --wishka.early-access.dry-run=true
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
  2026-12-11 keep `true` for good (D-44). Count them:
  `select count(*) from users where early_access;`
- Don't change `EARLY_ACCESS_LAUNCH_DATE` after launch: it decides which new accounts get the flag.
