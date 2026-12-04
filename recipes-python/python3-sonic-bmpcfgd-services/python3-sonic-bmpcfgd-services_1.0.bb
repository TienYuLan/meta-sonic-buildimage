SUMMARY = "SONiC BMP configuration daemon services"
LICENSE = "CLOSED"
SRC_URI = "file://sonic-bmpcfgd"
S = "${WORKDIR}/sonic-bmpcfgd"

inherit setuptools3

DEPENDS += "python3-pytest-runner-native"
RDEPENDS:${PN} += "python3-jinja2 python3-netaddr python3-pyyaml"
