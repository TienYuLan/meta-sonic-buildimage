#!/usr/bin/env bash
#Generate supervisord.conf based on device metadata
mkdir -p /etc/supervisor/conf.d/

# Try live DB first (10-second timeout), fall back to config_db.json
if timeout 10 sonic-cfggen -d \
       -a "{\"namespace_id\":\"$NAMESPACE_ID\"}" \
       -t /usr/share/sonic/templates/supervisord.conf.j2 \
       > /etc/supervisor/conf.d/supervisord.conf 2>/dev/null; then
    echo "[lldp] Generated supervisord.conf from DB"
else
    echo "[lldp] sonic-cfggen -d timed out, falling back to config_db.json"
    sonic-cfggen -j /etc/sonic/config_db.json \
        -a "{\"namespace_id\":\"$NAMESPACE_ID\"}" \
        -t /usr/share/sonic/templates/supervisord.conf.j2 \
        > /etc/supervisor/conf.d/supervisord.conf 2>/dev/null || true
fi

exec /usr/local/bin/supervisord
