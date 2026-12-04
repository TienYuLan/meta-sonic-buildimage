require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC DASH HA container image"
DESCRIPTION = "OCI container image for SONiC DASH HA service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "dash-ha"
SONIC_IMAGE_VERSION = "${PV}"

DASH_HA_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"dash-ha"},"service":{"name":"dash-ha","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":["swss"],"before":["syncd"]},"fast-shutdown":{"after":["swss"],"before":["syncd"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += " \
    com.azure.sonic.manifest=${DASH_HA_MANIFEST} \
    com.azure.sonic.versions.dash-ha=${SONIC_IMAGE_VERSION} \
    com.azure.sonic.versions.libswsscommon=1.0.0 \
"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += "sonic-dash-ha"

SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

ROOTFS_POSTPROCESS_COMMAND += "install_dash_ha_files;"

install_dash_ha_files() {
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -m 0644 ${THISDIR}/files/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/

    install -d ${IMAGE_ROOTFS}/etc/supervisor
    install -m 0644 ${THISDIR}/files/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -m 0755 ${THISDIR}/files/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
}