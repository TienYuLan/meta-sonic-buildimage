require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC Router Advertiser Docker Image"
DESCRIPTION = "Docker image for SONiC router advertiser (radv)"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "radv"
SONIC_IMAGE_VERSION = "${PV}"

RADV_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"radv"},"service":{"name":"radv","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":["swss"]},"fast-shutdown":{"after":[],"before":["swss"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${RADV_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/bin/docker-init.sh"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += " \
    radvd \
    router-advertiser \
"

ROOTFS_POSTPROCESS_COMMAND += "modify_rsyslog_conf; "
modify_rsyslog_conf() {
    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/radv#%syslogtag%/;" ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi
}