#!/bin/bash
# sonic-db-init.sh - Initialize SONiC DB state after database container starts.
# CONFIG_DB is loaded by database.sh, or on first boot by config-setup.service.

set -e

SONIC_VERSION_YML="/etc/sonic/sonic_version.yml"
REDIS_WAIT_TIMEOUT=30
SONIC_DB_CLI=${SONIC_DB_CLI:-/usr/bin/sonic-db-cli}

log() {
    echo "[sonic-db-init] $*"
}

wait_for_redis() {
    local timeout=$REDIS_WAIT_TIMEOUT

    log "Waiting for SONiC APPL_DB ..."
    while [ $timeout -gt 0 ]; do
        if [ -s /var/run/redis/sonic-db/database_config.json ] &&            "$SONIC_DB_CLI" APPL_DB PING >/dev/null 2>&1; then
            return 0
        fi
        sleep 1
        timeout=$((timeout - 1))
    done

    log "ERROR: Redis not ready after ${REDIS_WAIT_TIMEOUT}s"
    return 1
}

generate_version_file() {
    if [ -f "$SONIC_VERSION_YML" ]; then
        return 0
    fi

    local kernel_ver build_date
    kernel_ver=$(uname -r)
    build_date=$(date -u +"%Y-%m-%d %H:%M:%S")

    mkdir -p /etc/sonic
    cat > "$SONIC_VERSION_YML" << EOM
build_version: 'SONiC.$(date -u +%Y%m%d)'
sonic_os_version: '12'
debian_version: '12'
kernel_version: '${kernel_ver}'
commit_id: 'unknown'
build_date: '${build_date}'
built_by: 'yocto'
asic_type: 'marvell-prestera'
EOM
}

mark_appl_db_ready() {
    # Some CLI paths expect APPL_DB readiness; set the marker after CONFIG_DB setup.
    "$SONIC_DB_CLI" APPL_DB SET APPL_DB_INITIALIZED 1 >/dev/null 2>&1 || true
}

generate_version_file
wait_for_redis
mark_appl_db_ready
