SUMMARY = "SONiC Event Daemon and Tools"
DESCRIPTION = "SONiC eventd, event tools, and rsyslog plugin"
LICENSE = "CLOSED"

# =========================================================
# Build Dependencies
# =========================================================
DEPENDS = " \
    libevent \
    hiredis \
    sonic-swss-common \
    boost \
    zeromq \
    util-linux \
    lua \
"

SRC_URI = " \
    file://Makefile;subdir=${BPN} \
    file://debian/;subdir=${BPN} \
    file://rsyslog_plugin/;subdir=${BPN} \
    file://rsyslog_plugin_tests/;subdir=${BPN} \
    file://src/;subdir=${BPN} \
    file://tests/;subdir=${BPN} \
    file://tools/;subdir=${BPN} \
"

# Keep sources out of WORKDIR root so package/ hardlinks don't trip pseudo.
S = "${WORKDIR}/${BPN}"

# =========================================================
# Patch Makefile for Yocto Cross-Compilation
# =========================================================
do_configure:prepend() {
    if [ -f ${S}/Makefile ]; then
        sed -i 's|-I$(PWD)/../sonic-swss-common/common|-I${STAGING_INCDIR}/swss|g' ${S}/Makefile

        sed -i 's/-llua5.1/-llua/g' ${S}/Makefile
    fi

    find ${S} -type f \( -name "Makefile" -o -name "*.mk" \) -print0 | xargs -0 sed -i 's/\bg++\b/$(CXX)/g'
    find ${S} -type f \( -name "Makefile" -o -name "*.mk" \) -print0 | xargs -0 sed -i 's/\bgcc\b/$(CC)/g'

    find ${S}/rsyslog_plugin -type f \( -name "*.cpp" -o -name "*.h" \) -print0 | xargs -0 sed -i 's|<lua5.1/|<|g'
}

# =========================================================
# Compile step
# =========================================================
EXTRA_OEMAKE = " \
    CC='${CXX}' \
    CXX='${CXX}' \
    "

do_compile() {
    oe_runmake sonic-eventd eventd-tool rsyslog-plugin
}

# =========================================================
# Install step
# =========================================================
do_install() {
    oe_runmake DESTDIR=${D} install
}

# =========================================================
# Package definition
# =========================================================
FILES:${PN} += " \
    /usr/bin/* \
    /etc/monit/conf.d/* \
"