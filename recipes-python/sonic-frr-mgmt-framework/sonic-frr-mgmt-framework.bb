SUMMARY = "SONiC FRR Management Framework"
DESCRIPTION = "FRR management framework and plugins for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://setup.py;beginline=1;endline=15;md5=2ce1b41e0d9bd0ac7ce3cffabe738136"

SRC_URI = "file://sonic-frr-mgmt-framework"
S = "${WORKDIR}/sonic-frr-mgmt-framework"

inherit setuptools3

RDEPENDS:${PN} += " \
    python3-zipp \
"

do_configure:prepend() {
        sed -i "s/'pytest-runner'/'wheel'/g" ${S}/setup.py
}

do_install:append() {
    rm -rf ${D}${libdir}/python*/site-packages/tests
    rm -rf ${D}${PYTHON_SITEPACKAGES_DIR}/tests
}

FILES:${PN} += " \
    ${libdir}/python*/site-packages/* \
    /usr/sonic/* \
"