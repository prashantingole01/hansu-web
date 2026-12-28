# Setting up the server

The website runs as one Java file (the jar, built from `main`) on an Ubuntu server, with MySQL on the same server
and Caddy in front of it for HTTPS. These are the steps in order; the files in this folder are copied to the server
as shown.

| File here | Goes on the server at |
|---|---|
| `hansu.service` | `/etc/systemd/system/hansu.service` |
| `hansu.env.example` | `/etc/hansu/hansu.env`, with the `<...>` filled in |
| `Caddyfile` | `/etc/caddy/Caddyfile`, with the client's domain in place of `example.com` |
| `backup.sh` | `/opt/hansu/backup.sh`, run every night by root's crontab |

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
   sudo mysql -e "CREATE DATABASE store; CREATE USER 'store'@'localhost' IDENTIFIED BY '<password>';
                  GRANT ALL ON store.* TO 'store'@'localhost';"
   ```

## 3. The app
5. Java, and a user for the app:
   ```sh
   sudo apt install -y openjdk-21-jre-headless
   sudo useradd --system --no-create-home --shell /usr/sbin/nologin hansu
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
10. Install Caddy from its own package source (https://caddyserver.com/docs/install, "Debian, Ubuntu"), copy the
    `Caddyfile` with the client's domain in it, and `sudo systemctl reload caddy`.

## 5. Backups
11. In Lightsail, turn on automatic snapshots for the server (one a day, the last 7 kept).
12. For a copy off the server: create a Lightsail storage bucket with versioning on, `sudo apt install -y rclone`,
    and connect it with `sudo rclone config` (type "s3", provider "AWS", the bucket's access key). Then install
    `backup.sh` as its first lines say, and run it once by hand to check it.

## 6. Monitoring and Google
13. Two uptime monitors (UptimeRobot or similar, every 5 minutes, alerts to you and the client):
    `https://<domain>/actuator/health` (the site) and `https://<domain>/actuator/attacks` (blocks and floods; name
    it so that "down" reads as "attack").
14. Google Search Console: add the domain, verify it with the DNS record it gives, and ask it to index `/` and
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

## Restoring from a backup
```sh
sudo systemctl stop hansu
gunzip -c /var/backups/hansu/db-<date>.sql.gz | sudo mysql store      # or a copy fetched from the bucket
sudo rclone copy hansu-backup:hansu-backups/uploads /var/lib/hansu/uploads
sudo chown -R hansu:hansu /var/lib/hansu/uploads
sudo systemctl start hansu
```

## Reading the logs
- Everything: `journalctl -u hansu` (add `-f` to follow, `--since today` to narrow it down).
- What the admin changed, when and from where: `journalctl -u hansu | grep "Admin change by"`.
- Blocks, pauses, floods and refused PDFs: `journalctl -u hansu -p warning`.

## Updating the app
Build the new jar from `main`, copy it to `/opt/hansu/hansucontrols.jar` as in step 6, then `sudo systemctl restart hansu`.
A restart also clears the in-memory sign-in blocks, pauses and rate-limit counts.
