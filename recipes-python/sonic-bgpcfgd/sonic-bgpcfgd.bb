SUMMARY = "SONiC BGP configuration daemon"
DESCRIPTION = "BGP configuration daemon for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://setup.py;beginline=1;endline=15;md5=7aabf9124ccda4f64ed06e48a8b84156" 

SRC_URI = "file://sonic-bgpcfgd"
S = "${WORKDIR}/sonic-bgpcfgd"

inherit setuptools3

RDEPENDS:${PN} += " \
    python3-jinja2 \
    python3-netaddr \
    python3-pyyaml \
    python3-swsscommon \
    sonic-py-common \
"

do_configure:prepend() {
        sed -i "s/'pytest-runner'/'wheel'/g" ${S}/setup.py
}