SUMMARY = "SONiC Switch State Service (SWSS)"
DESCRIPTION = "Contains orchestration agent (orchagent) and synchronization daemons for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

DEPENDS = " \
    sonic-swss-common \
    sonic-sairedis \
    sai-marvell \
    hiredis \
    libnl \
    zeromq \
    usrsctp \
    python3-native \
    jansson \
    libteam \
    boost \
    nlohmann-json \
    googletest \
    protobuf \
    jemalloc \
    dash-api \
    yaml-cpp \
"

SRC_URI = " \
    gitsm://github.com/sonic-net/sonic-swss.git;protocol=https;branch=${SONIC_BRANCH};name=swss \
"
SRCREV_swss = "${AUTOREV}"

S = "${WORKDIR}/git"
B = "${S}"

inherit autotools pkgconfig python3native

# SWSS depends on libnl3 and swss-common, set the correct isolated paths
ISOLATED_INC = "${STAGING_INCDIR}/sonic-sairedis"
CFLAGS:prepend   = "-I${ISOLATED_INC} -I${ISOLATED_INC}/sai -I${ISOLATED_INC}/sairedis -I${STAGING_INCDIR}/libnl3 -I${STAGING_INCDIR}/swss "
CXXFLAGS:prepend = "-I${ISOLATED_INC} -I${ISOLATED_INC}/sai -I${ISOLATED_INC}/sairedis -I${STAGING_INCDIR}/libnl3 -I${STAGING_INCDIR}/swss "
CPPFLAGS:prepend = "-I${ISOLATED_INC} -I${ISOLATED_INC}/sai -I${ISOLATED_INC}/sairedis -I${STAGING_INCDIR}/libnl3 -I${STAGING_INCDIR}/swss "

# Pass configuration options to the configure script
EXTRA_OECONF = " \
    --disable-rpc \
    --disable-python2 \
    --enable-dash \
    --disable-p4orch \
    --with-swss-common-inc=${STAGING_INCDIR} \
    --with-swss-common-lib=${STAGING_LIBDIR} \
"

do_configure:prepend() {
    cd ${S}

    # ====================================================================
    # IDEMPOTENCY CLEANUP: Deep reset to pristine Git state.
    # ====================================================================
    git reset --hard HEAD || true
    git clean -fdx || true

    # Fix missing cstdint include
    sed -i '1i #include <cstdint>' ${S}/lib/subintf.cpp

    # Upgrade C++ standard to C++17
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s/-std=c++14/-std=c++17/g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s/-std=c++11/-std=c++17/g" {} +

    # Fix Automake compatibility
    sed -i 's/AM_INIT_AUTOMAKE(\[foreign\])/AM_INIT_AUTOMAKE([foreign subdir-objects])/g' \
        configure.ac || true

    # Configure script fixes for header paths
    sed -i 's/AC_CHECK_FILE/AC_CHECK_HEADER/g' configure.ac
    sed -i 's|-I/usr/include/swss||g' configure.ac
    sed -i 's|-I/usr/include/libnl3||g' configure.ac
    sed -i 's|-I/usr/include||g' configure.ac

    # Map hardcoded SAI paths to Yocto staging paths
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|/usr/include/sairedis|${STAGING_INCDIR}/sonic-sairedis/sairedis|g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|/usr/include/sai|${STAGING_INCDIR}/sonic-sairedis/sai|g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|-I /usr/include|-I${STAGING_INCDIR}|g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|-I/usr/include|-I${STAGING_INCDIR}|g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|-L/usr/lib|-L${STAGING_LIBDIR}|g" {} +
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|-L /usr/lib|-L${STAGING_LIBDIR}|g" {} +

    # Strip -Werror to prevent build halt on warnings
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) \
        -exec sed -i "s|-Werror||g" {} +

}

do_compile:prepend() {
    cd ${S}
}

do_install:prepend() {
    cd ${S}
}

do_install:append() {
    # Remove runtime directories not allowed to be packaged in Yocto
    rm -rf ${D}/run
    rm -rf ${D}/var/run

    # Files that upstream debian/swss.install adds to the swss package.
    # restore_neighbors is a dependent-startup program in the swss container.
    install -d ${D}${sysconfdir}/swss/config.d
    install -m 0644 ${S}/swssconfig/sample/netbouncer.json ${D}${sysconfdir}/swss/config.d/
    install -m 0755 ${S}/neighsyncd/restore_neighbors.py ${D}${bindir}/
    install -m 0755 ${S}/fpmsyncd/bgp_eoiu_marker.py ${D}${bindir}/
}

# Orchagent and syncd daemons rely on libsai, libsairedis, and libswsscommon
RDEPENDS:${PN} += "sai-marvell sonic-sairedis sonic-swss-common bash protobuf jemalloc dash-api"

FILES:${PN} += "${bindir}/* ${datadir}/swss/* ${sysconfdir}/swss"