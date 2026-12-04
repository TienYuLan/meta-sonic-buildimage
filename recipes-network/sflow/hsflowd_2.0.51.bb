SUMMARY = "hsflowd"
LICENSE = "CLOSED"
SRC_URI = "git://github.com/sflow/host-sflow.git;protocol=https;nobranch=1"
SRCREV = "refs/tags/v2.0.51-26"
S = "${WORKDIR}/git"

python () {
    import os
    patch_dir = os.path.join(d.getVar('THISDIR'), 'files', 'hsflowd-patches')
    if os.path.exists(patch_dir):
        patches = [f for f in os.listdir(patch_dir) if f.endswith('.patch')]
        patches.sort()
        for p in patches:
            d.appendVar('SRC_URI', ' file://hsflowd-patches/' + p)
}

do_compile() {
    oe_runmake CC="${CC}" LD="${LD}" AR="${AR}" RANLIB="${RANLIB}" ENABLE_SFLOW_DROPMON=1
}

do_install() {
    install -d ${D}/usr/sbin
    install -d ${D}/etc/hsflowd/modules

    install -m 0755 ${S}/src/Linux/hsflowd ${D}/usr/sbin/

    for mod in ${S}/src/Linux/*.so; do
        if [ -f "$mod" ]; then
            install -m 0755 "$mod" ${D}/etc/hsflowd/modules/
        fi
    done
}

FILES:${PN} += " \
    /usr/sbin/hsflowd \
    /etc/hsflowd/modules/*.so \
"

INSANE_SKIP:${PN} += "ldflags"

INSANE_SKIP:${PN}-dbg += "buildpaths"