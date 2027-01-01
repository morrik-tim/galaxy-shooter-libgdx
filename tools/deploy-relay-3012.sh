#!/bin/sh
set -eu
test -z "$(ss -Htn state established '( sport = :443 )')" || { echo 'Active connections: deployment blocked'; exit 1; }
backup=/var/backups/galaxy-relay-3012-final
mkdir -m 700 "$backup"
cp -a /opt/galaxy "$backup/config-and-code"
cp -a /etc/systemd/system/galaxy-relay.service "$backup/"
cp -a /var/lib/galaxy-relay "$backup/data"
python3 -c 'import ast; ast.parse(open("/tmp/galaxy-relay-3012.py").read())'
test -z "$(ss -Htn state established '( sport = :443 )')" || { echo 'New connections: deployment blocked'; exit 1; }
systemctl stop galaxy-relay
install -m 644 /tmp/galaxy-relay-3012.py /opt/galaxy/relay.py
systemctl start galaxy-relay
sleep 2
if ! systemctl is-active --quiet galaxy-relay; then
    cp -a "$backup/config-and-code/relay.py" /opt/galaxy/relay.py
    systemctl restart galaxy-relay
    echo 'Rolled back relay'
    exit 1
fi
sha256sum /opt/galaxy/relay.py
systemctl is-active galaxy-relay
