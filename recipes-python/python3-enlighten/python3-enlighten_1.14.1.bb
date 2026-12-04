SUMMARY = "Enlighten is a console progress bar library for Python"
HOMEPAGE = "https://github.com/Rockhopper-Technologies/enlighten"
LICENSE = "MPL-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MPL-2.0;md5=815ca599c9df247a0c7f619bab123dad"

SRC_URI[sha256sum] = "85c35412a9a4f3886b3337d41f813441fab9a30d9f5b5f0c015bd078a4411473"

inherit pypi setuptools3

PYPI_PACKAGE = "enlighten"

RDEPENDS:${PN} += "python3-blessed python3-prefixed"