#!/bin/bash
# SONiC teamd container control script.
# start/wait/kill are delegated to sonic-container-generic.sh. stop signals
# teamd first so warm/fast reboot state is saved before the container stops.
set -eu

NAME=teamd
IMAGE=docker-teamd:latest
CONTAINER_NAME=teamd
TEAMD_CMD=/usr/bin/teamd
GENERIC=/usr/bin/sonic-container-generic.sh
DEBUGLOG="/tmp/teamd-debug.log"
STOP_WAIT=20

debug() {
    logger -t "$NAME" -- "$*" 2>/dev/null || true
    echo "$(date) - $*" >> "$DEBUGLOG" 2>/dev/null || true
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

container_running() {
    docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "$CONTAINER_NAME"
}

stop() {
    if ! container_running; then
        debug "Container $CONTAINER_NAME is not running"
        return 0
    fi

    local sig=""
    if check_warm_boot; then
        sig=USR1
    elif check_fast_boot; then
        sig=USR2
    fi

    if [ -z "$sig" ]; then
        "$GENERIC" "$NAME" "$IMAGE" "$CONTAINER_NAME" stop
        return 0
    fi

    debug "Sending SIG$sig to $TEAMD_CMD in $CONTAINER_NAME"
    docker exec -i "$CONTAINER_NAME" pkill "-$sig" -f "$TEAMD_CMD" >/dev/null || [ $? -eq 1 ]

    local deadline=$((SECONDS + STOP_WAIT))
    while docker exec -i "$CONTAINER_NAME" pgrep -f "$TEAMD_CMD" >/dev/null 2>&1; do
        if [ "$SECONDS" -ge "$deadline" ]; then
            debug "teamd did not exit within ${STOP_WAIT}s, killing container"
            break
        fi
        sleep 0.05
    done

    docker kill "$CONTAINER_NAME" >/dev/null 2>&1 || debug "docker kill $CONTAINER_NAME failed"
}

case "${1:-}" in
    start|wait|kill)
        exec "$GENERIC" "$NAME" "$IMAGE" "$CONTAINER_NAME" "$1"
        ;;
    stop)
        stop
        ;;
    *)
        echo "Usage: $0 {start|wait|stop|kill}" >&2
        exit 1
        ;;
esac
