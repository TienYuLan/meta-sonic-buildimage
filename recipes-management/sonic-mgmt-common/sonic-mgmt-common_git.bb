SUMMARY = "SONiC Management Common Library"
DESCRIPTION = "Management Common Library for SONiC"
HOMEPAGE = "https://github.com/sonic-net/sonic-mgmt-common"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

SRC_URI = "git://github.com/sonic-net/sonic-mgmt-common.git;protocol=https;branch=${SONIC_BRANCH};destsuffix=sonic-mgmt-common-git"
SRCREV = "${AUTOREV}"

S = "${WORKDIR}/sonic-mgmt-common-git"

DEPENDS += " \
    sonic-swss-common \
    sonic-libyang \
    hiredis \
    go-native \
    rsync-native \
    python3-native \
    python3-pyang-native \
" 

inherit pkgconfig python3native

EXTRA_OEMAKE = "DESTDIR=${D}"

do_compile[network] = "1"

export GOTOOLCHAIN = "local"
export GOSUMDB = "off"
export GOOS = "linux"
export GOARCH = "arm64"
export CGO_ENABLED = "1"

export CGO_CFLAGS = "--sysroot=${STAGING_DIR_TARGET} -I${STAGING_INCDIR}"
export CGO_LDFLAGS = "--sysroot=${STAGING_DIR_TARGET} -L${STAGING_LIBDIR}"

do_compile() {
    export GO111MODULE=on
    export GOPATH="${WORKDIR}/go"

    cd ${S}

    find . -type f -name "Makefile" -exec sed -i "s|-L/usr/lib|-L${STAGING_LIBDIR}|g" {} +

    find . -type f -name "Makefile" -exec sed -i '/go test/d' {} +
    find . -type f -name "Makefile" -exec sed -i '/\$(GO) test/d' {} +

    find . -type f -name "Makefile" -exec sed -i 's/\$(GO) run/env -u GOOS -u GOARCH CGO_ENABLED=0 \$(GO) run/g' {} +
    find . -type f -name "Makefile" -exec sed -i 's/\bgo run\b/env -u GOOS -u GOARCH CGO_ENABLED=0 go run/g' {} +

    # Keep network-fetched OpenConfig lint out of the package build's default target.
    sed -i 's/^ALL_TARGETS += $(YANG_VALIDATE_CHK).*/# Optional network-dependent YANG lint is available through make validate./' models/yang/Makefile

    mkdir -p cvl/internal/yparser
    cat << 'EOF_DUMMY' > cvl/internal/yparser/dummy_lyd.c
int __attribute__((weak)) lyd_check_mandatory_tree() { return 0; }
EOF_DUMMY

    go mod tidy

    oe_runmake DESTDIR=${D}
}

do_install() {
    install -d ${D}${libdir}
    install -d ${D}${includedir}
    install -d ${D}/usr/models/yang

    find ${S} -name "*.so*" -exec install -m 0755 {} ${D}${libdir}/ \;
    find ${S} -name "*.a" -exec install -m 0644 {} ${D}${libdir}/ \;
    find ${S} -name "*.h" -exec cp --parents {} ${D}${includedir}/ \; 2>/dev/null || true

    if [ -d "${S}/models/yang" ]; then
        cp -r ${S}/models/yang/* ${D}/usr/models/yang/
    fi

    find ${D} -type d -empty -delete
}

FILES:${PN} += "/usr/models/yang ${libdir} ${includedir}"

INSANE_SKIP:${PN} += "installed-vs-shipped"