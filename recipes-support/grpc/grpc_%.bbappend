# grpc_%.bbappend

# gRPC compiles and installs its built-in benchmark library by default, which conflicts with the standalone googlebenchmark package.
# We forcefully remove it during the do_install phase, letting googlebenchmark provide it to resolve sysroot conflicts.

do_install:append() {
    # Remove dynamic libraries (.so, .so.x)
    rm -f ${D}${libdir}/libbenchmark*.so*
    rm -f ${D}${libdir}/libbenchmark*.a
    
    # Remove pkg-config files
    rm -f ${D}${libdir}/pkgconfig/benchmark.pc
    
    # Remove header files
    rm -rf ${D}${includedir}/benchmark
    rm -rf ${D}${libdir}/cmake
}