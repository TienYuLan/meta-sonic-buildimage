FILESEXTRAPATHS:prepend := "${THISDIR}/${PN}:"

SRC_URI += " \
    file://0001-SNMP-Stop-spamming-logs-with-statfs-permission-denie.patch \
"
