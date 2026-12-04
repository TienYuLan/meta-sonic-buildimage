SUMMARY = "SCP client for Python"
HOMEPAGE = "https://github.com/jbardin/scp.py"
LICENSE = "LGPL-2.1-or-later"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/LGPL-2.1-or-later;md5=2a4f4fd2128ea2f65047ee63fbca9f68"

SRC_URI[sha256sum] = "64f0015899b3d212cb8088e7d40ebaf0686889ff0e243d5c1242efe8b50f053e"

inherit pypi setuptools3

PYPI_PACKAGE = "scp"

RDEPENDS:${PN} += "python3-paramiko"
