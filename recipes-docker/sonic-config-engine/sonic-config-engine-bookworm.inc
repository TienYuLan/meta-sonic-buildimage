require ../sonic-base/sonic-base-bookworm.inc
SONIC_CONFIG_ENGINE_FILES_DIR := "${THISDIR}/../sonic-config-engine/files"
FILESEXTRAPATHS:prepend := "${SONIC_CONFIG_ENGINE_FILES_DIR}:"

# =========================================================
# Config Engine Packages (Corresponds to apt-get and pip install)
# =========================================================
IMAGE_INSTALL += " \
    python3-pyyaml \
    python3-pyangbind \
    python3-redis \
    libnl \
    libyang \
    libyang-cpp \
    python3-yang \
    sonic-swss-common \
    python3-swsscommon \
    sonic-db-cli \
    sonic-eventd \
    sonic-py-common \
    sonic-yang-mgmt \
    sonic-yang-models \
    sonic-containercfgd \
    sonic-config-engine \
"

# =========================================================
# Files to inject into the config engine container rootfs
# =========================================================
SRC_URI += " \
    file://swss_vars.j2 \
    file://readiness_probe.sh \
    file://container_startup.py \
"

# =========================================================
# Post-process: Install config engine files and create directories
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " install_config_engine_files ; "

install_config_engine_files() {
    # If SRC_DIR is not defined by the upper-level recipe, default to the 'files' directory
    SRC_DIR=${SRC_DIR:-"${THISDIR}/files"}

    # Create target directories
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/templates
    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/usr/share/sonic/scripts

    # Install template file
    install -m 0644 ${SONIC_CONFIG_ENGINE_FILES_DIR}/swss_vars.j2 ${IMAGE_ROOTFS}/usr/share/sonic/templates/swss_vars.j2

    # Install executable scripts
    if [ -f ${SRC_DIR}/readiness_probe.sh ]; then
        install -m 0755 ${SRC_DIR}/readiness_probe.sh ${IMAGE_ROOTFS}/usr/bin/
    fi

    if [ -f ${SRC_DIR}/container_startup.py ]; then
        install -m 0755 ${SRC_DIR}/container_startup.py ${IMAGE_ROOTFS}/usr/share/sonic/scripts/
    fi
}