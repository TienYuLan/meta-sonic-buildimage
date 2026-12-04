SUMMARY = "SONiC Switch State Service Common Library"
DESCRIPTION = "Common library for SONiC SWSS components, providing database access and logging."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

DEPENDS = "hiredis libnl swig-native python3 python3-pybind11-native \ 
           sonic-yang-models-native \
           sonic-yang-mgmt-native \ 
           sonic-libyang-native \
           python3-xmltodict-native \
           python3-jsonpointer-native \
           boost \
           zeromq \
           nlohmann-json \
           sonic-libyang \
           googletest \
           cppzmq \
"
RDEPENDS:${PN} = "hiredis libnl python3"

SRC_URI = "gitsm://github.com/sonic-net/sonic-swss-common.git;protocol=https;branch=${SONIC_BRANCH}"
SRCREV = "${AUTOREV}"

S = "${WORKDIR}/git"
B = "${S}"

inherit autotools pkgconfig python3native

EXTRA_OECONF += " \
    --disable-python2 \
    PYTHON_INCLUDE='-I${STAGING_INCDIR}/${PYTHON_DIR}' \
    PYTHON3_CFLAGS='-I${STAGING_INCDIR}/${PYTHON_DIR}' \
    PYTHON_CPPFLAGS='-I${STAGING_INCDIR}/${PYTHON_DIR}' \
"

# Force the correct Python development paths
export PYTHON_INCLUDE_DIR = "${STAGING_INCDIR}/${PYTHON_DIR}"
export PYTHON_LIB_DIR = "${STAGING_LIBDIR}/${PYTHON_DIR}"

# Define package splitting
PACKAGES =+ "python3-swsscommon sonic-db-cli"

# Python package configuration (converting _swsscommon.so to a physical file)
FILES:python3-swsscommon = " \
    ${libdir}/python*/site-packages/swsscommon/__init__.py \
    ${libdir}/python*/site-packages/swsscommon/_swsscommon.so \
    ${libdir}/python*/site-packages/swsscommon/swsscommon.py \
    ${libdir}/python*/site-packages/swsscommon/__pycache__/* \
"

# sonic-db-cli
FILES:sonic-db-cli = "${bindir}/sonic-db-cli"

# Main package files
FILES:${PN} += " \
    ${datadir}/swss/*.lua \
    ${datadir}/swss/*.i \
"

# Allow the package to contain .so files even if it is not a -dev package
INSANE_SKIP:python3-swsscommon += "dev-so"

do_configure:prepend() {
    cd ${S}

    # Remove -Werror to prevent SWIG Warning 506 or other warnings from breaking the build
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) -exec sed -i "s|-Werror||g" {} +

    if [ -f "common/dbconnector.cpp" ]; then
        bbnote "Patching hiredis context timeout for newer hiredis versions..."
        sed -i 's/octx->timeout/octx->connect_timeout/g' common/dbconnector.cpp
    fi

    ./autogen.sh

    # Fix Python.h path and add common search paths
    if [ -f "pyext/py3/Makefile.am" ]; then
        # 1. Correct the Python include path
        sed -i 's|-I/usr/include/python$(PYTHON3_VERSION)|-I${STAGING_INCDIR}/${PYTHON_DIR}|g' pyext/py3/Makefile.am
        
        # 2. Force inclusion of common directory paths (Source and Build)
        # This ensures swsscommon_wrap.cpp can locate schema.h and cfg_schema.h
        sed -i 's|pyext_py3__swsscommon_la_CPPFLAGS = |pyext_py3__swsscommon_la_CPPFLAGS = -I${S}/common -I${B}/common |g' pyext/py3/Makefile.am
    fi
}

do_compile() {
    # 1. Directory preparation
    mkdir -p ${B}/common ${B}/pyext/py3

    # 2. Path definitions
    YANG_DIR="${STAGING_DATADIR_NATIVE}/sonic/yang-models"
    
    # 3. Environment variables
    export PYTHONPATH="${STAGING_LIBDIR_NATIVE}/${PYTHON_DIR}/site-packages:$PYTHONPATH"
    export LIBYANG_EXTENSIONS_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/extensions"
    export LIBYANG_USER_TYPES_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/user_types"

    cd ${S}

    # 4. Inject <stdexcept> header to fix GCC 13/14 compatibility issues
    # Using echo and cat to ensure the header is prepended safely without sed syntax errors
    bbnote "Injecting <stdexcept> header for GCC compatibility..."
    for f in common/select.cpp common/exec.cpp; do
        if [ -f "$f" ] && ! grep -q "<stdexcept>" "$f"; then
            echo "#include <stdexcept>" > temp_header.cpp
            cat "$f" >> temp_header.cpp
            mv temp_header.cpp "$f"
        fi
    done

    # 5. Patch hardcoded libyang paths in sonic_yang.py
    SONIC_YANG_PY="${STAGING_LIBDIR_NATIVE}/${PYTHON_DIR}/site-packages/sonic_yang.py"
    if [ -f "$SONIC_YANG_PY" ]; then
        bbnote "Patching sonic_yang.py libyang path..."
        sed -i "s|/usr/local/yang-models|$YANG_DIR|g" $SONIC_YANG_PY
    fi

    # 6. Manually pre-generate cfg_schema.h
    if [ -f "gen_cfg_schema.py" ]; then
        bbnote "Pre-generating cfg_schema.h using relative path..."
        python3 gen_cfg_schema.py -d $YANG_DIR -o ${B}/common/cfg_schema.h
        
        # Copy to source directory to resolve compile-time inclusion issues
        cp ${B}/common/cfg_schema.h ${S}/common/cfg_schema.h
    else
        bbnote "gen_cfg_schema.py not found. Skipping manual schema generation."
    fi

    # 7. Execute the build
    oe_runmake \
        LIBYANG_EXTENSIONS_PLUGINS_DIR="$LIBYANG_EXTENSIONS_PLUGINS_DIR" \
        LIBYANG_USER_TYPES_PLUGINS_DIR="$LIBYANG_USER_TYPES_PLUGINS_DIR" \
        YANG_MODELS_PATH="$YANG_DIR"
}

do_install() {
    # Ensure libyang plugins are accessible during the install phase (Makefile dependency re-check)
    export PYTHONPATH="${STAGING_LIBDIR_NATIVE}/${PYTHON_DIR}/site-packages:$PYTHONPATH"
    export LIBYANG_EXTENSIONS_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/extensions"
    export LIBYANG_USER_TYPES_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/user_types"
    
    cd ${S}

    autotools_do_install
}

do_install:append() {
    # docker-database renders this from its template; a /etc/sonic copy would override it.
    find ${D} -name "database_config.json" -type f -delete
    # The runtime database directory is created by docker-database at boot.
    rmdir "${D}/var/run/redis/sonic-db" 2>/dev/null || true
    rmdir "${D}/var/run/redis" 2>/dev/null || true
    rmdir "${D}/var/run" 2>/dev/null || true
    rmdir "${D}/run/redis/sonic-db" 2>/dev/null || true
    rmdir "${D}/run/redis" 2>/dev/null || true
    rmdir "${D}/run" 2>/dev/null || true

    # Fix Python .so file naming to resolve dev-so QA issues
    PYTHON_SITE_DIR="${D}${libdir}/python3.12/site-packages/swsscommon"
    if [ -d "$PYTHON_SITE_DIR" ]; then
        # Find the physical file with version suffix and rename it to .so to overwrite the symlink
        REAL_SO=$(find $PYTHON_SITE_DIR -name "_swsscommon.so.*.*.*" -type f)
        if [ -n "$REAL_SO" ]; then
            mv "$REAL_SO" $PYTHON_SITE_DIR/_swsscommon.so
        fi
        # Remove remaining versioned symlinks
        rm -f $PYTHON_SITE_DIR/_swsscommon.so.[0-9]*
    fi

    install -d ${D}${includedir}/swss
    
    # Copy header files from the common source directory
    cp -r ${S}/common/*.h ${D}${includedir}/swss/
    
    # Copy subdirectories (e.g., c-api) if they exist
    if [ -d ${S}/common/c-api ]; then
        install -d ${D}${includedir}/swss/c-api
        cp -r ${S}/common/c-api/*.h ${D}${includedir}/swss/c-api/
    fi

    install -d ${D}${datadir}/swss
    find ${S} -name "swsscommon.i" -exec cp {} ${D}${datadir}/swss/ \;
    # Keep host wrapper from base-image-files as the canonical host command.
    rm -f ${D}${bindir}/swssloglevel
    rm -f ${D}${bindir}/tests
}

BBCLASSEXTEND = "native"
