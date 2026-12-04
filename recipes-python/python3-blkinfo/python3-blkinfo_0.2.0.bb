SUMMARY = "Python package to list information about block devices"
HOMEPAGE = "https://pypi.org/project/blkinfo/"
LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/GPL-3.0-only;md5=c79ff39f19dfec6d293b95dea7b07891"

SRC_URI[sha256sum] = "322a906595f78832d6725ac74a0b9fd2794df3388584d9f05c1a2f8e19324851"

inherit pypi setuptools3

PYPI_PACKAGE = "blkinfo"