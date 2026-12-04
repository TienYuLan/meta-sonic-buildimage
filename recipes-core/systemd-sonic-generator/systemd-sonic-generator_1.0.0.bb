SUMMARY = "Systemd generator for SONiC services"
DESCRIPTION = "Official SONiC systemd-sonic-generator, copied verbatim from \
sonic-net/sonic-buildimage src/systemd-sonic-generator (Apache-2.0)."
HOMEPAGE = "https://github.com/sonic-net/sonic-buildimage/tree/master/src/systemd-sonic-generator"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=31b8e124402d908f7a5fd17902e7d4e7"

DEPENDS = "boost json-c googletest"

# This cross-toolchain does not accept -fcanon-prefix-map, which Yocto injects
# by default; strip it here rather than patching upstream's Makefile/sources.
CXXFLAGS:remove = "-fcanon-prefix-map"
CFLAGS:remove = "-fcanon-prefix-map"
LDFLAGS:remove = "-fcanon-prefix-map"

# Sources are byte-identical copies of upstream sonic-buildimage
# src/systemd-sonic-generator/{systemd-sonic-generator.cpp,.h,Makefile}.
# ssg-test.cc (upstream unit tests) is intentionally not packaged here.
# googletest is still required: upstream LDFLAGS links -lgtest into the
# main binary target too, not only the unit-test target.
SRC_URI = " \
    file://systemd-sonic-generator.cpp \
    file://systemd-sonic-generator.h \
    file://Makefile \
    file://LICENSE \
"

S = "${WORKDIR}"

# Build with the upstream Makefile as-is. It hardcodes CC=gcc/CXX=g++, which
# in GNU Make overrides inherited environment variables, so pass the Yocto
# cross-compiler explicitly as command-line make overrides (highest
# precedence) instead of patching the Makefile.
do_compile() {
    oe_runmake CC="${CC}" CXX="${CXX}" LD="${LD}" systemd-sonic-generator
}

# Upstream installs to $(DESTDIR)/lib/systemd/system-generators. Yocto merges
# /lib into /usr/lib, so install directly under the Yocto generator path
# instead of reusing the upstream `make install` target.
do_install() {
    install -d ${D}${systemd_unitdir}/system-generators
    install -m 0755 ${B}/systemd-sonic-generator ${D}${systemd_unitdir}/system-generators/systemd-sonic-generator
}

FILES:${PN} = "${systemd_unitdir}/system-generators/systemd-sonic-generator"

# Installed into the image (core-image-base.bbappend). It creates the enable
# symlinks for every unit listed in /etc/sonic/generated_services.conf from each
# unit's [Install] section, so sonic-container-services sets SYSTEMD_AUTO_ENABLE=disable.
