SUMMARY = "SONiC DASH HA Daemons (Rust)"
DESCRIPTION = "Rust-based DASH High Availability daemons for SONiC"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://LICENSE;md5=8ce2094814199d3f8379c50dfab11f3f"

SRC_URI = "file://sonic-dash-ha"
S = "${WORKDIR}/sonic-dash-ha"

require ${BPN}-crates.inc
inherit cargo cargo-update-recipe-crates

DEPENDS = " \
    protobuf-native \
    sonic-swss-common \
"

do_configure:prepend() {
    if [ -f ${S}/Cargo.lock ]; then
        sed -i 's/^version = 4/version = 3/' ${S}/Cargo.lock
    fi

    find ${S} -name "build.rs" -exec sed -i "s|/usr/include|${STAGING_INCDIR}|g" {} +
    find ${S} -name "build.rs" -exec sed -i "s|/usr/lib|${STAGING_LIBDIR}|g" {} +

    for f in $(find ${S} -name "build.rs"); do
        if ! grep -q "layout_tests(false)" "$f"; then
            sed -i 's/bindgen::builder()/bindgen::builder().layout_tests(false)/g' "$f"
        fi
    done

    find ${S} -name "*.rs" -exec sed -i 's/PanicHookInfo/PanicInfo/g' {} +

    python3 -c '
import re, os

path1 = "'${S}'/crates/swss-common-bridge/src/consumer.rs"
if os.path.exists(path1):
    with open(path1, "r") as f: content = f.read()
    match = re.search(r"let\s+mut\s+send_kfv\s*=\s*async\s*\|[^|]*\|\s*\{", content)
    if match:
        start = match.end() - 1
        count = 0
        for i in range(start, len(content)):
            if content[i] == "{": count += 1
            elif content[i] == "}":
                count -= 1
                if count == 0:
                    body = content[start+1:i]
                    macro = "macro_rules! send_kfv { ($arg:expr) => { async { let mut kfv = $arg; " + body + "} } }"
                    content = content[:match.start()] + macro + content[i+1:]
                    content = re.sub(r"send_kfv\((.*?)\)", r"send_kfv!(\1)", content)
                    with open(path1, "w") as f: f.write(content)
                    break

path2 = "'${S}'/crates/container/src/main.rs"
if os.path.exists(path2):
    with open(path2, "r") as f: content2 = f.read()
    content2 = re.sub(r"\.inspect_err\(\|e\|\s*(eprintln!\([^)]*\))\)", r".map_err(|e| { \1; e })", content2)
    with open(path2, "w") as f: f.write(content2)
'
}

do_compile() {
    oe_cargo_fix_env
    export RUSTFLAGS="${RUSTFLAGS}"
    export PROTOC="${STAGING_BINDIR_NATIVE}/protoc"

    mkdir -p ${B}/swss-common-repo/common
    rm -rf ${B}/swss-common-repo/common/c-api ${B}/swss-common-repo/common/.libs
    ln -s ${STAGING_INCDIR}/swss/c-api ${B}/swss-common-repo/common/c-api
    mkdir -p ${B}/swss-common-repo/common/.libs
    ln -sf ${STAGING_LIBDIR}/libswsscommon.so ${B}/swss-common-repo/common/.libs/libswsscommon.so
    export SWSS_COMMON_REPO="${B}/swss-common-repo"

    cargo build -v --frozen --release --target ${RUST_HOST_SYS} --manifest-path=${S}/Cargo.toml
}

do_install() {
    install -d ${D}${bindir}

    for bin in hamgrd swbusd swbus-cli; do
        if [ -f ${B}/target/${RUST_HOST_SYS}/release/$bin ]; then
            install -m 0755 ${B}/target/${RUST_HOST_SYS}/release/$bin ${D}${bindir}/$bin
        fi
    done
}

FILES:${PN} = "${bindir}/*"
