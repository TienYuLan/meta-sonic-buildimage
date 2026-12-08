#!/bin/bash
# Container control for swss: the single-ASIC marvell-prestera rendering of
# upstream files/build_templates/docker_image_ctl.j2, which upstream installs
# as /usr/bin/swss.sh. The service logic (lock shared with syncd, database
# flush, syncd and the dependent services, warm and fast boot) is upstream
# files/scripts/swss.sh, installed as /usr/local/bin/swss.sh, which calls this.

NAME=swss
IMAGE=${IMAGE_SWSS:-docker-orchagent:latest}
DOCKERNAME=${NAME}
SONIC_DB_CLI=sonic-db-cli

getBootType() {
    case "$(cat /proc/cmdline)" in
        *SONIC_BOOT_TYPE=warm*) echo "warm" ;;
        *SONIC_BOOT_TYPE=fastfast*) echo "fastfast" ;;
        *SONIC_BOOT_TYPE=express*) echo "express" ;;
        *SONIC_BOOT_TYPE=fast*|*fast-reboot*)
            if [ "$($SONIC_DB_CLI STATE_DB hget "FAST_RESTART_ENABLE_TABLE|system" enable)" = "true" ]; then
                echo "fast"
            else
                echo "cold"
            fi
            ;;
        *) echo "cold" ;;
    esac
}

postStartAction() {
    until [ "$(docker inspect -f '{{.State.Running}}' $DOCKERNAME)" = "true" ]; do
        sleep 0.1
    done
    echo "swss container is up and running"

    docker exec $DOCKERNAME rm -f /ready
    if [ "$BOOT_TYPE" = "fast" ] && [ -d /host/fast-reboot ]; then
        for f in fdb.json arp.json default_routes.json media_config.json; do
            test -e /host/fast-reboot/$f && docker cp /host/fast-reboot/$f $DOCKERNAME:/
        done
        rm -fr /host/fast-reboot
    fi
    # Signal swssconfig.sh in the container to go.
    docker exec $DOCKERNAME touch /ready
    docker exec $DOCKERNAME test -f /ready && echo "File swss:/ready created" || echo "Error: File swss:/ready doesn't exist"
}

create() {
    local platform hwsku hwsku_dir
    platform=$(sonic-cfggen -H -v DEVICE_METADATA.localhost.platform)
    hwsku=$(sonic-cfggen -d -v 'DEVICE_METADATA["localhost"]["hwsku"]')
    hwsku_dir=/usr/share/sonic/device/$platform/$hwsku

    if [ -f "$hwsku_dir/create_only_config_db_buffers.json" ]; then
        $SONIC_DB_CLI CONFIG_DB HSET 'DEVICE_METADATA|localhost' create_only_config_db_buffers true
    fi
    if [ -f "$hwsku_dir/supporting_bulk_counter_groups" ]; then
        $SONIC_DB_CLI CONFIG_DB HSET 'DEVICE_METADATA|localhost' supporting_bulk_counter_groups@ "$(cat $hwsku_dir/supporting_bulk_counter_groups)"
    fi

    echo "Creating new $DOCKERNAME container with HWSKU $hwsku"
    if [ ! -f /etc/sonic/asic_table.json ] && [ -f /usr/share/sonic/templates/asic_table.j2 ]; then
        sonic-cfggen -d -t /usr/share/sonic/templates/asic_table.j2 > /etc/sonic/asic_table.json || \
            sonic-cfggen -a '{"DEVICE_METADATA":{"localhost":{"platform":"'$platform'"}}}' \
                -t /usr/share/sonic/templates/asic_table.j2 > /etc/sonic/asic_table.json
    fi
    if [ ! -f /etc/sonic/peripheral_table.json ] && [ -f /usr/share/sonic/device/$platform/port_peripheral_config.j2 ]; then
        sonic-cfggen -d -t /usr/share/sonic/device/$platform/port_peripheral_config.j2 > /etc/sonic/peripheral_table.json
    fi

    docker create -t \
        --net=host \
        -e RUNTIME_OWNER=local \
        --uts=host \
        --tmpfs /var/log/supervisor:rw \
        --log-opt max-size=2M --log-opt max-file=5 \
        --cap-add=NET_ADMIN \
        --security-opt apparmor=unconfined \
        --security-opt "systempaths=unconfined" \
        -e ASIC_VENDOR=marvell-prestera \
        -v /etc/network/interfaces:/etc/network/interfaces:ro \
        -v /etc/network/interfaces.d/:/etc/network/interfaces.d/:ro \
        -v /etc/localtime:/etc/localtime:ro \
        -v /host/machine.conf:/host/machine.conf:ro \
        -v /etc/sonic:/etc/sonic:ro \
        -v /var/log/swss:/var/log/swss:rw \
        -v /var/run/redis-chassis:/var/run/redis-chassis:ro \
        -v /usr/share/sonic/device/$platform/$hwsku:/usr/share/sonic/hwsku:ro \
        -v /var/run/redis:/var/run/redis:rw \
        -v /usr/share/sonic/platform:/usr/share/sonic/platform:ro \
        -v /usr/share/sonic/templates/rsyslog-container.conf.j2:/usr/share/sonic/templates/rsyslog-container.conf.j2:ro \
        --tmpfs /tmp \
        --tmpfs /var/tmp \
        -e NAMESPACE_ID= \
        -e NAMESPACE_PREFIX=asic \
        -e NAMESPACE_COUNT=1 \
        -e DEV= \
        -e CONTAINER_NAME=$DOCKERNAME \
        -e SYSLOG_TARGET_IP=127.0.0.1 \
        -e PLATFORM=$platform \
        --name=$DOCKERNAME \
        "$IMAGE" >/dev/null || {
            echo "Failed to docker create $DOCKERNAME"
            exit 4
        }
}

start() {
    BOOT_TYPE=$(getBootType)
    if ! docker inspect --type container $DOCKERNAME >/dev/null 2>&1; then
        create
    else
        echo "Starting existing $DOCKERNAME container"
    fi
    docker start $DOCKERNAME >/dev/null
    postStartAction
}

wait() {
    docker wait $DOCKERNAME
}

stop() {
    if [ -z "$(docker ps --filter "name=^${DOCKERNAME}\$" --quiet)" ]; then
        echo "container stop $DOCKERNAME - No such container: $DOCKERNAME"
    else
        docker stop $DOCKERNAME
    fi
}

kill() {
    docker kill $DOCKERNAME
}

case "$1" in
    start|wait|stop|kill)
        $1
        ;;
    *)
        echo "Usage: $0 {start|wait|stop|kill}"
        exit 1
        ;;
esac
