SUMMARY = "SONiC BGP Monitoring Protocol (BMP) daemon"
LICENSE = "CLOSED"
SRC_URI = "file://sonic-bmp file://0001-redis-build-use-portable-uint32.patch"
S = "${WORKDIR}/sonic-bmp"

DEPENDS += "sonic-swss-common librdkafka yaml-cpp cyrus-sasl"

inherit cmake

EXTRA_OECMAKE += "-DENABLE_REDIS=ON"

do_install:append() {
    install -d ${D}${sysconfdir}/bmp
    mv ${D}${prefix}/etc/openbmp/openbmpd.conf ${D}${sysconfdir}/bmp/openbmpd.conf
    rm -rf ${D}${prefix}/etc
}
