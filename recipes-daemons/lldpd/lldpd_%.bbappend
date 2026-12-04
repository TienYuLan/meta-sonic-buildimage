FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://patch"

export with_netlink_receive_bufsize = "1048576"

EXTRA_OECONF += "--with-netlink-receive-bufsize=1048576"

do_apply_sonic_patches() {
    if [ -d ${WORKDIR}/patch ] && [ -f ${WORKDIR}/patch/series ]; then
        cd ${S}
        grep -v '^[[:space:]]*#' ${WORKDIR}/patch/series | grep -v '^[[:space:]]*$' | while read -r patchfile; do
            bbnote "Applying SONiC LLDP patch: $patchfile"
            patch -p1 -N < ${WORKDIR}/patch/$patchfile || echo "Patch $patchfile already applied or failed, continuing..."
        done
    fi
}

addtask apply_sonic_patches after do_patch before do_configure