SUMMARY = "YANG data modeling language library (libyang 1.x, SONiC libyang1)"
DESCRIPTION = "libyang 1.0.184 from the Debian source package libyang_1.0.184-2, \
the source that upstream SONiC builds in src/libyang1, with SWIG Python bindings."
LICENSE = "BSD-3-Clause"
LIC_FILES_CHKSUM = "file://LICENSE;md5=2982272c97a8e417a844857ca0d303b1"

PV = "1.0.184"
LIBYANG_DEBIAN_REV = "2"
LIBYANG_DEBIAN_URL = "https://packages.trafficmanager.net/public/debian/pool/main/liby/libyang"

# The two files upstream src/libyang1/Makefile downloads, pinned by checksum.
SRC_URI = " \
    ${LIBYANG_DEBIAN_URL}/libyang_${PV}.orig.tar.gz;name=orig \
    ${LIBYANG_DEBIAN_URL}/libyang_${PV}-${LIBYANG_DEBIAN_REV}.debian.tar.xz;name=debian \
"
SRC_URI[orig.sha256sum] = "1a5637451b73c4c5683837eb4c51371bb084795f653bc1a5fc20fed5541b58bc"
SRC_URI[debian.sha256sum] = "5a6a4f24da1622d81e995c325f48bdefa00b73d375918994987f5af5721f6a74"

S = "${WORKDIR}/libyang-${PV}"

# python3targetconfig makes the build Python report the target sysconfig, so the
# Debian swig CMake code gets the aarch64 EXT_SUFFIX and the target Python headers.
inherit cmake pkgconfig python3targetconfig

DEPENDS = " \
    libpcre \
    swig-native \
    python3 \
    python3-native \
    python3-setuptools-native \
    flex-native \
    bison-native \
"

# The options follow the Debian rules (dh_auto_configure), except GEN_PYTHON_BINDINGS,
# which stays ON because SONiC consumers of python3-yang need the bindings.
EXTRA_OECMAKE = " \
    -DCMAKE_BUILD_TYPE=Release \
    -DENABLE_LYD_PRIV=ON \
    -DGEN_LANGUAGE_BINDINGS=ON \
    -DGEN_JAVA_BINDINGS=OFF \
    -DGEN_JAVASCRIPT_BINDINGS=OFF \
    -DGEN_PYTHON_BINDINGS=ON \
    -DGEN_CPP_BINDINGS=ON \
    -DPYTHON_MODULE_PATH=${PYTHON_SITEPACKAGES_DIR} \
"

# Source preparation as upstream src/libyang1/Makefile and dpkg-source do it: apply the
# Debian patch series and enable large file support. The SOVERSION edit is intentionally left out (see below).
do_unpack[cleandirs] += "${S}"
do_unpack[depends] += "patch-native:do_populate_sysroot"
do_unpack[postfuncs] += "libyang_source_prepare"

libyang_source_prepare() {
    while read -r p; do
        patch -p1 -d ${S} -i ${WORKDIR}/debian/patches/$p
    done < ${WORKDIR}/debian/patches/series
    # Upstream sets LIBYANG_MAJOR_SOVERSION 2 here. It stays 1 (libyang.so.1, libyang1/ plugins):
    # SOVERSION 2 gives the same SONAME as OE libyang 2.x, which sonic-frr and the containers
    # built from sonic-config-engine-bookworm.inc also install.
    echo 'add_definitions(-D_FILE_OFFSET_BITS=64)' >> ${S}/CMakeLists.txt
    # The pybuild patch recomputes PYTHON_MODULE_PATH from the build Python (a sysroot path)
    # and clears the cached value. Keep the value passed from EXTRA_OECMAKE instead.
    sed -i -e '/unset(PYTHON_MODULE_PATH CACHE)/d' -e 's/OUTPUT_VARIABLE PYTHON_MODULE_PATH/OUTPUT_VARIABLE PYTHON_MODULE_PATH_BUILD/' ${S}/swig/CMakeLists.txt
}

# =========================================================
# Define package splitting for C++ and Python bindings
# =========================================================
PACKAGES =+ "libyang-cpp python3-yang"

# Separate the C++ shared library into its own package
FILES:libyang-cpp = "${libdir}/libyang-cpp.so.*"

# Separate the Python bindings into their own package
FILES:python3-yang = "${PYTHON_SITEPACKAGES_DIR}/*"

# Keep runtime relation explicit for host-side consumers that depend on sonic-libyang.
RDEPENDS:${PN} += "python3-yang"

# Ensure the main package includes the libyang1 specific directories
FILES:${PN} += "${libdir}/libyang1"

# Ignore QA warnings for unversioned .so files
INSANE_SKIP:${PN} += "dev-so"
INSANE_SKIP:python3-yang += "dev-so"

BBCLASSEXTEND = "native"
