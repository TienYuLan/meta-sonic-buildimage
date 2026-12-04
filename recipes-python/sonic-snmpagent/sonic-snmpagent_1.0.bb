SUMMARY = "SONiC SNMP agent"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "git://github.com/sonic-net/sonic-snmpagent.git;protocol=https;branch=${SONIC_BRANCH}"
SRCREV = "${AUTOREV}"
S = "${WORKDIR}/git"

inherit setuptools3

DEPENDS += "python3-pytest-runner-native"
RDEPENDS:${PN} += "python3-arptable python3-psutil"
