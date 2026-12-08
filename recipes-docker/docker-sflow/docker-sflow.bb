# Upstream builds docker-sflow FROM docker-swss-layer-bookworm, which
# provides sflowmgrd (sonic-swss).
require ../sonic-swss-layer/sonic-swss-layer.inc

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
    dmidecode \
    libmnl \
    init-system-helpers-service \
"
# dmidecode and libmnl: the packages upstream Dockerfile.j2 apt-installs.
# init-system-helpers-service: Debian's service script; sflowmgrd runs
# "service hsflowd restart|stop".
# sonic-utilities intentionally omitted: only sflowmgrd and
# port_index_mapper.py run here; neither uses any sonic-utilities script and
# there is no /cli plugin directory.

# =========================================================
# Files to inject into the container rootfs: upstream dockers/docker-sflow as
# Dockerfile.j2 copies it, and the supervisor-proc-exit-listener of
# rules/docker-sflow.mk.
# Listed in SRC_URI so that their checksums are part of the task signatures.
# =========================================================
SONIC_SFLOW_DIR = "${SONIC_UPSTREAM_DIR}/dockers/docker-sflow"
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-sflow:"
SRC_URI += " \
    file://supervisord.conf \
    file://critical_processes \
    file://port_index_mapper.py \
    file://${SONIC_PROC_EXIT_LISTENER} \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_sflow_files ; "

install_sflow_files() {
    SRC_DIR="${SONIC_SFLOW_DIR}"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d

    install -m 0755 ${SRC_DIR}/port_index_mapper.py ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SONIC_PROC_EXIT_LISTENER} ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/

    # Upstream sets DAEMON_ARGS="-c /var/log/hsflowd.crash" in the Debian init
    # script. The generic init script installed here has no DAEMON_ARGS, so
    # add the argument to both of its hsflowd command lines.
    initscript=${IMAGE_ROOTFS}${sysconfdir}/init.d/hsflowd
    sed -i 's#su - root -c "$EXECPREFIX/$1#& -c /var/log/hsflowd.crash#' $initscript
    if [ "$(grep -c -- '-c /var/log/hsflowd.crash' $initscript)" != 2 ]; then
        bbfatal "$initscript: the crash file argument was not added to both command lines"
    fi
}
