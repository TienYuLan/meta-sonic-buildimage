FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
SONIC_BASE_FILES_DIR := "${THISDIR}/../sonic-base/files"

# =========================================================
# OCI image – minimize footprint
# =========================================================
IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
NO_RECOMMENDATIONS = "1"
IMAGE_CONTAINER_NO_DUMMY = "1"
PACKAGE_EXCLUDE_COMPLEMENTARY = "1"
IMAGE_ROOTFS_EXTRA_SPACE = "0"

# =========================================================
# Base Packages
# =========================================================
IMAGE_INSTALL += " \
    base-files \
    base-passwd \
    busybox \
    coreutils \
    procps \
    python3 \
    python3-setuptools \
    python3-wheel \
    rsyslog \
    libdaemon \
    dbus \
    jansson \
    iproute2 \
    net-tools \
    jq \
    zeromq \
    tcp-wrappers \
    libatomic \
    python3-j2cli \
    python3-supervisor \
    python3-supervisord-dependent-startup \
    socat \
"
# curl and perl are intentionally omitted – add per-container if actually needed.

# =========================================================
# Files to inject into the base container rootfs
# =========================================================
SRC_URI += " \
    file://rsyslog.conf \
    file://rsyslog.d/ \
    file://supervisor/supervisord.conf \
"

# =========================================================
# Post-process: install configs, strip docs/man pages
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_base_files ; \
    rootfs_fixup_var_volatile ; \
    remove_docs_and_locale ; \
"

install_base_files() {
    SRC_DIR=${SRC_DIR:-"${THISDIR}/files"}

    install -d ${IMAGE_ROOTFS}/etc
    install -d ${IMAGE_ROOTFS}/etc/supervisor
    install -d ${IMAGE_ROOTFS}/etc/rsyslog.d
    install -d ${IMAGE_ROOTFS}/root

    if [ -f ${SRC_DIR}/rsyslog.conf ]; then
        install -m 0644 ${SRC_DIR}/rsyslog.conf ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi
    if [ -d ${SRC_DIR}/rsyslog.d ]; then
        cp -r ${SRC_DIR}/rsyslog.d/* ${IMAGE_ROOTFS}/etc/rsyslog.d/
    fi
    install -m 0644 ${SONIC_BASE_FILES_DIR}/supervisor/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/supervisord.conf
}

rootfs_fixup_var_volatile() {
    # Nothing mounts /var/volatile in a container and empty_var_volatile wipes it, so use real dirs like Debian.
    for d in log tmp; do
        if [ -L ${IMAGE_ROOTFS}${localstatedir}/$d ]; then
            rm -f ${IMAGE_ROOTFS}${localstatedir}/$d
        fi
    done
    install -m 0755 -d ${IMAGE_ROOTFS}${localstatedir}/log/supervisor
    install -m 1777 -d ${IMAGE_ROOTFS}${localstatedir}/tmp
    install -m 0755 -d ${IMAGE_ROOTFS}${sysconfdir}/supervisor/conf.d

    # Upstream pip-installs supervisord here; entrypoints and init scripts use this path.
    install -d ${IMAGE_ROOTFS}/usr/local/bin
    ln -sf /usr/bin/supervisord ${IMAGE_ROOTFS}/usr/local/bin/supervisord
}

remove_docs_and_locale() {
    # Strip documentation and locale data to minimize container size.
    # Keep the packaged *.pyc: without them every container start compiles its
    # Python modules again (about 2 s per process on the switch).
    rm -rf ${IMAGE_ROOTFS}/usr/share/doc
    rm -rf ${IMAGE_ROOTFS}/usr/share/man
    rm -rf ${IMAGE_ROOTFS}/usr/share/info
    rm -rf ${IMAGE_ROOTFS}/usr/share/locale
    rm -rf ${IMAGE_ROOTFS}/usr/share/i18n
}
