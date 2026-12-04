SUMMARY = "Prefixed number formatting library for Python"
HOMEPAGE = "https://github.com/Rockhopper-Technologies/prefixed"
LICENSE = "MPL-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MPL-2.0;md5=815ca599c9df247a0c7f619bab123dad"

SRC_URI[sha256sum] = "164403fa9ebc83280bbc4705f4b243a28837e164310b4e65c38ccab1ebafeeb3"

inherit pypi setuptools3

PYPI_PACKAGE = "prefixed"

RDEPENDS:${PN} += "python3-core"
