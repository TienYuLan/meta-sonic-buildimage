#!/bin/bash
# Generic SONiC container control script for service units.
set -eu

SERVICE_NAME="${1:-}"
IMAGE="${2:-}"
CONTAINER_NAME="${3:-}"
ACTION="${4:-}"

if [ -z "$SERVICE_NAME" ] || [ -z "$IMAGE" ] || [ -z "$CONTAINER_NAME" ]; then
    echo "Usage: $0 <service_name> <image> <container_name> {start|wait|stop|kill}" >&2
    exit 1
fi

log_info() {
    echo "[$SERVICE_NAME] $*"
}

check_container() {
    docker inspect "$CONTAINER_NAME" >/dev/null 2>&1
}

# Images are built into /var/lib/docker. One left out of the build
# (SONIC_PRELOAD_ENABLE_LOWPRI=0) is reported after the timeout.
wait_for_image() {
    local timeout="${SONIC_IMAGE_WAIT_TIMEOUT:-60}" waited=0
    until docker image inspect "$IMAGE" >/dev/null 2>&1; do
        if [ "$waited" -ge "$timeout" ]; then
            log_info "Image $IMAGE not available after ${timeout}s"
            return 1
        fi
        [ "$waited" -eq 0 ] && log_info "Waiting for image $IMAGE to be loaded"
        sleep 5
        waited=$((waited + 5))
    done
}

create_if_missing() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "$CONTAINER_NAME"; then
        return 0
    fi

    wait_for_image

    # Per-service options mirror upstream rules/docker-<name>.mk _RUN_OPT.
    local run_opt=() run_env=()
    case "$SERVICE_NAME" in
        bgp)
            mkdir -p /etc/sonic/frr
            run_opt=(--cap-add=NET_ADMIN --cap-add=SYS_ADMIN -v /etc/sonic/frr:/etc/frr:rw)
            run_env=(-e DEV= -e NAMESPACE_ID= -e NAMESPACE_PREFIX=asic -e NAMESPACE_COUNT=1)
            ;;
        teamd) run_opt=(--cap-add=NET_ADMIN -v /host/warmboot:/var/warmboot) ;;
        lldp) run_opt=(--cap-add=NET_ADMIN) ;;
        sysmgr) run_opt=(-v /var/run/dbus:/var/run/dbus:rw) ;;
        snmp) run_opt=() ;;
        bmp) run_opt=(-v /var/run/dbus:/var/run/dbus:rw) ;;
        pmon)
            run_opt=(--privileged
                -v /host/reboot-cause:/host/reboot-cause:rw
                -v /host/pmon/stormond:/usr/share/stormond:rw
                -v /var/run/platform_cache:/var/run/platform_cache:ro
                -v /usr/share/sonic/device/pddf:/usr/share/sonic/device/pddf:ro)
            ;;
        gnmi) run_opt=(-v /var/run/dbus:/var/run/dbus:rw) ;;
        nat) run_opt=(--cap-add=NET_ADMIN -v /host/warmboot:/var/warmboot) ;;
        sflow) run_opt=(--cap-add=NET_ADMIN --cap-add=SYS_ADMIN -v /host/warmboot:/var/warmboot) ;;
        mgmt-framework)
            # --mount bind fails at docker create if the source is missing.
            mkdir -p /var/platform
            run_opt=(-v /etc:/host_etc:ro
                -v /var/run/dbus:/var/run/dbus:rw
                --mount type=bind,source=/var/platform/,target=/mnt/platform/)
            ;;
        *) run_opt=() ;;
    esac

    log_info "Creating container from $IMAGE"
    docker create -t \
        "${run_opt[@]}" \
        --log-opt max-size=2M --log-opt max-file=5 \
        --net=host \
        --uts=host \
        -e RUNTIME_OWNER=local \
        -e CONTAINER_NAME="$SERVICE_NAME" \
        "${run_env[@]}" \
        -v /etc/sonic:/etc/sonic:ro \
        -v /etc/localtime:/etc/localtime:ro \
        -v /host/machine.conf:/host/machine.conf:ro \
        -v /usr/share/sonic/platform:/usr/share/sonic/platform:ro \
        -v /var/run/redis:/var/run/redis:rw \
        --tmpfs /tmp \
        --tmpfs /var/tmp \
        --tmpfs /var/log/supervisor:rw \
        --name "$CONTAINER_NAME" \
        "$IMAGE" >/dev/null
}

start() {
    create_if_missing

    if docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "$CONTAINER_NAME"; then
        log_info "Container already running"
        return 0
    fi

    log_info "Starting container"
    docker start "$CONTAINER_NAME" >/dev/null
}

wait_ctr() {
    log_info "Waiting container"
    docker wait "$CONTAINER_NAME" 2>/dev/null || true
}

stop() {
    if docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "$CONTAINER_NAME"; then
        log_info "Stopping container"
        docker stop "$CONTAINER_NAME" >/dev/null || true
    fi
}

kill_ctr() {
    if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -qx "$CONTAINER_NAME"; then
        log_info "Removing container"
        docker rm -f "$CONTAINER_NAME" >/dev/null || true
    fi
}

case "$ACTION" in
    start) start ;;
    wait) wait_ctr ;;
    stop) stop ;;
    kill) kill_ctr ;;
    *)
        echo "Usage: $0 <service_name> <image> <container_name> {start|wait|stop|kill}" >&2
        exit 1
        ;;
esac
