#!/bin/bash
# SONiC swss container control script

set -eu

NAME=swss
IMAGE=${IMAGE_SWSS:-docker-orchagent:latest}
CONTAINER_NAME=${NAME}
DEBUGLOG="/tmp/swss-syncd-debug.log"
LOCKFILE="/tmp/swss-syncd-lock"

log_info() {
    echo "[$NAME] $*"
}

debug() {
    logger -t "$NAME" -- "$*" 2>/dev/null || true
    echo "$(date) - $*" >> "$DEBUGLOG" 2>/dev/null || true
}

# Shares LOCKFILE with syncd.sh so swss and syncd state changes are serialized.
lock_state_change() {
    exec {LOCKFD}>"$LOCKFILE"
    flock -x "$LOCKFD"
}

check_warm_boot() {
    local sys svc
    sys=$(sonic-db-cli STATE_DB hget "WARM_RESTART_ENABLE_TABLE|system" enable 2>/dev/null || true)
    svc=$(sonic-db-cli STATE_DB hget "WARM_RESTART_ENABLE_TABLE|${NAME}" enable 2>/dev/null || true)
    [ "$sys" = "true" ] || [ "$svc" = "true" ]
}

check_fast_boot() {
    [ "$(sonic-db-cli STATE_DB hget "FAST_RESTART_ENABLE_TABLE|system" enable 2>/dev/null || true)" = "true" ]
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

wait_for_config_db() {
    # Wait until DB and metadata are populated, not just Redis process up.
    local timeout=120
    local cfg_init=""
    local appl_init=""
    local hwsku=""

    while [ "$timeout" -gt 0 ]; do
        cfg_init="$(sonic-db-cli CONFIG_DB GET CONFIG_DB_INITIALIZED 2>/dev/null || true)"
        appl_init="$(sonic-db-cli APPL_DB GET APPL_DB_INITIALIZED 2>/dev/null || true)"
        hwsku="$(sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' hwsku 2>/dev/null || true)"

        if echo "$cfg_init" | grep -qx '"1"\|1' && \
           echo "$appl_init" | grep -qx '"1"\|1' && \
           [ -n "$hwsku" ] && [ "$hwsku" != "(nil)" ] && [ "$hwsku" != "None" ]; then
            return 0
        fi

        sleep 1
        timeout=$((timeout - 1))
    done

    log_info "Timed out waiting DB readiness: CONFIG_DB_INITIALIZED='${cfg_init}' APPL_DB_INITIALIZED='${appl_init}' HWSKU='${hwsku}'"
    return 1
}

preStartAction() {
    local boot_type
    boot_type=$(getBootType)
    log_info "Pre-start actions for swss (boot type: $boot_type)"

    if [ ! -f /etc/sonic/asic_table.json ] && [ -f /usr/share/sonic/templates/asic_table.j2 ]; then
        log_info "Generating asic_table.json"
        sonic-cfggen -d -t /usr/share/sonic/templates/asic_table.j2 > /etc/sonic/asic_table.json 2>/dev/null || true
    fi
}

postStartAction() {
    log_info "Post-start actions for swss"
    # Signal swssconfig inside the container to proceed with JSON config loading
    docker exec "${CONTAINER_NAME}" touch /ready 2>/dev/null || \
        log_info "WARN: could not touch /ready in ${CONTAINER_NAME}"
}

wait_for_supervisor_socket() {
    local timeout="${1:-180}"
    local elapsed=0

    while [ "$elapsed" -lt "$timeout" ]; do
        if ! check_container; then
            sleep 1
            elapsed=$((elapsed + 1))
            continue
        fi

        if docker inspect -f '{{.State.Running}}' "${CONTAINER_NAME}" 2>/dev/null | grep -qx 'true'; then
            if docker exec "${CONTAINER_NAME}" sh -c '[ -S /var/run/supervisor.sock ]' >/dev/null 2>&1; then
                log_info "Supervisor socket is ready"
                return 0
            fi
        fi

        sleep 1
        elapsed=$((elapsed + 1))
    done

    log_info "Supervisor socket not ready yet in ${CONTAINER_NAME}; continuing"
    return 0
}

create_if_missing() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        return 0
    fi

    local platform_dir=/usr/share/sonic/platform
    if [ -f "$platform_dir/default_sku" ] && [ ! -e /usr/share/sonic/hwsku ]; then
        local hwsku
        hwsku=$(awk 'NF {print $1; exit}' "$platform_dir/default_sku")
        if [ -n "$hwsku" ] && [ -d "$platform_dir/$hwsku" ]; then
            ln -sfn "$platform_dir/$hwsku" /usr/share/sonic/hwsku
        fi
    fi

    log_info "Creating new swss container"
    docker create -t \
        --log-opt max-size=2M --log-opt max-file=5 \
        --cap-add=NET_ADMIN \
        --security-opt apparmor=unconfined \
        --security-opt "systempaths=unconfined" \
        --net=container:database \
        --uts=host \
        -e RUNTIME_OWNER=local \
        -e ASIC_VENDOR=marvell-prestera \
        -e NAMESPACE_ID= \
        -e DEV= \
        -e CONTAINER_NAME="${NAME}" \
        -v /etc/network/interfaces:/etc/network/interfaces:ro \
        -v /etc/network/interfaces.d/:/etc/network/interfaces.d/:ro \
        -v /etc/localtime:/etc/localtime:ro \
        -v /host/machine.conf:/host/machine.conf:ro \
        -v /etc/sonic:/etc/sonic:ro \
        -v /var/log/swss:/var/log/swss:rw \
        -v /usr/share/sonic/hwsku:/usr/share/sonic/hwsku:ro \
        -v /usr/share/sonic/platform:/usr/share/sonic/platform:ro \
        -v /var/run/redis:/var/run/redis:rw \
        -v /var/run/redis-chassis:/var/run/redis-chassis:ro \
        --tmpfs /tmp \
        --tmpfs /var/tmp \
        --name "${CONTAINER_NAME}" \
        "${IMAGE}" >/dev/null
}

check_container() {
    docker inspect "${CONTAINER_NAME}" >/dev/null 2>&1
}

start() {
    if ! wait_for_config_db; then
        log_info "ERROR: database/config not ready, aborting swss start"
        return 1
    fi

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

    if ! wait_for_supervisor_socket; then
        log_info "ERROR: supervisor socket not ready after swss start"
        return 1
    fi

    postStartAction
}

wait_ctr() {
    log_info "Waiting for swss container"
    docker wait "${CONTAINER_NAME}" 2>/dev/null || true
}

stop() {
    debug "Stopping swss service..."
    lock_state_change

    local warm=false fast=false
    check_warm_boot && warm=true
    check_fast_boot && fast=true
    debug "Warm boot flag: swss ${warm}."
    debug "Fast boot flag: swss ${fast}."

    if [ "$warm" = false ] && [ "$fast" = false ]; then
        if docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
            if [ "${ENABLE_ASAN:-n}" = "y" ]; then
                log_info "Stopping swss container (ASAN enabled, timeout: 60s)"
                docker stop -t 60 "${CONTAINER_NAME}" >/dev/null || true
            else
                log_info "Stopping swss container"
                docker stop "${CONTAINER_NAME}" >/dev/null || true
            fi
        fi
        debug "Stopped swss service..."
        sonic-db-cli APPL_DB DEL PORT_TABLE:PortInitDone >/dev/null 2>&1 || true
        debug "Cleared PortInitDone from APPL_DB for swss..."
    else
        # Warm/fast reboot: kill rather than stop so the state is left for the new instance.
        debug "Killing Docker swss..."
        docker kill "${CONTAINER_NAME}" >/dev/null 2>&1 || debug "Docker swss is not running ($?) ..."
    fi

    # Only a fast-reboot can legitimately leave this flag set; otherwise clear it
    # so a later swss start does not try to fast-boot.
    if [ "$fast" = false ]; then
        debug "Clearing FAST_RESTART_ENABLE_TABLE flag..."
        sonic-db-cli STATE_DB hset "FAST_RESTART_ENABLE_TABLE|system" "enable" "false" >/dev/null 2>&1 || true
    fi
}

kill_ctr() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        log_info "Killing swss container"
        docker rm -f "${CONTAINER_NAME}" >/dev/null || true
    fi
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
