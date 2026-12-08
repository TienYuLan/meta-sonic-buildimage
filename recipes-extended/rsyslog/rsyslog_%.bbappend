# Host rsyslog set up like upstream build_debian.sh on Debian's unit:
# - ExecStart is "rsyslogd -n". Without -iNONE rsyslogd writes
#   /var/run/rsyslogd.pid, which the logrotate rules rendered from
#   logrotate/rsyslog.j2 and monit's conf.d/sonic-host use.
# - No network-online.target dependency (Debian's unit has none), so the
#   "systemctl restart rsyslog" in rsyslog-config.sh does not wait for
#   systemd-networkd-wait-online.
# - logrotate-config.service generates /etc/logrotate.d/rsyslog from
#   logrotate/rsyslog.j2; this recipe's logrotate.rsyslog would rotate
#   /var/log/syslog a second time.
do_install:append() {
    if ${@bb.utils.contains('DISTRO_FEATURES', 'systemd', 'true', 'false', d)}; then
        unit=${D}${systemd_system_unitdir}/rsyslog.service
        sed -i -e 's#^\(ExecStart=.*/rsyslogd\) -n -iNONE$#\1 -n#' \
               -e '/^Wants=network.target network-online.target$/d' \
               -e '/^After=network.target network-online.target$/d' $unit
        grep -qx 'ExecStart=${sbindir}/rsyslogd -n' $unit ||
            bbfatal "rsyslog.service: ExecStart is not '${sbindir}/rsyslogd -n'"
        if grep -q 'network' $unit; then
            bbfatal "rsyslog.service still orders against the network"
        fi
    fi
    rm ${D}${sysconfdir}/logrotate.d/logrotate.rsyslog

    # $WorkDirectory of the upstream rsyslog.conf.j2; Debian's rsyslog package
    # ships it.
    install -d -m 0700 ${D}${localstatedir}/spool/rsyslog
}
