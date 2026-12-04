SUMMARY = "Syntax-highlighting, declarative and composable pretty printer for Python"
HOMEPAGE = "https://github.com/tommikaikkonen/prettyprinter"
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI[sha256sum] = "9fe5da7ec53510881dd35d7a5c677ba45f34cfe6a8e78d1abd20652cf82139a8"

inherit pypi setuptools3

PYPI_PACKAGE = "prettyprinter"

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        sed -i '/setup_requires=setup_requirements/d' ${S}/setup.py
    fi
}

RDEPENDS:${PN} += " \
    python3-colorful \
    python3-pygments \
"