SUMMARY = "Configuration files and scripts for router advertiser"
LICENSE = "CLOSED"

SRC_URI = " \
    file://start.sh \
    file://docker-init.sh \
    file://radvd.conf.j2 \
    file://wait_for_link.sh.j2 \
    file://docker-router-advertiser.supervisord.conf.j2 \
    file://critical_processes \
    file://supervisor-proc-exit-listener \
"

S = "${WORKDIR}"

RDEPENDS:${PN} += "bash"

do_install() {
    install -d ${D}/usr/bin
    install -d ${D}/usr/share/sonic/templates
    install -d ${D}/etc/supervisor

    install -m 0755 ${WORKDIR}/start.sh ${D}/usr/bin/
    install -m 0755 ${WORKDIR}/docker-init.sh ${D}/usr/bin/
    install -m 0755 ${WORKDIR}/supervisor-proc-exit-listener ${D}/usr/bin/

    install -m 0644 ${WORKDIR}/radvd.conf.j2 ${D}/usr/share/sonic/templates/
    install -m 0644 ${WORKDIR}/wait_for_link.sh.j2 ${D}/usr/share/sonic/templates/
    install -m 0644 ${WORKDIR}/docker-router-advertiser.supervisord.conf.j2 ${D}/usr/share/sonic/templates/

    install -m 0644 ${WORKDIR}/critical_processes ${D}/etc/supervisor/
}

FILES:${PN} += " \
    /usr/bin \
    /usr/share/sonic/templates \
    /etc/supervisor \
"