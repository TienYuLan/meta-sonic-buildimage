FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI:append = " file://sonic-l2-overlay.scc file://sonic-features.scc file://sonic-features.cfg"

KERNEL_FEATURES:append = " sonic-l2-overlay.scc sonic-features.scc"
