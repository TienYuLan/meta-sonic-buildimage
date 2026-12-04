require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC syncd docker image for Marvell Prestera"
DESCRIPTION = "OCI container image for SONiC mrvl syncd"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "syncd"
SONIC_IMAGE_VERSION = "${PV}"

SYNCD_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"syncd"},"service":{"name":"syncd","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":true,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/syncd.json"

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
    net-tools \
    iputils-ping \
    libpcap \
    libxml2 \
    python3 \
    libnl \
    libnl-route \
    libnl-genl \
    libnl-nf \
    libnl-cli \
    libyang \
    sonic-swss-common \
    sonic-sairedis \
    syncd \
    sai-marvell \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://syncd.sh \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += "install_syncd_files;"

install_syncd_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/syncd.conf
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/

    install -m 0755 ${SRC_DIR}/syncd.sh ${IMAGE_ROOTFS}/usr/bin/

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