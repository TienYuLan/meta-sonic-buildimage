SUMMARY = "SONiC core container systemd services"
DESCRIPTION = "Provides SONiC container systemd units and control scripts"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

# Root prepend (not files/image_config/copp/) so upstream copp_cfg.j2 is used
# without shadowing the layer's own copp-config.service/.sh.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/:"

SRC_URI = " \
    file://database.service \
    file://copp-config.service \
    file://bgp.service \
    file://swss.service \
    file://syncd.service \
    file://teamd.service \
    file://lldp.service \
    file://sysmgr.service \
    file://snmp.service \
    file://bmp.service \
    file://pmon.service \
    file://eventd.service \
    file://dhcp_relay.service \
    file://radv.service \
    file://gnmi.service \
    file://mgmt-framework.service \
    file://nat.service \
    file://sflow.service \
    file://database.sh \
    file://copp-config.sh \
    file://bgp.sh \
    file://sonic-db-init.sh \
    file://swss.sh \
    file://syncd.sh \
    file://teamd.sh \
    file://lldp.sh \
    file://sysmgr.sh \
    file://snmp.sh \
    file://bmp.sh \
    file://pmon.sh \
    file://eventd.sh \
    file://dhcp_relay.sh \
    file://radv.sh \
    file://gnmi.sh \
    file://mgmt-framework.sh \
    file://nat.sh \
    file://sflow.sh \
    file://sonic-container-generic.sh \
    file://files/image_config/constants/constants.yml \
    file://files/image_config/copp/copp_cfg.j2 \
    file://files/image_config/sysctl/sysctl-net.conf \
    file://files/image_config/ebtables/ebtables.filter.cfg \
    file://90-sonic-networkd.conf \
    file://00-sonic-unmanaged.network \
"

inherit systemd sonic-upstream

SYSTEMD_SERVICE:${PN} = "database.service copp-config.service bgp.service swss.service syncd.service teamd.service lldp.service sysmgr.service snmp.service bmp.service pmon.service eventd.service dhcp_relay.service radv.service gnmi.service mgmt-framework.service nat.service sflow.service"
# Enablement is owned by systemd-sonic-generator via generated_services.conf.
SYSTEMD_AUTO_ENABLE:${PN} = "disable"

RDEPENDS:${PN} += "docker bash sonic-config-engine sonic-db-cli python3 python3-json python3-swsscommon util-linux ebtables"

do_install() {
    install -d ${D}${systemd_system_unitdir}
    install -d ${D}${bindir}
    install -d ${D}${sysconfdir}/sonic

    install -m 0644 ${WORKDIR}/database.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/copp-config.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/bgp.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/swss.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/syncd.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/teamd.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/lldp.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/sysmgr.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/snmp.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/bmp.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/pmon.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/eventd.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/dhcp_relay.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/radv.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/gnmi.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/mgmt-framework.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/nat.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/sflow.service ${D}${systemd_system_unitdir}/

    install -m 0755 ${WORKDIR}/database.sh ${D}${bindir}/database.sh
    install -m 0755 ${WORKDIR}/copp-config.sh ${D}${bindir}/copp-config.sh
    install -m 0755 ${WORKDIR}/bgp.sh ${D}${bindir}/bgp.sh
    install -m 0755 ${WORKDIR}/sonic-db-init.sh ${D}${bindir}/sonic-db-init.sh
    install -m 0755 ${WORKDIR}/swss.sh ${D}${bindir}/swss.sh
    install -m 0755 ${WORKDIR}/syncd.sh ${D}${bindir}/syncd.sh
    install -m 0755 ${WORKDIR}/teamd.sh ${D}${bindir}/teamd.sh
    install -m 0755 ${WORKDIR}/lldp.sh ${D}${bindir}/lldp.sh
    install -m 0755 ${WORKDIR}/sysmgr.sh ${D}${bindir}/sysmgr.sh
    install -m 0755 ${WORKDIR}/snmp.sh ${D}${bindir}/snmp.sh
    install -m 0755 ${WORKDIR}/bmp.sh ${D}${bindir}/bmp.sh
    install -m 0755 ${WORKDIR}/pmon.sh ${D}${bindir}/pmon.sh
    install -m 0755 ${WORKDIR}/eventd.sh ${D}${bindir}/eventd.sh
    install -m 0755 ${WORKDIR}/dhcp_relay.sh ${D}${bindir}/dhcp_relay.sh
    install -m 0755 ${WORKDIR}/radv.sh ${D}${bindir}/radv.sh
    install -m 0755 ${WORKDIR}/gnmi.sh ${D}${bindir}/gnmi.sh
    install -m 0755 ${WORKDIR}/mgmt-framework.sh ${D}${bindir}/mgmt-framework.sh
    install -m 0755 ${WORKDIR}/nat.sh ${D}${bindir}/nat.sh
    install -m 0755 ${WORKDIR}/sflow.sh ${D}${bindir}/sflow.sh
    install -m 0755 ${WORKDIR}/sonic-container-generic.sh ${D}${bindir}/sonic-container-generic.sh
    install -m 0644 ${WORKDIR}/files/image_config/constants/constants.yml ${D}${sysconfdir}/sonic/constants.yml
    # Official SONiC CoPP template (files/image_config/copp/copp_cfg.j2);
    # rendered to /etc/sonic/copp_cfg.json by copp-config.service before swss starts.
    install -d ${D}${datadir}/sonic/templates
    install -m 0644 ${WORKDIR}/files/image_config/copp/copp_cfg.j2 ${D}${datadir}/sonic/templates/copp_cfg.j2
    install -d ${D}${sysconfdir}/sysctl.d
    install -d ${D}${sysconfdir}/systemd/networkd.conf.d
    # Official SONiC files/image_config/sysctl/sysctl-net.conf; upstream merges it
    # into /etc/sysctl.conf at build time. Sorts after 99-sysctl.conf, so it wins.
    # The augtool merge upstream drops the quotes around values; systemd-sysctl keeps
    # them and the kernel rejects '"32768 50001"', so strip them here.
    sed -e 's/="\(.*\)"$/=\1/' ${WORKDIR}/files/image_config/sysctl/sysctl-net.conf > ${D}${sysconfdir}/sysctl.d/sysctl-net.conf
    chmod 0644 ${D}${sysconfdir}/sysctl.d/sysctl-net.conf
    install -m 0644 ${WORKDIR}/90-sonic-networkd.conf ${D}${sysconfdir}/systemd/networkd.conf.d/
    # Sorts before catch-all network files such as poky's 80-wired.network, so
    # networkd leaves SONiC netdevs alone.
    install -d ${D}${systemd_unitdir}/network
    install -m 0644 ${WORKDIR}/00-sonic-unmanaged.network ${D}${systemd_unitdir}/network/
    # Upstream build_debian.sh copies the ebtables rules to /etc; database.sh
    # loads them after the database container starts.
    install -m 0644 ${WORKDIR}/files/image_config/ebtables/ebtables.filter.cfg ${D}${sysconfdir}/ebtables.filter.cfg
}

FILES:${PN} += " \
    ${systemd_system_unitdir}/database.service \
    ${systemd_system_unitdir}/copp-config.service \
    ${systemd_system_unitdir}/bgp.service \
    ${systemd_system_unitdir}/swss.service \
    ${systemd_system_unitdir}/syncd.service \
    ${systemd_system_unitdir}/teamd.service \
    ${systemd_system_unitdir}/lldp.service \
    ${systemd_system_unitdir}/sysmgr.service \
    ${systemd_system_unitdir}/snmp.service \
    ${systemd_system_unitdir}/bmp.service \
    ${systemd_system_unitdir}/pmon.service \
    ${systemd_system_unitdir}/eventd.service \
    ${systemd_system_unitdir}/dhcp_relay.service \
    ${systemd_system_unitdir}/radv.service \
    ${systemd_system_unitdir}/gnmi.service \
    ${systemd_system_unitdir}/mgmt-framework.service \
    ${systemd_system_unitdir}/nat.service \
    ${systemd_system_unitdir}/sflow.service \
    ${bindir}/database.sh \
    ${bindir}/copp-config.sh \
    ${bindir}/bgp.sh \
    ${bindir}/sonic-db-init.sh \
    ${bindir}/swss.sh \
    ${bindir}/syncd.sh \
    ${bindir}/teamd.sh \
    ${bindir}/lldp.sh \
    ${bindir}/sysmgr.sh \
    ${bindir}/snmp.sh \
    ${bindir}/bmp.sh \
    ${bindir}/pmon.sh \
    ${bindir}/eventd.sh \
    ${bindir}/dhcp_relay.sh \
    ${bindir}/radv.sh \
    ${bindir}/gnmi.sh \
    ${bindir}/mgmt-framework.sh \
    ${bindir}/nat.sh \
    ${bindir}/sflow.sh \
    ${bindir}/sonic-container-generic.sh \
    ${sysconfdir}/sonic/constants.yml \
    ${datadir}/sonic/templates/copp_cfg.j2 \
    ${sysconfdir}/sysctl.d/sysctl-net.conf \
    ${sysconfdir}/systemd/networkd.conf.d/90-sonic-networkd.conf \
    ${systemd_unitdir}/network/00-sonic-unmanaged.network \
    ${sysconfdir}/ebtables.filter.cfg \
"
