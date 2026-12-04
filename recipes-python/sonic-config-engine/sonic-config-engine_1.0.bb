SUMMARY = "Utilities for generating SONiC configuration files"
DESCRIPTION = "SONiC configuration engine and sonic-cfggen tool"
HOMEPAGE = "https://github.com/sonic-net/sonic-buildimage"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = "file://data/ \
           file://__init__.py \
           file://asic_sensors_config.py \
           file://config_samples.py \
           file://MANIFEST.in \
           file://minigraph.py \
           file://openconfig_acl.py \
           file://portconfig.py \
           file://setup.cfg \
           file://setup.py \
           file://smartswitch_config.py \
           file://sonic_yang_cfg_generator.py \
           file://sonic-acl-extension.yang \
           file://sonic-cfggen \
          "
S = "${WORKDIR}"

inherit setuptools3

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        
        sed -i 's/for package in sonic_dependencies:/for package in []:/g' ${S}/setup.py

        sed -i '/setup_requires/,/],/d' ${S}/setup.py

        sed -i '/tests_require/,/],/d' ${S}/setup.py
    fi
}

RDEPENDS:${PN} += " \
    python3-bitarray \
    python3-jinja2 \
    python3-lxml \
    python3-netaddr \
    python3-pyyaml \
    sonic-py-common \
    sonic-yang-mgmt \
    sonic-yang-models \
    python3-swsscommon \
    python3-yang \
"

FILES:${PN} += " \
    /usr/share/sonic/templates/* \
"

do_install:append() {
    install -d ${D}${base_prefix}/usr/local/bin
    ln -sf ${bindir}/sonic-cfggen ${D}${base_prefix}/usr/local/bin/sonic-cfggen
}

FILES:${PN} += " ${base_prefix}/usr/local/bin/sonic-cfggen"
