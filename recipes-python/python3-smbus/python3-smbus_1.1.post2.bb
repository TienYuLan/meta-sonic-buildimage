SUMMARY = "Python bindings for Linux SMBus access through i2c-dev"
LICENSE = "CLOSED"
SRC_URI = "https://files.pythonhosted.org/packages/source/s/smbus/smbus-${PV}.tar.gz"
SRC_URI[sha256sum] = "f96d345e0aa10053a8a4917634f1dc37ba1f656fa5cace7629b71777e90855c6"
S = "${WORKDIR}/smbus-${PV}"
inherit setuptools3
DEPENDS += "i2c-tools"
