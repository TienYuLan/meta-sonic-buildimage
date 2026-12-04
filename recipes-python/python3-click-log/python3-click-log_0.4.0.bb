SUMMARY = "Logging integration for Click"
HOMEPAGE = "https://github.com/click-contrib/click-log"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI[sha256sum] = "3970f8570ac54491237bcdb3d8ab5e3eef6c057df29f8c3d1151a51a9c23b975"

inherit pypi setuptools3

PYPI_PACKAGE = "click-log"