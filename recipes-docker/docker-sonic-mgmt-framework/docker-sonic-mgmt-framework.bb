require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC mgmt-framework container image"
DESCRIPTION = "OCI container image for SONiC Management Framework"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "mgmt-framework"
SONIC_IMAGE_VERSION = "1.0.0"

MGMT_FRAMEWORK_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"mgmt-framework"},"service":{"name":"mgmt-framework","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${MGMT_FRAMEWORK_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    libxml2 \
    curl \
    cjson \
    python3-requests \
    python3-urllib3 \
    libyang \
    sonic-mgmt-common \
    sonic-mgmt-framework \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://start.sh \
    file://rest-server.sh \
    file://mgmt_vars.j2 \
    file://supervisord.conf \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += "install_mgmt_framework_files;"

install_mgmt_framework_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/usr/local/bin

    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/rest-server.sh ${IMAGE_ROOTFS}/usr/bin/
    
    install -m 0644 ${SRC_DIR}/mgmt_vars.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/

    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord
}