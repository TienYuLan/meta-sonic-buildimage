require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC sysmgr container image"
DESCRIPTION = "OCI container image for SONiC sysmgr service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "sysmgr"
SONIC_IMAGE_VERSION = "1.0.0"

SYSMGR_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"sysmgr"},"service":{"name":"sysmgr","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/sysmgr.json"

OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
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
    dbus \
    libdbus-c++ \
    libnl \
    libnl-route \
    libnl-genl \
    libnl-nf \
    libnl-cli \
    libyang \
    sonic-swss-common \
    protobuf \
    sonic-sysmgr \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
    file://start.sh \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += "install_sysmgr_files;"

install_sysmgr_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/var/sonic

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    
    if [ -f ${SRC_DIR}/supervisor-proc-exit-listener ]; then
        install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
    fi

    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/

    echo "# Config files managed by sonic-config-engine" > ${IMAGE_ROOTFS}/var/sonic/config_status

    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/sysmgr#%syslogtag%/;" ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi

    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord

    if [ -L ${IMAGE_ROOTFS}/var/log ]; then
        rm -f ${IMAGE_ROOTFS}/var/log
    fi
    install -d ${IMAGE_ROOTFS}/var/log/supervisor
    
    if [ -L ${IMAGE_ROOTFS}/var/run ]; then
        rm -f ${IMAGE_ROOTFS}/var/run
    fi
}