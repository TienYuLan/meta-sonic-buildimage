# Public Source Limitations

This repository does not use any private Marvell SDK repository.

## Marvell Prestera kernel driver

`recipes-kernel/mrvl-prestera-mvcpss` builds `mvcpss.ko` from the public Marvell Prestera driver sources, the `platform/marvell-prestera/mrvl-prestera` submodule of the upstream `sonic-buildimage` checkout (https://github.com/Marvell-switching/mrvl-prestera). As upstream SONiC does for `rd98dx35xx_cn9131`, it builds only the PCI and interrupt drivers (`CONFIG_KM_MVPCI=y CONFIG_KM_MVINT=y`). The driver files offer the GPL-2.0 license option, which the recipe uses (`LICENSE = "GPL-2.0-only"`).

The proprietary CPSS SDK and its `appDemo` diagnostic application are not available from a public source and are not included. Workflows that need `appDemo` need a separately licensed private layer.

## Marvell SAI

`recipes-support/sai-marvell` fetches the proprietary Marvell SAI package (`mrvllibsai_*_arm64.deb`) from https://github.com/Marvell-switching/sonic-marvell-binaries at build time. No SAI binary is committed to this repository.

`sonic-sairedis` and `sonic-swss` depend on `sai-marvell`. Every build therefore fetches the SAI package, also with the defaults below, and installs its libraries into the containers that include `sonic-swss`, such as `docker-orchagent` and `docker-teamd`. Confirm the Marvell redistribution terms before distributing any image built from this layer.

This repository is not an official SONiC distribution, certification, or endorsement.

## Disabled-by-default vendor components

To reduce redistribution risk in generic/public builds, these vendor-specific pieces are not enabled by default in `core-image-base.bbappend`:

- `docker-syncd-mrvl-prestera` is not in the default container set.
- `sonic-platform-marvell-rd98dx35xx-cn9131` is not in the default host package set. It brings `mrvl-prestera-mvcpss` (`mvcpss.ko`) as a runtime dependency.

They can still be enabled intentionally via local configuration:

```conf
SONIC_DOCKER_PLATFORM_IMAGES = "docker-syncd-mrvl-prestera"
SONIC_PLATFORM_EXTRA_PACKAGES = "sonic-platform-marvell-rd98dx35xx-cn9131"
```

Without them, `syncd.service` fails because its container image is missing, and orchagent cannot create the switch, so the switching services do not come up; this is expected for builds without the matching hardware. Before enabling vendor-specific components in a redistributed image, confirm license and redistribution rights for all proprietary dependencies (including Marvell SAI binaries).
