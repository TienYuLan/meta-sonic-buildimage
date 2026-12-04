SUMMARY = "Pure-Python, high-level bindings to libpci"
HOMEPAGE = "https://pypi.org/project/libpci/"
LICENSE = "LGPL-3.0-only"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/LGPL-3.0-only;md5=bfccfe952269fff2b407dd11f2f3083b"

SRC_URI[sha256sum] = "d66b4d3e9555c1af8c05949dc31db1b5f61bbf9644115e270600cdc221e6f630"

inherit pypi setuptools3

PYPI_PACKAGE = "libpci"
