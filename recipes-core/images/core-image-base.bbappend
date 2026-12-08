# SONiC Container Images packaged into core-image-base.
# Keep this list aligned with CRITICAL/HIGH/NORMAL/LOW tiers in
# recipes-core/sonic-container-preload/files/load_images.sh.
#
# Docker CLI/dockerd image used to preload containers. docker-moby is 25.0.9 on the
# target, but no 25.0.9 image is published; 25.0.5 is the newest published 25.0 patch.
SONIC_DOCKERD_IMAGE ?= "docker:25.0.5"

SONIC_DOCKER_CRITICAL_IMAGES = " \
    docker-database \
    docker-orchagent \
    docker-fpm-frr \
"

# Platform/vendor-specific containers are disabled by default for public builds.
# docker-syncd-mrvl-prestera contains the proprietary Marvell SAI binary. Enable
# it explicitly in local.conf when building for the matching hardware:
#   SONIC_DOCKER_PLATFORM_IMAGES = "docker-syncd-mrvl-prestera"
SONIC_DOCKER_PLATFORM_IMAGES ?= ""

SONIC_DOCKER_HIGH_IMAGES = " \
    docker-teamd \
    docker-sysmgr \
    docker-lldp \
"

SONIC_DOCKER_NORMAL_IMAGES = " \
    docker-dhcp-relay \
    docker-snmp \
    docker-sonic-bmp \
    docker-sflow \
    docker-nat \
    docker-mux \
    docker-router-advertiser \
    docker-dash-ha \
    docker-sonic-gnmi \
    docker-sonic-mgmt-framework \
"

SONIC_DOCKER_LOW_IMAGES = " \
    docker-auditd \
    docker-auditd-watchdog \
    docker-bmp-watchdog \
    docker-gnmi-watchdog \
    docker-platform-monitor \
    docker-eventd \
"

SONIC_DOCKER_IMAGES = "${SONIC_DOCKER_CRITICAL_IMAGES} ${SONIC_DOCKER_PLATFORM_IMAGES} ${SONIC_DOCKER_HIGH_IMAGES} ${SONIC_DOCKER_NORMAL_IMAGES} ${@bb.utils.contains('SONIC_PRELOAD_ENABLE_LOWPRI', '1', '${SONIC_DOCKER_LOW_IMAGES}', '', d)}"

# Keep image ordering stable for deterministic task signatures.
SONIC_DOCKER_IMAGES_ORDERED = "${@' '.join(sorted(set(d.getVar('SONIC_DOCKER_IMAGES').split())))}"
SONIC_DOCKER_IMAGE_TASKDEPS = "${@' '.join([x + ':do_image_complete' for x in d.getVar('SONIC_DOCKER_IMAGES_ORDERED').split()])}"

# Host-side packages - kept here so they don't bleed into OCI container recipes.
# Platform/vendor-specific host packages are disabled by default. Enable them in
# local.conf when building for the matching hardware (mvcpss.ko comes with the
# platform package):
#   SONIC_PLATFORM_EXTRA_PACKAGES = "sonic-platform-marvell-rd98dx35xx-cn9131"
SONIC_PLATFORM_EXTRA_PACKAGES ?= ""

IMAGE_INSTALL:append = " \
    base-image-files \
    sonic-utilities \
    sonic-py-common \
    sonic-config-engine \
    sonic-swss-common \
    sonic-db-cli \
    python3-swsscommon \
    sonic-host-services \
    sonic-target \
    sonic-package-manager-config \
    systemd-sonic-generator \
    sonic-container-services \
    docker \
    sonic-device-data \
    sonic-version-config \
    sonic-config-setup \
    sonic-image-config \
"

# sonic-utilities runs "sudo systemctl ..." (config reload, config sflow
# enable) and other commands through sudo; upstream build_debian.sh installs it.
IMAGE_INSTALL:append = " sudo"

# Upstream runs rsyslog as the host syslog daemon (sonic-image-config pulls it
# in); poky's default busybox syslogd/klogd conflicts with it. The deb package
# backend ignores BAD_RECOMMENDATIONS; PACKAGE_EXCLUDE works with every backend.
PACKAGE_EXCLUDE += "busybox-syslog"

IMAGE_INSTALL:append = " ${SONIC_PLATFORM_EXTRA_PACKAGES}"

# Upstream build_debian.sh renders /etc/sonic/sonic_version.yml for every
# image. The sonic-version-config package keeps the build_version of the build
# that produced it, so set build_version and build_date at image creation, as
# image-buildinfo does for /etc/build.
python sonic_version_image () {
    import re

    path = d.expand('${IMAGE_ROOTFS}${sysconfdir}/sonic/sonic_version.yml')
    with open(path) as f:
        text = f.read()
    for key, value in (('build_version', "'%s'" % d.getVar('SONIC_BUILD_VERSION')),
                       ('build_date', d.getVar('SONIC_BUILD_DATE'))):
        text, count = re.subn(r'^%s: .*$' % key, '%s: %s' % (key, value), text, flags=re.M)
        if count != 1:
            bb.fatal('%s: expected one %s line, found %d' % (path, key, count))
    with open(path, 'w') as f:
        f.write(text)
}
sonic_version_image[vardepsexclude] = "SONIC_BUILD_VERSION SONIC_BUILD_DATE DATETIME DATE"
IMAGE_PREPROCESS_COMMAND += "sonic_version_image"

# Build the SONiC docker storage (/var/lib/docker) into the rootfs.
# Upstream SONiC ships dockerfs.tar.gz and unpacks it to disk when the image
# is installed, so dockerd starts on an existing storage. A Yocto image is
# written to the disk as a whole, so the same storage is unpacked into the
# rootfs instead:
# 1. Convert OCI containers into docker-archives with injected SONiC manifest labels.
# 2. Load them into an isolated docker storage through a dockerd container.
# 3. Archive that storage to ${WORKDIR}/sonic-docker-storage.tar.
# 4. sonic_install_docker_storage unpacks it into ${IMAGE_ROOTFS}/var/lib/docker.
do_bundle_sonic_containers[depends] += "${SONIC_DOCKER_IMAGE_TASKDEPS} skopeo-native:do_populate_sysroot jq-native:do_populate_sysroot"
do_bundle_sonic_containers[dirs] = "${TOPDIR}"
do_bundle_sonic_containers() {
    DOCKER_STAGE_DIR="${WORKDIR}/staging-docker-load"
    rm -rf "${DOCKER_STAGE_DIR}"
    install -d "${DOCKER_STAGE_DIR}/archives" "${DOCKER_STAGE_DIR}/dockerfs_storage"

    for img in ${SONIC_DOCKER_IMAGES_ORDERED}; do
        out_name="${img#docker-}"
        tmp_tar="${DOCKER_STAGE_DIR}/archives/${img}.tar"

        echo "Converting ${img} OCI -> docker-archive ..."
        src_oci="${DEPLOY_DIR_IMAGE}/${img}-latest-oci.tar"
        skopeo copy \
            oci-archive:${src_oci} \
            docker-archive:${tmp_tar}:${img}:latest

        # Preserve the official SONiC manifest when converting OCI to Docker archive.
        oci_index_entry=$(tar -tf "${src_oci}" | sed -n 's|^\(\./\)\?index.json$|&|p' | head -n 1)
        sonic_manifest=""
        if [ -n "${oci_index_entry}" ]; then
            oci_prefix="${oci_index_entry%index.json}"
            src_index=$(tar -xOf "${src_oci}" "${oci_index_entry}")
            src_manifest_digest=$(printf '%s' "${src_index}" | jq -r '.manifests[0].digest')
            src_manifest_algo="${src_manifest_digest%%:*}"
            src_manifest_hash="${src_manifest_digest#*:}"
            src_manifest=$(tar -xOf "${src_oci}" "${oci_prefix}blobs/${src_manifest_algo}/${src_manifest_hash}")
            src_config_digest=$(printf '%s' "${src_manifest}" | jq -r '.config.digest')
            src_config_algo="${src_config_digest%%:*}"
            src_config_hash="${src_config_digest#*:}"
            sonic_manifest=$(tar -xOf "${src_oci}" "${oci_prefix}blobs/${src_config_algo}/${src_config_hash}" \
                | jq -r '.config.Labels["com.azure.sonic.manifest"] // empty')
        fi

        if [ -n "${sonic_manifest}" ] && \
            printf '%s' "${sonic_manifest}" | jq -e . >/dev/null 2>&1; then
            archive_dir="${DOCKER_STAGE_DIR}/archive-${out_name}"
            rm -rf "${archive_dir}"
            install -d "${archive_dir}"
            tar -xf "${tmp_tar}" -C "${archive_dir}"
            archive_config=$(jq -r '.[0].Config' "${archive_dir}/manifest.json")
            jq --arg manifest "${sonic_manifest}" \
                '.config.Labels["com.azure.sonic.manifest"] = $manifest' \
                "${archive_dir}/${archive_config}" > "${archive_dir}/${archive_config}.new"
            mv "${archive_dir}/${archive_config}.new" "${archive_dir}/${archive_config}"
            tar -C "${archive_dir}" -cf "${tmp_tar}.fixed" .
            mv "${tmp_tar}.fixed" "${tmp_tar}"
            rm -rf "${archive_dir}"
        fi
    done

    echo "Preloading containers into isolated dockerfs storage via Docker daemon..."
    /usr/bin/docker run --rm --privileged \
        -e DOCKER_HOST=unix:///var/run/docker.sock \
        -v "${DOCKER_STAGE_DIR}/dockerfs_storage:/var/lib/docker" \
        -v "${DOCKER_STAGE_DIR}/archives:/archives:ro" \
        ${SONIC_DOCKERD_IMAGE} sh -c '
            set -e
            dockerd --iptables=false --storage-driver=overlay2 >/tmp/dockerd.log 2>&1 &
            DPID=$!
            for i in $(seq 1 40); do
                if docker info >/dev/null 2>&1; then
                    break
                fi
                sleep 0.5
            done
            if ! docker info >/dev/null 2>&1; then
                cat /tmp/dockerd.log >&2
                exit 1
            fi

            for f in /archives/*.tar; do
                [ -f "$f" ] || continue
                echo "Loading $f into dockerfs..."
                docker load -i "$f"
            done

            echo "=== Loaded Docker Images in dockerfs ==="
            docker images

            kill -15 $DPID 2>/dev/null || true
            wait $DPID 2>/dev/null || true
        '

    echo "Archiving the docker storage..."
    storage_tar="${WORKDIR}/sonic-docker-storage.tar"
    rm -f "$storage_tar" "$storage_tar.new"
    if ! /usr/bin/docker run --rm \
        -v "${DOCKER_STAGE_DIR}/dockerfs_storage:/dockerfs:ro" \
        ${SONIC_DOCKERD_IMAGE} sh -c 'tar -cf - --numeric-owner -C /dockerfs .' \
        > "$storage_tar.new"; then
        rm -f "$storage_tar.new"
        bbfatal "failed to archive the docker storage"
    fi
    [ -s "$storage_tar.new" ] || bbfatal "the docker storage archive is empty"
    mv -f "$storage_tar.new" "$storage_tar"

    # Clean up staging directory contents
    /usr/bin/docker run --rm -v "${DOCKER_STAGE_DIR}:/work" ${SONIC_DOCKERD_IMAGE} sh -c 'rm -rf /work/dockerfs_storage /work/archives /work/archive-*' || true
    rm -rf "${DOCKER_STAGE_DIR}" || true
}

addtask bundle_sonic_containers after do_rootfs before do_image

# do_image runs under pseudo, so the unpacked files keep the root ownership
# recorded in the archive.
sonic_install_docker_storage () {
    storage_tar="${WORKDIR}/sonic-docker-storage.tar"
    docker_dir="${IMAGE_ROOTFS}${localstatedir}/lib/docker"
    [ -s "$storage_tar" ] || bbfatal "$storage_tar is missing"
    rm -rf "$docker_dir"
    install -d "$docker_dir"
    # backingFsBlockDev is a device node of the build host; dockerd recreates it.
    tar -xf "$storage_tar" --numeric-owner \
        --exclude=./volumes/backingFsBlockDev -C "$docker_dir"
    [ -s "$docker_dir/image/overlay2/repositories.json" ] || \
        bbfatal "no image/overlay2/repositories.json in $docker_dir"
}
IMAGE_PREPROCESS_COMMAND += "sonic_install_docker_storage"
