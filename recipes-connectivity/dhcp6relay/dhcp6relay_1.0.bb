SUMMARY = "SONiC DHCPv6 Relay daemon"
DESCRIPTION = "DHCPv6 relay daemon for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://dhcprelay"
S = "${WORKDIR}/dhcprelay"

DEPENDS = " \
    libevent \
    hiredis \
    sonic-swss-common \
    boost \
"

EXTRA_OEMAKE = " \
    CXX='${CXX}' \
    CXXFLAGS='${CXXFLAGS}' \
    LDFLAGS='${LDFLAGS}' \
"

do_configure:prepend() {
    if [ -f ${S}/Makefile ]; then
        sed -i 's|-I/usr/include|-I${STAGING_INCDIR}|g' ${S}/Makefile
    fi
}

do_compile() {
    oe_runmake build/dhcp6relay
}

do_install() {
    oe_runmake install DESTDIR=${D}
}

INSANE_SKIP:${PN} += "buildpaths"

FILES:${PN} += "${sbindir}/dhcp6relay"