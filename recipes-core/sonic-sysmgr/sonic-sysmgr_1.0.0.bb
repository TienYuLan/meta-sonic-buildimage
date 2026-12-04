SUMMARY = "SONiC System Manager"
DESCRIPTION = "System Manager daemon for SONiC"
LICENSE = "Apache-2.0"

LIC_FILES_CHKSUM = "file://Makefile.am;md5=d46ed2ec587fccaa14a0f001a5bb1d8d"

SRC_URI = "file://sonic-sysmgr "

S = "${WORKDIR}/sonic-sysmgr"

inherit autotools-brokensep pkgconfig

DEPENDS = " \
    dbus \
    libdbus-c++ \
    libdbus-c++-native \
    sonic-swss-common \
    protobuf \
    protobuf-native \
    jansson \
    hiredis \
"

CXXFLAGS += "-std=c++17 -fpermissive -DDBUS_HAS_RECURSIVE_MUTEX -I${STAGING_INCDIR}/dbus-c++-1 -I${STAGING_INCDIR}/swss"

do_configure:prepend() {
    sed -i 's|/usr/bin/protoc|protoc|g' ${S}/Makefile.am
    sed -i 's|/usr/bin/dbusxx-xml2cpp|dbusxx-xml2cpp|g' ${S}/Makefile.am

    sed -i 's/-std=c++14/-std=c++17/g' ${S}/configure.ac

    sed -i 's/gpu::Status /absl::Status /g' ${S}/rebootbackend/reboot_thread.cpp
    sed -i 's/google::protobuf::util::Status /absl::Status /g' ${S}/rebootbackend/rebootbe.cpp
    sed -i 's/^\s*Status status /  absl::Status status /g' ${S}/rebootbackend/rebootbe.cpp
    
    sed -i 's/status.message().as_string()/std::string(status.message())/g' ${S}/rebootbackend/rebootbe.cpp
    sed -i 's/status.message().as_string()/std::string(status.message())/g' ${S}/rebootbackend/reboot_thread.cpp

    sed -i 's/-lprotobuf/-lprotobuf -labsl_status/g' ${S}/rebootbackend/Makefile.am
}

INSANE_SKIP:${PN} += "ldflags"

