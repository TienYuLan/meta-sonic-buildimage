#!/bin/bash
# SONiC database container control script

set -eu

NAME=database
IMAGE=${IMAGE_DATABASE:-docker-database:latest}
CONTAINER_NAME=${NAME}
SONIC_CFGGEN=${SONIC_CFGGEN:-/usr/bin/sonic-cfggen}
REDIS_CLI=${REDIS_CLI:-/usr/bin/redis-cli}
SONIC_DB_CLI=${SONIC_DB_CLI:-/usr/bin/sonic-db-cli}
REDIS_SOCK=${REDIS_SOCK:-/var/run/redis/redis.sock}
SONIC_DB_CONFIG=/var/run/redis/sonic-db/database_config.json
CONFIG_DB_JSON=/etc/sonic/config_db.json

log_info() {
    echo "[$NAME] $*"
}

getBootType() {
    case "$(cat /proc/cmdline)" in
        *SONIC_BOOT_TYPE=warm*) echo "warm" ;;
        *SONIC_BOOT_TYPE=fastfast*) echo "fastfast" ;;
        *SONIC_BOOT_TYPE=express*) echo "express" ;;
        *SONIC_BOOT_TYPE=fast*|*fast-reboot*) echo "fast" ;;
        *) echo "cold" ;;
    esac
}

preStartAction() {
    local warm_dir=/host/warmboot
    local boot_type
    boot_type=$(getBootType)

    if [[ ("$boot_type" == "warm" || "$boot_type" == "fastfast" || "$boot_type" == "express" || "$boot_type" == "fast") && -f $warm_dir/dump.rdb ]]; then
        log_info "Loading redis state from warm boot"
        docker cp "$warm_dir/dump.rdb" "${CONTAINER_NAME}:/var/lib/redis/dump.rdb" 2>/dev/null || true
    else
        log_info "Initializing redis for cold boot"
        : > /tmp/dump.rdb
        docker cp /tmp/dump.rdb "${CONTAINER_NAME}:/var/lib/redis/" 2>/dev/null || true
        docker cp /tmp/dump.rdb "${CONTAINER_NAME}:/var/lib/redis_bmp/" 2>/dev/null || true
        rm -f /tmp/dump.rdb
    fi
}

postStartAction() {
    local warm_dir=/host/warmboot
    local boot_type
    boot_type=$(getBootType)

    # Upstream docker_image_ctl.j2 ebtables_config (single ASIC). A failure is
    # logged and does not stop the database service, as upstream.
    ebtables-restore < /etc/ebtables.filter.cfg || \
        log_info "ERROR: ebtables-restore /etc/ebtables.filter.cfg failed"

    log_info "Waiting for SONiC Redis and database configuration..."
    local timeout=60
    until [ -s "$SONIC_DB_CONFIG" ] &&           $SONIC_DB_CLI APPL_DB PING >/dev/null 2>&1; do
        sleep 1
        timeout=$((timeout - 1))
        if [ $timeout -le 0 ]; then
            log_info "ERROR: SONiC Redis/APPL_DB not ready after 60s"
            return 1
        fi
    done

    if [[ ("$boot_type" == "warm" || "$boot_type" == "fastfast" || "$boot_type" == "express" || "$boot_type" == "fast") && -f $warm_dir/dump.rdb ]]; then
        log_info "Warm boot: retaining existing DB state"
        $SONIC_DB_CLI CONFIG_DB SET "CONFIG_DB_INITIALIZED" "1" || true
    else
        $SONIC_DB_CLI CONFIG_DB SET "CONFIG_DB_INITIALIZED" "0" || true

        if [ -r "$CONFIG_DB_JSON" ]; then
            log_info "Loading $CONFIG_DB_JSON into Redis..."
            if [ -r /etc/sonic/init_cfg.json ]; then
                $SONIC_CFGGEN -j /etc/sonic/init_cfg.json -j "$CONFIG_DB_JSON" --write-to-db
            else
                $SONIC_CFGGEN -j "$CONFIG_DB_JSON" --write-to-db
            fi
            log_info "config_db.json loaded."
        else
            # First boot: config-setup.service generates and loads it.
            log_info "No $CONFIG_DB_JSON found, skipping load."
        fi

        $SONIC_DB_CLI CONFIG_DB SET "CONFIG_DB_INITIALIZED" "1" || true
        log_info "CONFIG_DB_INITIALIZED set to 1."
    fi

    if [ -x /usr/bin/sonic-db-init.sh ]; then
        /usr/bin/sonic-db-init.sh || log_info "WARN: sonic-db-init.sh failed"
    else
        $SONIC_DB_CLI APPL_DB SET "APPL_DB_INITIALIZED" "1" >/dev/null 2>&1 || true
    fi
}

link_namespace() {
    mkdir -p /var/run/netns
    local pid
    pid="$(docker inspect -f '{{.State.Pid}}' "${CONTAINER_NAME}" 2>/dev/null || echo "")"
    [ -n "$pid" ] || return 1
    ln -sf "/proc/$pid/ns/net" "/var/run/netns/${NAME}" 2>/dev/null || true
}

create_if_missing() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        return 0
    fi

    log_info "Creating new database container"
    docker create -t \
        --log-opt max-size=2M --log-opt max-file=5 \
        --security-opt apparmor=unconfined \
        --security-opt "systempaths=unconfined" \
        --net=host \
        --uts=host \
        -e RUNTIME_OWNER=local \
        -e CONTAINER_NAME="${NAME}" \
        -e SYSLOG_TARGET_IP=127.0.0.1 \
        -e DEV= \
        -e NAMESPACE_ID= \
        -v /etc/sonic:/etc/sonic:ro \
        -v /etc/localtime:/etc/localtime:ro \
        -v /usr/share/sonic/platform:/usr/share/sonic/platform:ro \
        -v /usr/share/sonic/templates/rsyslog-container.conf.j2:/usr/share/sonic/templates/rsyslog-container.conf.j2:ro \
        -v /var/run/redis:/var/run/redis:rw \
        -v /var/run/redis-chassis:/var/run/redis-chassis:ro \
        -v /host/warmboot:/var/warmboot:rw \
        --tmpfs /var/log/supervisor:rw \
        --name "${CONTAINER_NAME}" \
        "${IMAGE}" >/dev/null
}

check_container() {
    docker inspect "${CONTAINER_NAME}" >/dev/null 2>&1
}

start() {
    create_if_missing
    preStartAction

    if check_container; then
        if docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
            log_info "Container already running"
        else
            log_info "Starting existing container"
            docker start "${CONTAINER_NAME}" >/dev/null || true
        fi
    fi

    link_namespace || true
    postStartAction
}

wait_ctr() {
    log_info "Waiting for container"
    docker wait "${CONTAINER_NAME}" 2>/dev/null || true
}

stop() {
    if docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        log_info "Stopping container"
        docker stop "${CONTAINER_NAME}" >/dev/null || true
    fi

    [ -L "/var/run/netns/${NAME}" ] && rm -f "/var/run/netns/${NAME}"
}

kill_ctr() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        log_info "Killing container"
        docker rm -f "${CONTAINER_NAME}" >/dev/null || true
    fi

    [ -L "/var/run/netns/${NAME}" ] && rm -f "/var/run/netns/${NAME}"
}

case "${1:-}" in
    start) start ;;
    wait) wait_ctr ;;
    stop) stop ;;
    kill) kill_ctr ;;
    *)
        echo "Usage: $0 {start|wait|stop|kill}" >&2
        exit 1
        ;;
esac
