SUMMARY = "SONiC Platform API for Marvell rd98dx35xx_cn9131"
DESCRIPTION = "sonic_platform Python package, init service and platform \
device directory for Marvell rd98dx35xx / CN9131."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = " \
    file://setup.py \
    file://sonic_platform/__init__.py \
    file://sonic_platform/chassis.py \
    file://sonic_platform/component.py \
    file://sonic_platform/eeprom.py \
    file://sonic_platform/platform.py \
    file://sonic_platform/sfp.py \
    file://sonic_platform/sfp_event.py \
    file://sonic_platform/utils.py \
    file://sonic_platform/watchdog.py \
    file://0001-chassis-add-the-system-LED-methods.patch \
    file://0002-service-keep-the-init-service-active-after-it-exits.patch \
    file://scripts/rd98dx35xx-cn9131-init.sh \
    file://service/rd98dx35xx-cn9131-init.service \
    file://utils/get-base-mac.py \
    file://913x/etc/modules-load.d/marvell.conf \
    file://913x/etc/sysctl.d/98-sysctl.conf \
    file://913x/etc/fw_env.config \
"

S = "${WORKDIR}"

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/platform/marvell-prestera/mrvl-prestera/platform/arm64/:"

inherit setuptools3 systemd sonic-upstream

SYSTEMD_SERVICE:${PN} = "rd98dx35xx-cn9131-init.service"
SYSTEMD_AUTO_ENABLE:${PN} = "enable"

DEPENDS += "sonic-py-common sonic-platform-common"
RDEPENDS:${PN} += "python3-core sonic-py-common sonic-platform-common bash"
# Upstream ships mvcpss.ko in the sonic-platform-rd98dx35xx-cn9131 package;
# 913x/etc/modules-load.d/marvell.conf loads it at boot.
RDEPENDS:${PN} += "mrvl-prestera-mvcpss"
# fw_printenv/fw_setenv, as in upstream build_debian.sh (libubootenv-tool on
# arm64). rd98dx35xx-cn9131-init.sh reads the U-Boot ethaddr with it.
RDEPENDS:${PN} += "libubootenv-bin"

do_configure:prepend() {
    sed -i 's/^sonic_dependencies\s*=.*/sonic_dependencies = []/g' ${S}/setup.py || true
    sed -i 's/^dependencies\s*=.*/dependencies = []/g' ${S}/setup.py || true
    sed -i 's/sys\.exit(1)/pass/g' ${S}/setup.py || true
}

do_install:append() {
    install -d ${D}${base_prefix}/usr/local/bin
    install -m 0755 ${WORKDIR}/scripts/rd98dx35xx-cn9131-init.sh \
                    ${D}${base_prefix}/usr/local/bin/rd98dx35xx-cn9131-init.sh
    install -m 0755 ${WORKDIR}/utils/get-base-mac.py \
                    ${D}${base_prefix}/usr/local/bin/get-base-mac.py

    install -d ${D}${systemd_system_unitdir}
    install -m 0644 ${WORKDIR}/service/rd98dx35xx-cn9131-init.service \
                    ${D}${systemd_system_unitdir}/rd98dx35xx-cn9131-init.service
    install -d ${D}${sysconfdir}/modules-load.d
    install -m 0644 ${WORKDIR}/913x/etc/modules-load.d/marvell.conf ${D}${sysconfdir}/modules-load.d/
    install -d ${D}${sysconfdir}/sysctl.d
    install -m 0644 ${WORKDIR}/913x/etc/sysctl.d/98-sysctl.conf ${D}${sysconfdir}/sysctl.d/
    install -m 0644 ${WORKDIR}/913x/etc/fw_env.config ${D}${sysconfdir}/fw_env.config
}

FILES:${PN} += " \
    ${base_prefix}/usr/local/bin/rd98dx35xx-cn9131-init.sh \
    ${base_prefix}/usr/local/bin/get-base-mac.py \
    ${systemd_system_unitdir}/rd98dx35xx-cn9131-init.service \
    ${sysconfdir}/modules-load.d/marvell.conf \
    ${sysconfdir}/sysctl.d/98-sysctl.conf \
    ${sysconfdir}/fw_env.config \
"
