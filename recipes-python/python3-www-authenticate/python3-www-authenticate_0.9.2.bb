SUMMARY = "WWW-Authenticate header parser for Python"
HOMEPAGE = "https://github.com/alexsdutton/www-authenticate"
LICENSE = "BSD-3-Clause"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/BSD-3-Clause;md5=550794465ba0ec5312d6919e203a55f9"

SRC_URI[sha256sum] = "cf75fc2ea5effb0f9342d7de7619b736f2a7d4b223331a53e296863a286e9dcb"

inherit pypi setuptools3

PYPI_PACKAGE = "www-authenticate"

RDEPENDS:${PN} += "python3-core"
