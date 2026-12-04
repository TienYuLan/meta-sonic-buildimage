SONIC_OCI_MANIFEST_FILE ?= ""

python do_validate_sonic_oci_manifest() {
    import json
    import os

    path = d.expand(d.getVar('SONIC_OCI_MANIFEST_FILE'))
    if not path or not os.path.isfile(path):
        bb.fatal('SONIC_OCI_MANIFEST_FILE is missing: %s' % path)
    with open(path, encoding='utf-8') as stream:
        json.load(stream)
}
addtask validate_sonic_oci_manifest after do_unpack before do_image_oci

IMAGE_CMD:oci:append() {
    manifest_file="${SONIC_OCI_MANIFEST_FILE}"
    manifest=$(tr -d '\r\n' < "$manifest_file")
    image_name="${IMAGE_NAME}${IMAGE_NAME_SUFFIX}-oci"
    image_tag="${OCI_IMAGE_TAG}"
    [ -n "$image_tag" ] || image_tag="initial-tag"

    cd ${IMGDEPLOYDIR}
    umoci config --image "$image_name:$image_tag" \
        --config.label "com.azure.sonic.manifest=$manifest"

    if [ -n "${OCI_IMAGE_TAR_OUTPUT}" ]; then
        (
            cd "$image_name"
            tar -cf ../"$image_name.tar" "."
        )
        tar -cf "$image_name-dir.tar" "$image_name"
    fi
}
