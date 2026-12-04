require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC BMP Watchdog container image"
DESCRIPTION = "OCI container image for SONiC BMP Watchdog service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "bmp-watchdog"
SONIC_IMAGE_VERSION = "${PV}"

BMP_WATCHDOG_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"bmp_watchdog"},"service":{"name":"bmp_watchdog","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${BMP_WATCHDOG_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += "bmp-watchdog"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += "file://supervisord.conf"

ROOTFS_POSTPROCESS_COMMAND += "install_bmp_watchdog_files;"

install_bmp_watchdog_files() {
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -m 0644 ${THISDIR}/files/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/

    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/${SONIC_CONTAINER_NAME}#%syslogtag%/;" ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi
}