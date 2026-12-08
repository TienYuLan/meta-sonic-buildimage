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
# Files to inject into the container rootfs: upstream
# dockers/docker-platform-monitor as Dockerfile.j2 copies it, and the
# supervisor-proc-exit-listener of rules/docker-platform-monitor.mk.
# Listed in SRC_URI so that their checksums are part of the task signatures.
# =========================================================
SONIC_PMON_DIR = "${SONIC_UPSTREAM_DIR}/dockers/docker-platform-monitor"
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-platform-monitor:"
SRC_URI += " \
    file://lm-sensors.sh \
    file://docker-pmon.supervisord.conf.j2 \
    file://docker_init.j2 \
    file://ssd_tools \
    file://critical_processes \
    file://etc/rsyslog.conf \
    file://${SONIC_PROC_EXIT_LISTENER} \
"

# docker_init.j2 is rendered at build time, as upstream does with sonic-cfggen.
inherit python3-dir
DEPENDS += "python3-jinja2-native"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_pmon_files ; render_pmon_docker_init ; "

install_pmon_files() {
    SRC_DIR="${SONIC_PMON_DIR}"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/usr/share/stormond

    install -m 0755 ${SRC_DIR}/lm-sensors.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0644 ${SRC_DIR}/docker-pmon.supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0755 ${SRC_DIR}/ssd_tools/* ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SONIC_PROC_EXIT_LISTENER} ${IMAGE_ROOTFS}/usr/bin/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    install -m 0644 ${SRC_DIR}/etc/rsyslog.conf ${IMAGE_ROOTFS}/etc/

    # The supervisord template runs the platform daemons from /usr/local/bin.
    sonic_link_local_bin ${SRC_DIR}/docker-pmon.supervisord.conf.j2
}

python render_pmon_docker_init() {
    import os
    import sys

    sys.path.insert(0, os.path.join(d.getVar('STAGING_LIBDIR_NATIVE'), d.getVar('PYTHON_DIR'), 'site-packages'))
    import jinja2

    # sonic-cfggen renders templates with trim_blocks.
    env = jinja2.Environment(loader=jinja2.FileSystemLoader(d.getVar('SONIC_PMON_DIR')),
                             trim_blocks=True, undefined=jinja2.StrictUndefined)
    text = env.get_template('docker_init.j2').render(CONFIGURED_PLATFORM='marvell-prestera')
    path = os.path.join(d.getVar('IMAGE_ROOTFS'), 'usr', 'bin', 'docker_init.sh')
    with open(path, 'w') as f:
        f.write(text + '\n')
    os.chmod(path, 0o755)
}
