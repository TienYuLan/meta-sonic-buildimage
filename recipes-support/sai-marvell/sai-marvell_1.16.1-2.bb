SUMMARY = "Marvell SAI SDK for arm64"
DESCRIPTION = "Marvell proprietary Switch Abstraction Interface library and headers"

LICENSE = "Proprietary"
LIC_FILES_CHKSUM = "file://../LICENSE;md5=9c34235eeb3f52e8c95df396d39be77b"

MRVL_SAI_VERSION = "1.16.1-2"
BRANCH = "202505"

SRC_URI = " \
    https://github.com/Marvell-switching/sonic-marvell-binaries/raw/master/arm64/sai-plugin/${BRANCH}/mrvllibsai_${MRVL_SAI_VERSION}_arm64.deb;subdir=git \
    file://LICENSE \
"

SRC_URI[md5sum] = "8151cda7c1ec17a2edd338e964e5d9a0"
SRC_URI[sha256sum] = "9ac265b13a564b8206d53a10b4dc3fc90f9ec1a334250c6ebfb07ed56b4eedee"

S = "${WORKDIR}/git"

RDEPENDS:${PN} += "libxcrypt-compat"

# No configuration and compilation required for binary packages
do_configure[noexec] = "1"
do_compile[noexec] = "1"

do_install() {
    install -d ${D}${includedir}/sai
    install -d ${D}${libdir}
    install -d ${D}${bindir}
    install -d ${D}/opt/marvell
    install -d ${D}/fwFiles

    if [ -d ${S}/usr/include/sai ]; then
        cp -r ${S}/usr/include/sai/*.h ${D}${includedir}/sai/
    fi

    if [ -d ${S}/usr/lib ]; then
        cp -dr ${S}/usr/lib/lib*.so* ${D}${libdir}/
    fi
    
    if [ -d ${S}/usr/bin ]; then
        cp -dr ${S}/usr/bin/* ${D}${bindir}/
    fi

    if [ -d ${S}/opt/marvell ]; then
        cp -dr ${S}/opt/marvell/* ${D}/opt/marvell/
    fi

    if [ -d ${S}/fwFiles ]; then
        cp -dr ${S}/fwFiles/* ${D}/fwFiles/
    fi

    # Create symlinks in the include root directory to facilitate sairedis compilation
    cd ${D}${includedir}
    for f in sai/*.h; do
        ln -sf $f .
    done
}

FILES:${PN} = " \
    ${libdir}/*.so* \
    ${bindir}/* \
    /opt/marvell/* \
    /fwFiles/* \
"

FILES:${PN}-dev = "${includedir}/*"

# QA checks bypass for pre-compiled libraries
INSANE_SKIP:${PN} += "already-stripped dev-so ldflags"

# Prevent stripping and debug splitting for pre-compiled files
INHIBIT_PACKAGE_STRIP = "1"
INHIBIT_SYSROOT_STRIP = "1"
INHIBIT_PACKAGE_DEBUG_SPLIT = "1"

# Allow native and nativesdk versions for Metadata generator usage
BBCLASSEXTEND = "native nativesdk"