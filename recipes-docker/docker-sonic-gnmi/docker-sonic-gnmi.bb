require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC gnmi container image"
DESCRIPTION = "OCI container image for SONiC gNMI agent"
LICENSE = "Apache-2.0"

SONIC_CONTAINER_NAME = "gnmi"
SONIC_IMAGE_VERSION = "${PV}"

GNMI_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"gnmi"},"service":{"name":"gnmi","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":["/etc/sonic:/etc/sonic:ro","/etc/localtime:/etc/localtime:ro","/var/run/dbus:/var/run/dbus:rw"],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${GNMI_MANIFEST}"
OCI_IMAGE_LABELS += "com.azure.sonic.versions.libswsscommon=1.0.0"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"
OCI_IMAGE_ENV_VARS += "DEBIAN_FRONTEND=noninteractive"

IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/bin/supervisord"
OCI_IMAGE_TAG = "latest"

IMAGE_INSTALL += " \
    libnl \
    libnl-cli \
    libnl-genl \
    libnl-nf \
    libnl-route \
    sonic-libyang \
    sonic-swss-common \
    sonic-mgmt-common \
    sonic-gnmi \
    python3-swsscommon \
    python3-redis \
    python3-pyyaml \
    python3-netifaces \
    python3-psutil \
    python3-requests \
    glibc-localedata-en-us \
    glibc-utils \
"

ROOTFS_POSTPROCESS_COMMAND += " install_gnmi_files ; "

install_gnmi_files() {
    SRC_DIR="${THISDIR}/files"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${IMAGE_ROOTFS}/etc/monit/conf.d

    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/gnmi-native.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/dialout.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/telemetry_vars.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
}