# Debian's chrony packaging, which upstream SONiC runs: chrony.service from
# debian/ at tag debian/4.3-2+deb12u1, the /etc/chrony/ layout and
# /etc/default/chrony. sonic-image-config adds upstream's override.conf,
# chrony-config.sh and templates, and enables the unit under sonic.target.
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SRC_URI += " \
    file://chrony.service \
    file://chrony.default \
    file://disable-with-time-daemon.conf \
"

do_install:append() {
    # chrony-config.sh renders /etc/chrony/chrony.conf and chrony.keys.
    rm ${D}${sysconfdir}/chrony.conf
    install -d ${D}${sysconfdir}/chrony/conf.d ${D}${sysconfdir}/chrony/sources.d
    install -D -m 0644 ${WORKDIR}/chrony.default ${D}${sysconfdir}/default/chrony

    rm ${D}${systemd_system_unitdir}/chronyd.service
    install -m 0644 ${WORKDIR}/chrony.service ${D}${systemd_system_unitdir}/
    # chronyd is built without privilege dropping, so there is no _chrony user.
    sed -i '/^User=_chrony$/d' ${D}${systemd_system_unitdir}/chrony.service
    if grep -q '^User=' ${D}${systemd_system_unitdir}/chrony.service; then
        bbfatal "chrony.service still sets User="
    fi

    install -D -m 0644 ${WORKDIR}/disable-with-time-daemon.conf \
        ${D}${systemd_system_unitdir}/systemd-timesyncd.service.d/disable-with-time-daemon.conf
}

CONFFILES:${PN} = ""
FILES:${PN} += "${systemd_system_unitdir}/systemd-timesyncd.service.d"
SYSTEMD_SERVICE:${PN} = "chrony.service"
SYSTEMD_AUTO_ENABLE:${PN} = "disable"
