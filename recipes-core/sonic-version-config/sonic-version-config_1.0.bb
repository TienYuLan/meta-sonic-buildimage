SUMMARY = "SONiC version configuration file"
DESCRIPTION = "Renders /etc/sonic/sonic_version.yml using the official SONiC \
template populated with the Yocto build identity. \
Mirrors build_debian.sh line 653 in upstream SONiC."
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

inherit sonic-upstream

FILESEXTRAPATHS:prepend := "${SONIC_UPSTREAM_DIR}/files/image_config/:"

SRC_URI = " \
    file://sonic_version.yml.j2 \
    file://sonic_release \
"

S = "${WORKDIR}"

# ----------------------------------------------------------------
# Yocto build identity mapped to sonic_version.yml fields
#   build_version:  SONIC_BUILD_VERSION (conf/layer.conf)
#   build_date:     SONIC_BUILD_DATE    (conf/layer.conf)
#   release:        DISTRO_VERSION  (e.g. 5.0.16)
#   branch:         MACHINE         (e.g. qemuarm64)
#   built_by:       SONIC_BUILD_BY  (default "yocto")
#   commit_id:      DISTRO_CODENAME (e.g. scarthgap)
# This package is reused from sstate while its inputs are unchanged, so
# core-image-base.bbappend sets build_version and build_date again for each
# image build.
# ----------------------------------------------------------------
SONIC_BUILD_RELEASE      ?= "${DISTRO_VERSION}"
SONIC_BUILD_BRANCH       ?= "${MACHINE}"
SONIC_BUILD_BY           ?= "yocto"
SONIC_BUILD_COMMIT_ID    ?= "${DISTRO_CODENAME}"
SONIC_BUILD_ASIC_TYPE    ?= "marvell-prestera"
SONIC_BUILD_OS_VERSION   ?= "12"

inherit python3native

python do_install() {
    import os
    import sys

    # Use the Python-versioned site-packages directory from the native sysroot.
    sys.path.insert(0, d.getVar('RECIPE_SYSROOT_NATIVE') + d.getVar('PYTHON_SITEPACKAGES_DIR'))
    try:
        import jinja2
    except ImportError:
        bb.fatal("jinja2 not available in native python. Add python3-jinja2-native to DEPENDS.")

    template_path = os.path.join(d.getVar('S'), 'sonic_version.yml.j2')
    destdir       = d.getVar('D') + d.getVar('sysconfdir') + '/sonic'
    output_path   = os.path.join(destdir, 'sonic_version.yml')

    with open(template_path) as f:
        template = jinja2.Template(f.read())

    ctx = {
        'build_version'      : d.getVar('SONIC_BUILD_VERSION'),
        'release'            : d.getVar('SONIC_BUILD_RELEASE'),
        'branch'             : d.getVar('SONIC_BUILD_BRANCH'),
        'built_by'           : d.getVar('SONIC_BUILD_BY'),
        'build_date'         : d.getVar('SONIC_BUILD_DATE'),
        'build_number'       : '0',
        'asic_type'          : d.getVar('SONIC_BUILD_ASIC_TYPE'),
        'asic_subtype'       : '',
        'sonic_os_version'   : d.getVar('SONIC_BUILD_OS_VERSION'),
        'debian_version'     : d.getVar('SONIC_BUILD_OS_VERSION'),
        'kernel_version'     : 'yocto',
        'commit_id'          : d.getVar('SONIC_BUILD_COMMIT_ID'),
        'ENABLE_ASAN'        : 'n',
        'SECURE_UPGRADE_MODE': 'none',
    }

    os.makedirs(destdir, exist_ok=True)
    with open(output_path, 'w') as f:
        f.write(template.render(**ctx))

    import shutil
    shutil.copyfile(os.path.join(d.getVar('WORKDIR'), 'sonic_release'),
                    os.path.join(destdir, 'sonic_release'))

    bb.note('Generated sonic_version.yml: build_version=' + ctx['build_version'])
}

# DATETIME and DATE change every build run — exclude from task hash so
# Yocto does not flag the task as non-deterministic.
do_install[vardepsexclude] += "DATETIME DATE SONIC_BUILD_VERSION SONIC_BUILD_DATE"

DEPENDS += "python3-jinja2-native"

FILES:${PN} = "${sysconfdir}/sonic/sonic_version.yml ${sysconfdir}/sonic/sonic_release"
RDEPENDS:${PN} = ""
