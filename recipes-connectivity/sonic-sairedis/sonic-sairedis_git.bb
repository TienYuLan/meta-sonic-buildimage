SUMMARY = "SONiC SAI Redis and Syncd"
DESCRIPTION = "Provides a SAI redis service and syncd for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=57f06271d653493cb776b18510c2dd9e"

DEPENDS = " \
    sonic-swss-common \
    sai-marvell \
    sai-marvell-native \
    hiredis \
    libnl \
    libxcrypt \
    zeromq \
    python3-native \
    swig-native \
    autoconf-archive-native \
    python3-setuptools-native \
    doxygen-native \
    graphviz-native \
"

SRC_URI = "gitsm://github.com/sonic-net/sonic-sairedis.git;protocol=https;branch=${SONIC_BRANCH}"
SRCREV = "${AUTOREV}"

S = "${WORKDIR}/git"
B = "${S}"

inherit autotools pkgconfig python3native

# Configuration for Marvell hardware.
EXTRA_OECONF = " \
    --enable-rpc \
    --disable-python2 \
    --with-swss-common-inc=${STAGING_INCDIR} \
    --with-swss-common-lib=${STAGING_LIBDIR} \
"

CFLAGS:prepend = "-I${S}/SAI/inc -I${S}/SAI/experimental -I${S}/SAI/meta -I${STAGING_INCDIR}/libnl3 "
CXXFLAGS:prepend = "-I${S}/SAI/inc -I${S}/SAI/experimental -I${S}/SAI/meta -I${STAGING_INCDIR}/libnl3 "
CPPFLAGS:prepend = "-I${S}/SAI/inc -I${S}/SAI/experimental -I${S}/SAI/meta -I${STAGING_INCDIR}/libnl3 "

CXXFLAGS:append = " -Wno-error=overloaded-virtual -Wno-error"
CFLAGS:append = " -Wno-error"

do_configure:prepend() {
    cd ${S}
    # The SAI spelling check is optional and Yocto does not provide its dictionary.
    sed -i 's|perl -I\. parse\.pl$|perl -I. parse.pl -A|' ${S}/SAI/meta/Makefile
    mkdir -p ${S}/m4
    
    # Remove -Werror to prevent build failure on warnings
    find ${S} -type f \( -name "Makefile.am" -o -name "configure.ac" \) -exec sed -i "s|-Werror||g" {} +

    # Fix missing headers for specific source files
    if [ -f "syncd/RequestShutdownCommandLineOptions.h" ] && ! grep -q "<cstdint>" "syncd/RequestShutdownCommandLineOptions.h"; then
        bbnote "Injecting <cstdint> header to RequestShutdownCommandLineOptions.h..."
        echo "#include <cstdint>" > temp_header.h
        cat syncd/RequestShutdownCommandLineOptions.h >> temp_header.h
        mv temp_header.h syncd/RequestShutdownCommandLineOptions.h
    fi

    bbnote "Injecting <array> header to syncd test files..."
    for f in syncd/tests/TestSyncdBrcm.cpp syncd/tests/TestSyncdNvdaBf.cpp syncd/tests/TestSyncdMlnx.cpp; do
        if [ -f "$f" ] && ! grep -q "<array>" "$f"; then
            echo "#include <array>" > temp_header.h
            cat "$f" >> temp_header.h
            mv temp_header.h "$f"
        fi
    done

    # Force Python development check to support Python 3+
    sed -i "s/^AX_PYTHON_DEVEL.*/AX_PYTHON_DEVEL([>= '3.0'])/g" configure.ac
    
    # Add default behavior for AC_TRY_RUN to support cross-compilation
    sed -i 's/library version mismatch")\])/library version mismatch")\], [AC_MSG_RESULT(ok for cross-compile)])/g' configure.ac

    # Clean and replace hardcoded local absolute paths with Yocto staging paths
    find ${S} \( -name "Makefile.am" -o -name "configure.ac" -o -name "*.m4" \) -exec sed -i "s|/usr/include/libnl3|${STAGING_INCDIR}/libnl3|g" {} +
    find ${S} \( -name "Makefile.am" -o -name "configure.ac" -o -name "*.m4" \) -exec sed -i "s|/usr/include/python|${STAGING_INCDIR}/python|g" {} +
}

do_compile:prepend() {
    # Set environment variables required by the Metadata generator
    export PYTHONPATH="${STAGING_LIBDIR_NATIVE}/${PYTHON_DIR}/site-packages:$PYTHONPATH"
    export LIBYANG_EXTENSIONS_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/extensions"
    export LIBYANG_USER_TYPES_PLUGINS_DIR="${STAGING_LIBDIR_NATIVE}/libyang1/user_types"

    YANG_DIR="${STAGING_DATADIR_NATIVE}/sonic/yang-models"
    
    # Prevent Python scripts from searching host system path /usr/local
    find ${S} -name "*.py" -exec sed -i "s|/usr/local/yang-models|$YANG_DIR|g" {} +

    cd ${S}
}

do_install:prepend() {
    cd ${S}
}

do_install:append() {
    # Remove /run and /var/run directories which are not allowed in packages
    rm -rf ${D}/run
    rm -rf ${D}/var/run

    # Install syncd startup helpers used by supervisord in the syncd container
    install -d ${D}${bindir}
    install -m 0755 ${S}/syncd/scripts/syncd_start.sh ${D}${bindir}/syncd_start.sh
    install -m 0755 ${S}/syncd/scripts/syncd_init_common.sh ${D}${bindir}/syncd_init_common.sh
    
    # isolate and install sonic-swss missing headers
    ISOLATED_INC="${D}${includedir}/sonic-sairedis"
    install -d ${ISOLATED_INC}/sairedis
    install -d ${ISOLATED_INC}/sai
    
    find ${S}/meta -name "*.h" -exec install -m 0644 {} ${ISOLATED_INC}/sairedis/ \;
    find ${S}/lib -name "*.h" -exec install -m 0644 {} ${ISOLATED_INC}/sairedis/ \;
    find ${S}/SAI/inc -name "*.h" -exec install -m 0644 {} ${ISOLATED_INC}/sai/ \;
    find ${S}/SAI/experimental -name "*.h" -exec install -m 0644 {} ${ISOLATED_INC}/sai/ \;
    find ${S}/SAI/meta -name "*.h" -exec install -m 0644 {} ${ISOLATED_INC}/sai/ \;


    # Fix .so symlink naming convention to resolve dev-so QA issues
    PYTHON_SITE_DIR="${D}${libdir}/python3.12/site-packages/sairedis"
    if [ -d "$PYTHON_SITE_DIR" ]; then
        for f in $(find $PYTHON_SITE_DIR -name "*.so.*.*.*"); do
            base_name=$(echo $f | sed 's/\.so\..*//').so
            mv $f $base_name
        done
    fi

    rm -f ${D}${bindir}/tests
}

PACKAGES =+ "libsairedis libsaivs syncd python3-sairedis"

FILES:libsairedis = "${libdir}/libsairedis.so*"
FILES:libsaivs = "${libdir}/libsaivs.so*"
FILES:syncd = "${bindir}/syncd ${bindir}/syncd_start.sh ${bindir}/syncd_init_common.sh"
FILES:python3-sairedis = "${libdir}/python3*/site-packages/sairedis/*"
FILES:${PN} += "${libdir}/lib*.so* ${datadir}/swss/*"

RDEPENDS:${PN} += "sai-marvell"
RDEPENDS:syncd += "sai-marvell"

INSANE_SKIP:libsairedis = "dev-so"
INSANE_SKIP:libsaivs = "dev-so"
INSANE_SKIP:python3-sairedis = "dev-so"
INSANE_SKIP:${PN} = "dev-so"