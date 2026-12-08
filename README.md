# meta-sonic-buildimage

`meta-sonic-buildimage` is a Yocto/OpenEmbedded layer that builds SONiC (Software for Open Networking in the Cloud) host components, SONiC service containers, platform integration and their runtime configuration on top of a Poky-based image. Recipes follow the upstream `sonic-buildimage` repository at a pinned revision and read upstream files from a local checkout where possible, so moving to a newer upstream mostly means moving that checkout. It is not a complete replacement for the upstream SONiC Debian build system.

## Scope and Target

- Yocto Project 5.0 (Scarthgap), Python 3.12, systemd.
- The layer extends `core-image-base` (`recipes-core/images/core-image-base.bbappend`) with the SONiC host packages and the SONiC container images.
- Platform data is the upstream Marvell `arm64-marvell_rd98DX35xx_cn9131-r0` platform with the `rd98DX35xx_cn9131` HwSKU (Marvell RD reference board), installed from the upstream checkout.
- Container root filesystems are OCI images built by the recipes in `recipes-docker`, with the Bookworm-compatible layout that upstream SONiC containers expect.
- Vendor-specific Marvell components are not packaged by default; see [Vendor Components](#vendor-components).

The build produces three kinds of output:

- A host root filesystem with systemd, Docker, SONiC CLI and configuration tools, and the container service units.
- OCI images for the SONiC daemons. `recipes-docker` defines each image and the common container base layers.
- Platform data: port and HwSKU files, and the list of services enabled at boot.

## Dependencies

| Layer | Branch |
| --- | --- |
| `poky` (`meta`, `meta-poky`) | `scarthgap` |
| `meta-openembedded` (`meta-oe`, `meta-python`, `meta-networking`, `meta-filesystems`) | `scarthgap` |
| `meta-virtualization` | `scarthgap` |
| upstream `sonic-buildimage` checkout (not a layer) | pinned commit, see below |

With exactly these layers and the configuration below, the layer parses and `bitbake -g core-image-base` resolves every dependency, both with the default settings and with the vendor components enabled.

### Upstream sonic-buildimage checkout

Recipes that inherit `classes/sonic-upstream.bbclass` take scripts, templates, patches and platform files from a `sonic-buildimage` checkout. The parse fails unless the checkout's `HEAD` is the commit in `SONIC_UPSTREAM_REV` (`conf/layer.conf`). The default location is `${LAYERDIR}/../../sonic-buildimage`, two levels above the layer directory; set `SONIC_UPSTREAM_DIR` in `local.conf` to use another path.

```bash
git clone https://github.com/sonic-net/sonic-buildimage.git
git -C sonic-buildimage checkout 77d024ab33ea44ae1d6c106030d8bda91dd353e8
# Needed only for the Marvell platform package and mvcpss.ko
git -C sonic-buildimage submodule update --init platform/marvell-prestera/mrvl-prestera
```

Most SONiC sources that upstream keeps in submodules (`sonic-swss`, `sonic-sairedis`, `sonic-gnmi` and others) are fetched by their recipes, and `conf/layer.conf` pins them to the submodule commits of `SONIC_UPSTREAM_REV`. Some, such as `sonic-utilities` and `sonic-frr`, are carried in the layer as source snapshots. `conf/layer.conf` also describes how to move to a newer upstream commit.

### Build configuration

`conf/local.conf`:

```conf
MACHINE = "qemuarm64"
DISTRO = "poky"
INIT_MANAGER = "systemd"
DISTRO_FEATURES:append = " virtualization seccomp pam"
```

`conf/bblayers.conf` lists the layers in the table above plus this layer.

The build host needs a Docker Engine that the build user can use and that can run privileged containers. `do_bundle_sonic_containers` loads the container images into a Docker storage through a `dockerd` container (`SONIC_DOCKERD_IMAGE`, default `docker:25.0.5`, pulled from Docker Hub).

```bash
source poky/oe-init-build-env build
bitbake core-image-base
```

Useful individual targets:

```bash
bitbake sonic-container-services sonic-device-data sonic-config-setup
bitbake sonic-swss-common sonic-sairedis sonic-swss
bitbake docker-database docker-orchagent docker-fpm-frr
bitbake docker-teamd docker-sysmgr docker-lldp docker-snmp docker-sonic-bmp
```

## Vendor Components

The Marvell syncd container and the Marvell platform package are not packaged by default, because they contain or depend on proprietary Marvell components. To build an image for rd98DX35xx_cn9131 hardware, add to `local.conf`:

```conf
SONIC_DOCKER_PLATFORM_IMAGES = "docker-syncd-mrvl-prestera"
SONIC_PLATFORM_EXTRA_PACKAGES = "sonic-platform-marvell-rd98dx35xx-cn9131"
```

- `docker-syncd-mrvl-prestera` contains syncd and the Marvell SAI library (`sai-marvell`).
- `sonic-platform-marvell-rd98dx35xx-cn9131` contains the platform API, the init script that sets `switchMacAddress` in `profile.ini` from the U-Boot `ethaddr`, and the upstream `913x` modules-load, sysctl and `fw_env.config` files. It depends on `mrvl-prestera-mvcpss`, which builds `mvcpss.ko` from the upstream driver sources with only the PCI and interrupt drivers, as upstream does for this platform.
- Without `/dev/mvdma`, the Marvell SAI library takes its 32 MiB DMA blocks from hugepages and assumes each block is physically contiguous. The kernel command line must therefore contain the parameters from the platform's `installer.conf`: `default_hugepagesz=32M hugepages=4 pci=noaer`. How to add them depends on the boot loader.

`sonic-sairedis` and `sonic-swss` depend on `sai-marvell`, so every build, including one with the defaults above, fetches the proprietary Marvell SAI package and installs its libraries into the containers that include `sonic-swss` (for example `docker-orchagent` and `docker-teamd`). See [PUBLIC_SOURCE_LIMITATIONS.md](PUBLIC_SOURCE_LIMITATIONS.md) before distributing a built image.

## Layer Structure

| Directory | Responsibility | Representative recipes |
| --- | --- | --- |
| `recipes-core/images` | Extend the host image, select packages and container images, and build the Docker storage into the image | `core-image-base.bbappend` |
| `recipes-core/sonic-container-services` | Container units rendered from the upstream `*.service.j2` templates, the upstream service scripts (`/usr/local/bin`), and the scripts that create, start and stop each container (`/usr/bin`, the single-ASIC equivalent of upstream `docker_image_ctl.j2`) | `sonic-container-services`, `swss.sh`, `syncd.sh`, `sonic-container-generic.sh` |
| `recipes-core/systemd-sonic-generator` | Generate systemd service wiring from `/etc/sonic/generated_services.conf` | `systemd-sonic-generator` |
| `recipes-core/sonic-device-data` | Install the upstream platform and HwSKU files, `/host/machine.conf` and `/etc/sonic/sonic-environment` | `sonic-device-data` |
| `recipes-core/sonic-config-setup` | Upstream `config-setup`: generate and load `config_db.json` on first boot; list of services enabled at boot | `sonic-config-setup` |
| `recipes-core/sonic-image-config` | Upstream `files/image_config` host services and configuration (hostname, banner, serial, rsyslog, logrotate, journald, monit, chrony, system-health) and host packages such as auditd | `sonic-image-config` |
| `recipes-containers/docker` | `docker.service` settings: upstream dockerd options drop-in, no wait for `network-online.target` | `docker-moby_%.bbappend` |
| `recipes-docker` | Build SONiC OCI containers and shared container base layers | `docker-database`, `docker-orchagent`, `docker-snmp`, `sonic-base` |
| `recipes-connectivity` | SONiC switching libraries, daemons, protocol services, and dependencies | `sonic-swss`, `sonic-sairedis`, `sonic-bmp`, `sonic-yang-mgmt` |
| `recipes-python` | Python SONiC utilities, platform common code, agents, and Python dependencies | `sonic-utilities`, `sonic-platform-common`, `sonic-system-health`, `python3-j2cli`, `python3-cryptography_%.bbappend` |
| `recipes-management` | gNMI and management-framework services | `sonic-gnmi`, `sonic-mgmt-framework`, `sonic-mgmt-common` |
| `recipes-routing`, `recipes-network`, `recipes-daemons` | FRR, sFlow, router advertisement, LLDP and related networking services | `sonic-frr`, `hsflowd`, `lldpd`, `ebtables_%.bbappend` |
| `recipes-support`, `recipes-extended` | Libraries, the Marvell SAI package, and package adjustments | `sonic-libyang`, `sai-marvell`, `monit`, `chrony_%.bbappend`, `rsyslog_%.bbappend`, `libteam_1.31.bbappend`, Redis append files |
| `recipes-kernel` | Kernel configuration and out-of-tree modules required by SONiC and platform services | `linux-yocto_%.bbappend` (`sonic-l2-overlay.cfg`, `sonic-features.cfg`), `mrvl-prestera-mvcpss` |

## Container Base Layers

Container recipes use `require` to share package sets and common files. This keeps the container runtime consistent while allowing each image to add only its daemon-specific packages and files.

1. `sonic-base/sonic-base-bookworm.inc` supplies common runtime packages, Python/Jinja and supervisor support, logging/configuration files, and the filesystem layout expected by SONiC container entrypoints.
2. `sonic-config-engine/sonic-config-engine-bookworm.inc` adds `sonic-cfggen`, SONiC configuration libraries, YANG models, Redis bindings, and configuration templates.
3. `sonic-swss-layer/sonic-swss-layer.inc` adds the SWSS/SAI runtime libraries needed by switching containers.

For example, `docker-snmp` uses the config-engine layer and adds Net-SNMP plus the SONiC SNMP agent; `docker-orchagent` uses the SWSS layer; `docker-syncd-mrvl-prestera` adds the Marvell SAI runtime and SDK dependencies.

The common base installs the upstream `dockers/docker-base-bookworm/etc` files (`rsyslog.conf`, `rsyslog.d/supervisor.conf`, `supervisor/supervisord.conf`), provides `/usr/local/bin/supervisord` for upstream entrypoints, and makes `/var/log` and `/var/tmp` usable inside containers. This matters because a container does not receive the host's `/var/volatile` tmpfs mounts. As upstream, the container rsyslog keeps no local log file: it forwards every message to the host rsyslog at `$SYSLOG_TARGET_IP` (127.0.0.1, set when the container is created). `sonic_link_local_bin` links the `/usr/local/bin` paths that upstream templates use (pip installs there) to the `/usr/bin` programs, and `SONIC_PROC_EXIT_LISTENER` is the upstream `supervisor-proc-exit-listener`. The images keep the `.pyc` files that their packages ship, so container programs do not compile their Python modules at every start.

## Host Service Architecture

`/etc/sonic/generated_services.conf` (from `recipes-core/sonic-config-setup`) lists the SONiC units: `database`, `config-setup`, `copp-config`, `bgp`, `swss`, `syncd`, `teamd`, `lldp`, `sysmgr`, `snmp`, `bmp`, `pmon`, `eventd`, `dhcp_relay`, `radv`, `gnmi`, `mgmt-framework`, `nat`, `sflow`, and the host services `hostname-config`, `banner-config`, `serial-config`, `warmboot-finalizer`, `logrotate-config`, `rsyslog-config` and `system-health`. `systemd-sonic-generator` reads that file, and a platform's `/usr/share/sonic/device/<platform>/services.conf` if present, and creates the enable links and dependencies at boot from the `[Install]` section of each unit.

The container units are the upstream `files/build_templates/*.service.j2` templates, rendered at build time for a single-ASIC `marvell-prestera` device. As upstream:

- `database` starts with `multi-user.target`; `bgp`, `swss`, `syncd`, `teamd`, `sysmgr`, `bmp`, `eventd`, `dhcp_relay`, `radv` and `nat` start with `sonic.target`, and every container unit is `BindsTo=sonic.target`, so `config reload` stops and restarts them.
- `lldp`, `snmp`, `pmon`, `gnmi`, `mgmt-framework` and `sflow` have no `[Install]` section. `featured` (started by `featured.timer` 90 s after boot) starts them from the FEATURE table, the delayed ones once port initialization is done, and masks the disabled features such as `nat` and `sflow`.
- Each unit runs the upstream service script `/usr/local/bin/<service>.sh` (`files/scripts`), which handles warm/fast boot, database flushes and peer services. That script calls `/usr/bin/<service>.sh` to create, start, wait for and stop the container with the upstream `docker_image_ctl.j2` options.

Layer additions to the upstream units: a `TimeoutStopSec=90s` drop-in for every container unit (upstream relies on Debian's 90 s default, which a base image may lower), the `swss.service.d/copp-config.conf` drop-in, and `WantedBy=sonic.target` for `bmp` (the pinned upstream has no bmp FEATURE). A service being enabled or a container being `Up` does not by itself prove the daemons inside it are healthy; use the checks in [README.os-operations.md](README.os-operations.md).

## Core SONiC Recipe Responsibilities

The recipes below provide the main host/container contracts. Their dependency recipes are built as required by BitBake; not every package is installed in every image.

| Recipe/package | Responsibility |
| --- | --- |
| `sonic-config-engine` | `sonic-cfggen`, Jinja templates, and SONiC configuration parsing/rendering |
| `sonic-swss-common` | Shared SWSS/Redis connectors, database mappings, common C++/Python bindings |
| `sonic-sairedis` | SAI Redis transport and syncd-facing SAI implementation |
| `sonic-swss` | Orchagent and switching control-plane managers such as port, VLAN, neighbor, and VRF managers |
| `sonic-libyang`, `sonic-yang-mgmt`, `sonic-yang-models` | YANG libraries, bindings, schemas, and management validation |
| `sonic-utilities` | Host `config`, `show`, and operational CLI commands |
| `sonic-frr`, `sonic-bgpcfgd` | FRRouting (built with `--enable-multipath=514`, as upstream) and SONiC-to-FRR configuration integration |
| `sonic-bmp`, `python3-sonic-bmpcfgd-services` | OpenBMP collector built for Redis state storage, plus the daemon that tracks BMP table settings |
| `sonic-gnmi`, `sonic-mgmt-common`, `sonic-mgmt-framework` | gNMI/gNOI and REST management services |
| `sonic-platform-marvell-rd98dx35xx-cn9131`, `mrvl-prestera-mvcpss`, `sai-marvell` | Marvell vendor components: CN9131 platform API, `mvcpss.ko` built from the upstream driver sources, and the Prestera SAI runtime (see [Vendor Components](#vendor-components)) |
| `sonic-host-services`, `sonic-platform-daemons` | Host-side services (hostcfgd, featured, caclmgrd, sonic-hostservice and others) and platform monitoring daemons |
| `sonic-system-health`, `monit` | `healthd` and the `health_checker` package (`show system-health`); monit 5.20.0 built as upstream `src/monit` builds it, with the upstream `monitrc` and checkers |
| `rsyslog`, `chrony` (bbappends) | Host syslog daemon set up as upstream `build_debian.sh` does; chrony with Debian's `chrony.service` and the upstream SONiC override and templates |
| `hsflowd` | sFlow agent from tag v2.0.51-26 with the upstream patch series, `FEATURES=SONIC` |
| `python3-j2cli` | Jinja CLI used by SONiC shell scripts; patched for Python 3.12 after removal of `imp` |

## Container Image Recipes

The image set in `core-image-base.bbappend` is grouped for image bundling. These groups describe packaging priority, not whether a service is enabled on the target.

| Image | Main role |
| --- | --- |
| `docker-database` | Redis databases and database configuration |
| `docker-orchagent` | SWSS/orchagent, port, VLAN, neighbor and related managers |
| `docker-syncd-mrvl-prestera` | Marvell Prestera SAI synchronization; not packaged by default |
| `docker-fpm-frr` | FRR/BGP routing container, registered at runtime as `bgp` |
| `docker-teamd` | LAG/teamd management |
| `docker-sysmgr` | System management and reboot backend |
| `docker-lldp` | `lldpd`, LLDP sync and management |
| `docker-snmp` | `snmpd` and SONiC SNMP subagent |
| `docker-sonic-bmp` | OpenBMP collector and BMP state/config handling |
| `docker-dhcp-relay` | DHCP relay |
| `docker-sflow` | `sflowmgrd` and the hsflowd sFlow agent |
| `docker-nat` | NAT manager and synchronization |
| `docker-mux` | MUX/link manager |
| `docker-router-advertiser` | IPv6 router advertisements |
| `docker-dash-ha` | DPU/DASH high availability |
| `docker-sonic-gnmi` | gNMI service |
| `docker-sonic-mgmt-framework` | REST management framework |

`docker-auditd`, watchdog images, `docker-platform-monitor` and `docker-eventd` are in the low-priority image group. `SONIC_PRELOAD_ENABLE_LOWPRI` defaults to `1` (`conf/layer.conf`), so they are built into the image. `pmon` and `eventd` start from `generated_services.conf`; the auditd and watchdog images have no systemd unit yet. `docker-bmp-watchdog` is a separate watchdog; it is not the OpenBMP listener. `docker-macsec` is not packaged, as upstream does not install it by default.

## Image Bundling and Boot

Upstream SONiC ships the preloaded Docker storage as `dockerfs.tar.gz` and unpacks it to disk when the image is installed, so `dockerd` starts on an existing storage. A Yocto image is written to the disk as a whole, so the build does the unpacking instead. `do_bundle_sonic_containers` in `core-image-base.bbappend` converts the OCI images to Docker archives, loads them into an isolated storage through a `dockerd` container, and archives that storage. In `do_image`, which runs under pseudo, `sonic_install_docker_storage` unpacks the archive into the rootfs at `/var/lib/docker`. At boot, `dockerd` starts on that storage with no unpacking step. Containers are created on the first boot after writing the image, and later boots start the existing containers, as upstream does. The Docker storage adds several GB to the root filesystem.

As upstream, the database container's Redis keeps nothing on disk (`save ""`, `appendonly no`), so each boot starts from empty databases. OE's `redis.conf` enables both, so `docker-database.bb` sets them explicitly.

`recipes-containers/docker/docker-moby_%.bbappend` installs `/etc/systemd/system/docker.service.d/docker.service.conf` from upstream `files/docker/docker.service.conf` (`--bip=240.127.1.1/24 --iptables=false --ipv6=true --fixed-cidr-v6=fd00::/80`). It keeps `-H fd://`, because `docker.socket` starts `dockerd`. It also removes `network-online.target` from the unit's `After=` and `Wants=`: upstream disables `systemd-networkd-wait-online`, so the target is reached at once, while with wait-online enabled it waits until its 120 s timeout when a managed link such as eth0 has no carrier. `sonic-container-preload` remains in the layer as an alternate image-loading recipe and is not installed.

`core-image-base.bbappend` also sets `build_version` and `build_date` in `/etc/sonic/sonic_version.yml` for every image build (`SONIC_BUILD_VERSION`, `SONIC_BUILD_DATE` in `conf/layer.conf`), as upstream `build_debian.sh` does.

## Kernel

`recipes-kernel/linux/linux-yocto_%.bbappend` adds two configuration fragments to `linux-yocto`:

- `sonic-l2-overlay.cfg`: bridge VLAN filtering, dummy and VXLAN devices.
- `sonic-features.cfg`: options used by SONiC features, with the values of the Debian 6.1 kernel that upstream SONiC builds: team (PortChannel), VRF (with `NET_L3_MASTER_DEV`), psample and tc sample (sFlow), ebtables, MACsec, MPLS, SRv6, multicast routing (FRR pimd), the iptables `limit` and `physdev` matches, the `NOTRACK` target that caclmgrd uses, hugetlbfs for the Marvell SAI DMA buffers, and the legacy `eeprom` driver.

With the `qemuarm64` configuration above, every option in both fragments reaches the final linux-yocto 6.6 `.config`. A BSP that uses another kernel recipe needs the same fragments. Upstream also carries a full cone NAT kernel patch, which this layer does not port; the `nat` feature is disabled by default, and enabling it also needs `CONFIG_NF_CONNTRACK_EVENTS` for `natsyncd`.

## Runtime Configuration Notes

- The host's `/etc/sonic/config_db.json` is persistent device configuration and is not part of the image. As upstream, `config-setup.service` creates it on the first boot: it runs the factory-default hooks, and if none writes a configuration, renders the `default_sku` preset (`t1` for `rd98DX35xx_cn9131`) with `sonic-cfggen -H -k <hwsku> --preset t1`, which adds the platform, the port table and the system MAC, and loads the result with `config reload`. Changes on a running system must be saved with `config save`.
- A BSP layer can ship its own factory configuration as `/usr/share/sonic/device/<platform>/<hwsku>/factory_config_db.json` (for example through a `sonic-device-data` bbappend). The `10-platform-factory-config` hook then renders that file with `sonic-cfggen -H` instead of the preset.
- bgpcfgd applies `BGP_NEIGHBOR` entries only when `DEVICE_METADATA|localhost` has `type` and `LOOPBACK_INTERFACE` has `Loopback0`; the `t1` preset sets both. The FRR `network` statements for VLAN and Loopback0 prefixes are rendered when the `bgp` container starts, so restart `bgp` after changing those addresses.
- Poky's `80-wired.network` (systemd-conf) puts every `Type=ether` link under systemd-networkd with DHCP. That includes the SAI TAP ports, PortChannel (team), Loopback, VRF and `dummy` devices that SONiC creates. `sonic-container-services` installs `00-sonic-unmanaged.network`, which marks those SONiC interface names `Unmanaged=yes`. Without it, networkd unsets their bridge or team master and deletes addresses and routes it did not add. eth0 stays under networkd.
- `docker-database` renders `database_config.json` from templates when no explicit `/etc/sonic/database_config.json` is supplied. The single-ASIC container must receive empty `DEV` and `NAMESPACE_ID` environment variables for the template.
- The database container's `/var/run/redis/sonic-db/database_config.json` is runtime output; it is not a persistent configuration file.
- The OpenBMP collector is a TCP listener (default port 5000). A listening port proves the collector is up; a BMP-speaking BGP router must connect before BMP peer/route data appears.
- Python 3.12 removed `imp`; `python3-j2cli` carries a compatibility patch so the `j2` command works in the host and container runtime.
- Logs follow upstream: containers forward to the host rsyslog, which writes `/var/log/syslog` (FRR and teamd to their own files through `rsyslog.d/00-sonic.conf`), and journald forwards to rsyslog. The image excludes poky's `busybox-syslog`. With poky's default `VOLATILE_LOG_DIR = "yes"`, `/var/log` is a symlink to a tmpfs: the logs are in RAM and cleared on reboot, and the upstream on-demand archive cleanup (`du -s /var/log`) does not see the files behind the symlink.
- As upstream, CONFIG_DB has no NTP server by default; chrony does not synchronize the clock until one is added with `config ntp add <server>` (and saved with `config save`). `systemd-timesyncd` does not start while chrony is installed, and chrony conflicts with the `ntp` package.
- monit (AGPL-3.0) is part of the host image, as upstream; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Project Status and Attribution

This is an independent Yocto/OpenEmbedded integration layer for selected SONiC components. It is **not an official SONiC distribution, release, certification, or endorsement**. SONiC and the names of upstream projects remain the property of their respective owners.

Copyright and license notices for upstream components are retained where applicable. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), [SOURCE_COMPLIANCE.md](SOURCE_COMPLIANCE.md), [PUBLIC_SOURCE_LIMITATIONS.md](PUBLIC_SOURCE_LIMITATIONS.md) and the [LICENSES](LICENSES/) directory before redistributing source or binary images.
