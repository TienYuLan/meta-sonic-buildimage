#!/bin/bash
# SONiC syncd container control script

set -eu

NAME=syncd
IMAGE=${IMAGE_SYNCD:-docker-syncd-mrvl-prestera:latest}
CONTAINER_NAME=${NAME}
DEBUGLOG="/tmp/swss-syncd-debug.log"
LOCKFILE="/tmp/swss-syncd-lock"
WARM_MARKER=/host/warmboot/warm-starting

log_info() {
    echo "[$NAME] $*"
}

debug() {
    logger -t "$NAME" -- "$*" 2>/dev/null || true
    echo "$(date) - $*" >> "$DEBUGLOG" 2>/dev/null || true
}

# Lock is released when this process exits.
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
    # Use the official SONiC DB mapping instead of hardcoded Redis DB numbers.
    local timeout=90
    local cfg_init
    while [ "$timeout" -gt 0 ]; do
        cfg_init="$(sonic-db-cli CONFIG_DB GET CONFIG_DB_INITIALIZED 2>/dev/null || true)"
        if [ "$cfg_init" = "1" ] || [ "$cfg_init" = '"1"' ]; then
            return 0
        fi
        sleep 1
        timeout=$((timeout - 1))
    done
    return 1
}

preStartAction() {
    local warm_dir=/host/warmboot
    local boot_type
    boot_type=$(getBootType)

    log_info "Pre-start actions for syncd (boot type: $boot_type)"

    if [[ ("$boot_type" == "warm" || "$boot_type" == "fastfast" || "$boot_type" == "express" || "$boot_type" == "fast") ]]; then
        [ -d "$warm_dir" ] && log_info "Warm boot detected, syncd will restore SAI state"
    fi

    # Create hwsku symlink on host so it can be bind-mounted into the container.
    # Official SONiC does this via platform-init.service; we do it inline here.
    local platform_dir=/usr/share/sonic/platform
    if [ -f "$platform_dir/default_sku" ] && [ ! -L /usr/share/sonic/hwsku ]; then
        local hwsku
        hwsku=$(awk '{print $1}' "$platform_dir/default_sku" 2>/dev/null)
        if [ -n "$hwsku" ] && [ -d "$platform_dir/$hwsku" ]; then
            ln -sfn "$platform_dir/$hwsku" /usr/share/sonic/hwsku
            log_info "Created hwsku symlink -> $platform_dir/$hwsku"
        fi
    fi
}

postStartAction() {
    log_info "Post-start actions for syncd"
}

create_if_missing() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        return 0
    fi

    log_info "Creating new syncd container"
    docker create --privileged -t \
        --log-opt max-size=2M --log-opt max-file=5 \
        --net=container:database \
        --uts=host \
        -e RUNTIME_OWNER=local \
        -e CONTAINER_NAME="${NAME}" \
        -e ASIC_VENDOR=marvell-prestera \
        -v /host/machine.conf:/host/machine.conf:ro \
        -v /etc/sonic:/etc/sonic:ro \
        -v /host/warmboot:/var/warmboot:rw \
        -v /var/run/redis:/var/run/redis:rw \
        -v /var/run/redis-chassis:/var/run/redis-chassis:ro \
        -v /var/log/syncd:/var/log/syncd:rw \
        -v /usr/share/sonic/hwsku:/usr/share/sonic/hwsku:ro \
        -v /usr/share/sonic/platform:/usr/share/sonic/platform:ro \
        --tmpfs /tmp \
        --tmpfs /var/tmp \
        --name "${CONTAINER_NAME}" \
        "${IMAGE}" >/dev/null
}

# mvcpss.ko has no DMA driver (built as upstream does for rd98dx35xx_cn9131),
# so libsai takes its 32 MiB DMA blocks from hugepages and assumes each block
# is physically contiguous. That only holds with 32 MiB hugepages, which the
# kernel gets from installer.conf (default_hugepagesz=32M hugepages=4).
check_dma_hugepages() {
    local size_kb
    [ -e /dev/mvdma ] && return 0
    size_kb=$(awk '/^Hugepagesize:/ {print $2}' /proc/meminfo)
    if [ "${size_kb:-0}" != "32768" ]; then
        log_info "ERROR: hugepage size is ${size_kb:-unknown} kB, libsai DMA needs 32768 kB." \
            "Add the kernel parameters from /usr/share/sonic/platform/installer.conf" \
            "to the U-Boot boot command."
        return 1
    fi
}

check_container() {
    docker inspect "${CONTAINER_NAME}" >/dev/null 2>&1
}

start() {
    debug "Starting syncd service..."
    lock_state_change

    wait_for_config_db || log_info "WARN: CONFIG_DB_INITIALIZED not observed before syncd start"

    mkdir -p /host/warmboot
    if check_warm_boot; then
        debug "Warm boot flag: syncd true"
        touch "$WARM_MARKER"
    else
        debug "Warm boot flag: syncd false"
        rm -f "$WARM_MARKER"
    fi

    check_dma_hugepages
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

    postStartAction
}

wait_ctr() {
    log_info "Waiting for syncd container"
    docker wait "${CONTAINER_NAME}" 2>/dev/null || true
}

stop() {
    debug "Stopping syncd service..."
    lock_state_change

    if ! docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        return 0
    fi

    local type=cold
    if check_warm_boot; then
        type=warm
    elif check_fast_boot; then
        type=fast
    fi
    debug "Shutdown type for syncd: ${type}"

    if docker exec "${CONTAINER_NAME}" sh -c 'command -v syncd_request_shutdown' >/dev/null 2>&1; then
        debug "${type} shutdown syncd process ..."
        docker exec -i "${CONTAINER_NAME}" syncd_request_shutdown "--${type}" || \
            debug "syncd_request_shutdown --${type} failed"

        local deadline=$((SECONDS + 20))
        while docker top "${CONTAINER_NAME}" 2>/dev/null | grep -q /usr/bin/syncd \
                && [ "$SECONDS" -lt "$deadline" ]; do
            sleep 0.1
        done
        if docker top "${CONTAINER_NAME}" 2>/dev/null | grep -q /usr/bin/syncd; then
            debug "syncd process in container ${CONTAINER_NAME} did not exit gracefully"
        fi

        docker exec "${CONTAINER_NAME}" sync >/dev/null 2>&1 || true
    else
        debug "syncd_request_shutdown not found in ${CONTAINER_NAME}; using docker stop only"
    fi

    log_info "Stopping syncd container (timeout: 60s)"
    docker stop -t 60 "${CONTAINER_NAME}" >/dev/null || true
    debug "Stopped syncd service..."
}

kill_ctr() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "${CONTAINER_NAME}"; then
        log_info "Killing syncd container"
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
