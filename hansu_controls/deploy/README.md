# Setting up the server

The website runs as one Java file (the jar, built from `main`) on an Ubuntu server, with MySQL on the same server
and Caddy in front of it for HTTPS. These are the steps in order; the files in this folder are copied to the server
as shown.

| File here | Goes on the server at |
|---|---|
| `hansu.service` | `/etc/systemd/system/hansu.service` |
| `hansu.env.example` | `/etc/hansu/hansu.env`, with the `<...>` filled in |
| `Caddyfile` | `/etc/caddy/Caddyfile`, with the client's domain in place of `example.com` |
| `Caddyfile.preview` | `/etc/caddy/Caddyfile` instead, only while showing the site on the static IP, before the domain points at the server |
| `backup.sh` | `/opt/hansu/backup.sh`, run every night by root's crontab |
| `daily-logs.sh` | `/opt/hansu/daily-logs.sh`, run every night by root's crontab |
| `hansu-logs` | `/usr/local/bin/hansu-logs`, the command for reading the logs |

## 1. The server
1. Lightsail, region Mumbai, an Ubuntu LTS image, the 2 GB RAM plan, with your SSH key. Attach a static IP.
2. Lightsail firewall (IPv4 and IPv6): only ports 22, 80 and 443; port 22 only from your own IP address.
3. Update, and check that password login is off and security updates install themselves:
   ```sh
   sudo apt update && sudo apt upgrade -y
   grep -i '^PasswordAuthentication' /etc/ssh/sshd_config /etc/ssh/sshd_config.d/*   # should say no
   sudo dpkg-reconfigure -plow unattended-upgrades                                    # answer Yes
   sudo timedatectl set-timezone Asia/Kolkata
   ```

## 2. MySQL
4. Install it; it listens only on the server itself (`bind-address = 127.0.0.1`, the default). Then create the
   database and its user, with a long random password:
   ```sh
   sudo apt install -y mysql-server
   sudo mysql_secure_installation
   sudo mysql -e "CREATE DATABASE catalogue; CREATE USER 'hansu-store'@'localhost' IDENTIFIED BY '<password>';
                  GRANT ALL ON catalogue.* TO 'hansu-store'@'localhost';"
   ```

## 3. The app
5. Java, and a user for the app:
   ```sh
   sudo apt install -y openjdk-21-jre-headless
   sudo useradd --system --no-create-home --shell /usr/sbin/nologin hansu-user
   ```
6. On your own computer, build the jar from `main` (never from `unpaid-extras`) and copy it over:
   ```sh
   cd hansu_service && ./mvnw -Pwebsite package
   scp target/hansucontrols.jar ubuntu@<server>:
   ```
   On the server: `sudo install -d /opt/hansu && sudo install -m 644 ~/hansucontrols.jar /opt/hansu/hansucontrols.jar`
7. The settings: copy `hansu.env.example` as its first lines say, and fill it in.
8. The service: copy `hansu.service`, then start it and watch the first start:
   ```sh
   sudo systemctl daemon-reload && sudo systemctl enable --now hansu
   journalctl -u hansu -f
   ```
   The log says "Created the admin user '...'": check the username is the one you chose. Then delete the
   `ADMIN_PASSWORD` line from `/etc/hansu/hansu.env`.

## 4. HTTPS
9. At the domain's registrar, point the A records of the domain and of `www` at the static IP.
   To show the client the site first, leave the domain alone for now and, in step 10, install `Caddyfile.preview`
   instead of `Caddyfile`, as its first lines say: the site is then at `https://<static IP>`, with a real
   certificate. At go-live, come back to steps 9 and 10.
10. Install Caddy from its own package source (https://caddyserver.com/docs/install, "Debian, Ubuntu"), copy the
    `Caddyfile` with the client's domain in it, and `sudo systemctl reload caddy`.

## 5. Logs, by day
11. One folder for the logs, one sub-folder per source and one file per day, kept 90 days (see "Reading the logs"
    below). Before the backup in step 13, since its log goes in there too:
    ```sh
    sudo install -d -m 750 -o root -g adm /var/log/hansu /var/log/hansu/{app,caddy,backup,mysql}
    # MySQL's error log in India time, so its days match the others: add under [mysqld], then restart MySQL
    echo "log_timestamps = SYSTEM" | sudo tee -a /etc/mysql/mysql.conf.d/mysqld.cnf && sudo systemctl restart mysql
    # The system journal holds the visitor log too: keep it no longer than the 90 days either
    sudo mkdir -p /etc/systemd/journald.conf.d
    printf '[Journal]\nMaxRetentionSec=90day\n' | sudo tee /etc/systemd/journald.conf.d/hansu.conf
    sudo systemctl restart systemd-journald
    ```
    Then the log command and the nightly filing (both need jq):
    ```sh
    sudo apt install -y jq
    sudo install -m 755 hansu-logs /usr/local/bin/hansu-logs
    sudo install -m 750 daily-logs.sh /opt/hansu/daily-logs.sh
    sudo crontab -e     # add: 15 0 * * * systemd-cat -t hansu-logs /opt/hansu/daily-logs.sh
    sudo /opt/hansu/daily-logs.sh    # once by hand, to check it
    ```

## 6. Backups
12. In Lightsail, turn on automatic snapshots for the server (one a day, the last 7 kept).
13. For a copy off the server: create a Lightsail storage bucket with versioning on, `sudo apt install -y rclone`,
    and connect it with `sudo rclone config` (type "s3", provider "AWS", the bucket's access key). Then install
    `backup.sh` as its first lines say, and run it once by hand to check it.

## 7. Monitoring and Google
14. Two uptime monitors (UptimeRobot or similar, every 5 minutes, alerts to you and the client):
    `https://<domain>/actuator/health` (the site) and `https://<domain>/actuator/attacks` (blocks and floods; name
    it so that "down" reads as "attack").
15. Two Lightsail alarms on the server, so its own health is watched too (free). First, in Lightsail under Account
    → Notification contacts, add the email addresses that should hear (yours and the client's) and confirm each one.
    Then on the server's Metrics tab:

    | Metric | Alarm when | What it means |
    |---|---|---|
    | Burst capacity (percentage) | at or below 20%, for 2 checks in a row (10 minutes) | The server is busier than its plan handles comfortably: time for the next size up (snapshot, new server from it, move the static IP) |
    | Status check failures (any) | 1 or more, for 1 check (5 minutes) | The server or the machine under it is unhealthy: Lightsail usually recovers it; if not, stop and start the server |

    In each alarm's advanced settings, also notify on "OK", so you hear when it's over too. Memory isn't a Lightsail
    metric: `free -h` on the server shows it, and `hansu-logs problems` shows the app restarting if it ever runs out.
16. Google Search Console: add the domain, verify it with the DNS record it gives, and ask it to index `/` and
    `/catalogues`.

## Checks before handover
| Check | Expected |
|---|---|
| `http://<domain>` | Redirects to `https://`, with a valid padlock |
| `curl -sI https://<domain> \| grep -i strict-transport` | The Strict-Transport-Security header |
| `curl -m 5 http://<IP>:8080` and `curl -m 5 http://<IP>:3306`, from your computer | Both time out |
| `ssh -o PubkeyAuthentication=no ubuntu@<IP>` | Refused |
| 5 wrong passwords from a phone on mobile data | The phone is blocked; your computer still signs in |
| `https://<domain>/actuator/attacks` and `/actuator/env` | `{"status":"CLEAR"}`, and 401 |
| A restore (below), once | The site comes back with its catalogues and photos |
| Lightsail → the server's Metrics tab | Both alarms (burst capacity, status check) set, and in OK |
| The morning after setup: `sudo hansu-logs check` | "All good"; any ✗ line says what to fix |

## Restoring from a backup
```sh
sudo systemctl stop hansu
gunzip -c /var/backups/hansu/db-<date>.sql.gz | sudo mysql catalogue  # or a copy fetched from the bucket
sudo rclone copy hansu-backup:hansu-backups/uploads /var/lib/hansu/uploads
sudo chown -R hansu-user:hansu-user /var/lib/hansu/uploads
sudo systemctl start hansu
```

## Reading the logs
Each night `daily-logs.sh` files the day that ended in `/var/log/hansu`, one file per source and day. Yesterday's
file is plain text; older days are compressed (read them with `zcat` or `zless`); days older than 90 are deleted.

| Folder | What's in it |
|---|---|
| `/var/log/hansu/app/` | The Java app: admin changes, blocks, pauses, floods, refused PDFs, errors |
| `/var/log/hansu/caddy/` | Every visitor request (time, address, page, answer, user agent; passwords and cookies blanked), certificates, Caddy errors |
| `/var/log/hansu/backup/` | The nightly backup: done, or what failed |
| `/var/log/hansu/mysql/` | MySQL errors |

`hansu-logs` reads them all the same way, for any day or for today (which isn't filed until midnight), with the
compressed days handled for you. A day is `2026-12-28`, `today` or `yesterday`.

| Command | Shows |
|---|---|
| `hansu-logs summary yesterday` | One line: visitors, requests, 404s, 429s, server errors, admin changes, warnings, app restarts, MySQL errors, backup, free disk |
| `hansu-logs history` | That line for each of the last 30 days (kept in `/var/log/hansu/summary.log`, counts only, kept for good) |
| `hansu-logs problems [day]` | Warnings and errors from all four, app or Caddy restarts and crashes, addresses refused with 429 |
| `hansu-logs show caddy [day]` | Visitor requests as short lines (`--raw` for Caddy's full lines); `show app`, `show backup`, `show mysql` likewise |
| `hansu-logs visitor 203.0.113.5 [days]` | One visitor's requests and any app lines about them, in time order (default 7 days) |
| `hansu-logs admin [days]` | What the admin changed, when and from where (default 30 days) |
| `sudo hansu-logs activity [days]` | The admin activity table in the database: every add, change and delete, refused ones too with the reason, and each field's old → new value (default 30 days, kept for a year) |
| `hansu-logs follow` | Live, as it happens: the app and Caddy together (or `follow app`, `follow caddy`, `follow mysql`) |
| `sudo hansu-logs check` | Checks the log and backup setup: folders, cron lines, retention, MySQL time, yesterday filed, last backup, disk |

The activity table can also be read straight from MySQL (times are UTC there):
`sudo mysql catalogue -e "SELECT happened_at, username, action, target, target_name, outcome, reason, changes FROM admin_activity ORDER BY id DESC LIMIT 20;"`

The files are plain text too: `zless /var/log/hansu/app/2026-12-28.log.gz`. The filing job's own messages:
`journalctl -t hansu-logs`.

## Updating the app
Build the new jar from `main`, copy it to `/opt/hansu/hansucontrols.jar` as in step 6, then `sudo systemctl restart hansu`.
A restart also clears the in-memory sign-in blocks, pauses and rate-limit counts.
