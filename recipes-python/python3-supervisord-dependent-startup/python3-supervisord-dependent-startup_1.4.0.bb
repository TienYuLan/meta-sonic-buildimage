SUMMARY = "A plugin for Supervisor that allows starting up services after dependent services have reached specific states."
HOMEPAGE = "https://github.com/bendikro/supervisord-dependent-startup"

LICENSE = "Apache-2.0"

LIC_FILES_CHKSUM = "file://LICENSE;md5=e3fc50a88d0a364313df4b21ef20c29e"

inherit pypi python_setuptools_build_meta

PYPI_PACKAGE = "supervisord-dependent-startup"

SRC_URI[sha256sum] = "bc45bd4c7a4a68a35ddf505046d203cb076c35512650af230d156a0570e74813"

RDEPENDS:${PN} += " \
    python3-supervisor \
    python3-toposort \
"