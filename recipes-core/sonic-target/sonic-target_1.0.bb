SUMMARY = "SONiC systemd target"
DESCRIPTION = "Installs and enables the official SONiC services target."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://sonic.target"

S = "${WORKDIR}"

inherit systemd

SYSTEMD_SERVICE:${PN} = "sonic.target"
SYSTEMD_AUTO_ENABLE:${PN} = "enable"

do_install() {
    install -d ${D}${systemd_system_unitdir}
    install -m 0644 ${WORKDIR}/sonic.target ${D}${systemd_system_unitdir}/sonic.target
}

FILES:${PN} = "${systemd_system_unitdir}/sonic.target"
