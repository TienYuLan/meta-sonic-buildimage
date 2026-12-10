SUMMARY = "SONiC host image configuration services"
DESCRIPTION = "Host oneshot services and helper scripts from upstream files/image_config and files/build_templates, installed to the upstream paths. Units listed in generated_services.conf start at boot; the others are installed but not enabled."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

inherit systemd sonic-upstream python3native

DEPENDS += "python3-jinja2-native"

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/files/image_config/:${SONIC_UPSTREAM_DIR}/files/build_templates/:"

SRC_URI = " \
    file://hostname/hostname-config.service \
    file://hostname/hostname-config.sh \
    file://bannerconfig/banner-config.service \
    file://bannerconfig/banner-config.sh \
    file://cli_sessions/serial-config.service \
    file://cli_sessions/serial-config.sh \
    file://cli_sessions/tmout-env.sh.j2 \
    file://cli_sessions/sysrq-sysctl.conf.j2 \
    file://warmboot-finalizer/warmboot-finalizer.service \
    file://warmboot-finalizer/finalize-warmboot.sh \
    file://logrotate/logrotate-config.service \
    file://logrotate/logrotate-config.sh \
    file://logrotate/rsyslog.j2 \
    file://logrotate/on_demand_archived_log_clean_up.j2 \
    file://logrotate/logrotateOverride.conf \
    file://logrotate/timerOverride.conf \
    file://rsyslog/rsyslog-config.service \
    file://rsyslog/rsyslog-config.sh \
    file://rsyslog/rsyslog.conf.j2 \
    file://rsyslog/rsyslog-container.conf.j2 \
    file://rsyslog/rsyslog.d \
    file://systemd/journald.conf \
    file://journald-forward-to-syslog.conf \
    file://pcie-check/pcie-check.service \
    file://pcie-check/pcie-check.sh \
    file://system-health/system-health.service \
    file://monit/monitrc \
    file://monit/conf.d/sonic-host \
    file://monit/container_checker \
    file://monit/memory_checker \
    file://0001-memory_checker-read-the-cgroup-v2-memory-files.patch \
    file://monit/restart_service \
    file://monit/arp_update_checker \
    file://monit/control_plane_drop_check \
    file://monit/mgmt_oper_status.py \
    file://chrony/chrony-config.sh \
    file://chrony/chronyd-starter.sh \
    file://chrony/chrony.conf.j2 \
    file://chrony/chrony.keys.j2 \
    file://chrony/override.conf \
    file://chrony/check_ntp_status.sh \
    file://interfaces/interfaces-config.service \
    file://interfaces/interfaces-config.sh \
    file://resolv-config/resolv-config.service \
    file://resolv-config/resolv-config.sh \
    file://resolv-config/resolv.conf.j2 \
    file://backend_acl/backend-acl.service \
    file://watchdog-control/watchdog-control.service \
    file://watchdog-control/watchdog-control.sh \
    file://tacacs-config.service \
    file://tacacs-config.timer \
"

S = "${WORKDIR}"

SYSTEMD_SERVICE:${PN} = "hostname-config.service banner-config.service serial-config.service warmboot-finalizer.service logrotate-config.service rsyslog-config.service pcie-check.service system-health.service interfaces-config.service resolv-config.service backend-acl.service watchdog-control.service tacacs-config.service tacacs-config.timer"
# Enablement is owned by systemd-sonic-generator via generated_services.conf.
SYSTEMD_AUTO_ENABLE:${PN} = "disable"

RDEPENDS:${PN} += "bash sonic-config-engine sonic-db-cli"
# Host packages upstream build_debian.sh installs for these configs: logrotate
# runs the rotation that logrotate-config prepares, and auditd consumes audit
# records (journald enables kernel auditing; without auditd the kernel prints
# every record to the console).
RDEPENDS:${PN} += "logrotate auditd"
# rsyslog-config.service renders /etc/rsyslog.conf (ip -j | jq) and restarts
# the host rsyslog, which receives the logs every container forwards.
RDEPENDS:${PN} += "rsyslog iproute2-ip jq"
# system-health.service runs healthd, which checks services through monit.
# The monit checkers are Python scripts using swsscommon and docker.
RDEPENDS:${PN} += "sonic-system-health monit python3-docker python3-swsscommon python3-syslog sonic-py-common"
# chrony.service with upstream's override; "show ntp" runs chronyc and
# chrony.conf.j2 reads leap seconds from right/UTC.
RDEPENDS:${PN} += "chrony chronyc tzdata-right"

# Upstream renders rsyslog.d/00-sonic.conf.j2 with j2 at build time. The
# system-eventd rsyslog plugin (omprog to rsyslog_plugin) is not ported, so
# render it as with INCLUDE_SYSTEM_EVENTD=n.
python do_compile() {
    import os
    import sys

    sys.path.insert(0, d.getVar('RECIPE_SYSROOT_NATIVE') + d.getVar('PYTHON_SITEPACKAGES_DIR'))
    import jinja2

    outdir = os.path.join(d.getVar('B'), 'rendered')
    os.makedirs(outdir, exist_ok=True)
    env = jinja2.Environment(
        loader=jinja2.FileSystemLoader(os.path.join(d.getVar('WORKDIR'), 'rsyslog', 'rsyslog.d')),
        keep_trailing_newline=True,
        undefined=jinja2.StrictUndefined)
    text = env.get_template('00-sonic.conf.j2').render(
        include_system_eventd='n',
        build_reduce_image_size='n')
    with open(os.path.join(outdir, '00-sonic.conf'), 'w') as f:
        f.write(text)
}

do_install() {
    install -d ${D}${systemd_system_unitdir}
    install -d ${D}${bindir}
    install -d ${D}${prefix}/local/bin
    install -d ${D}${datadir}/sonic/templates

    install -m 0644 ${WORKDIR}/hostname/hostname-config.service \
                    ${WORKDIR}/bannerconfig/banner-config.service \
                    ${WORKDIR}/cli_sessions/serial-config.service \
                    ${WORKDIR}/warmboot-finalizer/warmboot-finalizer.service \
                    ${WORKDIR}/logrotate/logrotate-config.service \
                    ${WORKDIR}/rsyslog/rsyslog-config.service \
                    ${WORKDIR}/pcie-check/pcie-check.service \
                    ${WORKDIR}/system-health/system-health.service \
                    ${WORKDIR}/interfaces/interfaces-config.service \
                    ${WORKDIR}/resolv-config/resolv-config.service \
                    ${WORKDIR}/backend_acl/backend-acl.service \
                    ${WORKDIR}/watchdog-control/watchdog-control.service \
                    ${WORKDIR}/tacacs-config.service \
                    ${WORKDIR}/tacacs-config.timer \
                    ${D}${systemd_system_unitdir}/

    install -m 0755 ${WORKDIR}/hostname/hostname-config.sh \
                    ${WORKDIR}/bannerconfig/banner-config.sh \
                    ${WORKDIR}/cli_sessions/serial-config.sh \
                    ${WORKDIR}/logrotate/logrotate-config.sh \
                    ${WORKDIR}/rsyslog/rsyslog-config.sh \
                    ${WORKDIR}/pcie-check/pcie-check.sh \
                    ${WORKDIR}/interfaces/interfaces-config.sh \
                    ${WORKDIR}/resolv-config/resolv-config.sh \
                    ${D}${bindir}/
    install -m 0755 ${WORKDIR}/warmboot-finalizer/finalize-warmboot.sh \
                    ${WORKDIR}/watchdog-control/watchdog-control.sh \
                    ${D}${prefix}/local/bin/

    install -m 0644 ${WORKDIR}/cli_sessions/tmout-env.sh.j2 \
                    ${WORKDIR}/cli_sessions/sysrq-sysctl.conf.j2 \
                    ${WORKDIR}/rsyslog/rsyslog.conf.j2 \
                    ${WORKDIR}/rsyslog/rsyslog-container.conf.j2 \
                    ${WORKDIR}/logrotate/rsyslog.j2 \
                    ${WORKDIR}/logrotate/on_demand_archived_log_clean_up.j2 \
                    ${WORKDIR}/resolv-config/resolv.conf.j2 \
                    ${D}${datadir}/sonic/templates/

    install -d ${D}${sysconfdir}/rsyslog.d
    install -m 0644 ${B}/rendered/00-sonic.conf \
                    ${WORKDIR}/rsyslog/rsyslog.d/*.conf \
                    ${WORKDIR}/rsyslog/rsyslog.d/*.json \
                    ${D}${sysconfdir}/rsyslog.d/

    # Upstream replaces /etc/systemd/journald.conf with its own; keep the base
    # image's file and apply the upstream settings as drop-ins.
    install -d ${D}${sysconfdir}/systemd/journald.conf.d
    install -m 0644 ${WORKDIR}/systemd/journald.conf \
                    ${D}${sysconfdir}/systemd/journald.conf.d/50-sonic.conf
    install -m 0644 ${WORKDIR}/journald-forward-to-syslog.conf \
                    ${D}${sysconfdir}/systemd/journald.conf.d/50-sonic-forward-to-syslog.conf

    # Upstream sonic_debian_extension.j2 / build_debian.sh logrotate setup.
    install -d ${D}${sysconfdir}/systemd/system/logrotate.timer.d \
               ${D}${sysconfdir}/systemd/system/logrotate.service.d \
               ${D}${sysconfdir}/tmpfiles.d
    install -m 0644 ${WORKDIR}/logrotate/timerOverride.conf \
                    ${D}${sysconfdir}/systemd/system/logrotate.timer.d/
    install -m 0644 ${WORKDIR}/logrotate/logrotateOverride.conf \
                    ${D}${sysconfdir}/systemd/system/logrotate.service.d/
    printf 'd\t/dev/shm/logrotate/ 0755 root root\n' \
        > ${D}${sysconfdir}/tmpfiles.d/tmpfs-logrotate.conf

    # Upstream build_debian.sh auditd log directory drop-in.
    install -d ${D}${sysconfdir}/systemd/system/auditd.service.d
    printf '[Service]\nLogsDirectory=audit\nLogsDirectoryMode=0750\n' \
        > ${D}${sysconfdir}/systemd/system/auditd.service.d/log-directory.conf

    # Upstream sonic_debian_extension.j2: monit configuration and checkers,
    # with monit's state in /dev/shm/monit.
    install -d ${D}${sysconfdir}/monit/conf.d
    install -m 0600 ${WORKDIR}/monit/monitrc ${D}${sysconfdir}/monit/
    install -m 0600 ${WORKDIR}/monit/conf.d/sonic-host ${D}${sysconfdir}/monit/conf.d/
    install -m 0755 ${WORKDIR}/monit/container_checker \
                    ${WORKDIR}/monit/memory_checker \
                    ${WORKDIR}/monit/restart_service \
                    ${WORKDIR}/monit/arp_update_checker \
                    ${WORKDIR}/monit/control_plane_drop_check \
                    ${WORKDIR}/monit/mgmt_oper_status.py \
                    ${D}${bindir}/
    printf 'd\t/dev/shm/monit/ 0755 root root\n' \
        > ${D}${sysconfdir}/tmpfiles.d/tmpfs-monit.conf

    # Upstream sonic_debian_extension.j2: chrony configuration. It enables
    # chrony.service again after adding override.conf, whose [Install] moves
    # it to sonic.target; these links are what that leaves, with Debian's
    # chronyd.service alias.
    install -m 0755 ${WORKDIR}/chrony/chrony-config.sh ${D}${bindir}/
    install -m 0644 ${WORKDIR}/chrony/chrony.conf.j2 \
                    ${WORKDIR}/chrony/chrony.keys.j2 \
                    ${D}${datadir}/sonic/templates/
    install -d ${D}${prefix}/local/sbin
    install -m 0755 ${WORKDIR}/chrony/chronyd-starter.sh ${D}${prefix}/local/sbin/
    install -m 0755 ${WORKDIR}/chrony/check_ntp_status.sh ${D}${prefix}/local/bin/
    install -d ${D}${systemd_system_unitdir}/chrony.service.d
    install -m 0644 ${WORKDIR}/chrony/override.conf ${D}${systemd_system_unitdir}/chrony.service.d/
    install -d ${D}${sysconfdir}/systemd/system/sonic.target.wants
    ln -s ${systemd_system_unitdir}/chrony.service \
          ${D}${sysconfdir}/systemd/system/sonic.target.wants/chrony.service
    ln -s ${systemd_system_unitdir}/chrony.service \
          ${D}${sysconfdir}/systemd/system/chronyd.service
}

FILES:${PN} += " \
    ${systemd_system_unitdir}/hostname-config.service \
    ${systemd_system_unitdir}/banner-config.service \
    ${systemd_system_unitdir}/serial-config.service \
    ${systemd_system_unitdir}/warmboot-finalizer.service \
    ${systemd_system_unitdir}/logrotate-config.service \
    ${systemd_system_unitdir}/rsyslog-config.service \
    ${systemd_system_unitdir}/pcie-check.service \
    ${systemd_system_unitdir}/system-health.service \
    ${systemd_system_unitdir}/interfaces-config.service \
    ${systemd_system_unitdir}/resolv-config.service \
    ${systemd_system_unitdir}/backend-acl.service \
    ${systemd_system_unitdir}/watchdog-control.service \
    ${systemd_system_unitdir}/tacacs-config.service \
    ${systemd_system_unitdir}/tacacs-config.timer \
    ${bindir}/hostname-config.sh \
    ${bindir}/banner-config.sh \
    ${bindir}/serial-config.sh \
    ${bindir}/logrotate-config.sh \
    ${bindir}/rsyslog-config.sh \
    ${bindir}/pcie-check.sh \
    ${bindir}/interfaces-config.sh \
    ${bindir}/resolv-config.sh \
    ${prefix}/local/bin/finalize-warmboot.sh \
    ${prefix}/local/bin/watchdog-control.sh \
    ${datadir}/sonic/templates/tmout-env.sh.j2 \
    ${datadir}/sonic/templates/sysrq-sysctl.conf.j2 \
    ${datadir}/sonic/templates/rsyslog.conf.j2 \
    ${datadir}/sonic/templates/rsyslog-container.conf.j2 \
    ${datadir}/sonic/templates/rsyslog.j2 \
    ${datadir}/sonic/templates/on_demand_archived_log_clean_up.j2 \
    ${datadir}/sonic/templates/resolv.conf.j2 \
    ${sysconfdir}/systemd/system/logrotate.timer.d/timerOverride.conf \
    ${sysconfdir}/systemd/system/logrotate.service.d/logrotateOverride.conf \
    ${sysconfdir}/tmpfiles.d/tmpfs-logrotate.conf \
    ${sysconfdir}/systemd/system/auditd.service.d/log-directory.conf \
    ${sysconfdir}/rsyslog.d \
    ${sysconfdir}/systemd/journald.conf.d \
    ${sysconfdir}/monit \
    ${sysconfdir}/tmpfiles.d/tmpfs-monit.conf \
    ${bindir}/container_checker \
    ${bindir}/memory_checker \
    ${bindir}/restart_service \
    ${bindir}/arp_update_checker \
    ${bindir}/control_plane_drop_check \
    ${bindir}/mgmt_oper_status.py \
    ${bindir}/chrony-config.sh \
    ${datadir}/sonic/templates/chrony.conf.j2 \
    ${datadir}/sonic/templates/chrony.keys.j2 \
    ${prefix}/local/sbin/chronyd-starter.sh \
    ${prefix}/local/bin/check_ntp_status.sh \
    ${systemd_system_unitdir}/chrony.service.d \
    ${sysconfdir}/systemd/system/sonic.target.wants/chrony.service \
    ${sysconfdir}/systemd/system/chronyd.service \
"
