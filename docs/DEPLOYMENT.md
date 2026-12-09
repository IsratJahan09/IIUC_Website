# Deployment, backup and operations

## Server checklist

1. Ubuntu 22.04/24.04 (or similar), Java 21 (Temurin), MySQL 8 (or a managed MySQL), Nginx.
2. Create a database user with rights on the `iiuc_ums` database only.
3. Build: `mvn clean verify` then `mvn -DskipTests package` → `target/iiuc-ums-*.jar`.
4. Create `/etc/iiuc-ums/env` (owner root, mode 600) with every variable from `.env.example`
   (`SPRING_PROFILES_ACTIVE=prod`, strong `DB_PASSWORD`, `UMS_OTP_SECRET`, `UMS_REMEMBER_ME_KEY`,
   `MAIL_*`, `UMS_BASE_URL=https://ums.example.edu.bd`, `UMS_UPLOAD_DIR=/var/lib/iiuc-ums/uploads`).
5. systemd service:
   ```ini
   [Unit]
   Description=IIUC UMS
   After=network.target mysql.service
   [Service]
   User=ums
   EnvironmentFile=/etc/iiuc-ums/env
   ExecStart=/usr/bin/java -Xms256m -Xmx1g -jar /opt/iiuc-ums/iiuc-ums.jar
   Restart=on-failure
   [Install]
   WantedBy=multi-user.target
   ```
6. Nginx with HTTPS (Let's Encrypt) in front, proxying to `127.0.0.1:8080`, with
   `client_max_body_size 12m;` and `proxy_set_header X-Forwarded-Proto $scheme;`.
   The `prod` profile trusts forwarded headers and sets secure cookies.
7. Firewall: only 80/443 (and SSH) open; MySQL not reachable from the internet.
8. First start: create the first admin at `/setup`, then remove `UMS_SETUP_TOKEN`.

## Backups (both are needed)

- **Database**, nightly, keep 14+ days, copy off the server:
  `mysqldump --single-transaction --routines -u backup -p iiuc_ums | gzip > /backup/ums-$(date +%F).sql.gz`
- **Uploaded files**: `rsync -a /var/lib/iiuc-ums/uploads/ backup-host:/backup/ums-uploads/`
- Test a restore every term on a separate machine: `gunzip < file.sql.gz | mysql iiuc_ums_restore`.

## Upgrades

Back up first, stop the service, replace the jar, start. Flyway applies new migrations automatically;
never edit an applied migration. Watch the log: `journalctl -u iiuc-ums -f`.

## Before going live (must be done)

- Run the full test suite on the real build and fix failures.
- Penetration test / security review (OWASP ASVS level 1 at least).
- Load test registration day (many students at the same minute).
- Move rate limits to a shared store if more than one server is used.
- Decide data-retention and privacy rules for student data with the university.
