SUMMARY = "SONiC command line utilities"
DESCRIPTION = "Provides 'show', 'config', 'clear' and other CLI utilities for SONiC"
HOMEPAGE = "https://github.com/sonic-net/sonic-utilities"
LICENSE = "Apache-2.0"

# Please ensure the md5 hash matches your LICENSE file
LIC_FILES_CHKSUM = "file://LICENSE;md5=51c38f467fdc77a6defaeffbafd318e6"

SRC_URI = " \
    file://sonic-utilities \
    file://0001-show-bmp-tables-handle-missing-BMP-config.patch \
"
S = "${WORKDIR}/sonic-utilities"

# Let Yocto know this package provides "sonic-utilities"
PROVIDES += "sonic-utilities"

# Inherit setuptools3 to automatically handle setup.py build and install
inherit setuptools3

# Runtime dependencies required by SONiC utilities
RDEPENDS:${PN} += " \
    bash \
    gawk \
    python3-core \
    python3-json \
    python3-six \
"

RDEPENDS:${PN} += " \
    sonic-config-engine \
    sonic-platform-common \
    sonic-py-common \
    sonic-yang-mgmt \
    python3-yang \
"

RDEPENDS:${PN} += " \
    python3-bcrypt \
    python3-click \
    python3-cryptography \
    python3-urllib3 \
    python3-click-log \
    python3-docker \
    python3-docker-image \
    python3-filelock \
    python3-enlighten \
    python3-ipaddress \
    python3-protobuf \
    python3-jinja2 \
    python3-jsondiff \
    python3-jsonpatch \
    python3-jsonpointer \
    python3-m2crypto \
    python3-natsort \
    python3-netaddr \
    python3-netifaces \
    python3-paramiko \
    python3-pexpect \
    python3-semantic-version \
    python3-prettyprinter \
    python3-pyroute2 \
    python3-requests \
    python3-tabulate \
    python3-toposort \
    python3-www-authenticate \
    python3-xmltodict \
    python3-lazy-object-proxy \
    python3-scp \
"

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        # 1. Remove fastentrypoints dependency (not strictly required for functionality)
        sed -i 's/import fastentrypoints/pass/g' ${S}/setup.py
        
        # Disable 'exit' calls to prevent build interruption
        sed -i 's/exit(1)/pass # /g' ${S}/setup.py


        # 2. Safely replace 'pytest-runner' with 'wheel' to prevent setuptools
        # from attempting to download packages via pip during build.
        # This maintains Python syntax/bracket structure safely.
        sed -i "s/'pytest-runner'/'wheel'/g" ${S}/setup.py
    fi
}

do_install:append() {
    # Install official sonic-utilities-data templates used by service_creator.
    install -d ${D}${datadir}/sonic/templates
    cp -r ${S}/sonic-utilities-data/templates/. ${D}${datadir}/sonic/templates/

    # Remove the unnecessary 'tests' directory to avoid file conflicts 
    # with other SONiC packages (e.g., sonic-containercfgd) in rootfs.
    rm -rf ${D}${libdir}/python*/site-packages/tests

    # Upstream pip-installs sonic-utilities, which puts its scripts in
    # /usr/local/bin; monit's conf.d/sonic-host, for one, runs them there.
    install -d ${D}${prefix}/local/bin
    for f in ${D}${bindir}/*; do
        ln -s ${bindir}/$(basename $f) ${D}${prefix}/local/bin/
    done
}

# Ensure all installed executables and python modules are packaged
FILES:${PN} += " \
    ${bindir}/* \
    ${prefix}/local/bin/* \
    ${libdir}/python*/site-packages/* \
    ${datadir}/sonic/templates/ \
"
