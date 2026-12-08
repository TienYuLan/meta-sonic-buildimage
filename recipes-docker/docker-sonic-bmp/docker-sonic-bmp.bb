require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC BMP container image"
DESCRIPTION = "OCI container image for SONiC BGP Monitoring Protocol (BMP)"
LICENSE = "Apache-2.0"

SONIC_CONTAINER_NAME = "bmp"
SONIC_IMAGE_VERSION = "${PV}"

BMP_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"bmp"},"service":{"name":"bmp","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${BMP_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/bin/supervisord"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += " \
    libnl \
    libnl-cli \
    libnl-genl \
    libnl-nf \
    libnl-route \
    sonic-libyang \
    sonic-swss-common \
    sonic-bmp \
    python3-sonic-bmpcfgd-services \
    python3-jinja2 \
    python3-netaddr \
    python3-pyyaml \
    sonic-py-common \
    sonic-platform-common \
    sonic-config-engine \
    glibc-localedata-en-us \
    glibc-utils \
"

# Listed so that its checksum is part of the task signatures.
SRC_URI += "file://${SONIC_PROC_EXIT_LISTENER}"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_bmp_files ; "

install_bmp_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/etc/monit/conf.d
    install -d ${IMAGE_ROOTFS}/etc/bmp
    install -d ${IMAGE_ROOTFS}/usr/local/bin

    install -m 0755 ${SRC_DIR}/bmp.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SONIC_PROC_EXIT_LISTENER} ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    ln -sf /usr/bin/bmpcfgd ${IMAGE_ROOTFS}/usr/local/bin/bmpcfgd
    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    
}
