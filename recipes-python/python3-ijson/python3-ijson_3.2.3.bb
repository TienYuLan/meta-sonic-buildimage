SUMMARY = "Iterative JSON parser with standard Python iterator interfaces"
HOMEPAGE = "https://github.com/ICRAR/ijson"
LICENSE = "BSD-3-Clause"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/BSD-3-Clause;md5=550794465ba0ec5312d6919e203a55f9"

SRC_URI[sha256sum] = "10294e9bf89cb713da05bc4790bdff616610432db561964827074898e174f917"

inherit pypi setuptools3

PYPI_PACKAGE = "ijson"

BBCLASSEXTEND = "native"