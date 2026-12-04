SUMMARY = "SONiC Device Data for Marvell rd98DX35xx CN9131"
DESCRIPTION = "Installs /usr/share/sonic/device/<platform>/ with HWSKU data and SONiC platform metadata from the upstream checkout (Marvell RD reference board). fast-reboot_order, warm-reboot_order and swss_dependent, which upstream generates at build time, are layer files."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SONIC_PLATFORM    = "arm64-marvell_rd98DX35xx_cn9131-r0"
SONIC_HWSKU       = "rd98DX35xx_cn9131"

inherit sonic-upstream

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/:"

SRC_URI = " \
    file://fast-reboot_order \
    file://warm-reboot_order \
    file://swss_dependent \
    file://files/image_config/snmp/snmp.yml \
    file://device/marvell/${SONIC_PLATFORM}/installer.conf \
    file://device/marvell/${SONIC_PLATFORM}/plugins/eeprom.py \
    file://device/marvell/${SONIC_PLATFORM}/default_sku \
    file://device/marvell/${SONIC_PLATFORM}/platform_asic \
    file://device/marvell/${SONIC_PLATFORM}/pmon_daemon_control.json \
    file://device/marvell/${SONIC_PLATFORM}/system_health_monitoring_config.json \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/port_config.ini \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/profile.ini \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/sai.profile \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-Board-ac5x-rd-32x1G-16x2_5G-6x25G.md5 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-Board-ac5x-rd-32x1G-16x2_5G-6x25G.xml \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-L1-AC5X-RD-32x1G-16x2_5G-6x25G.md5 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-L1-AC5X-RD-32x1G-16x2_5G-6x25G.xml \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-PP-AC5X-RD.md5 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/ASK-PP-AC5X-RD.xml \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/SAI-AC5X-RD-32x1G-16x2_5G-6x25G.md5 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/SAI-AC5X-RD-32x1G-16x2_5G-6x25G.xml \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/buffers_defaults_t0.j2 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/buffers_defaults_t1.j2 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/buffers.json.j2 \
    file://device/marvell/${SONIC_PLATFORM}/${SONIC_HWSKU}/qos.json.j2 \
"

S = "${WORKDIR}"

do_install() {
    DEVDIR="${D}${datadir}/sonic/device/${SONIC_PLATFORM}"
    UPDEV="${S}/device/marvell/${SONIC_PLATFORM}"
    HWSKUDIR="${DEVDIR}/${SONIC_HWSKU}"

    install -d ${DEVDIR}
    install -d ${DEVDIR}/plugins
    install -m 0644 ${UPDEV}/installer.conf ${DEVDIR}/
    install -m 0644 ${UPDEV}/plugins/eeprom.py ${DEVDIR}/plugins/
    install -m 0644 ${UPDEV}/default_sku         ${DEVDIR}/
    install -m 0644 ${UPDEV}/platform_asic        ${DEVDIR}/
    install -m 0644 ${UPDEV}/pmon_daemon_control.json  ${DEVDIR}/
    install -m 0644 ${UPDEV}/system_health_monitoring_config.json ${DEVDIR}/

    install -d ${HWSKUDIR}
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/port_config.ini ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/profile.ini     ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/sai.profile      ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-Board-ac5x-rd-32x1G-16x2_5G-6x25G.md5 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-Board-ac5x-rd-32x1G-16x2_5G-6x25G.xml ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-L1-AC5X-RD-32x1G-16x2_5G-6x25G.md5 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-L1-AC5X-RD-32x1G-16x2_5G-6x25G.xml ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-PP-AC5X-RD.md5 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/ASK-PP-AC5X-RD.xml ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/SAI-AC5X-RD-32x1G-16x2_5G-6x25G.md5 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/SAI-AC5X-RD-32x1G-16x2_5G-6x25G.xml ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/buffers_defaults_t0.j2 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/buffers_defaults_t1.j2 ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/buffers.json.j2  ${HWSKUDIR}/
    install -m 0644 ${UPDEV}/${SONIC_HWSKU}/qos.json.j2      ${HWSKUDIR}/

    # /host/machine.conf
    install -d ${D}/host
    printf "onie_platform=%s\nonie_machine=%s\nonie_arch=arm64\n" \
        "${SONIC_PLATFORM}" "marvell_rd98DX35xx_cn9131" \
        > ${D}/host/machine.conf

    # /usr/share/sonic/platform symlink for container compatibility
    ln -sf ${datadir}/sonic/device/${SONIC_PLATFORM} \
           ${D}${datadir}/sonic/platform

    install -d ${D}${sysconfdir}/sonic
    install -m 0644 ${S}/files/image_config/snmp/snmp.yml ${D}${sysconfdir}/sonic/snmp.yml
    install -m 0644 ${S}/fast-reboot_order ${D}${sysconfdir}/sonic/fast-reboot_order
    install -m 0644 ${S}/warm-reboot_order ${D}${sysconfdir}/sonic/warm-reboot_order
    install -m 0644 ${S}/swss_dependent ${D}${sysconfdir}/sonic/swss_dependent

    # /etc/sonic/sonic-environment
    install -d ${D}${sysconfdir}/sonic
    printf "PLATFORM=%s\nHWSKU=%s\nDEVICE_TYPE=\nASIC_TYPE=%s\n" "${SONIC_PLATFORM}" "${SONIC_HWSKU}" "$(awk '{print $1}' ${UPDEV}/platform_asic)" \
        > ${D}${sysconfdir}/sonic/sonic-environment
}

FILES:${PN} += " \
    /host/machine.conf \
    ${datadir}/sonic/device/ \
    ${datadir}/sonic/platform \
    ${sysconfdir}/sonic/sonic-environment \
    ${sysconfdir}/sonic/snmp.yml \
    ${sysconfdir}/sonic/fast-reboot_order \
    ${sysconfdir}/sonic/warm-reboot_order \
    ${sysconfdir}/sonic/swss_dependent \
"
