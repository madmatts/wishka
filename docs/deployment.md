# Deployment

Production is one VPS with Docker Compose (`deploy/docker-compose.prod.yml`). `dc` below means
`docker compose -f docker-compose.prod.yml`, run in `/opt/wishka/deploy` on the server.

| Topic | Where |
|---|---|
| First deploy: VPS, DNS, `.env`, registry login, first certificate, smoke test | [`early-access-runbook.md`](early-access-runbook.md) §2 |
| DNS records for email, mail-tester | [`email-domain-checklist.md`](email-domain-checklist.md) |
| Backups, restore, monthly restore drill | [`backup-runbook.md`](backup-runbook.md) |
| Building and publishing images | [`ci.md`](ci.md) |

## Upgrade
1. Read the release's notes in `IMPLEMENTATION_PLAN.md`: new variables, new migrations.
2. If `deploy/` changed, copy it to the server. **Never overwrite the server's `.env`**; compare it with `.env.example`
   and add what is missing.
3. Back up now: `dc exec backup backup.sh once`.
4. Set `APP_VERSION` in `.env` to the new version (e.g. `0.10.0`), then `dc pull && dc up -d`.
5. `dc ps` until `backend` is `healthy` (migrations run on start), then `dc logs --since 5m backend | grep -i error`.
6. Log in, open a list, open an image.

Rollback: the previous `APP_VERSION` and `dc up -d`. If the release had a migration, restore the backup from step 3 too.

## Upgrading to 0.10.0
- `V13` deletes in-app notifications and sent messages that hold only somebody's name. This is intended (D-47).
- `EARLY_ACCESS_ENABLED=false`: the launch date has passed, and an `.env` made earlier has `true`.
- For push: `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` (how to make the keys: README).

## Old images in GHCR
Each release adds a version of `wishka-backend` and `wishka-frontend`. Keep the last 10 and always the running one: GitHub →
Packages → the package → Package settings → Manage versions. On the server: `docker image prune -a` removes images that
no container uses, so run it only after the new release has proved itself.

## Regular checks
| How often | What |
|---|---|
| Weekly | the newest backup exists (`backup-runbook.md` §3), `df -h`, `dc ps` |
| Monthly | restore drill (`backup-runbook.md` §7), `apt upgrade`, `dc pull` for nginx, postgres and certbot updates |
