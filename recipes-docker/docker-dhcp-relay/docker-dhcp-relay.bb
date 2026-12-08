require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC DHCP Relay container image"
DESCRIPTION = "OCI container image for SONiC DHCP/DHCPv6 Relay service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "dhcp-relay"
SONIC_IMAGE_VERSION = "${PV}"

DHCP_RELAY_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":["database^1.0.0"],"name":"dhcp-relay"},"service":{"name":"dhcp_relay","requires":["config-setup"],"after":["swss","syncd","teamd"],"before":[],"dependent-of":["swss"],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":["/etc/sonic:/etc/sonic:ro","/etc/localtime:/etc/localtime:ro"],"tmpfs":["/tmp/","/var/tmp/"]},"cli":{"config":"/cli/config/plugins/dhcp_relay.py","show":"/cli/show/plugins/show_dhcp_relay.py","clear":"/cli/clear/plugins/clear_dhcp_relay.py"}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${DHCP_RELAY_MANIFEST}"
OCI_IMAGE_ENV_VARS += "IMAGE_VERSION=${SONIC_IMAGE_VERSION}"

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
    isc-dhcp-relay \
    dhcpmon \
    dhcp6relay \
    sonic-dhcp-utilities \
    python3-psutil \
    python3-dateutil \
    libevent \
    lsof \
"

# =========================================================
# Files to inject into the container rootfs: upstream dockers/docker-dhcp-relay
# as Dockerfile.j2 copies it, and the supervisor-proc-exit-listener of
# rules/docker-dhcp-relay.mk.
# Listed in SRC_URI so that their checksums are part of the task signatures.
# =========================================================
SONIC_DHCP_RELAY_DIR = "${SONIC_UPSTREAM_DIR}/dockers/docker-dhcp-relay"
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-dhcp-relay:"
SRC_URI += " \
    file://docker_init.sh \
    file://start.sh \
    file://docker-dhcp-relay.supervisord.conf.j2 \
    file://port-name-alias-map.txt.j2 \
    file://wait_for_intf.sh.j2 \
    file://dhcp-relay.programs.j2 \
    file://dhcpv4-relay.agents.j2 \
    file://dhcpv6-relay.agents.j2 \
    file://dhcp-relay.monitors.j2 \
    file://critical_processes \
    file://cli \
    file://${SONIC_PROC_EXIT_LISTENER} \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += "install_dhcprelay_files;"

install_dhcprelay_files() {
    SRC_DIR="${SONIC_DHCP_RELAY_DIR}"

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/etc/supervisor
    install -d ${IMAGE_ROOTFS}/cli

    install -m 0755 ${SRC_DIR}/docker_init.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SONIC_PROC_EXIT_LISTENER} ${IMAGE_ROOTFS}/usr/bin/

    install -m 0644 ${SRC_DIR}/docker-dhcp-relay.supervisord.conf.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/port-name-alias-map.txt.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/wait_for_intf.sh.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/dhcp-relay.programs.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/dhcpv4-relay.agents.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/dhcpv6-relay.agents.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/
    install -m 0644 ${SRC_DIR}/dhcp-relay.monitors.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/

    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/
    cp -r ${SRC_DIR}/cli/* ${IMAGE_ROOTFS}/cli/

    # The supervisord templates run dhcprelayd from /usr/local/bin.
    sonic_link_local_bin ${SRC_DIR}/*.j2
}
