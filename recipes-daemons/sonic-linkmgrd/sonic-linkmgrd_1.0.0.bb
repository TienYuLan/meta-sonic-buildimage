SUMMARY = "SONiC Link Manager Daemon"
DESCRIPTION = "SONiC Link Manager Daemon (linkmgrd) for MUX container"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=ecef9e95a016d575ea6f5757efe910f9"

DEPENDS = " \
    boost \
    sonic-swss-common \
    libnl \
"

SRC_URI = "file://linkmgrd"

S = "${WORKDIR}/linkmgrd"

inherit pkgconfig

do_configure:prepend() {
    cd ${S}
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i 's|-I/usr/include/libnl3|-I${STAGING_INCDIR}/libnl3|g' {} +
}

EXTRA_OEMAKE = " \
    CXX='${CXX} -I${STAGING_INCDIR}/libnl3 -Wno-error=format-security' \
    CC='${CC} -I${STAGING_INCDIR}/libnl3 -Wno-error=format-security' \
    LDFLAGS='${LDFLAGS}' \
"

do_compile() {
    cd ${S}

    oe_runmake
}

do_install() {
    install -d ${D}${bindir}
    
    if [ -f ${S}/linkmgrd ]; then
        install -m 0755 ${S}/linkmgrd ${D}${bindir}/
    else
        bbwarn "linkmgrd binary not found in expected location!"
    fi
}

INSANE_SKIP:${PN} += "ldflags buildpaths"