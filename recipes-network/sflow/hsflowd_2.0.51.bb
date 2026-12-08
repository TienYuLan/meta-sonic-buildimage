SUMMARY = "Host sFlow agent (hsflowd)"
DESCRIPTION = "hsflowd for the SONiC sflow container, built as upstream \
src/sflow/hsflowd builds it: tag v2.0.51-26 with the upstream patch series \
and FEATURES=SONIC (mod_sonic, mod_psample, mod_docker and mod_dropmon)."
HOMEPAGE = "https://sflow.net"
# The source tree's LICENSE only refers to http://sflow.net/license.html.
LICENSE = "CLOSED"

inherit sonic-upstream

# HSFLOWD_VERSION and HSFLOWD_SUBVERSION in upstream rules/sflow.mk.
SRC_URI = "git://github.com/sflow/host-sflow.git;protocol=https;nobranch=1"
# Tag v2.0.51-26.
SRCREV = "b9b61bc037aed4d3d0fac6b0b4d88bc78b7b485d"
S = "${WORKDIR}/git"

# Upstream src/sflow/hsflowd/patch/series, in series order.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/src/sflow/hsflowd/patch:"
SRC_URI += " \
    file://0001-host_sflow_psample.patch \
    file://0002-host_sflow_debian.patch \
    file://0003-sflow-enabled-drop-monitor-support-for-SONiC.patch \
    file://0004-When-interface-removed-just-as-we-discover-it-log-wi.patch \
"

# mod_sonic links libhiredis.
DEPENDS = "hiredis"

# The make arguments of upstream's debian/rules (patch 0002), which builds
# with dh --no-parallel. DEBIAN=no and REDHAT=no select the generic init
# script instead of the build host's: the Debian one needs
# /lib/lsb/init-functions. The Makefiles set their own compiler and link
# flags and use $(LD) as the compiler driver.
PARALLEL_MAKE = ""
EXTRA_OEMAKE = " \
    FEATURES=SONIC DEBIAN=no REDHAT=no \
    CC='${CC} -std=gnu99' LD='${CC}' AR='${AR}' \
    SYSTEMDDIR=${systemd_system_unitdir} \
"

do_compile() {
    oe_runmake hsflowd
}

do_install() {
    oe_runmake install INSTROOT=${D}
}

# /usr/sbin/hsflowd, /etc/hsflowd.conf (from hsflowd.conf.sonic),
# /etc/init.d/hsflowd, /etc/hsflowd/modules and the D-Bus policy are in the
# default FILES.
FILES:${PN} += "${systemd_system_unitdir}/hsflowd.service"

INSANE_SKIP:${PN} += "ldflags"
INSANE_SKIP:${PN}-dbg += "buildpaths"
