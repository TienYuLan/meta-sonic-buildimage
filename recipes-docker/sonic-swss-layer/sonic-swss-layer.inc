require ../sonic-config-engine/sonic-config-engine-bookworm.inc
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"
IMAGE_FEATURES = ""
IMAGE_LINGUAS = ""
NO_RECOMMENDATIONS = "1"

# =========================================================
# Config Engine Packages
# =========================================================
IMAGE_INSTALL += " \
    iputils-ping \
    sonic-swss \
"

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
