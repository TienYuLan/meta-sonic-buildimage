SUMMARY = "SONiC host-side wrapper scripts for container CLI tools"
DESCRIPTION = "Shell wrappers that proxy host commands into SONiC containers via docker exec, matching upstream sonic-buildimage BASE_IMAGE_FILES convention"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://base-image-files"

S = "${WORKDIR}/base-image-files"

do_compile[noexec] = "1"

do_install() {
    install -d ${D}${bindir}
    install -d ${D}${sbindir}
    install -d ${D}/etc/monit/conf.d

    # CLI proxy wrappers → /usr/bin/ (mirrors sonic-buildimage BASE_IMAGE_FILES destinations)
    for f in lldpctl lldpcli redis-cli natctl psample sflowtool sonic-cli swssloglevel \
              vtysh rvtysh TS TSA TSB TSC idf_isolation platform_utils prefix_list; do
        [ -f ${S}/$f ] && install -m 0755 ${S}/$f ${D}${bindir}/$f
    done

    # cmd_wrapper is one script serving multiple host tool names for pmon container
    if [ -f ${S}/cmd_wrapper ]; then
        install -m 0755 ${S}/cmd_wrapper ${D}${bindir}/sensors
        install -m 0755 ${S}/cmd_wrapper ${D}${sbindir}/iSmart
        install -m 0755 ${S}/cmd_wrapper ${D}${sbindir}/SmartCmd
    fi

    # monit configs for host-side monitoring of SONiC containers
    [ -f ${S}/monit_snmp ] && install -m 0644 ${S}/monit_snmp ${D}/etc/monit/conf.d/snmp
    [ -f ${S}/monit_gnmi ] && install -m 0644 ${S}/monit_gnmi ${D}/etc/monit/conf.d/gnmi
    [ -f ${S}/monit_bmp  ] && install -m 0644 ${S}/monit_bmp  ${D}/etc/monit/conf.d/bmp
}

FILES:${PN} += " \
    ${bindir}/* \
    ${sbindir}/iSmart \
    ${sbindir}/SmartCmd \
    /etc/monit/conf.d/* \
"

INSANE_SKIP:${PN} += "already-stripped architecture file-rdeps"
