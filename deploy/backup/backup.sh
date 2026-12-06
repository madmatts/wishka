#!/bin/sh
# Wishka backup (D-27): pg_dump -Fc + image volume tar into /backups/{daily,weekly,monthly}.
# Retention: 7 daily, 4 weekly (Sundays), 6 monthly (1st of the month). On this VPS only: losing the VPS loses them.
#   backup.sh once   run one backup now (e.g. before a release: docker compose exec backup backup.sh once)
#   backup.sh loop   run every day at BACKUP_HOUR (local time), used by the compose service
set -eu

run_backup() {
  stamp=$(date +%Y-%m-%d_%H%M)
  mkdir -p /backups/daily /backups/weekly /backups/monthly
  db="/backups/daily/wishka-db-$stamp.dump"
  img="/backups/daily/wishka-images-$stamp.tar.gz"
  pg_dump -Fc -f "$db.part" && mv "$db.part" "$db"
  tar -czf "$img.part" -C /data images
  mv "$img.part" "$img"
  if [ "$(date +%u)" = 7 ]; then cp "$db" "$img" /backups/weekly/; fi
  if [ "$(date +%d)" = 01 ]; then cp "$db" "$img" /backups/monthly/; fi
  prune /backups/daily 7
  prune /backups/weekly 4
  prune /backups/monthly 6
  echo "backup ok: $db"
}

# Keeps the newest N backups (one backup = one .dump + one .tar.gz) in a folder.
prune() {
  for kind in db images; do
    ls -1t "$1"/wishka-"$kind"-* 2>/dev/null | tail -n +"$(($2 + 1))" | xargs -r rm -f
  done
}

case "${1:-once}" in
  once) run_backup ;;
  loop)
    while :; do
      # Seconds since local midnight (sed strips leading zeros so "08" isn't read as octal).
      now=$(( $(date +%H | sed 's/^0//')0 / 10 * 3600 + $(date +%M | sed 's/^0//')0 / 10 * 60 + $(date +%S | sed 's/^0//')0 / 10 ))
      wait_s=$(( ${BACKUP_HOUR:-3} * 3600 - now ))
      [ "$wait_s" -le 0 ] && wait_s=$((wait_s + 86400))
      sleep "$wait_s"
      run_backup || echo "backup FAILED" >&2
    done ;;
  *) echo "usage: backup.sh once|loop" >&2; exit 2 ;;
esac
