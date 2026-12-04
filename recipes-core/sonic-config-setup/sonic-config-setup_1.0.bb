SUMMARY = "SONiC config-setup service"
DESCRIPTION = "Installs upstream files/image_config/config-setup to the \
upstream paths with config-setup.service. On a boot without \
/etc/sonic/config_db.json (first boot), config-setup generates the factory \
default through the factory-default hooks or the default_sku preset and loads \
it with 'config reload'. When a platform ships <hwsku>/factory_config_db.json \
(for example from a BSP layer), 10-platform-factory-config renders it with \
'sonic-cfggen -H', so the MAC comes from the hardware; otherwise the \
default_sku preset is used, as upstream."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

inherit systemd sonic-upstream

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/files/image_config/config-setup/:"

SRC_URI = " \
    file://config-setup \
    file://config-setup.conf \
    file://config-setup.service \
    file://10-platform-factory-config \
    file://generated_services.conf \
    file://init_cfg.json \
"

S = "${WORKDIR}"

SYSTEMD_SERVICE:${PN} = "config-setup.service"
SYSTEMD_AUTO_ENABLE:${PN} = "enable"

# config-setup runs "run-parts --list" (busybox run-parts has no --list),
# jq for "factory keep-basic", and "config reload" from sonic-utilities.
RDEPENDS:${PN} += "bash debianutils-run-parts jq sonic-config-engine sonic-db-cli sonic-utilities"

do_install() {
    # Upstream paths from files/build_templates/sonic_debian_extension.j2
    install -d ${D}${bindir}
    install -m 0755 ${S}/config-setup ${D}${bindir}/config-setup
    install -d ${D}${sysconfdir}/config-setup
    install -m 0644 ${S}/config-setup.conf ${D}${sysconfdir}/config-setup/config-setup.conf
    install -d ${D}${systemd_system_unitdir}
    install -m 0644 ${S}/config-setup.service ${D}${systemd_system_unitdir}/config-setup.service

    install -d ${D}${sysconfdir}/config-setup/factory-default-hooks.d
    install -m 0755 ${S}/10-platform-factory-config ${D}${sysconfdir}/config-setup/factory-default-hooks.d/
    install -d ${D}${sysconfdir}/config-setup/config-migration-pre-hooks.d
    install -d ${D}${sysconfdir}/config-setup/config-migration-post-hooks.d
    install -d ${D}${localstatedir}/lib/config-setup

    install -d ${D}${sysconfdir}/sonic
    install -m 0644 ${S}/generated_services.conf ${D}${sysconfdir}/sonic/generated_services.conf
    install -m 0644 ${S}/init_cfg.json ${D}${sysconfdir}/sonic/init_cfg.json
}

FILES:${PN} = " \
    ${bindir}/config-setup \
    ${systemd_system_unitdir}/config-setup.service \
    ${localstatedir}/lib/config-setup/ \
    ${sysconfdir}/config-setup/ \
    ${sysconfdir}/sonic/ \
"
