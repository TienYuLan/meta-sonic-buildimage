SUMMARY = "sflowtool"
LICENSE = "CLOSED"
SRC_URI = "git://github.com/sflow/sflowtool.git;protocol=https;nobranch=1"
SRCREV = "6c2963b1c1b75b384ba6c9ce27e6272fdc11dc25"
S = "${WORKDIR}/git"

inherit autotools
EXTRA_OECONF = "--prefix=/usr"