SUMMARY = "NDP Proxy Daemon"
DESCRIPTION = "ndppd, or NDP Proxy Daemon, is a daemon that proxies IPv6 neighbor discovery messages."
HOMEPAGE = "https://github.com/DanielAdolfsson/ndppd"

LICENSE = "GPL-3.0-only"
LIC_FILES_CHKSUM = "file://LICENSE;md5=d32239bcb673463ab874e80d47fae504"

SRC_URI = "git://github.com/DanielAdolfsson/ndppd.git;protocol=https;branch=master"
SRCREV = "4f0301f94345c92b723392ed2d73f04f910e6c30"

S = "${WORKDIR}/git"

EXTRA_OEMAKE = "PREFIX=${prefix} DESTDIR=${D}"

do_compile() {
    oe_runmake
}

do_install() {
    install -d ${D}${sbindir}
    install -d ${D}${sysconfdir}
    
    oe_runmake install PREFIX=${prefix} DESTDIR=${D}
    
    if [ -f ${S}/ndppd.conf-dist ]; then
        install -m 0644 ${S}/ndppd.conf-dist ${D}${sysconfdir}/ndppd.conf
    fi
}