require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC fpm-frr container image"
DESCRIPTION = "OCI container image for SONiC BGP routing service (FRR)"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "bgp"
SONIC_IMAGE_VERSION = "${PV}"

FPM_FRR_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"fpm-frr"},"service":{"name":"bgp","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":["radv"],"before":["swss"]},"fast-shutdown":{"after":["radv"],"before":["swss"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${FPM_FRR_MANIFEST}"
OCI_IMAGE_ENV_VARS += " \
    IMAGE_VERSION=${SONIC_IMAGE_VERSION} \
    DEBIAN_FRONTEND=noninteractive \
"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/bin/docker_init.sh"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
IMAGE_INSTALL += " \
    c-ares \
    iproute2 \
    logrotate \
    libunwind \
    sonic-frr \
    sonic-swss \
    libyang \
    python3-swsscommon \
    sonic-bgpcfgd \
    sonic-frr-mgmt-framework \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
# Pointing to the local files based on the tree structure
SRC_URI += " \
    file://docker_init.sh \
    file://snmp.conf \
    file://TS \
    file://TSA \
    file://TSB \
    file://TSC \
    file://zsocket.sh \
    file://supervisor-proc-exit-listener \
    file://frr \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_fpm_frr_files ; \
"

install_fpm_frr_files() {
    SRC_DIR="${THISDIR}/files"

    # Create necessary directories
    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/snmp
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/frr

    # Install main scripts with correct executable permissions
    install -m 0755 ${SRC_DIR}/docker_init.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/TS ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/TSA ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/TSB ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/TSC ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/zsocket.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/

    # Install SNMP configuration
    install -m 0644 ${SRC_DIR}/snmp.conf ${IMAGE_ROOTFS}/etc/snmp/frr.conf


    # Upstream: COPY ["frr", "/usr/share/sonic/templates"] copies the *contents*
    # of frr/ into templates/ (docker_init.sh expects templates/frr_vars.j2,
    # templates/supervisord/..., templates/bgpd/..., etc.).
    cp -r ${SRC_DIR}/frr/. ${IMAGE_ROOTFS}/usr/share/sonic/templates/

    # Handle User/Group configuration
    # Note: According to the docker log, the 'frr' package already creates the 'frr' user and group.
    # We just need to ensure the configuration directory is owned by them, replicating the Dockerfile.
    chown -R frr:frr ${IMAGE_ROOTFS}/etc/frr/
}