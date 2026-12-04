SUMMARY = "SONiC specific wpa_supplicant"
DESCRIPTION = "SONiC modified version of wpa_supplicant with MACsec and swsscommon support"
LICENSE = "BSD-3-Clause"
LIC_FILES_CHKSUM = "file://COPYING;md5=279b4f5abb9c153c285221855ddb78cc"

inherit pkgconfig

DEPENDS = "libnl dbus openssl pcsc-lite sonic-swss-common readline"

SRC_URI = "file://sonic-wpa-supplicant"

S = "${WORKDIR}/sonic-wpa-supplicant"

do_apply_debian_patches() {
    cd ${S}
    if [ -d debian/patches ] && [ -f debian/patches/series ]; then
        grep -v '^[[:space:]]*#' debian/patches/series | grep -v '^[[:space:]]*$' | while read -r patchfile; do
            bbnote "Applying Debian patch: $patchfile"
            patch -p1 -N < debian/patches/$patchfile || echo "Patch $patchfile already applied."
        done
    fi
}
addtask apply_debian_patches after do_patch before do_configure

EXTRA_OEMAKE += " \
    EXTRA_CFLAGS='-I${STAGING_INCDIR}/libnl3 -I${STAGING_INCDIR}/PCSC' \
"

do_configure:prepend() {
    cd ${S}
    find . -type f \( -name "Makefile" -o -name "*.mk" -o -name "*.rules" \) -exec sed -i 's/-Werror//g' {} +
}

do_configure() {
    cd ${S}/wpa_supplicant
    cp ${S}/debian/config/wpasupplicant/linux .config
}

do_compile() {
    cd ${S}/wpa_supplicant
    oe_runmake
    oe_runmake wpa_cli
}

do_install() {
    cd ${S}/wpa_supplicant
    install -d ${D}${sbindir}
    install -d ${D}${bindir}

    install -m 0755 wpa_supplicant ${D}${sbindir}/
    install -m 0755 wpa_cli ${D}${bindir}/
}