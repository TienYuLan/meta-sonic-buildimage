SUMMARY = "SONiC container config daemon package"
DESCRIPTION = "Daemon for generating and managing SONiC container configurations"
HOMEPAGE = "https://github.com/sonic-net/sonic-buildimage"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = " \
    file://containercfgd \
    file://tests \
    file://pytest.ini \
    file://setup.cfg \
    file://setup.py \
"

S = "${WORKDIR}"

inherit python3native python3-dir

DEPENDS += "python3-setuptools-native"
RDEPENDS:${PN} += "sonic-py-common python3-swsscommon"

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        sed -i 's/install_requires=dependencies,/install_requires=[],/g' ${S}/setup.py
        sed -i '/setup_requires=\[/,/],/d' ${S}/setup.py
        sed -i '/tests_require=\[/,/],/d' ${S}/setup.py
    fi
}

do_compile() {
    cd ${S}
    python3 setup.py build
}

do_install() {
    cd ${S}

    install -d ${D}${PYTHON_SITEPACKAGES_DIR}
    install -d ${D}${bindir}

    python3 setup.py install --root=${D} --prefix=${prefix} --install-lib=${PYTHON_SITEPACKAGES_DIR} --optimize=1
}

do_install:append() {
    if [ -f ${D}${bindir}/containercfgd ]; then
        sed -i '1s|^#!.*|#!/usr/bin/env python3|' ${D}${bindir}/containercfgd
    fi
}

FILES:${PN} += " \
    ${PYTHON_SITEPACKAGES_DIR}/* \
    ${bindir}/* \
"