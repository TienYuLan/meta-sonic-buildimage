SUMMARY = "Prebuilt libexplain library (Debian Bookworm arm64)"
DESCRIPTION = "Binary package extraction to bypass libexplain cross-compilation nightmare"
LICENSE = "CLOSED"

SRC_URI = " \
    http://packages.trafficmanager.net/snapshot/debian/20260420T000742Z/pool/main/libe/libexplain/libexplain51_1.4.D001-12+b1_arm64.deb;name=lib51;unpack=false \
    http://packages.trafficmanager.net/snapshot/debian/20260420T000742Z/pool/main/libe/libexplain/libexplain-dev_1.4.D001-12+b1_arm64.deb;name=libdev;unpack=false \
"

SRC_URI[lib51.sha256sum] = "1885eb4c0612daa451b1847ac0f889b0083db012ff32d11b0d43f2fd93052d39"
SRC_URI[libdev.sha256sum] = "a59a83e5353285ca1a17893dfd13c3948101a49af3893c1b51af0a2834fe136a"

PROVIDES = "libexplain"
DEPENDS = "dpkg-native acl libcap"

RDEPENDS:${PN} += "acl libcap"

S = "${WORKDIR}"

do_compile() {
    mkdir -p ${WORKDIR}/deb_extract
    cd ${WORKDIR}/deb_extract

    dpkg-deb -x ${WORKDIR}/libexplain51_1.4.D001-12+b1_arm64.deb .
    dpkg-deb -x ${WORKDIR}/libexplain-dev_1.4.D001-12+b1_arm64.deb .
}

fakeroot do_install() {
    install -d ${D}${libdir}
    install -d ${D}${includedir}

    cp -r ${WORKDIR}/deb_extract/usr/include/* ${D}${includedir}/

    if [ -d "${WORKDIR}/deb_extract/usr/lib/aarch64-linux-gnu" ]; then
        cp -a ${WORKDIR}/deb_extract/usr/lib/aarch64-linux-gnu/* ${D}${libdir}/
    elif [ -d "${WORKDIR}/deb_extract/lib/aarch64-linux-gnu" ]; then
        cp -a ${WORKDIR}/deb_extract/lib/aarch64-linux-gnu/* ${D}${libdir}/
    fi

    chown -R root:root ${D}${libdir}/
    chown -R root:root ${D}${includedir}/
}

INSANE_SKIP:${PN} += "already-stripped dev-so ldflags arch file-rdeps"
INSANE_SKIP:${PN}-dev += "dev-elf"

FILES:${PN} = "${libdir}/lib*.so.*"
FILES:${PN}-dev = "${includedir} ${libdir}/lib*.so ${libdir}/pkgconfig ${libdir}/*.a"