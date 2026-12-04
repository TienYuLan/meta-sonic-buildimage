require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC Platform Monitor container image"
DESCRIPTION = "OCI container image for SONiC Platform Monitor (pmon)"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "pmon"
SONIC_IMAGE_VERSION = "${PV}"

PMON_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"pmon"},"service":{"name":"pmon","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${PMON_MANIFEST}"
OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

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
    ipmitool \
    rrdtool \
    i2c-tools \
    dmidecode \
    pciutils \
    nvme-cli \
    ethtool \
    psmisc \
    smartmontools \
    lmsensors \
    python3-smbus \
    python3-jsonschema \
    python3-psutil \
    python3-requests \
    python3-netifaces \
    python3-grpcio \
    python3-thrift \
    python3-smbus2 \
    python3-blkinfo \
    python3-libpci \
    sonic-platform-common \
    sonic-py-common \
    sonic-config-engine \
    sonic-ledd \
    sonic-pcied \
    sonic-psud \
    sonic-syseepromd \
    sonic-thermalctld \
    sonic-sensormond \
    sonic-xcvrd \
    sonic-ycabled \
    sonic-chassisd \
    sonic-stormond \
    sonic-platform-pddf-common \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://lm-sensors.sh \
    file://docker-pmon.supervisord.conf.j2 \
    file://docker_init.j2 \
    file://ssd_tools/iSmart \
    file://ssd_tools/SmartCmd \
    file://critical_processes \
    file://etc/rsyslog.conf \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_pmon_files ; "

install_pmon_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/sbin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/usr/share/stormond

    install -m 0755 ${SRC_DIR}/lm-sensors.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0644 ${SRC_DIR}/docker-pmon.supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/docker_init.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0755 ${SRC_DIR}/ssd_tools/iSmart ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/ssd_tools/SmartCmd ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    install -m 0644 ${SRC_DIR}/etc/rsyslog.conf ${IMAGE_ROOTFS}/etc/


    sed 's/{{CONFIGURED_PLATFORM}}/marvell-prestera/g' ${SRC_DIR}/docker_init.j2 > ${IMAGE_ROOTFS}/usr/bin/docker_init.sh
    chmod 0755 ${IMAGE_ROOTFS}/usr/bin/docker_init.sh

    rm -f ${IMAGE_ROOTFS}/usr/share/sonic/templates/docker_init.j2
}