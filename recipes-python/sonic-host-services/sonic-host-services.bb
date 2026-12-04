SUMMARY = "Python services which run in the SONiC host OS"
DESCRIPTION = "Provides caclmgrd, hostcfgd, and other host-level services for SONiC"
HOMEPAGE = "https://github.com/sonic-net/sonic-host-services"
LICENSE = "Apache-2.0"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"


SRC_URI = "git://github.com/sonic-net/sonic-host-services.git;protocol=https;branch=${SONIC_BRANCH}"

SRCREV = "${AUTOREV}"

S = "${WORKDIR}/git"

inherit setuptools3 systemd

SYSTEMD_SERVICE:${PN} = " \
    hostcfgd.service \
    determine-reboot-cause.service \
    process-reboot-cause.service \
    aaastatsd.service \
    featured.service \
    featured.timer \
    procdockerstatsd.service \
    sonic-hostservice.service \
    caclmgrd.service \
"

do_configure:prepend() {
    if [ -f ${S}/setup.py ]; then
        sed -i 's/for package in sonic_dependencies:/for package in []:/g' ${S}/setup.py
        
        sed -i '/setup_requires/,/\]/d' ${S}/setup.py

        sed -i '/tests_require/,/\]/d' ${S}/setup.py
    fi
}

do_install:append() {
    install -d ${D}${systemd_system_unitdir}

    for srv in hostcfgd determine-reboot-cause process-reboot-cause aaastatsd featured procdockerstatsd sonic-hostservice caclmgrd; do
        if [ -f ${S}/data/debian/sonic-host-services-data.${srv}.service ]; then
            install -m 0644 ${S}/data/debian/sonic-host-services-data.${srv}.service ${D}${systemd_system_unitdir}/${srv}.service
        fi
    done

    # Upstream starts featured, hostcfgd and aaastatsd from these timers, 90 s after boot.
    # Only featured.timer is enabled (SYSTEMD_SERVICE): hostcfgd rewrites PAM/AAA files,
    # so it and aaastatsd (which requires it) stay installed but disabled.
    for timer in featured hostcfgd aaastatsd; do
        install -m 0644 ${S}/data/debian/sonic-host-services-data.${timer}.timer ${D}${systemd_system_unitdir}/${timer}.timer
    done

    # data/debian/install: D-Bus policy that lets sonic-hostservice own org.SONiC.HostService,
    # and the AAA templates hostcfgd renders.
    install -d ${D}${sysconfdir}/dbus-1/system.d
    install -m 0644 ${S}/data/org.sonic.hostservice.conf ${D}${sysconfdir}/dbus-1/system.d/
    install -d ${D}${datadir}/sonic/templates
    install -m 0644 ${S}/data/templates/*.j2 ${D}${datadir}/sonic/templates/

    # The upstream units start these scripts from /usr/local/bin, where pip installs
    # them on Debian; setuptools3 installs them into ${bindir}.
    install -d ${D}${base_prefix}/usr/local/bin
    for script in $(sed -n 's#.*\(/usr/local/bin/[^ ]*\).*#\1#p' ${D}${systemd_system_unitdir}/*.service | sort -u); do
        name=$(basename $script)
        [ -e ${D}${bindir}/$name ] || bbfatal "$script is used by a unit but ${bindir}/$name is not installed"
        ln -sf ${bindir}/$name ${D}${base_prefix}/usr/local/bin/$name
    done
}

FILES:${PN} += " \
    ${base_prefix}/usr/local/bin/* \
    ${systemd_system_unitdir}/hostcfgd.timer \
    ${systemd_system_unitdir}/aaastatsd.timer \
    ${sysconfdir}/dbus-1/system.d/org.sonic.hostservice.conf \
    ${datadir}/sonic/templates/*.j2 \
"

RDEPENDS:${PN} += " \
    python3-dbus \
    python3-systemd \
    python3-jinja2 \
    python3-pygobject \
    python3-pycairo \
    python3-psutil \
    sonic-py-common \
    sonic-utilities \
"