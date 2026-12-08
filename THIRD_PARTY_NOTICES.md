# Third-Party Notices

This layer is an independent integration project. It contains original layer
metadata plus recipes and selected source snapshots from multiple upstream
projects. It is not an official SONiC distribution or endorsement.

`COPYING.MIT` applies only to original layer metadata unless a file or recipe
states otherwise. Each upstream component keeps its own copyright, license,
NOTICE file, and source-file SPDX headers. The license files in `LICENSES/`
are provided as a review aid; component-specific files remain authoritative.

## Main upstream projects

| Component | Upstream source | Typical license or notice |
| --- | --- | --- |
| SONiC components | https://github.com/sonic-net | Apache-2.0 in the corresponding SONiC projects |
| FRRouting | https://github.com/FRRouting/frr | GPLv2-or-later composite work; individual files vary |
| wpa_supplicant/hostapd | https://w1.fi/wpa_supplicant/ | See upstream COPYING, README, and source headers |
| Yocto/OpenEmbedded | https://www.yoctoproject.org/ | Component-specific licenses |
| Marvell Prestera driver (`mvcpss.ko`) | https://github.com/Marvell-switching/mrvl-prestera, through the `sonic-buildimage` submodule | Marvell multi-license headers; built under the GPL-2.0 option |
| Marvell SAI packages | https://github.com/Marvell-switching/sonic-marvell-binaries | Proprietary and restricted; not included in this repository |
| monit | https://mmonit.com/monit/, built from the Debian packaging repository https://salsa.debian.org/sk-guest/monit.git (tag `debian/1%5.20.0-6`), as upstream SONiC does | AGPL-3.0 with an OpenSSL linking exception |
| Host sFlow agent (`hsflowd`) | https://github.com/sflow/host-sflow (tag `v2.0.51-26`) | InMon sFlow License agreement (http://www.inmon.com/technology/sflowlicense.txt); not an OSI license, so the recipe sets `LICENSE = "CLOSED"` |
| Debian chrony packaging (`recipes-support/chrony/files/chrony.service`, `chrony.default`) | https://salsa.debian.org/debian/chrony (tag `debian/4.3-2+deb12u1`) | GPL-2 (the Debian `debian/*` files) |

Recipes also read scripts, templates, patches and platform files from a local
checkout of https://github.com/sonic-net/sonic-buildimage at the commit in
`SONIC_UPSTREAM_REV` (see [README.md](README.md)). Those files are not copied
into this repository and keep their upstream license and notices.

## Source and binary distribution

For a binary release, provide the corresponding source, exact source revisions,
local patches, applicable license texts, and notices for the complete build.
See [SOURCE_COMPLIANCE.md](SOURCE_COMPLIANCE.md) for the GPL/LGPL source
correspondence process.

The Marvell SAI recipe fetches a proprietary binary package at build time. The
binary is not stored in this Git repository. `sonic-sairedis` and `sonic-swss`
depend on it, so default builds also contain it (see
[PUBLIC_SOURCE_LIMITATIONS.md](PUBLIC_SOURCE_LIMITATIONS.md)). Do not
redistribute a built image containing it unless you have confirmed the
applicable Marvell authorization and terms.

The vendored wpa_supplicant test trees may contain upstream test certificates
and private-key-looking fixtures. They are public test data, not deployment
credentials, and must never be reused as credentials.
