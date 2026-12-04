require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC auditd container image"
DESCRIPTION = "OCI container image for SONiC auditd service"
LICENSE = "CLOSED"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

# =========================================================
# OCI Metadata & SONiC Manifest
# =========================================================
SONIC_CONTAINER_NAME = "auditd"
SONIC_IMAGE_VERSION = "${PV}"

OCI_IMAGE_TAG = "latest"
OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

AUDITD_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"auditd"},"service":{"name":"auditd","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${AUDITD_MANIFEST}"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://config_checker.py \
    file://auditd_config_files \
    file://supervisord.conf \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_auditd_container_files ; \
"

install_auditd_container_files() {
    SRC_DIR=${SRC_DIR:-"${THISDIR}/files"}

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/auditd_config_files
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/${SONIC_CONTAINER_NAME}#%syslogtag%/;" \
            ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi

    if [ -f ${SRC_DIR}/config_checker.py ]; then
        install -m 0755 ${SRC_DIR}/config_checker.py ${IMAGE_ROOTFS}/usr/bin/
    fi

    if [ -f ${SRC_DIR}/supervisor-proc-exit-listener ]; then
        install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
    fi

    if [ -f ${SRC_DIR}/supervisord.conf ]; then
        install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    fi

    if [ -d ${SRC_DIR}/auditd_config_files ]; then
        cp -r ${SRC_DIR}/auditd_config_files/* ${IMAGE_ROOTFS}/usr/share/sonic/auditd_config_files/
    fi
}