#!/bin/bash
# Nightly backup of the database and the uploaded files (catalogue PDFs, logo, photos).
#
# Install:
#   sudo install -m 750 backup.sh /opt/hansu/backup.sh
#   sudo crontab -e, and add (2:30 at night; BACKUP_REMOTE as set up with rclone, see below; its messages go in the
#   day's file in /var/log/hansu/backup, next to the other logs filed by daily-logs.sh):
#     30 2 * * * BACKUP_REMOTE=hansu-backup:hansu-backups /opt/hansu/backup.sh >> /var/log/hansu/backup/$(date +\%F).log 2>&1
# It runs as root: on Ubuntu, root signs in to MySQL without a password.
#
# On the server it keeps 30 days of database copies in /var/backups/hansu. Copies on the server don't help if the
# server itself is lost, so with BACKUP_REMOTE set it also copies them, and every uploaded file, off the server with
# rclone: for example to a Lightsail storage bucket (`sudo rclone config` to connect it). Turn on the bucket's
# versioning, so that a copy gone wrong, or a file deleted by mistake, never replaces the older ones. It doesn't stop
# someone who broke into the server: the bucket's access key, kept on the server for rclone, can delete old versions
# too. Against that, Lightsail's automatic snapshots are the separate safety net: nothing on the server can delete
# them. How to restore: README.md.
set -euo pipefail

BACKUP_DIR=${BACKUP_DIR:-/var/backups/hansu}
UPLOADS_DIR=${UPLOADS_DIR:-/var/lib/hansu/uploads}
BACKUP_REMOTE=${BACKUP_REMOTE:-}
KEEP_DAYS=${KEEP_DAYS:-30}
DATABASE=${DATABASE:-catalogue}

stamp=$(date +%F)
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
trap 'rm -f "$BACKUP_DIR/db-$stamp.sql.gz.part"' EXIT

# The database: one consistent copy, taken without stopping the site. Written under a temporary name first, so a
# failed run never leaves a broken file that looks like a good one.
mysqldump --single-transaction --no-tablespaces "$DATABASE" | gzip > "$BACKUP_DIR/db-$stamp.sql.gz.part"
mv "$BACKUP_DIR/db-$stamp.sql.gz.part" "$BACKUP_DIR/db-$stamp.sql.gz"
find "$BACKUP_DIR" -name 'db-*.sql.gz' -mtime +"$KEEP_DAYS" -delete

if [ -n "$BACKUP_REMOTE" ]; then
	rclone copy "$BACKUP_DIR" "$BACKUP_REMOTE/database"
	# A stored file never changes (each has its own random name), so only new ones are copied. Files deleted on the
	# site stay in the backup.
	rclone copy "$UPLOADS_DIR" "$BACKUP_REMOTE/uploads"
	echo "$(date '+%F %T') backup done: db-$stamp.sql.gz, copied to $BACKUP_REMOTE"
else
	echo "$(date '+%F %T') backup done: db-$stamp.sql.gz. WARNING: BACKUP_REMOTE isn't set, so nothing left the server"
fi
