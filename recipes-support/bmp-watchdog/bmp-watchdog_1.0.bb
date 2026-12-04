SUMMARY = "SONiC BMP Watchdog (Rust Binary)"
DESCRIPTION = "Rust-based BMP watchdog daemon for SONiC"
LICENSE = "CLOSED"

inherit sonic-upstream

# Sources come from upstream. Upstream's Cargo.lock is stale (one package, wrong
# name), so the layer's Cargo.lock is unpacked after the upstream tree to replace it.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-bmp-watchdog/:"

SRC_URI = " \
    file://watchdog \
    file://Cargo.lock;subdir=watchdog \
"

S = "${WORKDIR}/watchdog"

require ${BPN}-crates.inc
inherit cargo cargo-update-recipe-crates

do_compile() {
    oe_cargo_fix_env

    export RUSTFLAGS="${RUSTFLAGS}"
    export RUST_TARGET_PATH="${RUST_TARGET_PATH}"

    cargo build -v --frozen --release --target ${RUST_HOST_SYS} --manifest-path=${S}/Cargo.toml
}

do_install() {
    install -d ${D}${bindir}
    install -m 0755 ${WORKDIR}/build/target/${RUST_HOST_SYS}/release/bmp_watchdog ${D}${bindir}/bmp_watchdog
}

FILES:${PN} = "${bindir}/bmp_watchdog"