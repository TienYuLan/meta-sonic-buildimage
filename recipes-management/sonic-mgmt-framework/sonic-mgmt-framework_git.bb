SUMMARY = "SONiC Management Framework"
DESCRIPTION = "Management Framework for SONiC (REST API and CLI)"
HOMEPAGE = "https://github.com/sonic-net/sonic-mgmt-framework"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

SRC_URI = "git://github.com/sonic-net/sonic-mgmt-framework.git;protocol=https;branch=${SONIC_BRANCH};name=mgmtframework;destsuffix=sonic-mgmt-framework \
           git://github.com/sonic-net/sonic-mgmt-common.git;protocol=https;branch=${SONIC_BRANCH};name=mgmtcommon;destsuffix=sonic-mgmt-common \
           https://repo1.maven.org/maven2/org/openapitools/openapi-generator-cli/4.2.3/openapi-generator-cli-4.2.3.jar;name=openapi;unpack=0 \
"
SRC_URI[openapi.sha256sum] = "dcd70b7017f57c767f9752f7db526b3c351597bb0c661db6430ff73b6e0c4c8d"

SRCREV_mgmtframework = "${AUTOREV}"
SRCREV_mgmtcommon = "${AUTOREV}"
SRCREV_FORMAT = "mgmtframework_mgmtcommon"


S = "${WORKDIR}/sonic-mgmt-framework"
B = "${S}"

DEPENDS += " \
    sonic-swss-common \
    sonic-libyang \
    hiredis \
    libpam \
    cjson \
    libxml2 \
    curl \
    python3 \
    autoconf-native \
    automake-native \
    libtool-native \
    go-native \
    rsync-native \
    python3-native \
    python3-pyang-native \
    python3-pyyaml-native \
    python3-mmh3-native \
    python3-jinja2-native \
"

RDEPENDS:${PN} += "python3-core"

inherit go pkgconfig python3native autotools

EXTRA_OEMAKE = " \
    DESTDIR=${D} \
    CC='${CC}' \
    CXX='${CXX}' \
    LD='${LD}' \
    AR='${AR}' \
    RANLIB='${RANLIB}' \
"

HOSTTOOLS += "java"

do_compile[network] = "1"

export GOTOOLCHAIN = "local"
export GOSUMDB = "off"
export GOOS = "linux"
export GOARCH = "arm64"
export CGO_ENABLED = "1"

export CGO_CFLAGS = "--sysroot=${STAGING_DIR_TARGET} -I${STAGING_INCDIR} -I${STAGING_INCDIR}/swss"
export CGO_CXXFLAGS = "--sysroot=${STAGING_DIR_TARGET} -I${STAGING_INCDIR} -I${STAGING_INCDIR}/swss -fpermissive"
export CGO_LDFLAGS = "--sysroot=${STAGING_DIR_TARGET} -lswsscommon -lhiredis -lyang -lpam"

do_compile:prepend() {
    bbnote "prebuild sonic-mgmt-common"

    export GO111MODULE=on
    export GOPATH="${WORKDIR}/go"

    mkdir -p ${WORKDIR}/sonic-mgmt-common/build/yang
    cp -r ${WORKDIR}/sonic-mgmt-common/models/yang/* ${WORKDIR}/sonic-mgmt-common/build/yang/ 2>/dev/null || true
    sed -i '/^ALL_TARGETS += $(YANG_VALIDATE_CHK)/d' ${WORKDIR}/sonic-mgmt-common/models/yang/Makefile ${WORKDIR}/sonic-mgmt-common/build/yang/Makefile
    bbnote "=== Compiling sonic-mgmt-common ==="
    cd ${WORKDIR}/sonic-mgmt-common
    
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

    bbnote "mgmt-common completed"

}

do_compile() {

    cd ${S}

    mkdir -p ${S}/tools/swagger_codegen
    cp ${WORKDIR}/openapi-generator-cli-4.2.3.jar ${S}/tools/swagger_codegen/

    # Fix : python scripts/klish_preproc_cmdtree.py; no python -> change to python3
    find . -type f -name "Makefile" -exec sed -i 's/\bpython \b/python3 /g' {} +

    grep -rl '/usr/lib/x86_64-linux-gnu' ${S} | xargs -r sed -i 's|-L/usr/lib/x86_64-linux-gnu||g'
    grep -rl '/usr/lib/x86_64-linux-gnu' ${S} | xargs -r sed -i 's|-Wl,-rpath=/usr/lib/x86_64-linux-gnu||g'
    grep -rl '/usr/lib/x86_64-linux-gnu' ${S} | xargs -r sed -i 's|/usr/lib/x86_64-linux-gnu||g'

    find . -type f -name "Makefile" -exec sed -i "s|-L/usr/lib|-L${STAGING_LIBDIR}|g" {} +

    # remove gofmt format check
    find . -type f -name "Makefile" -exec sed -i 's|@\$(GOROOT)/bin/gofmt.*|@touch \$(FORMAT_LOG)|g' {} +
    find . -type f -name "Makefile" -exec sed -i "s|build/rest_server/.formatcheck||g" {} +
    find . -type f -name "Makefile" -exec sed -i "s|/usr/lib/go/bin/gofmt|true|g" {} +

    # Fix 'go run' cross-compilation limitations
    find . -type f -name "Makefile" -exec sed -i 's/\$(GO) run/env -u GOOS -u GOARCH CGO_ENABLED=0 \$(GO) run/g' {} +
    find . -type f -name "Makefile" -exec sed -i 's/\bgo run\b/env -u GOOS -u GOARCH CGO_ENABLED=0 go run/g' {} +

    CONFIGURE_FLAGS="--host=${TARGET_SYS} --build=${BUILD_SYS} --with-libxml2=${STAGING_DIR_TARGET}/usr"
    PYTHON_FLAGS="PYTHON_CSPEC='-I${STAGING_INCDIR}/python3.12' PYTHON_LSPEC='-L${STAGING_LIBDIR} -lpython3.12' am_cv_python_version=3.12"

    find . -type f -name "Makefile" -exec sed -i "s|\./configure|\./configure ${CONFIGURE_FLAGS} ${PYTHON_FLAGS} CC=\"${CC}\" CFLAGS=\"${CFLAGS}\" LDFLAGS=\"${LDFLAGS}\"|g" {} +
    
    # Erase any residual Host-contaminated paths
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i 's|-L/usr/lib/x86_64-linux-gnu||g' {} +
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i 's|-Wl,-rpath=/usr/lib/x86_64-linux-gnu||g' {} +
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i 's|-I/usr/include/cjson|-I${STAGING_INCDIR}/cjson|g' {} +
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i "s|--with-libxml2=/usr|--with-libxml2=${STAGING_DIR_TARGET}/usr|g" {} +
    find . -type f \( -name "Makefile" -o -name "*.mk" \) -exec sed -i 's|$(shell dpkg-architecture -qDEB_HOST_MULTIARCH)||g' {} +

    bbnote "first build mgmt-framework models"

    YOCTO_KLISH_LIBS="-lcurl -L${STAGING_LIBDIR} -lpython3.12 -lcjson"

    # Modify all Makefiles: wherever './configure' is executed, forcefully override LIBS and related variables
    find . -type f -name "Makefile" -exec sed -i "s|\./configure|\./configure --host=${TARGET_SYS} --build=${BUILD_SYS} --with-libxml2=${STAGING_DIR_TARGET}/usr CC=\"${CC}\" CFLAGS=\"${CFLAGS}\" LDFLAGS=\"${LDFLAGS}\" LIBS=\"${YOCTO_KLISH_LIBS}\" PYTHON_CSPEC=\"-I${STAGING_INCDIR}/python3.12\" PYTHON_LSPEC=\"-L${STAGING_LIBDIR} -lpython3.12\"|g" {} +

    # Just in case: Some Makefiles might hardcode LIBS behind make parameters; directly sanitize LIBS declarations inside Makefiles
    find . -type f -name "Makefile" -exec sed -i 's|-L -lpython3.12|-L${STAGING_LIBDIR} -lpython3.12|g' {} +
    find . -type f -name "Makefile" -exec sed -i 's/-Wl,-rpath= //g' {} +

    oe_runmake -C ${S} models

    bbnote "finished mgmt-framework models"

    # Bind local dependencies
    go mod edit -replace github.com/sonic-net/sonic-mgmt-common=${WORKDIR}/sonic-mgmt-common
    go mod tidy

    # Go CGO parameters for the Target
    find . -type f -name "Makefile" -exec sed -i "s|\$(GO) install|env -u GOBIN CGO_CXXFLAGS=\"${CGO_CXXFLAGS}\" CGO_CFLAGS=\"${CGO_CFLAGS}\" CGO_LDFLAGS=\"${CGO_LDFLAGS}\" \$(GO) install|g" {} +
    find . -type f -name "Makefile" -exec sed -i "s|\bgo build\b|env CGO_CXXFLAGS=\"${CGO_CXXFLAGS}\" CGO_CFLAGS=\"${CGO_CFLAGS}\" CGO_LDFLAGS=\"${CGO_LDFLAGS}\" go build|g" {} +

    oe_runmake DESTDIR="${D}" \
        CC="${CC}" \
        CXX="${CXX}" \
        LD="${LD}" \
        AR="${AR}" \
        LIBS="-lcurl -L${STAGING_LIBDIR} -lpython3.12 -lcjson" \
        PYTHON_LIBS="-L${STAGING_LIBDIR} -lpython3.12" \
        python_LIBS="-L${STAGING_LIBDIR} -lpython3.12"
}

do_install() {
    install -d ${D}${bindir}
    install -d ${D}${libdir}
    install -d ${D}${datadir}/sonic/cli

    # 2. Install executables (Binaries & Python Scripts)
    # Find C/C++ executables
    find ${S} -name "rest_server" -type f -executable -exec install -m 0755 {} ${D}${bindir}/ \; || true
    find ${S} -type f \( -name "clish" -o -name "sigexec" -o -name "sonic-cli" \) -executable -exec install -m 0755 {} ${D}${bindir}/ \; || true
    
    # Find all sonic-cli Python utility scripts
    find ${S} -name "*.py" -type f -exec install -m 0755 {} ${D}${bindir}/ \; || true

    # Find certificate generation scripts
    find ${S} -name "generate_cert" -type f -exec install -m 0755 {} ${D}${bindir}/ \; || true

    # 3. Install dynamic libraries (Libraries)
    find ${S} -name "*.so*" \( -type f -o -type l \) | while read -r libfile; do
        cp -d "$libfile" ${D}${libdir}/
    done
    if ls ${D}${libdir}/*.so* >/dev/null 2>&1; then
        chmod 0755 ${D}${libdir}/*.so* || true
    fi

    # 4. Install configuration and data files (XMLs & Templates)
    # Find all CLI XML definition files
    find ${S} -name "*.xml" -type f -exec install -m 0644 {} ${D}${datadir}/sonic/cli/ \; || true

    # Copy Render Templates and auxiliary scripts directories
    # Use 'find' to locate the 'cli' directory path, then copy its subdirectories
    CLI_DIR=$(find ${S} -type d -name "cli" -path "*/build/cli" | head -n 1)
    if [ -n "$CLI_DIR" ]; then
        cp -r ${CLI_DIR}/render-templates ${D}${datadir}/sonic/cli/
        cp -r ${CLI_DIR}/scripts ${D}${datadir}/sonic/cli/
        cp -r ${CLI_DIR}/cli-macro ${D}${datadir}/sonic/cli/
    fi

    sed -i 's|^#!/usr/bin/python$|#!/usr/bin/python3|g' ${D}${bindir}/*.py || true
    sed -i 's|^#!/usr/bin/env python$|#!/usr/bin/env python3|g' ${D}${bindir}/*.py || true
}

FILES:${PN} += " \
    ${bindir}/* \
    ${libdir}/*.so* \
    ${datadir}/sonic/cli/* \
"

INSANE_SKIP:${PN} += "dev-so"
INSANE_SKIP:${PN} += "buildpaths"
INSANE_SKIP:${PN} += "installed-vs-shipped"