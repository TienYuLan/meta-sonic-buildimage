SUMMARY = "An extensible YANG validator and converter in python"
LICENSE = "CLOSED"

inherit pypi setuptools3 native

PYPI_PACKAGE = "pyang"

SRC_URI[sha256sum] = "4364b42df8fb25ae036e933186bd2b58f87bef9f6ac932b49f2f056f4f473358"

RDEPENDS:${PN} += "python3-lxml-native"
