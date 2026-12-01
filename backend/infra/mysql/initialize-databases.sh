#!/bin/sh
set -eu

mysql_user=$(printf '%s' "$MYSQL_USER" | sed "s/'/''/g")
mysql_password=$(printf '%s' "$MYSQL_PASSWORD" | sed "s/'/''/g")

MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=SOCKET \
    --socket=/var/run/mysqld/mysqld.sock --user=root <<SQL
SET SESSION sql_mode = 'NO_BACKSLASH_ESCAPES';

CREATE DATABASE IF NOT EXISTS \`FutaBus_AuthDb\` CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS \`futabus_transport_service\` CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS \`booking_db\` CHARACTER SET utf8mb4;

CREATE USER IF NOT EXISTS '$mysql_user'@'%' IDENTIFIED BY '$mysql_password';
GRANT ALL PRIVILEGES ON \`FutaBus\\_AuthDb\`.* TO '$mysql_user'@'%';
GRANT ALL PRIVILEGES ON \`futabus\\_transport\\_service\`.* TO '$mysql_user'@'%';
GRANT ALL PRIVILEGES ON \`booking\\_db\`.* TO '$mysql_user'@'%';
SQL

for database in FutaBus_AuthDb futabus_transport_service booking_db; do
    MYSQL_PWD="$MYSQL_PASSWORD" mysql --protocol=TCP --host=mysql \
        --user="$MYSQL_USER" --database="$database" --execute='SELECT 1' >/dev/null
done

printf '%s\n' 'MySQL đã sẵn sàng cho Auth, Transport và Booking.'
