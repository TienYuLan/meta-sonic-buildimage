require ../sonic-config-engine/sonic-config-engine-bookworm.inc

SUMMARY = "SONiC eventd container image"
DESCRIPTION = "OCI container image for SONiC eventd service"
LICENSE = "Apache-2.0"

# =========================================================
# OCI Metadata & SONiC Manifest 
# =========================================================
SONIC_CONTAINER_NAME = "eventd"
SONIC_IMAGE_VERSION = "${PV}"

# Extract Manifest JSON from docker build log
EVENTD_MANIFEST = '{"version":"1.0.0","package":{"version":"1.0.0","depends":[],"name":"eventd"},"service":{"name":"eventd","requires":[],"after":[],"before":[],"dependent-of":[],"asic-service":false,"host-service":true,"warm-shutdown":{"after":[],"before":[]},"fast-shutdown":{"after":[],"before":[]},"syslog":{"support-rate-limit":true}},"container":{"privileged":false,"volumes":[],"tmpfs":[]},"cli":{"config":"","show":"","clear":""}}'

OCI_IMAGE_LABELS += "com.azure.sonic.manifest=${EVENTD_MANIFEST}"
OCI_IMAGE_ENV_VARS += " \
    IMAGE_VERSION=${SONIC_IMAGE_VERSION} \
    DEBIAN_FRONTEND=noninteractive \
"

# =========================================================
# OCI image setup
# =========================================================
IMAGE_FSTYPES = "container oci"
inherit image
inherit image-oci

OCI_IMAGE_ENTRYPOINT = "/usr/local/bin/supervisord"
OCI_IMAGE_TAG = "latest"

# =========================================================
# Packages inside this container
# =========================================================
# Corresponds to DEPENDS in rules.mk and packages installed in Dockerfile
IMAGE_INSTALL += " \
    sonic-eventd \
    python3-swsscommon \
"
# sonic-utilities intentionally omitted: eventd only runs /usr/bin/eventd and
# start.sh, neither of which invokes any sonic-utilities script; the container
# has no /cli plugin directory either, so the package is unused at runtime.

# Add native python packages for jinja2 template rendering
DEPENDS += "python3-native python3-jinja2-native"

# =========================================================
# Files to inject into the container rootfs
# =========================================================
# Corresponds to the files printed by 'tree' and COPY commands in Dockerfile.j2
SRC_URI += " \
    file://start.sh \
    file://supervisord.conf \
    file://supervisor-proc-exit-listener \
    file://critical_processes \
    file://host_events_info.json \
    file://bgp_events_info.json \
    file://dhcp_relay_events_info.json \
    file://swss_events_info.json \
    file://syncd_events_info.json \
    file://rsyslog_plugin.conf.j2 \
"

# =========================================================
# Post-process: install files into the container rootfs
# =========================================================
ROOTFS_POSTPROCESS_COMMAND += " \
    install_eventd_files ; \
    patch_rsyslog_conf ; \
"

install_eventd_files() {
    SRC_DIR="${THISDIR}/files"
    PLUGIN_CONF_DIR="${IMAGE_ROOTFS}/etc/rsyslog.d/rsyslog_plugin_conf"

    # Create directories
    install -d ${IMAGE_ROOTFS}/usr/bin
    install -d ${IMAGE_ROOTFS}/etc/supervisor/conf.d
    install -d ${PLUGIN_CONF_DIR}

    # Install executables and configuration files
    install -m 0755 ${SRC_DIR}/start.sh ${IMAGE_ROOTFS}/usr/bin/
    install -m 0755 ${SRC_DIR}/supervisor-proc-exit-listener ${IMAGE_ROOTFS}/usr/bin/
    install -m 0644 ${SRC_DIR}/supervisord.conf ${IMAGE_ROOTFS}/etc/supervisor/conf.d/
    install -m 0644 ${SRC_DIR}/critical_processes ${IMAGE_ROOTFS}/etc/supervisor/

    # Install json and j2 templates
    install -m 0644 ${SRC_DIR}/*_events_info.json ${PLUGIN_CONF_DIR}/
    install -m 0644 ${SRC_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/

    # --- Render templates using built-in Python3 + Jinja2 (replacing j2cli) ---
    cat << 'EOF' > ${WORKDIR}/render_j2.py
import sys, json, os
from jinja2 import Environment, FileSystemLoader

template_full_path = sys.argv[1]
json_path = sys.argv[2]
output_path = sys.argv[3]

with open(json_path, 'r') as f:
    data = json.load(f)

# Set up Jinja2 environment
env = Environment(loader=FileSystemLoader(os.path.dirname(template_full_path)))
template = env.get_template(os.path.basename(template_full_path))

# Render and write to output file
with open(output_path, 'w') as f:
    f.write(template.render(data))
EOF

    # Execute Python script to render files
    nativepython3 ${WORKDIR}/render_j2.py ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/host_events_info.json ${PLUGIN_CONF_DIR}/host_events.conf
    nativepython3 ${WORKDIR}/render_j2.py ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/bgp_events_info.json ${PLUGIN_CONF_DIR}/bgp_events.conf
    nativepython3 ${WORKDIR}/render_j2.py ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/dhcp_relay_events_info.json ${PLUGIN_CONF_DIR}/dhcp_relay_events.conf
    nativepython3 ${WORKDIR}/render_j2.py ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/swss_events_info.json ${PLUGIN_CONF_DIR}/swss_events.conf
    nativepython3 ${WORKDIR}/render_j2.py ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2 ${PLUGIN_CONF_DIR}/syncd_events_info.json ${PLUGIN_CONF_DIR}/syncd_events.conf

    # Clean up JSON and j2 temp files after rendering to match original Dockerfile behavior
    rm -f ${PLUGIN_CONF_DIR}/rsyslog_plugin.conf.j2
    rm -f ${PLUGIN_CONF_DIR}/*_events_info.json
}

patch_rsyslog_conf() {
    # Matches Dockerfile: RUN [ -f /etc/rsyslog.conf ] && sed -ri "s/%syslogtag%/$docker_container_name#%syslogtag%/;" /etc/rsyslog.conf
    if [ -f ${IMAGE_ROOTFS}/etc/rsyslog.conf ]; then
        sed -ri "s/%syslogtag%/${SONIC_CONTAINER_NAME}#%syslogtag%/;" ${IMAGE_ROOTFS}/etc/rsyslog.conf
    fi
}