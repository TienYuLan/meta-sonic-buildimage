require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC lldp container image"
DESCRIPTION = "OCI container image for SONiC LLDP agent"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "lldp"
SONIC_IMAGE_VERSION = "${PV}"

LLDP_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"lldp"},"service":{"name":"lldp","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/lldp.json"

OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci
inherit sonic-oci-manifest

OCI_IMAGE_ENTRYPOINT = "/usr/bin/docker-lldp-init.sh"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    lldpd \
    sonic-dbsyncd \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://docker-lldp-init.sh \
    file://start.sh \
    file://waitfor_lldp_ready.sh \
    file://supervisord.conf.j2 \
    file://lldpd.conf.j2 \
    file://lldpdSysDescr.conf.j2 \
    file://lldpd \
    file://lldpmgrd \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_lldp_files ; \
"

install_lldp_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/default
    install -d ${IMAGE_ROOTFS}/etc/supervisor

    install -m 0755 ${SRC_DIR}/docker-lldp-init.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/waitfor_lldp_ready.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/lldpmgrd ${IMAGE_ROOTFS}/usr/bin/

    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/


    install -m 0644 ${SRC_DIR}/supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/lldpd.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/lldpdSysDescr.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/

    install -m 0644 ${SRC_DIR}/lldpd ${IMAGE_ROOTFS}/etc/default/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
}