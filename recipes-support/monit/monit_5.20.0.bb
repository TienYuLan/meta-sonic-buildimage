SUMMARY = "Monit, as upstream SONiC builds it"
DESCRIPTION = "Monit 5.20.0 from the Debian packaging repository at tag \
debian/1%5.20.0-6, with the upstream SONiC patches (src/monit) and the Debian \
patches, as upstream src/monit/Makefile builds it. healthd parses the \
'monit summary -B' output of this version. This layer's priority makes it \
preferred over the meta-oe monit."
HOMEPAGE = "https://mmonit.com/monit/"
LICENSE = "AGPL-3.0-only"
LIC_FILES_CHKSUM = "file://COPYING;md5=ea116a7defaf0e93b3bb73b2a34a3f51 \
                    file://libmonit/COPYING;md5=2405f1c59ed1bf3714cebdb40162ce92"

inherit sonic-upstream autotools-brokensep systemd

# MONIT_VERSION 5.20.0-6 in upstream rules/monit.mk.
SRC_URI = "git://salsa.debian.org/sk-guest/monit.git;protocol=https;nobranch=1"
# Tag debian/1%5.20.0-6.
SRCREV = "dc9bc1c949125140d967edfc598dfad47eedc552"
S = "${WORKDIR}/git"

# Upstream src/monit/patch/series. Its cross-compile-changes.patch only
# changes debian/rules for upstream's cross builds.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/src/monit/patch:"
SRC_URI += " \
    file://0001-used_system_memory_sysdep-Use-MemAvailable-value-if-.patch \
    file://0002-change_monit_alert_log_error.patch \
    file://0003-fix-yacc-header-file-naming.patch \
"

# dpkg-buildpackage also applies the Debian quilt series. It changes other
# files than the SONiC patches, so apply it right after the unpack.
do_unpack[postfuncs] += "monit_apply_debian_patches"
monit_apply_debian_patches() {
    cd ${S}
    for p in $(sed -e 's/#.*//' debian/patches/series); do
        patch -p1 < debian/patches/$p || bbfatal "debian/patches/$p does not apply"
    done
}

DEPENDS = "zlib bison-native libnsl2 flex-native openssl virtual/crypt"

# Debian builds monit with PAM.
PACKAGECONFIG ??= "${@bb.utils.filter('DISTRO_FEATURES', 'pam', d)}"
PACKAGECONFIG[pam] = "--with-pam,--without-pam,libpam"

# --sysconfdir as debian/rules sets it. The cache variables answer the
# configure run-time tests that cannot run when cross-compiling, as they
# come out for glibc.
EXTRA_OECONF = " \
    --sysconfdir=${sysconfdir}/monit \
    --with-ssl-lib-dir=${STAGING_LIBDIR} \
    --with-ssl-incl-dir=${STAGING_INCDIR} \
    libmonit_cv_setjmp_available=yes \
    libmonit_cv_vsnprintf_c99_conformant=yes \
    ac_cv_ipv6=yes \
"

do_configure:prepend() {
    # Bundled libtool macros; autoreconf installs the build system's own.
    rm -f ${S}/m4/* ${S}/libmonit/m4/*
}

do_install:append() {
    # debian/monit.dirs. /etc/monit/monitrc and conf.d/sonic-host come from
    # upstream files/image_config/monit (sonic-image-config).
    install -d ${D}${sysconfdir}/monit/conf.d ${D}${sysconfdir}/monit/conf-enabled

    # Debian starts monit from its init script; install the unit that the
    # monit source provides (configured with the paths above) instead.
    install -D -m 0644 ${B}/system/startup/monit.service ${D}${systemd_system_unitdir}/monit.service
}

SYSTEMD_SERVICE:${PN} = "monit.service"
