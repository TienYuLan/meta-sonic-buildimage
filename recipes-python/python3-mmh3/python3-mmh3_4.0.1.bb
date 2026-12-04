SUMMARY = "Python wrapper for MurmurHash3"
HOMEPAGE = "https://github.com"
LICENSE = "CC0-1.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=4f03c1cb7037a6c312b737a38b3f7024"

SRC_URI[md5sum] = "7c7842fdfe5cbeba10897778267ccd5a"
SRC_URI[sha256sum] = "ad8be695dc4e44a79631748ba5562d803f0ac42d36a6b97a53aca84a70809385"

inherit pypi setuptools3

BBCLASSEXTEND = "native"