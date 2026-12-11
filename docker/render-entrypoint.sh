#!/bin/sh
set -eu

# Render's free web service has no persistent disk. This local database is for
# a public preview only; production must use a separate managed MySQL service.
: "${DB_PASSWORD:?Set DB_PASSWORD in the Render service environment}"

app_db_user=ums_user
db_password_hex="$(printf '%s' "$DB_PASSWORD" | od -An -tx1 | tr -d ' \n')"
if [ -z "$db_password_hex" ]; then
    echo "DB_PASSWORD must not be empty" >&2
    exit 1
fi

service mariadb start
ready=0
attempt=0
while [ "$attempt" -lt 30 ]; do
    if mariadb-admin --protocol=socket ping --silent >/dev/null 2>&1; then
        ready=1
        break
    fi
    attempt=$((attempt + 1))
    sleep 1
done
if [ "$ready" -ne 1 ]; then
    echo "MariaDB did not become ready" >&2
    exit 1
fi

# Hex encoding keeps arbitrary provider-generated passwords out of SQL syntax.
mariadb --protocol=socket -uroot <<SQL
CREATE DATABASE IF NOT EXISTS iiuc_ums CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @app_password = CONVERT(UNHEX('${db_password_hex}') USING utf8mb4);
SET @create_user = CONCAT("CREATE USER IF NOT EXISTS '${app_db_user}'@'%' IDENTIFIED BY ", QUOTE(@app_password));
PREPARE create_user FROM @create_user;
EXECUTE create_user;
DEALLOCATE PREPARE create_user;
SET @alter_user = CONCAT("ALTER USER '${app_db_user}'@'%' IDENTIFIED BY ", QUOTE(@app_password));
PREPARE alter_user FROM @alter_user;
EXECUTE alter_user;
DEALLOCATE PREPARE alter_user;
GRANT ALL PRIVILEGES ON iiuc_ums.* TO '${app_db_user}'@'%';
SQL

export DB_URL='jdbc:mysql://127.0.0.1:3306/iiuc_ums?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8'
export DB_USERNAME="$app_db_user"
export SPRING_PROFILES_ACTIVE='prod'

exec java -jar /app/app.jar
