SUMMARY = "Module of SONiC built-in dhcp_utilities"
DESCRIPTION = "SONiC DHCP utilities Python package"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://sonic-dhcp-utilities"
S = "${WORKDIR}/sonic-dhcp-utilities"

inherit setuptools3

RDEPENDS:${PN} += " \
    python3-core \
    python3-psutil \
    python3-freezegun \
"

do_configure:prepend() {
    sed -i '/setup_requires=\[/,/\]/d' ${S}/setup.py
}

do_install:append() {
    if [ -d ${D}${bindir} ]; then
        for script in ${D}${bindir}/*; do
            sed -i '1s|^#!.*|#!/usr/bin/env python3|' $script
        done
    fi
}

INSANE_SKIP:${PN} += "buildpaths"