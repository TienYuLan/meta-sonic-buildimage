SUMMARY = "SONiC Docker preload service"
DESCRIPTION = "Loads pre-bundled SONiC Docker archives into Docker during boot"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = " \
    file://sonic-preload-docker-images.service \
    file://sonic-preload-docker-images-lowpri.service \
    file://load_images.sh \
"

inherit systemd

SYSTEMD_SERVICE:${PN} = "sonic-preload-docker-images.service sonic-preload-docker-images-lowpri.service"
SYSTEMD_AUTO_ENABLE:${PN} = "enable"

RDEPENDS:${PN} += "docker"

do_install() {
    install -d ${D}${systemd_system_unitdir}
    install -d ${D}/usr/share/sonic/images

    install -m 0644 ${WORKDIR}/sonic-preload-docker-images.service \
        ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/sonic-preload-docker-images-lowpri.service \
        ${D}${systemd_system_unitdir}/

    install -m 0755 ${WORKDIR}/load_images.sh \
        ${D}/usr/share/sonic/images/load_images.sh

    # Stamp the low-priority preload default from layer.conf into the script.
    if [ "${SONIC_PRELOAD_ENABLE_LOWPRI}" = "1" ]; then
        sed -i 's|SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI:-1|SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI:-1|g' \
            ${D}/usr/share/sonic/images/load_images.sh
    else
        sed -i 's|SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI:-1|SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI:-0|g' \
            ${D}/usr/share/sonic/images/load_images.sh
    fi
}

FILES:${PN} += " \
    ${systemd_system_unitdir}/sonic-preload-docker-images.service \
    ${systemd_system_unitdir}/sonic-preload-docker-images-lowpri.service \
    /usr/share/sonic/images/load_images.sh \
"
