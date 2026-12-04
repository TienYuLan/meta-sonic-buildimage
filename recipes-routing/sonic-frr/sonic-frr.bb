SUMMARY = "SONiC specific FRRouting (FRR)"
DESCRIPTION = "FRR with SONiC patches and dplane_fpm_sonic plugin"
HOMEPAGE = "https://frrouting.org/"
LICENSE = "GPL-2.0-only"

LIC_FILES_CHKSUM = "file://COPYING;md5=f2d96ec630bee462fb7114dd26a305e1"

SRC_URI = "file://sonic-frr"

# Apply SONiC FRR patches via do_patch (series order) so reruns never double-apply.
python __anonymous() {
    import os
    series = os.path.join(d.getVar('THISDIR'), 'files', 'sonic-frr', 'patch', 'series')
    with open(series) as f:
        patches = [l.strip() for l in f if l.strip() and not l.startswith('#')]
    d.appendVar('SRC_URI', ''.join(' file://sonic-frr/patch/%s' % p for p in patches))
}

S = "${WORKDIR}/sonic-frr/frr"

inherit autotools-brokensep python3native pkgconfig useradd


DEPENDS:class-native = "bison-native elfutils-native"
DEPENDS:class-target = "c-ares json-c libcap readline libyang net-snmp bison-native flex-native python3-native sonic-frr-native protobuf-c-native protobuf-c"

RDEPENDS:${PN}:class-target += "bash iproute2 python3-core"

PACKAGECONFIG[fpm] = "--enable-fpm,--disable-fpm"
PACKAGECONFIG[pam] = "--with-libpam,--without-libpam,libpam"
PACKAGECONFIG[grpc] = "--enable-grpc,--disable-grpc,grpc-native grpc"
PACKAGECONFIG[snmp] = "--enable-snmp,--disable-snmp,net-snmp"
PACKAGECONFIG:append:class-target = " snmp"
PACKAGECONFIG[zeromq] = "--enable-zeromq,--disable-zeromq,zeromq"
PACKAGECONFIG[protobuf] = "--enable-protobuf,--disable-protobuf,protobuf-c-native protobuf-c"
PACKAGECONFIG[capabilities] = "--enable-capabilities,--disable-capabilities,libcap"
PACKAGECONFIG[cumulus] = "--enable-cumulus,--disable-cumulus"
PACKAGECONFIG[ospfclient] = "--enable-ospfapi --enable-ospfclient,--disable-ospfapi --disable-ospfclient"

EXTRA_OECONF:class-native = "--enable-clippy-only"

# Upstream sets --enable-multipath=514 in debian/rules (sonic-frr patch 0016),
# which this recipe does not use. It must match constants.yml maximum_paths
# (514); bgpd rejects a larger "maximum-paths" value.
EXTRA_OECONF:class-target = "--sbindir=${libexecdir}/frr \
                             --sysconfdir=${sysconfdir}/frr \
                             --localstatedir=${localstatedir}/run/frr \
                             --enable-vtysh \
                             --enable-multipath=514 \
                             --enable-user=frr \
                             --enable-group=frr \
                             --enable-vty-group=frrvty \
                             --enable-configfile-mask=0640 \
                             --enable-logfile-mask=0640 \
                             --disable-doc \
                             --with-clippy=${RECIPE_SYSROOT_NATIVE}/usr/lib/clippy \
                            "

CACHED_CONFIGUREVARS += "ac_cv_path_PERL='/usr/bin/env perl'"

do_configure:prepend() {
    if [ -d ${WORKDIR}/sonic-frr/dplane_fpm_sonic ]; then
        echo "Copying dplane_fpm_sonic sources to zebra/"
        cp -rf ${WORKDIR}/sonic-frr/dplane_fpm_sonic/* ${S}/zebra/
    fi

    cd ${S}
    if [ -x bootstrap.sh ]; then
        ./bootstrap.sh
    fi
}

do_compile:class-native() {
    oe_runmake clippy-only
}

do_install:class-native() {
    install -d ${D}${libdir}
    install -m 755 ${S}/lib/clippy ${D}${libdir}/clippy
}

do_configure:prepend:class-target() {
    sed -i 's|os.path.relpath(self._spec\["defun"\]\["file"\], frr_top_src)|os.path.relpath(self._spec["defun"]["file"], "${TARGET_DBGSRC_DIR}" if self._spec["defun"]["file"].startswith("${TARGET_DBGSRC_DIR}/") else frr_top_src)|' ${S}/python/xref2vtysh.py
}

do_compile:prepend:class-target() {
    if [ -f ${S}/lib/version.h ]; then
        sed -i -e 's#${RECIPE_SYSROOT_NATIVE}##g' -e 's#${RECIPE_SYSROOT}##g' ${S}/lib/version.h
    fi
}

USERADD_PACKAGES = "${PN}"
GROUPADD_PARAM:${PN} = "--system frr ; --system frrvty"
USERADD_PARAM:${PN} = "--system --home /var/run/frr/ -M -g frr -G frrvty --shell /bin/false frr"

FILES:${PN} += " \
    /usr/lib/frr/* \
    /usr/lib/frr/modules/* \
    /etc/frr/* \
    ${datadir}/yang/* \
"

BBCLASSEXTEND = "native"