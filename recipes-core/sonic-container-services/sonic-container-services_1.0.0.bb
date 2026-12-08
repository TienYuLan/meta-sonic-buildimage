SUMMARY = "SONiC core container systemd services"
DESCRIPTION = "Provides SONiC container systemd units and control scripts"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

# Root prepend (not files/image_config/copp/) so upstream copp_cfg.j2 is used
# without shadowing the layer's own copp-config.service/.sh.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/:"

# Container services as upstream builds them: slave.mk renders each
# files/build_templates/[per_namespace/]<name>.service.j2 with j2, and
# sonic_debian_extension.j2 installs the service scripts from files/scripts in
# /usr/local/bin. The units run those scripts, which call the container control
# scripts /usr/bin/<name>.sh (upstream: docker_image_ctl.j2 renderings).
SONIC_SERVICE_TEMPLATES = " \
    swss:per_namespace/swss \
    syncd:per_namespace/syncd \
    bgp:per_namespace/bgp \
    teamd:per_namespace/teamd \
    lldp:per_namespace/lldp \
    bmp:per_namespace/bmp \
    snmp:snmp \
    sysmgr:sysmgr \
    radv:radv \
    gnmi:gnmi \
    mgmt-framework:mgmt-framework \
    pmon:pmon \
    eventd:eventd \
    dhcp_relay:dhcp_relay \
    nat:nat \
    sflow:sflow \
"
SONIC_SERVICE_SCRIPTS = " \
    swss.sh syncd.sh syncd_common.sh bgp.sh teamd.sh lldp.sh radv.sh snmp.sh \
    gnmi.sh bmp.sh mgmt-framework.sh asic_status.sh asic_status.py write_standby.py \
"

SRC_URI = " \
    file://database.service \
    file://copp-config.service \
    file://swss.service.d/copp-config.conf \
    file://sonic-timeout-stop.conf \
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
    ${@' '.join('file://files/build_templates/%s.service.j2' % t.split(':')[1] for t in d.getVar('SONIC_SERVICE_TEMPLATES').split())} \
    ${@' '.join('file://files/scripts/' + s for s in d.getVar('SONIC_SERVICE_SCRIPTS').split())} \
    file://files/image_config/misc/docker-wait-any \
    file://files/image_config/constants/constants.yml \
    file://files/image_config/copp/copp_cfg.j2 \
    file://files/image_config/sysctl/sysctl-net.conf \
    file://files/image_config/ebtables/ebtables.filter.cfg \
    file://90-sonic-networkd.conf \
    file://00-sonic-unmanaged.network \
"

inherit systemd sonic-upstream python3native

DEPENDS += "python3-jinja2-native"

SYSTEMD_SERVICE:${PN} = "database.service copp-config.service ${@' '.join(t.split(':')[0] + '.service' for t in d.getVar('SONIC_SERVICE_TEMPLATES').split())}"
# Enablement is owned by systemd-sonic-generator via generated_services.conf.
SYSTEMD_AUTO_ENABLE:${PN} = "disable"

RDEPENDS:${PN} += "docker bash sonic-config-engine sonic-db-cli python3 python3-json python3-swsscommon util-linux ebtables"
# docker-wait-any (docker API, sonic_py_common); pgrep in snmp.service;
# write_standby.py (bgp ExecStopPost) uses swsscommon and sonic_py_common
RDEPENDS:${PN} += "python3-docker sonic-py-common procps"

# j2 values from slave.mk for a single-ASIC marvell-prestera image. Upstream
# runs the containers as the admin user; this image has only root.
python do_compile() {
    import os
    import sys

    sys.path.insert(0, d.getVar('RECIPE_SYSROOT_NATIVE') + d.getVar('PYTHON_SITEPACKAGES_DIR'))
    import jinja2

    outdir = os.path.join(d.getVar('B'), 'units')
    os.makedirs(outdir, exist_ok=True)
    templates = os.path.join(d.getVar('WORKDIR'), 'files', 'build_templates')
    env = jinja2.Environment(loader=jinja2.FileSystemLoader(templates),
                             keep_trailing_newline=True,
                             undefined=jinja2.StrictUndefined)
    for entry in d.getVar('SONIC_SERVICE_TEMPLATES').split():
        name, template = entry.split(':')
        text = env.get_template(template + '.service.j2').render(
            docker_container_name=name,
            multi_instance='false',
            sonic_asic_platform='marvell-prestera',
            sonicadmin_user='root')
        if name == 'bmp':
            # The pinned upstream has no FEATURE entry for bmp, so featured
            # never starts it; keep the BMP container starting with sonic.target.
            if '[Install]' in text:
                bb.fatal('bmp.service.j2 now has an [Install] section; review the bmp addition')
            text = text.rstrip('\n') + '\n\n[Install]\nWantedBy=sonic.target\n'
        with open(os.path.join(outdir, name + '.service'), 'w') as f:
            f.write(text)
}

do_install() {
    install -d ${D}${systemd_system_unitdir}
    install -d ${D}${bindir}
    install -d ${D}${sysconfdir}/sonic

    install -m 0644 ${WORKDIR}/database.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${WORKDIR}/copp-config.service ${D}${systemd_system_unitdir}/
    install -m 0644 ${B}/units/*.service ${D}${systemd_system_unitdir}/
    install -d ${D}${systemd_system_unitdir}/swss.service.d
    install -m 0644 ${WORKDIR}/swss.service.d/copp-config.conf ${D}${systemd_system_unitdir}/swss.service.d/
    for unit in database ${@' '.join(t.split(':')[0] for t in d.getVar('SONIC_SERVICE_TEMPLATES').split())}; do
        install -d ${D}${systemd_system_unitdir}/$unit.service.d
        install -m 0644 ${WORKDIR}/sonic-timeout-stop.conf ${D}${systemd_system_unitdir}/$unit.service.d/
    done

    # Upstream service scripts, run by the units above
    install -d ${D}${prefix}/local/bin
    for script in ${SONIC_SERVICE_SCRIPTS}; do
        install -m 0755 ${WORKDIR}/files/scripts/$script ${D}${prefix}/local/bin/$script
    done
    install -m 0755 ${WORKDIR}/files/image_config/misc/docker-wait-any ${D}${bindir}/docker-wait-any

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
    ${systemd_system_unitdir}/*.service \
    ${systemd_system_unitdir}/*.service.d \
    ${prefix}/local/bin/* \
    ${bindir}/docker-wait-any \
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
