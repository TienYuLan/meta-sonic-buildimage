SUMMARY = "Command-line interface to Jinja2 for templating in shell scripts."
HOMEPAGE = "https://github.com/kolypto/j2cli"
LICENSE = "BSD-3-Clause"

LIC_FILES_CHKSUM = "file://LICENSE;md5=e46989ee3017dd8d4373102ac88457be"

inherit pypi python_setuptools_build_meta

PYPI_PACKAGE = "j2cli"

SRC_URI += "file://0001-j2cli-replace-removed-imp-module-with-importlib.patch"

SRC_URI[sha256sum] = "6f6f643b3fa5c0f72fbe9f07e246f8e138052b9f689e14c7c64d582c59709ae4"

RDEPENDS:${PN} += " \
    python3-jinja2 \
    python3-pyyaml \
    python3-setuptools \
"