#!/bin/bash
# Container control for syncd: the single-ASIC marvell-prestera rendering of
# upstream files/build_templates/docker_image_ctl.j2, which upstream installs
# as /usr/bin/syncd.sh. The service logic (lock shared with swss, warm boot
# marker, syncd_request_shutdown before the container stops) is upstream
# files/scripts/syncd.sh and syncd_common.sh, installed in /usr/local/bin,
# which call this.

NAME=syncd
IMAGE=${IMAGE_SYNCD:-docker-syncd-mrvl-prestera:latest}
DOCKERNAME=${NAME}

# mvcpss.ko has no DMA driver (built as upstream does for rd98dx35xx_cn9131),
# so libsai takes its 32 MiB DMA blocks from hugepages and assumes each block
# is physically contiguous. That only holds with 32 MiB hugepages, which the
# kernel gets from installer.conf (default_hugepagesz=32M hugepages=4).
check_dma_hugepages() {
    local size_kb
    [ -e /dev/mvdma ] && return 0
    size_kb=$(awk '/^Hugepagesize:/ {print $2}' /proc/meminfo)
    if [ "${size_kb:-0}" != "32768" ]; then
        echo "ERROR: hugepage size is ${size_kb:-unknown} kB, libsai DMA needs 32768 kB." \
            "Add the kernel parameters from /usr/share/sonic/platform/installer.conf" \
            "to the U-Boot boot command."
        return 1
    fi
}

create() {
    local platform hwsku
    platform=$(sonic-cfggen -H -v DEVICE_METADATA.localhost.platform)
    hwsku=$(sonic-cfggen -d -v 'DEVICE_METADATA["localhost"]["hwsku"]')

    echo "Creating new $DOCKERNAME container with HWSKU $hwsku"
    docker create --privileged -t \
        --net=host \
        -e RUNTIME_OWNER=local \
        --uts=host \
        --tmpfs /var/log/supervisor:rw \
        --log-opt max-size=2M --log-opt max-file=5 \
        -e ASIC_VENDOR=marvell-prestera \
        -v /host/machine.conf:/host/machine.conf:ro \
        -v /etc/sonic:/etc/sonic:ro \
        -v /host/warmboot:/var/warmboot:rw \
        -v /var/log/syncd:/var/log/syncd:rw \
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
    check_dma_hugepages || exit 1
    if ! docker inspect --type container $DOCKERNAME >/dev/null 2>&1; then
        create
    else
        echo "Starting existing $DOCKERNAME container"
    fi
    docker start $DOCKERNAME >/dev/null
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
