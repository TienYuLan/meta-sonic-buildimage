# Upstream SONiC loads /etc/ebtables.filter.cfg with ebtables-restore (see
# database.sh). Debian provides ebtables-restore/ebtables-save as alternatives
# for the legacy tools; this recipe only installs the -legacy names.
do_install:append() {
    ln -sf ebtables-legacy-restore ${D}${sbindir}/ebtables-restore
    ln -sf ebtables-legacy-save ${D}${sbindir}/ebtables-save
}
