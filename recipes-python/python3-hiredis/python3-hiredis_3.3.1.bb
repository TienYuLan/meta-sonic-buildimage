SUMMARY = "Python wrapper for hiredis"
LICENSE = "CLOSED"
SRC_URI = "https://files.pythonhosted.org/packages/source/h/hiredis/hiredis-${PV}.tar.gz"
SRC_URI[sha256sum] = "da6f0302360e99d32bc2869772692797ebadd536e1b826d0103c72ba49d38698"
S = "${WORKDIR}/hiredis-${PV}"
inherit setuptools3
