FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://docker.service.conf"

do_install:append() {
    # Upstream SONiC reaches network-online.target at once: it disables
    # systemd-networkd-wait-online and brings eth0 up without waiting for DHCP.
    # With wait-online enabled, that target waits until its timeout (120 s)
    # when a managed link such as eth0 has no carrier, and SONiC containers
    # use the host network.
    unit=${D}${systemd_unitdir}/system/docker.service
    sed -i -e '/^\(After\|Wants\)=/s/network-online\.target *//' $unit
    if grep -q 'network-online' $unit; then
        bbfatal "docker.service still references network-online.target"
    fi

    install -d ${D}${sysconfdir}/systemd/system/docker.service.d
    install -m 0644 ${WORKDIR}/docker.service.conf \
        ${D}${sysconfdir}/systemd/system/docker.service.d/docker.service.conf
}

FILES:${PN} += "${sysconfdir}/systemd/system/docker.service.d"
