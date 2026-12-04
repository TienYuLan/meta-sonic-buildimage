SUMMARY = "Common Python libraries for SONiC"
DESCRIPTION = "Provides common Python utility functions and classes for SONiC."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://sonic_py_common/ \
           file://tests/ \
           file://pytest.ini \
           file://setup.cfg \
           file://setup.py"

S = "${WORKDIR}"

inherit setuptools3

RDEPENDS:${PN} += " \
    python3-natsort \
    python3-pyyaml \
    python3-redis-dump-load \
    python3-swsscommon \
"

do_configure:prepend() {
    sed -i 's/^sonic_dependencies = .*/sonic_dependencies = []/g' ${S}/setup.py
    sed -i '/setup_requires/,/],/d' ${S}/setup.py
    sed -i '/tests_require/,/],/d' ${S}/setup.py
}
