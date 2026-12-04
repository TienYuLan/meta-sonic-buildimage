require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC gnmi_watchdog container image"
DESCRIPTION = "OCI container image for SONiC GNMI watchdog"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "gnmi_watchdog"
SONIC_IMAGE_VERSION = "${PV}"

WATCHDOG_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"gnmi_watchdog"},"service":{"name":"gnmi_watchdog","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${WATCHDOG_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += " \
    gnmi-watchdog \
"

ROOTFS_POSTPROCESS_COMMAND += " \
    patch_rsyslog_conf ; \
"

patch_rsyslog_conf() {
    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/gnmi_watchdog#%syslogtag%/;" ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi
}