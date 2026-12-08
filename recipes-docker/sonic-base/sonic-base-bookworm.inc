inherit sonic-upstream

# Upstream dockers/docker-base-bookworm/etc: rsyslog.conf forwards every
# message to the host rsyslog at $SYSLOG_TARGET_IP (set when the container is
# created) and keeps no local log file; rsyslog.d/supervisor.conf also forwards
# supervisord.log; supervisor/supervisord.conf is the base supervisord config.
SONIC_BASE_FILES_DIR = "${SONIC_UPSTREAM_DIR}/dockers/docker-base-bookworm/etc"

# Listed only so that their checksums are part of the task signatures.
FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/dockers/docker-base-bookworm/etc:"
SRC_URI += " \
    file://rsyslog.conf \
    file://rsyslog.d/supervisor.conf \
    file://supervisor/supervisord.conf \
"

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
# Post-process: install configs, strip docs/man pages
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_base_files ; \
    rootfs_fixup_var_volatile ; \
    remove_docs_and_locale ; \
"

install_base_files() {
    install -d ${IMAGE_ROOTFS}/etc
    install -d ${IMAGE_ROOTFS}/etc/supervisor
    install -d ${IMAGE_ROOTFS}/etc/rsyslog.d
    install -d ${IMAGE_ROOTFS}/root

    # Containers with their own rsyslog.conf (pmon) install it after this.
    install -m 0644 ${SONIC_BASE_FILES_DIR}/rsyslog.conf ${IMAGE_ROOTFS}/etc/rsyslog.conf
    install -m 0644 ${SONIC_BASE_FILES_DIR}/rsyslog.d/supervisor.conf ${IMAGE_ROOTFS}/etc/rsyslog.d/
    install -m 0644 ${SONIC_BASE_FILES_DIR}/supervisor/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/supervisord.conf
}

# Upstream adds files/scripts/supervisor-proc-exit-listener to the containers
# through $(DOCKER_*)_FILES. A recipe that installs it also lists it in SRC_URI.
SONIC_PROC_EXIT_LISTENER = "${SONIC_UPSTREAM_DIR}/files/scripts/supervisor-proc-exit-listener"

# Upstream pip-installs the SONiC Python packages in the containers, so their
# console scripts are in /usr/local/bin. Link each /usr/local/bin/<name> that
# the given files reference to ${bindir}/<name>.
sonic_link_local_bin() {
    for path in $(grep -h -o '/usr/local/bin/[A-Za-z0-9_.-]*' "$@" | sort -u); do
        if [ -L ${IMAGE_ROOTFS}$path ] || [ -e ${IMAGE_ROOTFS}$path ]; then
            continue
        fi
        name=$(basename $path)
        if [ ! -x ${IMAGE_ROOTFS}${bindir}/$name ]; then
            bbfatal "$path: ${bindir}/$name is not in the image"
        fi
        install -d ${IMAGE_ROOTFS}/usr/local/bin
        ln -s ${bindir}/$name ${IMAGE_ROOTFS}$path
    done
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
    # $WorkDirectory of the upstream rsyslog.conf; Debian's rsyslog package ships it.
    install -m 0700 -d ${IMAGE_ROOTFS}${localstatedir}/spool/rsyslog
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
