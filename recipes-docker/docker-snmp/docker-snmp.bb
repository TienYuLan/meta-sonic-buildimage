require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC snmp container image"
DESCRIPTION = "OCI container image for SONiC SNMP agent"
LICENSE = "Apache-2.0"

SONIC_CONTAINER_NAME = "snmp"
SONIC_IMAGE_VERSION = "${PV}"

SNMP_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"snmp"},"service":{"name":"snmp","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":false,"warm-shutdown":{"after":[],"before":["swss"]},"fast-shutdown":{"after":[],"before":["swss"]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":["/etc/sonic:/etc/sonic:ro","/etc/localtime:/etc/localtime:ro"],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${SNMP_MANIFEST}"
OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci
inherit extrausers

# snmpd drops privileges to the Debian account named in supervisord.conf.j2.
EXTRA_USERS_PARAMS = " \
    groupadd --system Debian-snmp; \
    useradd --system --gid Debian-snmp --home-dir /var/lib/snmp --shell /sbin/nologin --no-create-home Debian-snmp; \
"

OCI_IMAGE_ENTRYPOINT = "/usr/bin/docker-snmp-init.sh"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += " \
    net-snmp-client \
    net-snmp-server \
    ipmitool \
    python3-pyyaml \
    python3-swsscommon \
    python3-redis \
    python3-hiredis \
    python3-smbus \
    sonic-py-common \
    sonic-platform-common \
    sonic-config-engine \
    sonic-yang-mgmt \
    sonic-yang-models \
    sonic-containercfgd \
    sonic-snmpagent \
    glibc-localedata-en-us \
    glibc-utils \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://docker-snmp-init.sh \
    file://start.sh \
    file://snmp_yml_to_configdb.py \
    file://supervisord.conf.j2 \
    file://snmpd.conf.j2 \
    file://sysDescription.j2 \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_snmp_files ; install_sonic_ax_impl ; "

install_snmp_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/supervisor
    install -m 0755 ${SRC_DIR}/docker-snmp-init.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/snmp_yml_to_configdb.py ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    install -m 0644 ${SRC_DIR}/supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/snmpd.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/sysDescription.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/

}

# Equivalent of upstream Dockerfile.j2 'python3 -m sonic_ax_impl install'
# (install_fragments): snmpd.conf.j2 serves sysDescr.0 through this script.
install_sonic_ax_impl() {
    AX_IMPL_DIR=$(find ${IMAGE_ROOTFS}/usr/lib/python3* -type d -name "sonic_ax_impl" | head -n 1)
    PASS_SCRIPT="$AX_IMPL_DIR/bin/sysDescr_pass.py"
    if [ -z "$AX_IMPL_DIR" ] || [ ! -f "$PASS_SCRIPT" ]; then
        bbfatal "sonic_ax_impl/bin/sysDescr_pass.py not found in the snmp rootfs"
    fi
    install -d ${IMAGE_ROOTFS}/usr/share/snmp
    install -m 0755 "$PASS_SCRIPT" ${IMAGE_ROOTFS}/usr/share/snmp/sysDescr_pass.py
}