require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC macsec container image"
DESCRIPTION = "OCI container image for SONiC MACsec agent"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "macsec"
SONIC_IMAGE_VERSION = "${PV}"

MACSEC_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"macsec"},"service":{"name":"macsec","requires":["config-setup"],"after":["swss","syncd"],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":["/etc/sonic:/etc/sonic:ro","/etc/localtime:/etc/localtime:ro","/host/warmboot:/var/warmboot"],"tmpfs":[]},"cli":{"config":"/cli/config/plugins/macsec.py","show":"/cli/show/plugins/show_macsec.py","clear":"/cli/clear/plugins/clear_macsec_counter.py"}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${MACSEC_MANIFEST}"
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
    sonic-wpa-supplicant \
"
# sonic-utilities intentionally omitted: the only process here is macsecmgrd.
# The files under /cli/{show,config,clear}/plugins are host-side CLI plugins
# (they import click/utilities_common) that get copied out per the container
# manifest and executed on the host, which already has sonic-utilities
# installed; they never run inside this container.

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://etc/wpa_supplicant.conf \
    file://cli/clear/plugins/clear_macsec_counter.py \
    file://cli/config/plugins/macsec.py \
    file://cli/show/plugins/show_macsec.py \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_macsec_files ; "

install_macsec_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/cli/clear/plugins
    install -d ${IMAGE_ROOTFS}/cli/config/plugins
    install -d ${IMAGE_ROOTFS}/cli/show/plugins

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    install -m 0644 ${SRC_DIR}/etc/wpa_supplicant.conf ${IMAGE_ROOTFS}/etc/wpa_supplicant.conf

    install -m 0755 ${SRC_DIR}/cli/clear/plugins/clear_macsec_counter.py ${IMAGE_ROOTFS}/cli/clear/plugins/
    install -m 0755 ${SRC_DIR}/cli/config/plugins/macsec.py ${IMAGE_ROOTFS}/cli/config/plugins/
    install -m 0755 ${SRC_DIR}/cli/show/plugins/show_macsec.py ${IMAGE_ROOTFS}/cli/show/plugins/

    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
}