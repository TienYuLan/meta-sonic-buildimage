SUMMARY = "Package contains Python Library for YANG for sonic."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=1de3f9bd89e87e99f588d0a3b8730bb7"

SRC_URI = " \
    file://tests \
    file://AUTHORS.rst \
    file://LICENSE \
    file://README.rst \
    file://setup.cfg \
    file://setup.py \
    file://sonic_yang_ext.py \
    file://sonic_yang_path.py \
    file://sonic_yang.py \
    file://sonic-cfg-help \
"

S = "${WORKDIR}"

DEPENDS:append:class-native = " sonic-yang-models-native \
                                sonic-libyang-native \
                                python3-xmltodict-native \
                                python3-jsonpointer-native \
                                python3-ijson-native \
                                python3-jsondiff-native \
                                python3-tabulate-native \
"

RDEPENDS:${PN} += " \
    sonic-yang-models \
    sonic-libyang \
    python3-yang \
    python3-xmltodict \
    python3-jsonpointer \
    python3-ijson \
    python3-jsondiff \
    python3-tabulate \
"

inherit setuptools3 python3native python3-dir

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        # Clear dependency check variables and bypass the checking loops
        sed -i 's/^sonic_dependencies = .*/sonic_dependencies = []/g' ${S}/setup.py
        sed -i 's/for package in sonic_dependencies:/for package in []:/g' ${S}/setup.py
        sed -i 's/for package in dependencies:/for package in []:/g' ${S}/setup.py

        # Remove the 'setup_requires' block (down to the closing bracket ']')
        sed -i '/setup_requires/,/\]/d' ${S}/setup.py

        # Remove the 'tests_require' block (down to the closing bracket ']')
        sed -i '/tests_require/,/\]/d' ${S}/setup.py
    fi
}

do_install:append() {
    rm -rf ${D}${PYTHON_SITEPACKAGES_DIR}/tests
}

BBCLASSEXTEND = "native"