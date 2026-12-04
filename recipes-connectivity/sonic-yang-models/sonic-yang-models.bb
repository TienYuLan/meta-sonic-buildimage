SUMMARY = "Package contains YANG models for sonic."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1de3f9bd89e87e99f588d0a3b8730bb7"

SRC_URI = " \
    file://doc/ \
    file://tests \
    file://yang-models/ \
    file://yang-templates/ \
    file://AUTHORS.rst \
    file://LICENSE \
    file://README.rst \
    file://setup.cfg \
    file://setup.py \
"

S = "${WORKDIR}"

DEPENDS = " \
    python3-native \
    python3-setuptools-native \
    python3-pyyaml-native \
    python3-pytest-runner-native \
    python3-wheel-native \
    python3-jinja2-native \
"

inherit setuptools3 python3native python3-dir

do_install:append() {
    # 1. Remove the tests directory to prevent conflicts with other packages
    rm -rf ${D}${PYTHON_SITEPACKAGES_DIR}/tests
    
    # 2. Ensure the destination directory for YANG models exists
    install -d ${D}${datadir}/sonic/yang-models
    
    # 3. Copy all contents from yang-models in the source to the destination
    if [ -d "${S}/yang-models" ]; then
        cp -rf ${S}/yang-models/* ${D}${datadir}/sonic/yang-models/
    fi

    # SONiC runtime tools hardcode the upstream Debian /usr/local paths.
    install -d ${D}${prefix}/local
    ln -sf ../yang-models ${D}${prefix}/local/yang-models
    ln -sf ../cvlyang-models ${D}${prefix}/local/cvlyang-models
}

FILES:${PN} += " \
    ${prefix}/cvlyang-models \
    ${prefix}/yang-models \
    ${prefix}/local/yang-models \
    ${prefix}/local/cvlyang-models \
    ${datadir}/sonic \
"

BBCLASSEXTEND = "native"