require ../sonic-swss-layer/sonic-swss-layer.inc

SUMMARY = "SONiC teamd container image"
DESCRIPTION = "OCI container image for SONiC teamd (LACP / Port-Channel) service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "teamd"
SONIC_IMAGE_VERSION = "1.0.0"

TEAMD_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"teamd"},"service":{"name":"teamd","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/teamd.json"

OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci
inherit sonic-oci-manifest

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    libteam \
    libteam-utils \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://start.sh \
    file://supervisord.conf \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += "install_teamd_files;"

install_teamd_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    if [ -f ${SRC_DIR}/start.sh ]; then
        install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    fi
    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    
    if [ -f ${SRC_DIR}/supervisor-proc-exit-listener ]; then
        install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
    fi

    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord

    if [ -L ${IMAGE_ROOTFS}/var/log ]; then
        rm -f ${IMAGE_ROOTFS}/var/log
    fi
    install -d ${IMAGE_ROOTFS}/var/log/supervisor

    if [ -L ${IMAGE_ROOTFS}/var/run ]; then
        rm -f ${IMAGE_ROOTFS}/var/run
    fi
    # Don't rely on the /var/run/redis bind mount to create /var/run.
    install -d ${IMAGE_ROOTFS}/var/run
}