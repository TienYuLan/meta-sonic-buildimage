SUMMARY = "GNMI Watchdog"
DESCRIPTION = "GNMI Watchdog written in Rust"
LICENSE = "CLOSED"

inherit sonic-upstream

# Sources come from upstream; upstream ships no Cargo.lock, so the layer's
# Cargo.lock is unpacked after the upstream tree.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-gnmi-watchdog/:"

SRC_URI = " \
    file://watchdog \
    file://Cargo.lock;subdir=watchdog \
    file://supervisord.conf \
"

S = "${WORKDIR}/watchdog"

require ${BPN}-crates.inc
inherit cargo cargo-update-recipe-crates

CARGO_BUILD_FLAGS = "-v --frozen --target ${RUST_HOST_SYS} --release --manifest-path=${CARGO_MANIFEST_PATH}"

do_install() {
    install -d ${D}${bindir}

    WATCHDOG_BIN=$(find ${B}/target -type f -executable -name "watchdog" | head -n 1)
    
    if [ -z "$WATCHDOG_BIN" ]; then
        echo "Error: Cannot find compiled watchdog binary!"
        exit 1
    fi

    install -m 0755 "$WATCHDOG_BIN" ${D}${bindir}/gnmi_watchdog

    install -d ${D}${sysconfdir}/supervisor/conf.d
    install -m 0644 ${WORKDIR}/supervisord.conf ${D}${sysconfdir}/supervisor/conf.d/supervisord.conf
}

FILES:${PN} += " \
    ${bindir}/gnmi_watchdog \
    ${sysconfdir}/supervisor/conf.d/supervisord.conf \
"