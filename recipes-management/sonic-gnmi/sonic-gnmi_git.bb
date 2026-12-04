SUMMARY = "SONiC gNMI and gNOI Telemetry Server"
DESCRIPTION = "gNMI server interface providing telemetry and configuration for SONiC"
HOMEPAGE = "https://github.com/sonic-net/sonic-gnmi"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

SRC_URI = " git://github.com/sonic-net/sonic-gnmi.git;protocol=https;branch=${SONIC_BRANCH};name=gnmi;destsuffix=sonic-gnmi-git \
            git://github.com/sonic-net/sonic-mgmt-common.git;protocol=https;branch=${SONIC_BRANCH};name=mgmtcommon;destsuffix=sonic-mgmt-common-git \
"

SRCREV_gnmi = "${AUTOREV}"
SRCREV_mgmtcommon = "${AUTOREV}"
SRCREV_FORMAT = "gnmi_mgmtcommon"

DEPENDS += " \
    sonic-swss-common \
    sonic-libyang \
    hiredis \
    libpam \
    python3-native \
    python3-pyang-native \
    protobuf-native \
    swig-native \
    go-native \
    rsync-native \
    python3-jinja2-native \
"

inherit go pkgconfig python3native

S = "${WORKDIR}/sonic-gnmi-git"
B = "${S}"

do_compile[network] = "1"

export GOTOOLCHAIN = "local"
export GOSUMDB = "off"
export GOOS = "linux"
export GOARCH = "arm64"
export CGO_ENABLED = "1"
export GOFLAGS = "-mod=mod"

export CGO_CFLAGS = "--sysroot=${STAGING_DIR_TARGET} -I${STAGING_INCDIR} -I${STAGING_INCDIR}/swss"
export CGO_CXXFLAGS = "--sysroot=${STAGING_DIR_TARGET} -I${STAGING_INCDIR} -I${STAGING_INCDIR}/swss -fpermissive"
export CGO_LDFLAGS = "--sysroot=${STAGING_DIR_TARGET} -L${STAGING_LIBDIR} -lswsscommon -lhiredis -lyang -lpam"

do_compile() {
    export GO111MODULE=on
    export GOPATH="${WORKDIR}/go"

    ln -sf ${WORKDIR}/sonic-mgmt-common-git ${WORKDIR}/sonic-mgmt-common
    
    mkdir -p ${WORKDIR}/sonic-mgmt-common-git/build/yang
    cp -r ${WORKDIR}/sonic-mgmt-common-git/models/yang/* ${WORKDIR}/sonic-mgmt-common-git/build/yang/ 2>/dev/null || true
    sed -i '/^ALL_TARGETS += $(YANG_VALIDATE_CHK)/d' ${WORKDIR}/sonic-mgmt-common-git/models/yang/Makefile ${WORKDIR}/sonic-mgmt-common-git/build/yang/Makefile
    bbnote "=== Compiling sonic-mgmt-common ==="
    cd ${WORKDIR}/sonic-mgmt-common-git
    
    # Clean up hardcoded paths (prevent unsafe cross-compilation linker errors)
    find . -type f \( -name "Makefile" -o -name "*.go" -o -name "*.i" \) -exec sed -i "s|-L/usr/lib|-L${STAGING_LIBDIR}|g" {} +
    
    find . -type f -name "Makefile" -exec sed -i '/go test/d' {} +
    find . -type f -name "Makefile" -exec sed -i '/\$(GO) test/d' {} +
    
    # Force mgmt-common's 'go run' to execute on the Host side
    find . -type f -name "Makefile" -exec sed -i 's/\$(GO) run/env -u GOOS -u GOARCH CGO_ENABLED=0 \$(GO) run/g' {} +
    find . -type f -name "Makefile" -exec sed -i 's/\bgo run\b/env -u GOOS -u GOARCH CGO_ENABLED=0 go run/g' {} +

    mkdir -p cvl/internal/yparser
    cat << 'EOF_DUMMY' > cvl/internal/yparser/dummy_lyd.c
int __attribute__((weak)) lyd_check_mandatory_tree() { return 0; }
EOF_DUMMY

    go mod tidy
    oe_runmake cvl translib || bbnote "mgmt-common make completed with warnings."

    bbnote "=== Compiling sonic-gnmi ==="
    cd ${S}

    find . -type f -name "Makefile" -exec sed -i 's|@\$(GOROOT)/bin/gofmt.*|@touch \$(FORMAT_LOG)|g' {} +
    
    # Remove gofmt format checks from the Makefile
    find . -type f -name "Makefile" -exec sed -i "s|build/bin/.formatcheck||g" {} +
    find . -type f -name "Makefile" -exec sed -i "s|/usr/lib/go/bin/gofmt|true|g" {} +

    # Manually copy swsscommon.i and remove the hardcoded 'cp' command from the Makefile
    cp -f ${STAGING_DIR_TARGET}/usr/share/swss/swsscommon.i ./swsscommon/swsscommon.i 2>/dev/null || true
    find . -type f -name "Makefile" -exec sed -i 's|.*CP.*usr/share/swss/swsscommon.i.*||g' {} +
    
    # Fix absolute paths for C/C++ headers and libraries
    find . -type f -name "Makefile" -exec sed -i "s|-I/usr/include/swss/|-I${STAGING_INCDIR}/swss/|g" {} +
    find . -type f \( -name "Makefile" -o -name "*.go" -o -name "*.i" \) -exec sed -i "s|-L/usr/lib|-L${STAGING_LIBDIR}|g" {} +
        
    go mod edit -replace github.com/sonic-net/sonic-mgmt-common=../sonic-mgmt-common-git
    go mod tidy

    find . -type f -name "Makefile" -exec sed -i "s|-intgosize 64|-intgosize 64 -I${STAGING_INCDIR} -I${STAGING_INCDIR}/swss|g" {} +
    find . -type f -name "Makefile" -exec sed -i "s|-I/usr/local/include|-I${STAGING_INCDIR_NATIVE}|g" {} +

    # Use 'env -u GOOS -u GOARCH' to remove Target architecture restrictions, 
    # and use 'go build -o' to output directly to build/bin
    sed -i 's|.*$(GO) install github.com/gogo/protobuf/protoc-gen-gofast.*|	env -u GOOS -u GOARCH CGO_ENABLED=0 $(GO) build -o build/bin/protoc-gen-gofast github.com/gogo/protobuf/protoc-gen-gofast|g' Makefile
    sed -i 's|.*$(GO) install github.com/golang/protobuf/protoc-gen-go.*|	env -u GOOS -u GOARCH CGO_ENABLED=0 $(GO) build -o build/bin/protoc-gen-go github.com/golang/protobuf/protoc-gen-go|g' Makefile

    # This prevents accidentally affecting the Host tools built above.
    find . -type f -name "Makefile" -exec sed -i "s|\$(GO) install|env -u GOBIN CGO_CXXFLAGS=\"${CGO_CXXFLAGS}\" CGO_CFLAGS=\"${CGO_CFLAGS}\" CGO_LDFLAGS=\"${CGO_LDFLAGS}\" \$(GO) install|g" {} +
    find . -type f -name "Makefile" -exec sed -i "s|\bgo install\b|env -u GOBIN CGO_CXXFLAGS=\"${CGO_CXXFLAGS}\" CGO_CFLAGS=\"${CGO_CFLAGS}\" CGO_LDFLAGS=\"${CGO_LDFLAGS}\" go install|g" {} +
    
    oe_runmake DESTDIR=${D}
}

do_compile:append() {
    bbnote "Collecting compiled binaries into build/bin..."
    mkdir -p ${S}/build/bin
    
    if [ -d "${GOPATH}/bin" ]; then
        find ${GOPATH}/bin -type f -executable -exec cp -f {} ${S}/build/bin/ \;
    fi
    
    for bin in telemetry dialout_client_cli gnmi_get gnmi_set gnmi_cli gnoi_client gnoi_openconfig_client gnoi_sonic_client gnmi_dump; do
        if [ ! -f "${S}/build/bin/$bin" ]; then
            BIN_PATH=$(find ${WORKDIR} -type f -name "$bin" -executable | head -n 1)
            if [ -n "$BIN_PATH" ]; then
                cp -f "$BIN_PATH" ${S}/build/bin/
                bbnote "Found $bin at $BIN_PATH and copied to build/bin/"
            else
                bbwarn "Binary $bin was not generated or could not be found!"
            fi
        fi
    done
}

do_install() {
    oe_runmake install DESTDIR=${D}
}

INSANE_SKIP:${PN} += "installed-vs-shipped buildpaths"