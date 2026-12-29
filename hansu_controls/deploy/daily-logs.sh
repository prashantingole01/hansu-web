#!/bin/bash
# Files yesterday's logs in one folder, one sub-folder per source and one file per day (decided 2026-12-29):
#   /var/log/hansu/app/2026-12-28.log     the Java app: admin changes, blocks, pauses, floods, refused PDFs, errors
#   /var/log/hansu/caddy/2026-12-28.log   Caddy: every visitor request, certificates, errors
#   /var/log/hansu/backup/2026-12-28.log  the nightly backup (backup.sh's cron line writes it there itself)
#   /var/log/hansu/mysql/2026-12-28.log   MySQL errors
# Days before yesterday are compressed (.log.gz: read them with zcat or zless), and days older than 90 are deleted:
# the visitor log holds IP addresses, which aren't kept longer than that.
#
# Install (README.md, step 11; it needs jq, which step 11 installs with hansu-logs):
#   sudo install -m 750 daily-logs.sh /opt/hansu/daily-logs.sh
#   sudo crontab -e, and add (15 minutes past midnight, for the day that just ended):
#     15 0 * * * systemd-cat -t hansu-logs /opt/hansu/daily-logs.sh
# Its own messages go to the journal: journalctl -t hansu-logs. A past day can be filed again while the journal
# still has it: sudo /opt/hansu/daily-logs.sh 2026-12-20
set -euo pipefail
shopt -s inherit_errexit

LOG_DIR=${LOG_DIR:-/var/log/hansu}
KEEP_DAYS=${KEEP_DAYS:-90}
APP_UNIT=${APP_UNIT:-hansu}
CADDY_UNIT=${CADDY_UNIT:-caddy}
MYSQL_ERROR_LOG=${MYSQL_ERROR_LOG:-/var/log/mysql/error.log}
JOURNALCTL=${JOURNALCTL:-journalctl}
HANSU_LOGS=${HANSU_LOGS:-hansu-logs}

day=${1:-$(date -d yesterday +%F)}
next=$(date -d "$day + 1 day" +%F)
oldest=$(date -d "$day - $KEEP_DAYS days" +%F)

# Readable by root and the adm group (Ubuntu's group for reading logs), nobody else.
umask 027
trap 'rm -f "$LOG_DIR"/*/*.part "$LOG_DIR"/*.part' EXIT
for d in "$LOG_DIR" "$LOG_DIR/app" "$LOG_DIR/caddy" "$LOG_DIR/backup" "$LOG_DIR/mysql"; do
	mkdir -p "$d"
	if [ "$(id -u)" = 0 ]; then chown root:adm "$d"; chmod 750 "$d"; fi
done

# Writes one source's lines for the day, under a temporary name first so a failed run never leaves half a day.
file_day() {
	local source=$1
	shift
	local file="$LOG_DIR/$source/$day.log"
	"$@" > "$file.part"
	if [ "$(id -u)" = 0 ]; then chown root:adm "$file.part"; fi
	mv "$file.part" "$file"
	echo "$source $(wc -l < "$file")"
}

# A journal entry as a line: as the program wrote it (the app's and Caddy's lines carry their own India time), except
# systemd's own lines about the service (started, stopped, crashed), which get their time added.
JOURNAL_LINE='(.MESSAGE | if type == "array" then implode else . end) as $m
	| if (.SYSLOG_IDENTIFIER // "") == "systemd"
	  then (.__REALTIME_TIMESTAMP | tonumber / 1000000 | strflocaltime("%Y-%m-%dT%H:%M:%S%z")) + "  systemd: " + $m
	  else $m end'
journal_day() {
	$JOURNALCTL -u "$1" --since "$day 00:00:00" --until "$next 00:00:00" -o json --no-pager -q | jq -r "$JOURNAL_LINE"
}

# MySQL writes its own file, rotated by logrotate: yesterday's lines can be in the rotated copy too. A line without a
# time stamp belongs to the line above it.
mysql_day() {
	for f in "$MYSQL_ERROR_LOG.1.gz" "$MYSQL_ERROR_LOG.1" "$MYSQL_ERROR_LOG"; do
		if [ -r "$f" ]; then zcat -f "$f"; fi
	done | awk -v day="$day" '/^[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T/ { current = substr($0, 1, 10) } current == day'
}

counts=$(file_day app journal_day "$APP_UNIT"; file_day caddy journal_day "$CADDY_UNIT"; file_day mysql mysql_day)

# Compress the days before this one, and delete the days older than KEEP_DAYS. File names are dates, so they sort.
for f in "$LOG_DIR"/{app,caddy,backup,mysql}/*.log; do
	[ -e "$f" ] || continue
	name=$(basename "$f" .log)
	if [[ "$name" < "$day" ]]; then gzip -f "$f"; fi
done
deleted=0
for f in "$LOG_DIR"/{app,caddy,backup,mysql}/*.log*; do
	[ -e "$f" ] || continue
	name=$(basename "$f"); name=${name%%.*}
	if [[ "$name" < "$oldest" ]]; then rm -f "$f"; deleted=$((deleted + 1)); fi
done

backup=$([ -e "$LOG_DIR/backup/$day.log" ] && echo present || echo "MISSING (did the backup run?)")
echo "filed $day: $(echo $counts | sed -E 's/([a-z]+) ([0-9]+)/\1 \2 lines,/g') backup log $backup; deleted $deleted file(s) older than $oldest"

# The day's summary line, kept in summary.log (one line a day, counts only, so it is kept for good): hansu-logs history.
if command -v "$HANSU_LOGS" > /dev/null; then
	line=$($HANSU_LOGS summary "$day")
	{ grep -v "^$day " "$LOG_DIR/summary.log" 2> /dev/null || true; echo "$line"; } | sort > "$LOG_DIR/summary.log.part"
	if [ "$(id -u)" = 0 ]; then chown root:adm "$LOG_DIR/summary.log.part"; fi
	mv "$LOG_DIR/summary.log.part" "$LOG_DIR/summary.log"
	echo "$line"
fi
