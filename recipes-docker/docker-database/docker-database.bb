require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC database container image"
DESCRIPTION = "OCI container image for SONiC redis database service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "database"
SONIC_IMAGE_VERSION = "${PV}"

DATABASE_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"database"},"service":{"name":"database","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/database.json"

OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci
inherit sonic-oci-manifest

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/docker-database-init.sh"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    redis \
    redis-cli \
    python3-click \
    python3-jinja2 \
    dash-api \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
inherit sonic-upstream

SRC_URI += " \
    file://scripts/supervisor-proc-exit-listener \
    file://scripts/update_chassisdb_config \
    file://docker-database-init.sh \
    file://supervisord.conf.j2 \
    file://critical_processes.j2 \
    file://database_config.json.j2 \
    file://database_global.json.j2 \
    file://flush_unused_database \
    file://multi_database_config.json.j2 \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_database_files ; \
    patch_redis_conf ; \
    patch_init_script ; \
"

install_database_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/sysctl.d

    install -m 0755 ${SRC_DIR}/docker-database-init.sh ${IMAGE_ROOTFS}/usr/local/bin/
    install -m 0755 ${SRC_DIR}/flush_unused_database ${IMAGE_ROOTFS}/usr/local/bin/
    install -m 0755 ${SRC_DIR}/scripts/update_chassisdb_config ${IMAGE_ROOTFS}/usr/local/bin/

    install -m 0755 ${SRC_DIR}/scripts/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SONIC_UPSTREAM_DIR}/files/image_config/sysctl/sysctl-net.conf ${IMAGE_ROOTFS}/etc/sysctl.d/

    install -m 0644 ${SRC_DIR}/supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/critical_processes.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/database_config.json.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/database_global.json.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/multi_database_config.json.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/

    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord
}

patch_redis_conf() {
    if [ -f ${IMAGE_ROOTFS}/etc/redis/redis.conf ]; then
        sed -i \
            -e 's/^# save ""$/save ""/g' \
            -e 's/^daemonize yes$/daemonize no/' \
            -e 's/^logfile .*$/logfile ""/' \
            -e 's/^# syslog-enabled no$/syslog-enabled no/' \
            -e 's/^# unixsocket/unixsocket/' \
            -e 's/redis-server.sock/redis.sock/g' \
            -e 's/^client-output-buffer-limit pubsub [0-9]*mb [0-9]*mb [0-9]*/client-output-buffer-limit pubsub 0 0 0/' \
            -e 's/^notify-keyspace-events ""$/notify-keyspace-events AKE/' \
            -e 's/^databases [0-9]*$/databases 100/' \
            ${IMAGE_ROOTFS}/etc/redis/redis.conf
        # The edits above are upstream's, written for Debian's redis.conf,
        # which has no save points and "appendonly no". OE's redis.conf has
        # save points, "appendonly yes" and "syslog-enabled yes" instead, so
        # set the values upstream ends up with. With persistence on, the
        # database container, which is reused across reboots, reloads the
        # previous boot's data and keeps writing the AOF to the eMMC.
        sed -i \
            -e '/^save /d' \
            -e 's/^appendonly .*/appendonly no/' \
            -e 's/^syslog-enabled .*/syslog-enabled no/' \
            ${IMAGE_ROOTFS}/etc/redis/redis.conf
        echo 'save ""' >> ${IMAGE_ROOTFS}/etc/redis/redis.conf
        if [ "$(grep -c '^save ' ${IMAGE_ROOTFS}/etc/redis/redis.conf)" != 1 ] || \
           ! grep -qx 'appendonly no' ${IMAGE_ROOTFS}/etc/redis/redis.conf || \
           ! grep -qx 'syslog-enabled no' ${IMAGE_ROOTFS}/etc/redis/redis.conf; then
            bbfatal "redis.conf still enables persistence or syslog"
        fi
    fi
}

patch_init_script() {
    INIT_SCRIPT="${IMAGE_ROOTFS}/usr/local/bin/docker-database-init.sh"
    
    if [ -f "$INIT_SCRIPT" ]; then
        sed -i 's/head -1/head -n 1/g' $INIT_SCRIPT
        
        sed -i '1 a mkdir -p /var/lib/redis_bmp /var/log/supervisor /var/run/redis /var/volatile/log' $INIT_SCRIPT
    fi
}