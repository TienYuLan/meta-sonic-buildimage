SUMMARY = "SONiC Switch State Service sync daemon for LLDP data."
DESCRIPTION = "Python package for SONiC LLDP and other DB sync daemons"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=807ecc8e943cd5e028e0fc4551548d39"

SRC_URI = " \
    file://sonic-dbsyncd \
"

DEPENDS += " \
    python3-pytest-runner-native \
    python3-wheel-native \
"

S = "${WORKDIR}/sonic-dbsyncd"

inherit setuptools3

RDEPENDS:${PN} += " \
    python3-core \
    python3-swsscommon \
"