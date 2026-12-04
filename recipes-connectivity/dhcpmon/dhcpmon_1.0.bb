SUMMARY = "SONiC DHCP Monitor daemon"
DESCRIPTION = "DHCP monitor daemon for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://dhcpmon"
S = "${WORKDIR}/dhcpmon"

DEPENDS = " \
    libevent \
    libexplain \
    sonic-swss-common \
    jsoncpp \
    boost \
    hiredis \
    acl \
    libcap \
"

EXTRA_OEMAKE = " \
    CC='${CXX}' \
    CXXFLAGS='${CXXFLAGS}' \
    LDFLAGS='${LDFLAGS}' \
"

do_configure:prepend() {
    if [ -f ${S}/src/subdir.mk ]; then
        sed -i 's|-I/usr/include|-I${STAGING_INCDIR}|g' ${S}/src/subdir.mk
    fi

    find ${S}/src -type f \( -name "*.cpp" -o -name "*.h" \) -exec sed -i 's|<jsoncpp/json/json.h>|<json/json.h>|g' {} +

    if [ -f ${S}/Makefile ]; then
        sed -i 's|$(CC) -o|$(CC) $(LDFLAGS) -o|g' ${S}/Makefile
    fi
}

do_compile() {
    oe_runmake
}

do_install() {
    install -d ${D}${sbindir}
    install -m 0755 ${S}/dhcpmon ${D}${sbindir}/
}

INSANE_SKIP:${PN} += "buildpaths"
