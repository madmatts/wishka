# Backup runbook

How the production database and images are backed up, when to do something by hand, and how to restore.
Decision: D-27 (backups on the VPS only, 7 daily + 4 weekly, nothing older than 30 days, as the privacy policy says).

All commands run on the server in `/opt/wishka/deploy`. `dc` means `docker compose -f docker-compose.prod.yml`.

## 1. What is backed up

| What | File | How |
|---|---|---|
| PostgreSQL database `wishka` (all tables, including sessions and outbox) | `wishka-db-<date>_<time>.dump` | `pg_dump -Fc` (compressed, restore with `pg_restore`) |
| Item images (volume `wishka_images`) | `wishka-images-<date>_<time>.tar.gz` | `tar` of `/data/images` |

Files live in `/opt/wishka/backups` (`BACKUP_DIR`), readable by root only:

- `daily/`: the last **7** daily backups.
- `weekly/`: a copy of each **Sunday** backup, the last **4**.

So the oldest copy is at most about 30 days old. The `.env` file and the TLS certificates are not backed up: keep a
copy of `.env` in your password manager, certificates are simply issued again (`deployment.md` §5).

## 2. Schedule: automatic, nothing to set up

The `backup` service in `docker-compose.prod.yml` **is** the scheduler. It starts with `dc up -d` together with the
rest of the stack and runs `backup.sh loop`: it sleeps until `BACKUP_HOUR` (default **03:00**, `Europe/Warsaw`), makes
the backup, prunes old files, and sleeps until the next day.

No cron job is needed, neither on the host nor in an image:

- The images are built in CI; a build is not a running server, so nothing scheduled "at build time" would run in prod.
- A cron daemon inside a container would do exactly what the loop does, with one more process to keep alive.
- `restart: unless-stopped` brings the loop back after a crash or a VPS reboot.

Limits of the loop: a run missed because the server or the container was down at 03:00 is **not** made up later
(make one by hand, §4). Changing `BACKUP_HOUR` takes effect after `dc up -d backup`.

## 3. Check that it works (weekly, 2 minutes)

```sh
dc ps backup                                  # State: running
dc logs --since 48h backup                    # "backup ok: …" each night, never "backup FAILED"
sudo ls -lt /opt/wishka/backups/daily | head  # newest file from last night, sizes similar day to day
sudo du -sh /opt/wishka/backups && df -h /    # keep at least 20 % of the disk free
```

A `.dump` of a few KB when it used to be MBs, or no new file, means something is wrong: see §8.

Also do a **restore drill once a month** (§7): a backup that was never restored is only a hope.

## 4. Backup by hand: when and how

Make one:

- **before deploying a release that adds a Flyway migration** (migrations are forward-only; this is your rollback),
- before any SQL you run by hand on the production database,
- before a restore (so the current state isn't lost if the restore was a mistake),
- before maintenance: PostgreSQL upgrade, Docker upgrade, VPS resize or move,
- after a missed nightly run (server was down at 03:00).

```sh
dc exec backup sh /usr/local/bin/backup.sh once
```

It goes to `daily/` and counts toward the 7 kept there. To keep one longer (e.g. the last copy before a big
migration), copy it aside and **delete it within 30 days** (privacy policy):

```sh
sudo mkdir -p -m 700 /opt/wishka/backups/manual
sudo cp /opt/wishka/backups/daily/wishka-*-<date>_<time>.* /opt/wishka/backups/manual/
```

## 5. Copy off the server (recommended)

All backups sit on the same VPS (D-27): losing the VPS loses them too. Until there is an offsite backup (Phase 8),
copy the newest backup to your own computer about once a week:

```sh
# on your computer
rsync -av --delete -e ssh <user>@<vps>:/opt/wishka/backups/daily/ ~/wishka-backups/
```

(`<user>` needs read access: e.g. run on the server `sudo rsync` to a folder of that user, or use `sudo` via
`--rsync-path="sudo rsync"`.) The copy holds personal data: keep it on an encrypted disk, and `--delete` keeps only
what is still on the server, so nothing outlives the 30 days.

## 6. Restore everything (bad data, broken release, lost volume)

Tested on `postgres:17-alpine` (2026-12-10): drop + recreate + `pg_restore` leaves exactly the dump's data, also with
open connections and with tables created after the dump.

1. Pick the backup: `sudo ls -lt /opt/wishka/backups/daily /opt/wishka/backups/weekly`.
   Set `STAMP=<date>_<time>` (e.g. `2026-12-10_0300`) and `DIR=daily` or `weekly`.
2. Back up the current state first: §4.
3. Stop the backend, so nothing writes during the restore: `dc stop backend`. Save the list of accounts deleted lately
   (bare ids), because the backup may bring them back and the privacy policy promises they are deleted again:
   ```sh
   dc exec -T postgres pg_dump -U wishka -d wishka --data-only -t deleted_accounts > /tmp/deleted_accounts.sql
   ```
   If the database is lost, there is no such list: go through the deletion confirmations sent since the backup
   (the `no-reply@` mailbox, if it keeps sent mail) and delete those accounts by hand.
4. Database:
   ```sh
   dc exec -T postgres dropdb   -U wishka --force wishka
   dc exec -T postgres createdb -U wishka -O wishka wishka
   sudo cat /opt/wishka/backups/$DIR/wishka-db-$STAMP.dump \
     | dc exec -T postgres pg_restore -U wishka -d wishka --exit-on-error
   ```
5. Images (only if they were lost or the restore must match an older point in time):
   ```sh
   sudo docker run --rm -v wishka_images:/data/images -v /opt/wishka/backups:/backups:ro alpine \
     sh -c "find /data/images -mindepth 1 -delete && tar -xzf /backups/$DIR/wishka-images-$STAMP.tar.gz -C /data"
   ```
6. Start the backend: `dc start backend`, then `dc ps` until `backend` is `healthy`. If the dump is older than the
   running release, Flyway applies the newer migrations on start; that is expected.
7. Delete the deleted accounts again: load the list and restart the backend. It deletes them on start, without another
   email, and logs `Deleted account … again`:
   ```sh
   (echo 'truncate deleted_accounts;'; cat /tmp/deleted_accounts.sql) \
     | dc exec -T postgres psql -U wishka -d wishka -v ON_ERROR_STOP=1
   dc restart backend && rm /tmp/deleted_accounts.sql
   ```
8. Check: log in, open the item list, open an image. Everyone was logged out only if the dump predates their session.

Rolling back a release with a migration: set `APP_VERSION` to the previous version (`deployment.md` §9) **and** restore the
backup made before that release (§4), because the older code doesn't know the newer schema.

Restoring a few rows only: restore into a separate database (§7, step 1–2), copy the rows over with SQL, then drop it.

## 7. Restore drill (monthly, 5 minutes)

Restores the newest backup into a throwaway database next to the real one; production keeps running.

```sh
LATEST=$(sudo ls -t /opt/wishka/backups/daily/wishka-db-*.dump | head -1)
dc exec -T postgres createdb -U wishka restore_check
sudo cat "$LATEST" | dc exec -T postgres pg_restore -U wishka -d restore_check --exit-on-error
dc exec -T postgres psql -U wishka -d restore_check -c "select count(*) from users;" \
                                                   -c "select max(installed_rank) from flyway_schema_history;"
dc exec -T postgres dropdb -U wishka restore_check
sudo tar -tzf "$(sudo ls -t /opt/wishka/backups/daily/wishka-images-*.tar.gz | head -1)" | wc -l
```

Pass: `pg_restore` prints no error, the user count looks right, the migration number matches the running release,
and the image archive lists files.

## 8. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| `backup FAILED` in `dc logs backup` | `postgres` down or disk full | `dc ps`, `df -h`; free space, then §4 |
| No new file, no log line | `backup` container stopped | `dc up -d backup`, then §4 |
| Backups take most of the disk | images grew | `sudo du -sh /opt/wishka/backups/*`; resize the disk or lower the retention (needs a privacy-policy check) |
| `pg_restore: error: … already exists` | restored into a database that wasn't empty | redo §6 step 4 from `dropdb` |
| `dropdb: … is being accessed by other users` | `--force` missing | keep `--force` (PostgreSQL ≥ 13) |
