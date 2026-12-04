SUMMARY = "Dump and load redis databases"
HOMEPAGE = "https://github.com/p/redis-dump-load"
LICENSE = "BSD-2-Clause"
LIC_FILES_CHKSUM = "file://LICENSE;md5=69d5ea0842f7393a526e21d58e3959d0"


inherit setuptools3

SRC_URI = "git://github.com/p/redis-dump-load;protocol=https;branch=master"
SRCREV = "${AUTOREV}"

S = "${WORKDIR}/git"
