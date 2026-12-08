# Source Compliance Notes

This layer combines original layer metadata with SONiC and other third-party
components. This document describes the source-correspondence process for
source distributions and binary images built from this repository.

## Corresponding source

When distributing a binary image, provide the exact source used to build it,
including this layer, the selected Yocto/OE layers, recipe patches, local
configuration that affects the image, the source revisions named by `SRCREV`,
and the upstream `sonic-buildimage` checkout at `SONIC_UPSTREAM_REV` from
which recipes read scripts, templates, patches and platform files. Do not
describe a build as reproducible unless those revisions and configuration are
recorded.

For GPL/LGPL components, provide the corresponding source and the applicable
license text to recipients. This includes, where selected by the build,
FRRouting, `ndppd`, `python3-blkinfo`, `python3-libpci`, Linux kernel code,
and other GPL/LGPL dependencies. Preserve source-file notices and SPDX
headers. If a component is obtained from an external URL, retain the URL,
revision/checksum, and any local patches needed to recreate the distributed
binary.

monit is licensed under AGPL-3.0 with an OpenSSL linking exception. Provide
its corresponding source with binary images: the Debian packaging repository
revision, the upstream SONiC patches from `src/monit/patch`, and the Debian
patches that the recipe applies. AGPL section 13 also applies when a modified
monit is offered to users over a network; this layer configures only the local
UNIX socket interface of monit (`set httpd unixsocket`).

This repository contains recipes and selected source snapshots; it is not a
complete mirror of every source package fetched by BitBake. A binary release
must therefore include a source archive or a written source-offer process that
covers all license obligations for that release.

## Apache, MIT, BSD, MPL and other permissive licenses

Preserve copyright, license, and NOTICE files for the corresponding component.
The repository-level `COPYING.MIT` applies only to original layer metadata
unless a file or recipe states otherwise.

## Proprietary components

Recipes marked `CLOSED`, `Proprietary`, or otherwise lacking a complete public
license are not automatically redistributable. Before shipping an image,
obtain the required permission or remove the component from the image.

In particular, the Marvell SAI recipe fetches a proprietary binary package.
This repository does not include that binary. `sonic-sairedis` and
`sonic-swss` depend on it, so default builds contain it too. Users must obtain
it from an authorized source and independently confirm the Marvell terms
before redistribution or deployment.

The `hsflowd` recipe is marked `CLOSED`: host-sflow is distributed under the
InMon sFlow License agreement, which grants a royalty-free license to use,
modify and distribute the software under conditions such as compliance with
the sFlow specifications and the trademark terms. It is part of the
`docker-sflow` image, which default builds include. Review the agreement
before distributing an image that contains it.