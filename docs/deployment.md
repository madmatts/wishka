# Deployment

How to put Wishka on the production server with the Docker images from GHCR, from an empty VPS to later releases.

Production is one VPS with Docker Compose. TeamCity builds the images from `main`, the server only downloads them:

```
merge to main → TeamCity → ghcr.io/madmatts/wishka-{backend,frontend}:<version> → docker compose pull on the VPS
```

- **Part A** (§1–§7): the first deployment, once.
- **Part B** (§8–§9): every later release and the rollback.
- **Part C**: what differs on a server without its own IPv4, such as mikr.us. **Read it first if that is your server.**

On the server, commands run in `/opt/wishka/deploy`, and `dc` means `docker compose -f docker-compose.prod.yml`. Define it
in each session: `dc() { docker compose -f docker-compose.prod.yml "$@"; }`

Related: [`ci.md`](ci.md) (how images are built), [`backup-runbook.md`](backup-runbook.md) (backup and restore),
[`email-domain-checklist.md`](email-domain-checklist.md) (email DNS).

---

# Part A: first deployment

## 1. Before you start
- [ ] **Images:** both TeamCity builds are green on `main`, and `wishka-backend` and `wishka-frontend` with the tag
      `0.10.1` are in <https://github.com/madmatts?tab=packages>.
- [ ] **VPS:** x86-64, Ubuntu LTS, at least 2 vCPU / 4 GB RAM / 40 GB disk, **its own public IPv4 with ports 80 and 443**.
      Without them Let's Encrypt can't issue the certificate.
- [ ] **GHCR token for the server:** a *classic* token with only
      [`read:packages`](https://github.com/settings/tokens/new?scopes=read:packages). Don't use TeamCity's
      `write:packages` token. (Not needed if the packages are made public.)
- [ ] **Mail:** `no-reply@wishka.pl` as its own OVH account, and the mailbox `pomoc@wishka.pl`.
- [ ] **Turnstile:** a Managed widget for `wishka.pl` in Cloudflare; site key and secret key at hand.
- [ ] **Privacy policy** read and approved.

## 2. DNS (OVH panel)
1. `A` for `wishka.pl` and `www.wishka.pl` → the VPS's IPv4. Remove OVH's default records and redirects for both names.
   Add `AAAA` only if IPv6 works on the VPS; a wrong one breaks the certificate.
2. DMARC: `_dmarc.wishka.pl TXT "v=DMARC1; p=none; rua=mailto:<your address>"`. Leave MX, SPF and DKIM as they are.
3. Wait until both commands print the VPS's address:
   ```sh
   dig +short wishka.pl
   dig +short www.wishka.pl
   ```

## 3. Prepare the server (once)
1. A non-root user with `sudo`, SSH by key only, password login off.
2. Firewall:
   ```sh
   sudo ufw allow OpenSSH && sudo ufw allow 80,443/tcp && sudo ufw enable
   ```
3. Docker Engine with the Compose plugin, from [Docker's repository](https://docs.docker.com/engine/install/ubuntu/).
   Then `sudo usermod -aG docker $USER` and log in again (this group is equal to root).
4. Folder, and a check that OVH's mail server is reachable:
   ```sh
   sudo mkdir -p /opt/wishka/deploy && sudo chown -R $USER: /opt/wishka
   nc -vz ssl0.ovh.net 587
   ```

## 4. Copy the files and fill in `.env`
Only the `deploy/` folder goes to the server, no source code. **On your computer**, in the repository:

```sh
rsync -av --exclude .env deploy/ <user>@<vps>:/opt/wishka/deploy/
```

**On the server:**

```sh
cd /opt/wishka/deploy
cp .env.example .env && chmod 600 .env
nano .env
```

| Variable | Value |
|---|---|
| `APP_VERSION` | `0.10.1`: the image tag, without `v` |
| `NGINX_CONFIG` | `bootstrap` for now, `tls` after §5 |
| `DB_PASSWORD` | `openssl rand -base64 33`. Set it before the first start: changing it here later doesn't change it in the database |
| `MAIL_HOST` | `ssl0.ovh.net` (`MAIL_PORT` stays `587`; 465 doesn't work with this configuration) |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | the `no-reply@wishka.pl` account |
| `TURNSTILE_SITE_KEY`, `TURNSTILE_SECRET_KEY` | from Cloudflare; without the secret the backend doesn't start |
| `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` | `npx web-push generate-vapid-keys` on your computer. Never change them later: every device would lose push |
| `VAPID_SUBJECT` | `mailto:pomoc@wishka.pl` |
| `EARLY_ACCESS_ENABLED` | `false`: the launch date has passed |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | empty = no Google button |

Put a value that contains `$` or `#` in single quotes. Keep a copy of `.env` in your password manager: backups don't
include it. Check the file (prints nothing when all is well; it notices a missing version or database password, but not empty
mail, Turnstile or `VAPID_*` values):

```sh
dc config --quiet
```

## 5. Download the images and get the certificate
1. Log in to GHCR and download:
   ```sh
   read -rs TOKEN && echo "$TOKEN" | docker login ghcr.io -u madmatts --password-stdin; unset TOKEN
   dc pull
   ```
2. Start in `bootstrap` mode, which answers only the Let's Encrypt check (other pages return 503):
   ```sh
   dc up -d nginx
   ```
3. Issue the certificate:
   ```sh
   dc run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
     -d wishka.pl -d www.wishka.pl --email pomoc@wishka.pl --agree-tos --no-eff-email
   ```
   If it fails, fix the cause (usually DNS or port 80) and try with `--dry-run` first: Let's Encrypt limits failed attempts.
4. Switch to normal mode:
   ```sh
   sed -i 's/^NGINX_CONFIG=.*/NGINX_CONFIG=tls/' .env
   ```

The certificate renews itself.

## 6. Start everything
```sh
dc up -d
dc ps
```

After about a minute `backend` and `postgres` are `healthy`; the other services are `Up`. The database schema is created on
the first start.

## 7. Check
- [ ] `https://wishka.pl` opens the login page with a valid certificate; `http://` and `https://www.` redirect to it.
- [ ] Register an account → the verification email arrives, not in spam, and its link opens `https://wishka.pl/…`.
- [ ] Its headers say `spf=pass`, `dkim=pass`, `dmarc=pass`; mail-tester.com gives at least 9/10
      (`email-domain-checklist.md`).
- [ ] Add an item from a shop link, with a photo. Try x-kom, Rossmann, Amazon and Media Expert: shops may treat a server
      differently than your home connection (`scraper-report.md`).
- [ ] With a second account: share a list, reserve an item. **The owner sees no trace of the reservation.**
- [ ] Install the app on a phone and turn on push.
- [ ] No errors: `dc logs backend | grep '"level":"ERROR"'`
- [ ] Backup works: `dc exec backup sh /usr/local/bin/backup.sh once`, then the restore drill (`backup-runbook.md` §7).
- [ ] The next day: a new file from 03:00 in `/opt/wishka/backups/daily`.

This also covers acceptance criteria 2 to 4 of Phase 8.

---

# Part B: later releases

## 8. Release a new version
**In the repository**
1. Raise the version to the same number in `backend/pom.xml` (no `-SNAPSHOT`) and in the frontend
   (`npm version <x.y.z> --no-git-tag-version`). Without a new number nothing is published (`ci.md` §1.5).
2. Merge to `main` and wait until **both** TeamCity builds are green.

**On the server**
1. Read the release's notes in `IMPLEMENTATION_PLAN.md`: new variables, new migrations. If `deploy/` changed, copy it with
   the `rsync` from §4 (it leaves `.env` alone) and add new variables from `.env.example` to `.env`.
2. Back up:
   ```sh
   dc exec backup sh /usr/local/bin/backup.sh once
   ```
3. Set the version and download. The app keeps running, so a missing image does no harm here:
   ```sh
   grep ^APP_VERSION .env                                  # note the old one, for the rollback
   sed -i 's/^APP_VERSION=.*/APP_VERSION=<x.y.z>/' .env
   dc pull backend frontend
   ```
4. Switch over (a short break while the backend starts):
   ```sh
   dc up -d
   dc ps                                                   # repeat until backend is healthy
   dc exec nginx nginx -s reload
   ```
   **Don't skip the reload.** The new containers can get new addresses, and nginx remembers the old ones: the site would
   answer 502 until its next automatic reload, up to 6 hours later.
5. Check: log in, open a list, open a photo, then `dc logs --since 10m backend | grep '"level":"ERROR"'`.

## 9. Rollback
- **The release had no new migration** (`backend/src/main/resources/db/migration`): set the previous `APP_VERSION`, then
  step 4 of §8.
- **It had one:** the old code doesn't know the new schema. Set the previous `APP_VERSION` **and** restore the backup from
  step 2 of §8 (`backup-runbook.md` §6). Whatever people did since that backup is lost, so fixing forward with a new
  version is often better.

---

# Part C: a server without its own IPv4 (mikr.us, Cloudflare Tunnel)

For the family test on the existing 2 GB server (ADR 0002). Visitors connect to Cloudflare, and the `cloudflared`
container on the server connects out to Cloudflare: no open web ports, no certificate on the server. Follow Part A with
these changes. In every session, define `dc` with both files:

```sh
dc() { docker compose -f docker-compose.prod.yml -f docker-compose.tunnel.yml "$@"; }
```

**§1 Before you start.** Version `0.10.1` or newer (its privacy policy describes Cloudflare's role). 2 GB RAM is enough
for a few people if other containers, such as n8n, are stopped.

**§2 DNS.** Replaces the whole section:
1. OVH panel: if DNSSEC is on for `wishka.pl`, turn it off first; otherwise the domain can become unreachable.
2. Cloudflare → *Domains* → *Onboard a domain* → `wishka.pl`, Free plan. Compare the imported records with the OVH DNS
   zone one by one: MX, SPF and the DKIM entries must all be there, as *DNS only* (grey cloud). Delete the `A`/`AAAA` records of
   `wishka.pl` and `www`. Add the DMARC record from §2.
3. OVH panel: change the domain's DNS servers to the two that Cloudflare shows. Wait until the domain is *Active*.
4. Cloudflare → *Networking* → *Tunnels* → *Create a tunnel*, name `wishka`. Don't run the install command; copy only the
   token from it (the long text starting with `ey`) for `.env`.
5. In the tunnel: *Routes* → *Add route* → *Published application*, twice: `wishka.pl` and `www.wishka.pl`, both with the
   service URL `http://nginx:80`.
6. Leave Cloudflare's Web Analytics, Bot Fight Mode, Rocket Loader and email obfuscation off: they add scripts or cookies
   that the privacy policy doesn't mention and the app's security headers block.

**§3 Server.** The firewall needs only SSH; skip `80,443`. Stop n8n (`docker stop <name>`; it keeps its data).

**§4 `.env`.** Also set the following; `NGINX_CONFIG` is ignored:

| Variable | Value |
|---|---|
| `TUNNEL_TOKEN` | the token from Cloudflare |
| `BACKEND_MEM_LIMIT` | `768m` |
| `POSTGRES_MEM_LIMIT` | `256m` |
| `JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=50` |

**§5 Images.** Only step 1 (login and `dc pull`). There is no certificate to issue.

**§6 Start.** The same. `dc logs cloudflared` shows `Registered tunnel connection`. Error 1033 on the website means that
the tunnel isn't connected, 502 that nginx or the backend isn't up yet.

**§7 Check.** Also: `dc exec nginx sh -c 'tail -n 3 /var/log/wishka-nginx/access-*.log'` shows visitors' real addresses, not
`172.…`; `curl -sI` of a photo's address twice never says `cf-cache-status: HIT`; `free -h` still shows available memory.

Never publish nginx's port in this setup: it trusts the visitor address it is given.

---

# Reference

## 10. Without GHCR
If GHCR refuses pushes or is down, send the images from a computer that has them (`docker images | grep wishka`):

```sh
docker save ghcr.io/madmatts/wishka-backend:<x.y.z> ghcr.io/madmatts/wishka-frontend:<x.y.z> \
  | gzip | ssh <user>@<vps> 'gunzip | docker load'
```

Then continue as usual, but skip `dc pull` for these two.

## 11. Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `dc pull`: `denied` or `unauthorized` | not logged in, token expired or without `read:packages` | log in again, §5 step 1 |
| `dc pull`: `not found` | this version isn't published | `APP_VERSION`; TeamCity step *Docker to GHCR* |
| TeamCity: layers pushed, then `denied` | GitHub's Packages budget is used up and set to stop usage (happened 2026-12-28, budget $0) | GitHub → Billing → Budgets and alerts → Packages: turn off *Stop usage when budget limit is reached* |
| `set APP_VERSION`, `set DB_PASSWORD` | empty in `.env` | §4 |
| `backend` restarts or stays `unhealthy` | usually the Turnstile secret or the database password | `dc logs --tail 100 backend` |
| nginx restarts, `cannot load certificate` | `NGINX_CONFIG=tls` before the certificate exists | §5 with `bootstrap` |
| 502 after a release | nginx has the old addresses, or the backend is still starting | `dc ps`, then `dc exec nginx nginx -s reload` |
| No emails | mail login or port 587 | `dc logs backend \| grep -i mail`, `nc -vz ssl0.ovh.net 587` |

## 12. Regular checks

| How often | What |
|---|---|
| Weekly | the newest backup exists (`backup-runbook.md` §3), `df -h`, `dc ps` |
| Monthly | restore drill (`backup-runbook.md` §7), `sudo apt update && sudo apt upgrade`, `dc pull && dc up -d` and the nginx reload, for nginx, postgres and certbot updates |

**Old images.** GitHub → Packages → the package → Package settings → Manage versions: keep the last 10 and always the
running one. On the server, `docker image prune -a` removes images that no container uses; run it only after the new
release has proved itself, because it also removes the previous one.

## 13. Notes for single releases
**0.10.0** matters only when upgrading an older installation: `V13` deletes in-app notifications and sent messages that
hold only somebody's name (intended, D-47).
