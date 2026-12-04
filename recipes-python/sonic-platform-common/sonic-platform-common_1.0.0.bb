SUMMARY = "SONiC Platform Common Python Package"
DESCRIPTION = "Provides common Python classes and interfaces for SONiC platform management"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=51c38f467fdc77a6defaeffbafd318e6"

SRC_URI = "git://github.com/sonic-net/sonic-platform-common.git;protocol=https;branch=${SONIC_BRANCH}"
SRCREV = "${AUTOREV}"
S = "${WORKDIR}/git"

inherit setuptools3

DEPENDS += " \
    sonic-py-common \
"

RDEPENDS:${PN} += " \
    python3-pyyaml \
    python3-natsort \
    python3-redis \
    sonic-py-common \
"

do_configure:prepend() {
    sed -i 's/^sonic_dependencies = .*/sonic_dependencies = []/g' ${S}/setup.py || true
    sed -i 's/^dependencies = .*/dependencies = []/g' ${S}/setup.py || true
    sed -i 's/sys.exit(1)/pass/g' ${S}/setup.py || true
    sed -i '/setup_requires/,/],/d' ${S}/setup.py || true
    sed -i '/tests_require/,/],/d' ${S}/setup.py || true
}
