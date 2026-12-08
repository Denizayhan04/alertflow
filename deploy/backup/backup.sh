#!/bin/sh
# AlertFlow günlük yedek (SEC-11, PRD 12). postgres:18 imajında çalışır.
#   backup.sh        her gün 03:00'te (TZ, varsayılan Europe/Istanbul) yedek alır
#   backup.sh now    hemen bir yedek alır (elle yedek)
# Son 7 günlük ve son 4 haftalık (pazar) yedek tutulur.
set -eu

BACKUP_DIR="${BACKUP_DIR:-/backups}"
KEEP_DAILY=7
KEEP_WEEKLY=4
export PGPASSWORD="${DB_PASSWORD:?DB_PASSWORD gerekli}"

prune() {
	# Ad tarih içerdiği için ters sıralama en yeniyi başa alır.
	ls -1 "$1"/alertflow-*.dump 2>/dev/null | sort -r | tail -n "+$(($2 + 1))" | while read -r old; do
		rm -f "$old"
	done
}

backup() {
	day="$(date +%F)"
	mkdir -p "$BACKUP_DIR/daily" "$BACKUP_DIR/weekly"
	target="$BACKUP_DIR/daily/alertflow-$day.dump"
	pg_dump -h "${DB_HOST:-db}" -p "${DB_PORT:-5432}" -U "${DB_USER:?DB_USER gerekli}" -d "${DB_NAME:?DB_NAME gerekli}" \
		-Fc -f "$target.tmp"
	mv "$target.tmp" "$target"
	if [ "$(date +%u)" = 7 ]; then
		cp "$target" "$BACKUP_DIR/weekly/alertflow-$day.dump"
	fi
	prune "$BACKUP_DIR/daily" "$KEEP_DAILY"
	prune "$BACKUP_DIR/weekly" "$KEEP_WEEKLY"
	echo "$(date '+%F %T') yedek alındı: $target ($(du -h "$target" | cut -f1))"
}

if [ "${1:-}" = "now" ]; then
	backup
	exit 0
fi

while :; do
	now="$(date +%s)"
	next="$(date -d 'today 03:00' +%s)"
	if [ "$next" -le "$now" ]; then
		next="$(date -d 'tomorrow 03:00' +%s)"
	fi
	sleep "$((next - now))"
	backup || echo "$(date '+%F %T') YEDEK BAŞARISIZ" >&2
done
