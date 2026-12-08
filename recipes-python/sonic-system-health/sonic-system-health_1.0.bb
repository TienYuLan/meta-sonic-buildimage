SUMMARY = "SONiC system health monitor"
DESCRIPTION = "Upstream src/system-health: the health_checker package and \
healthd, which system-health.service (sonic-image-config) runs and \
'show system-health' reads."
HOMEPAGE = "https://github.com/sonic-net/sonic-buildimage"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

inherit sonic-upstream setuptools3

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/src:"
SRC_URI = "file://system-health"
S = "${WORKDIR}/system-health"

# setup.py imports pkg_resources and packaging to check that sonic-py-common
# is installed on the build host; skip that check and the test-only
# requirements, as for sonic-host-services.
DEPENDS += "python3-packaging-native"
do_configure:prepend() {
    sed -i -e 's/for package in sonic_dependencies:/for package in []:/' \
           -e '/setup_requires/,/\]/d' \
           -e '/tests_require/,/\]/d' ${S}/setup.py
}

do_install:append() {
    # setup.py also installs its unit tests as a top-level "tests" package,
    # which other SONiC packages install as well.
    rm -r ${D}${PYTHON_SITEPACKAGES_DIR}/tests

    # system-health.service runs /usr/local/bin/healthd, where pip installs it.
    install -d ${D}${prefix}/local/bin
    ln -s ${bindir}/healthd ${D}${prefix}/local/bin/healthd
}

FILES:${PN} += "${prefix}/local/bin/healthd"

# healthd checks services through monit (ServiceChecker) and the platform
# through the sonic_platform API.
RDEPENDS:${PN} += " \
    monit \
    python3-core \
    python3-dbus \
    python3-docker \
    python3-jinja2 \
    python3-json \
    python3-multiprocessing \
    python3-natsort \
    python3-pickle \
    python3-pygobject \
    python3-swsscommon \
    sonic-py-common \
"
