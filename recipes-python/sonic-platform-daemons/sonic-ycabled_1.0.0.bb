SUMMARY = "SONiC ycabled Python Daemon"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${WORKDIR}/git/LICENSE;md5=8d2d90f746a88a54e594a0db46da6c6d"

SRC_URI = "git://github.com/sonic-net/sonic-platform-daemons.git;protocol=https;branch=${SONIC_BRANCH}"
SRCREV = "${AUTOREV}"
S = "${WORKDIR}/git/sonic-ycabled"

inherit setuptools3

DEPENDS += "python3-grpcio-tools-native python3-grpcio-native"

RDEPENDS:${PN} += " sonic-py-common sonic-platform-common "

do_configure:prepend() {
    sed -i 's/^sonic_dependencies = .*/sonic_dependencies = []/g' ${S}/setup.py || true
    sed -i 's/^dependencies = .*/dependencies = []/g' ${S}/setup.py || true
    sed -i 's/sys.exit(1)/pass/g' ${S}/setup.py || true
    sed -i '/setup_requires/,/],/d' ${S}/setup.py || true
    sed -i '/tests_require/,/],/d' ${S}/setup.py || true
}
DEPENDS += "sonic-platform-common sonic-py-common"

do_install:append() {
    rm -rf ${D}${PYTHON_SITEPACKAGES_DIR}/tests
}
