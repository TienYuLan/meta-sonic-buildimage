inherit sonic-upstream

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/src/libteam/patch:"

# meta-oe 0002 conflicts with the SONiC warm-reboot patch (0008) at teamd/teamd_runner_lacp.c.
SRC_URI:remove = "file://0002-teamd-Re-adjust-include-header-order.patch"

# SONiC libteam patch series from sonic-buildimage src/libteam/patch/series, in series order.
# Commented-out series entries (0004, 0007, 0009, 0010) are intentionally not included.
SRC_URI:append = " \
    file://0001-libteam-Temporarily-remove-redundant-debug-messages.patch \
    file://0002-teamd-lacp-runner-will-send-lacp-update-right-after-.patch \
    file://0003-libteam-Add-fallback-support-for-single-member-port-.patch \
    file://0005-Increase-default-buffer-size-from-98304-to-983040.patch \
    file://0006-teamd-Administratively-shutdown-port-channel-has-mem.patch \
    file://0008-libteam-Add-warm_reboot-mode.patch \
    file://0011-Remove-extensive-debug-output.patch \
    file://0012-Increase-min_ports-upper-limit-to-1024.patch \
    file://0013-set-port-to-disabled-state-during-removal.patch \
    file://0014-dont-move-the-port-state-from-disabled-when-admin-state-is-down.patch \
    file://0015-add-support-for-custom-retry.patch \
    file://0016-block-retry-count-changes.patch \
"
