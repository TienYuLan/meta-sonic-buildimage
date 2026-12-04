SUMMARY = "PyangBind is a plugin for pyang which converts YANG data models into a Python class hierarchy."
HOMEPAGE = "https://github.com/robshakir/pyangbind"
LICENSE = "CLOSED"

SRC_URI[sha256sum] = "8269aae801da31bb959bdafe85b016a55643e2c512403be5346b5c822e6e840f"

inherit pypi python_setuptools_build_meta

PYPI_PACKAGE = "pyangbind"

RDEPENDS:${PN} += " \
    python3-lxml \
    python3-bitarray \
    python3-regex \
"