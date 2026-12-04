SUMMARY = "SONiC Package Manager initial state"
DESCRIPTION = "Installs the built-in package database and default manifest used by sonic-package-manager."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

SRC_URI = " \
    file://default_manifest \
    file://packages.json \
"

S = "${WORKDIR}"

do_install() {
    install -d ${D}${localstatedir}/lib/sonic-package-manager/manifests
    install -m 0644 ${WORKDIR}/default_manifest \
        ${D}${localstatedir}/lib/sonic-package-manager/default_manifest
    install -m 0644 ${WORKDIR}/packages.json \
        ${D}${localstatedir}/lib/sonic-package-manager/packages.json
}

FILES:${PN} = "${localstatedir}/lib/sonic-package-manager"
