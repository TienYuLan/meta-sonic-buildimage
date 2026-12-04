require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC sflow container image"
DESCRIPTION = "OCI container image for SONiC sFlow agent"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest
# =========================================================
SONIC_CONTAINER_NAME = "sflow"
SONIC_IMAGE_VERSION = "${PV}"

SFLOW_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"sflow"},"service":{"name":"sflow","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":["swss"]},"fast-shutdown":{"after":[],"before":["swss"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":["/etc/sonic:/etc/sonic:ro","/etc/localtime:/etc/localtime:ro","/host/warmboot:/var/warmboot"],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${SFLOW_MANIFEST}"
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
    hsflowd \
    sflowtool \
    psample \
    python3-swsscommon \
"
# sonic-utilities intentionally omitted: only sflowmgrd and
# port_index_mapper.py run here; neither uses any sonic-utilities script and
# there is no /cli plugin directory.

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://port_index_mapper.py \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_sflow_files ; "

install_sflow_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/etc/supervisor

    install -m 0755 ${SRC_DIR}/port_index_mapper.py ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
}
