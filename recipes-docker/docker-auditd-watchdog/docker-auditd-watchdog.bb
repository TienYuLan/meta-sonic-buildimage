require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC auditd watchdog container image"
DESCRIPTION = "OCI container image for SONiC auditd watchdog service"
LICENSE = "CLOSED"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
NO_RECOMMENDATIONS = "1"
IMAGE_CONTAINER_NO_DUMMY = "1"

SONIC_CONTAINER_NAME = "auditd_watchdog"
SONIC_IMAGE_VERSION = "${PV}"

OCI_IMAGE_TAG = "latest"
OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

AUDITD_WD_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"auditd_watchdog"},"service":{"name":"auditd_watchdog","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${AUDITD_WD_MANIFEST}"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    base-files \
    base-passwd \
    busybox \
    bmp-watchdog \
"

SRC_URI += " \
    file://supervisord.conf \
    file://supervisor-proc-exit-listener \
"

ROOTFS_POSTPROCESS_COMMAND += " \
    install_auditd_watchdog_files ; \
    rootfs_fixup_var_volatile ; \
"

install_auditd_watchdog_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/${SONIC_CONTAINER_NAME}#%syslogtag%/;" \
            ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
    
    if [ -f ${IMAGE_ROOTFS}/usr/bin/bmp_watchdog ]; then
        mv ${IMAGE_ROOTFS}/usr/bin/bmp_watchdog ${IMAGE_ROOTFS}/usr/bin/auditd_watchdog
    elif [ -f ${IMAGE_ROOTFS}/usr/bin/watchdog ]; then
        mv ${IMAGE_ROOTFS}/usr/bin/watchdog ${IMAGE_ROOTFS}/usr/bin/auditd_watchdog
    fi
}

rootfs_fixup_var_volatile() {
    install -m 1777 -d ${IMAGE_ROOTFS}/${localstatedir}/volatile/tmp
    install -m 0755 -d ${IMAGE_ROOTFS}/${localstatedir}/volatile/log
}
