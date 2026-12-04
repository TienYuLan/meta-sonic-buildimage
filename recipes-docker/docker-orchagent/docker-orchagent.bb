require ../sonic-swss-layer/sonic-swss-layer.inc

SUMMARY = "SONiC orchagent (SWSS) container image"
DESCRIPTION = "OCI container image for SONiC SWSS service"
LICENSE = "Apache-2.0"

ORCHAGENT_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"swss"},"service":{"name":"swss","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":true,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'
SONIC_OCI_MANIFEST_FILE = "${THISDIR}/../../conf/sonic-manifests/swss.json"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci
inherit sonic-oci-manifest

# =========================================================
# Orchagent needed packages
# =========================================================
IMAGE_INSTALL += " \
    ifupdown \
    iputils-arping \
    iproute2 \
    ndisc6 \
    tcpdump \
    libelf \
    libmnl \
    bridge-utils \
    conntrack-tools \
    ndppd \
    python3-protobuf \
    pciutils \
    python3-pyroute2 \
    python3-netifaces \
    python3-scapy \
    dash-api \
"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
SRC_URI += " \
    file://arp_update \
    file://arp_update.conf \
    file://arp_update_vars.j2 \
    file://ndppd.conf \
    file://tunnel_packet_handler.conf \
    file://enable_counters.py \
    file://tunnel_packet_handler.py \
    file://orchagent.sh \
    file://swssconfig.sh \
    file://buffermgrd.sh \
    file://supervisor-proc-exit-listener \
    file://docker-init.j2 \
"

# =========================================================
# Container Entrypoint
# =========================================================
OCI_IMAGE_ENTRYPOINT = "/usr/bin/docker-init.sh"

# =========================================================
# Post-process:
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_orchagent_files ; "

install_orchagent_files() {
    SRC_DIR=${SRC_DIR:-"${THISDIR}/files"}

    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates

    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord

    for f in arp_update enable_counters.py tunnel_packet_handler.py orchagent.sh swssconfig.sh buffermgrd.sh supervisor-proc-exit-listener; do
        if [ -f ${SRC_DIR}/$f ]; then
            install -m 0755 ${SRC_DIR}/$f ${IMAGE_ROOTFS}/usr/bin/
        fi
    done

    # Keep all cfggen/runtime templates used by docker-init.sh inside the image.
    for f in \
        arp_update.conf \
        arp_update_vars.j2 \
        ndppd.conf \
        ndppd.conf.j2 \
        tunnel_packet_handler.conf \
        orch_zmq_tables.conf.j2 \
        switch.json.j2 \
        vxlan.json.j2 \
        ipinip.json.j2 \
        ports.json.j2 \
        vlan_vars.j2 \
        critical_processes.j2 \
        watchdog_processes.j2 \
        supervisord.conf.j2 \
        wait_for_link.sh.j2; do
        if [ -f ${SRC_DIR}/$f ]; then
            install -m 0644 ${SRC_DIR}/$f ${IMAGE_ROOTFS}/usr/share/sonic/templates/
        fi
    done

    if [ -f ${SRC_DIR}/docker-init.j2 ]; then
        sed '/{% if ENABLE_ASAN == "y" %}/,/{% endif %}/d' \
            ${SRC_DIR}/docker-init.j2 > ${IMAGE_ROOTFS}/usr/bin/docker-init.sh
        chmod 0755 ${IMAGE_ROOTFS}/usr/bin/docker-init.sh
    fi
}