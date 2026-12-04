require ../sonic-swss-layer/sonic-swss-layer.inc

SUMMARY = "SONiC NAT container image"
DESCRIPTION = "OCI container image for SONiC NAT daemon"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "nat"
SONIC_IMAGE_VERSION = "${PV}"

NAT_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"nat"},"service":{"name":"nat","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":["swss"]},"fast-shutdown":{"after":[],"before":["swss"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${NAT_MANIFEST}"
OCI_IMAGE_LABELS += "com.azure.sonic.versions.libsairedis=1.0.0"
OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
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

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    elfutils \
    libmnl \
    bridge-utils \
    conntrack-tools \
    iptables \
    sonic-swss \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://start.sh \
    file://supervisord.conf \
    file://restore_nat_entries.py \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_nat_files ; "

install_nat_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/restore_nat_entries.py ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/

    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
}