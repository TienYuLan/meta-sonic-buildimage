SUMMARY = "ISC DHCP Relay with SONiC patches"
DESCRIPTION = "Patched version of ISC DHCP relay for SONiC dual-tor and option 82 features"
LICENSE = "CLOSED"

SRC_URI = "https://ftp.isc.org/isc/dhcp/4.4.3-P1/dhcp-4.4.3-P1.tar.gz"
SRC_URI[sha256sum] = "0ac416bb55997ca8632174fd10737fd61cdb8dba2752160a335775bc21dc73c7"

SRC_URI += " \
    file://patch/0001-Bugfix-Don-t-print-log-messages-to-stderr-in-release.patch \
    file://patch/0002-Customizable-Option-82-circuit-ID-and-remote-ID-fiel.patch \
    file://patch/0003-Support-for-obtaining-name-of-physical-interface-tha.patch \
    file://patch/0004-Support-for-loading-port-alias-map-file-to-replace-p.patch \
    file://patch/0006-Bugfix-Ensure-HAVE_SO_BINDTODEVICE-has-a-chance-to-b.patch \
    file://patch/0007-If-destination-of-BOOTREQUEST-is-directed-broadcast-.patch \
    file://patch/0008-Don-t-skip-down-interfaces-when-discovering-interfac.patch \
    file://patch/0009-Support-for-dual-tor-scenario.patch \
    file://patch/0010-Bugfix-correctly-set-interface-netmask.patch \
    file://patch/0011-dhcp-relay-Prevent-Buffer-Overrun.patch \
    file://patch/0012-add-option-si-to-support-using-src-intf-ip-in-relay.patch \
    file://patch/0015-option-to-set-primary-address-in-interface.patch \
    file://patch/0016-Don-t-look-up-the-ifindex-for-fallback.patch \
    file://patch/0017-Register-IO-obj-before-create-fd-watch.patch \
"

S = "${WORKDIR}/dhcp-4.4.3-P1"

DEPENDS += "zlib openssl"

PROVIDES = "isc-dhcp-relay"
RPROVIDES:${PN} = "isc-dhcp-relay"

inherit autotools-brokensep

EXTRA_OECONF = " \
    --with-randomdev=/dev/urandom \
    --enable-use-sockets \
"

do_compile() {
    cd ${S}/bind && make
    cd ${S}/includes && make
    cd ${S}/common && make
    cd ${S}/omapip && make
    cd ${S}/relay && make
}

do_install() {
    install -d ${D}${sbindir}
    install -m 0755 ${S}/relay/dhcrelay ${D}${sbindir}/
}

FILES:${PN} = "${sbindir}/dhcrelay"