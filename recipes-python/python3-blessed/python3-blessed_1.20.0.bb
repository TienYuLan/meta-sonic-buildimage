SUMMARY = "Terminal capability wrapper for Python"
HOMEPAGE = "https://github.com/jquast/blessed"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI[sha256sum] = "2cdd67f8746e048f00df47a2880f4d6acbcdb399031b604e34ba8f71d5787680"

inherit pypi setuptools3

PYPI_PACKAGE = "blessed"

RDEPENDS:${PN} += "python3-six python3-wcwidth"
