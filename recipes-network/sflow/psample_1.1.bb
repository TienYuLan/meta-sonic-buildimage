SUMMARY = "psample executable and libpsample library"
LICENSE = "CLOSED"
SRC_URI = "git://github.com/Mellanox/libpsample.git;protocol=https;nobranch=1"
SRCREV = "e48fad2402500a2aeb73961729aad06f793ff46e"
S = "${WORKDIR}/git"

inherit cmake

DEPENDS = "libmnl libpcap"

INSANE_SKIP:${PN} += "ldflags dev-so"
INSANE_SKIP:${PN}-dbg += "buildpaths"

FILES_SOLIBSDEV = ""
FILES:${PN} += "${libdir}/libpsample.so"