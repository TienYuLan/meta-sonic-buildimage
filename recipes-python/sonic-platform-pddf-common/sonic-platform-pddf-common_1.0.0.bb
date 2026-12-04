SUMMARY = "SONiC PDDF Common"
LICENSE = "CLOSED"

SRC_URI = "file://platform-api-pddf-base"
S = "${WORKDIR}/platform-api-pddf-base"

inherit setuptools3

DEPENDS += "sonic-platform-common sonic-py-common"
RDEPENDS:${PN} += "sonic-platform-common sonic-py-common"

do_configure:prepend() {
    sed -i 's/^sonic_dependencies = .*/sonic_dependencies = []/g' ${S}/setup.py || true
    sed -i 's/^dependencies = .*/dependencies = []/g' ${S}/setup.py || true
    sed -i 's/sys.exit(1)/pass/g' ${S}/setup.py || true
    sed -i '/setup_requires/,/],/d' ${S}/setup.py || true
    sed -i '/tests_require/,/],/d' ${S}/setup.py || true
}
