# SONiC OS Operations and Verification Manual

This manual applies to images built with this layer (`core-image-base` with SONiC). The platform data is the upstream Marvell `arm64-marvell_rd98DX35xx_cn9131-r0` platform with the `rd98DX35xx_cn9131` HwSKU. Manage the containers through systemd; do not replace a systemd unit with a manual `docker run`. The checks cover three levels: host services, Docker containers, and the supervisor programs and protocol functions inside each container.

Command blocks contain only ASCII characters, with comments in English, so that they can be pasted through a serial console. Explanations are outside the blocks.

Switching functions (syncd, the ASIC, port forwarding) need the vendor components (Vendor Components in [README.md](README.md)) and matching hardware. Without them, the image has no syncd container image and `syncd.service` fails; the ASIC, port and forwarding checks in this manual do not apply.

## 0. Build and Pre-Write Checks

Run these commands in the Yocto workspace; the build directory is `build`.

```bash
source poky/oe-init-build-env build

bitbake -e core-image-base | grep -E '^(MACHINE|IMAGE_FSTYPES)='
bitbake core-image-base
```

If the build fails, find the recipe named in the `bitbake` error, run `bitbake -c cleansstate <recipe>`, and build again.

Before writing the image, check that the rootfs contains the SONiC files and the Docker storage:

```bash
ROOTFS=$(ls -d build/tmp/work/*/core-image-base/1.0/rootfs | head -n 1)
echo "$ROOTFS"
find "$ROOTFS" \( -name copp-config.service -o -name copp-config.sh -o -name copp_cfg.j2 \) -print
find "$ROOTFS" \( -name init_cfg.json -o -name sonic_release -o -name nat.service -o -name sflow.service \) -print
ls -l "$ROOTFS/var/lib/docker/image/overlay2/repositories.json"
du -sh "$ROOTFS/var/lib/docker"
```

Expected: the first `find` lists 3 files and the second lists 4; `repositories.json` exists; `/var/lib/docker` is about 6 GB. This is the Docker storage with all SONiC images, unpacked at build time (section 8.4).

How the image is written depends on the BSP (wic, bmaptool and so on). The Docker storage makes the rootfs more than 6 GB larger than a plain `core-image-base`, so the target partition needs room for it. After boot, check `DATETIME` in `/etc/build` to confirm which build is running.

### 0.1 Platform Requirements (rd98DX35xx_cn9131 Hardware with the Vendor Components)

SONiC needs the kernel parameters from the upstream `installer.conf`, `default_hugepagesz=32M hugepages=4 pci=noaer` (`/usr/share/sonic/platform/installer.conf` in the image). The upstream installer writes them into the boot loader when it installs the image. This layer has no installer, so add them to the kernel command line through the BSP's boot loader. Section 3.4 explains why: libsai takes the DMA memory of the ASIC from hugepages, which must be 32 MiB.

```bash
cat /usr/share/sonic/platform/installer.conf
cat /proc/cmdline
grep -E 'HugePages_Total|Hugepagesize' /proc/meminfo    # expect 4 and 32768 kB
```

On U-Boot platforms, `fw_printenv` and `fw_setenv` from the platform package can change the U-Boot environment (`/etc/fw_env.config` is the upstream 913x file). First check that `fw_printenv` prints exactly what `printenv` prints in U-Boot; only then does `/etc/fw_env.config` match the board. Then append the parameters to the variable that sets `bootargs`, and keep a copy of the original value. If `fw_printenv` reports `Cannot read environment`, make the change in U-Boot instead.

The system MAC (`mac` in CONFIG_DB `DEVICE_METADATA|localhost`, the router MAC that orchagent gives the ASIC) is set on the first boot by the upstream `get_system_mac` (section 0.2). On this platform it uses the system EEPROM when `decode-syseeprom` can read one, and otherwise the MAC of eth0. On U-Boot platforms, eth0 usually gets its MAC from the U-Boot variable `ethaddr`. At boot, `rd98dx35xx-cn9131-init` from the platform package also writes `ethaddr` (read with `fw_printenv -n ethaddr`) to `switchMacAddress` in `profile.ini`. Before the first boot, make sure that `ethaddr` is the MAC of this device; if you change it after the first boot, regenerate the configuration as described in section 0.2.

```bash
decode-syseeprom
fw_printenv -n ethaddr
cat /sys/class/net/eth0/address
grep switchMacAddress /usr/share/sonic/platform/rd98DX35xx_cn9131/profile.ini
```

### 0.2 First-Boot config_db.json (config-setup)

As upstream, the image does not contain `/etc/sonic/config_db.json`; `config-setup.service` (upstream `config-setup boot`) creates it on the first boot:

1. `database` starts with no `config_db.json` to load.
2. `config-setup` runs the upstream `generate_config factory`, which first runs the hooks in `/etc/config-setup/factory-default-hooks.d`. `10-platform-factory-config` creates a configuration only if the platform ships `/usr/share/sonic/device/<platform>/<hwsku>/factory_config_db.json`, which this layer does not. When no hook writes a configuration, config-setup uses `default_sku` (`rd98DX35xx_cn9131 t1`) and runs `sonic-cfggen -H -k rd98DX35xx_cn9131 --preset t1`; `-H` adds `platform` and the `mac` from `get_system_mac`.
3. The result is loaded with `config reload /etc/sonic/config_db.json -y -n`, which includes YANG validation, and `CONFIG_DB_INITIALIZED` is set to `1`.

The upstream `t1` preset creates this configuration (54 ports, from the upstream `port_config.ini`):

- `DEVICE_METADATA|localhost`: `hostname` `sonic`, `type` `LeafRouter`, `bgp_asn` `65100`.
- Every port is a routed port with `admin_status` `up` and `mtu` `9100`, and has a /31 address: `Ethernet0` has `10.0.0.0/31`, `Ethernet1` has `10.0.0.2/31`, and so on up to `10.0.0.106/31` on `Ethernet53`.
- The peer address of each port (`10.0.0.1`, `10.0.0.3`, ...) has a `BGP_NEIGHBOR` entry: AS `65200` for `Ethernet0` to `Ethernet26`, and AS `64001`, `64002`, ... from `Ethernet27` on. Without peers these sessions do not come up, which is expected.
- `Loopback0` has `10.1.0.1/32`. There is no VLAN.

swss (through copp-config), pmon and the host configuration services start after config-setup. On later boots, `database` loads this file directly, and config-setup does not change it.

After the first boot, check:

```bash
journalctl -b -u config-setup --no-pager
jq -r .DEVICE_METADATA.localhost.mac /etc/sonic/config_db.json
cat /sys/class/net/eth0/address
sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' mac
sonic-db-cli CONFIG_DB GET CONFIG_DB_INITIALIZED
sonic-db-cli CONFIG_DB KEYS 'PORT|*' | wc -l
show ip interfaces
```

Expected: the journal has `No configuration detected, generating factory default configuration...` and `Reloading existing config db...`, and no `fails YANG validation` or `Aborted!`; the three MACs are the same; `CONFIG_DB_INITIALIZED` is `1`; there are `54` ports; `show ip interfaces` lists the /31 address of each port and `10.1.0.1/32` on `Loopback0`. Later boots do not log these two lines.

To return to the factory configuration, or after changing the MAC after the first boot (reboot first, so that eth0 has the new MAC), run the commands below. The saved configuration is overwritten:

```bash
config-setup factory
reboot
```

Upstream `reset-factory` also reboots after `config-setup factory`. After the reboot, `database` loads the new `config_db.json`.

`config-setup factory keep-basic` keeps the tables listed in `KEEP_BASIC_TABLES` in `/etc/config-setup/config-setup.conf` (`MGMT_PORT`, `MGMT_INTERFACE`, `MGMT_VRF_CONFIG`, `PASSW_HARDENING`) and resets everything else. To change only the MAC and keep the rest of the configuration:

```bash
sonic-db-cli CONFIG_DB HSET 'DEVICE_METADATA|localhost' mac "$(cat /sys/class/net/eth0/address)"
config save -y
reboot
```

`config reload <file>` validates the file against the YANG models first; if validation fails, nothing from the file is loaded, and the same applies to config-setup on the first boot. `config reload` without a file name does not validate. A BSP that ships its own `factory_config_db.json` must pass the same validation; for example, an interface in `MGMT_INTERFACE` must also be in `MGMT_PORT`.

## 1. Startup Scope

`/etc/sonic/generated_services.conf` (from `recipes-core/sonic-config-setup`) lists the SONiC units, and `systemd-sonic-generator` creates enable links from the `[Install]` section of each unit:

- the core services `database`, `bgp`, `swss`, `syncd`, `teamd`, `sysmgr`, `lldp`, `snmp` and `bmp`;
- the feature containers `pmon`, `eventd`, `dhcp_relay`, `radv`, `gnmi` and `mgmt-framework` (section 3.10);
- the oneshot units `config-setup` and `copp-config`;
- the host configuration services (section 8.6).

Except for `database`, the container units are the upstream `files/build_templates/*.service.j2` templates, rendered at build time, and they start as upstream:

- Units with an `[Install]` section start with `sonic.target`: `bgp`, `swss`, `syncd`, `teamd`, `sysmgr`, `bmp`, `eventd`, `dhcp_relay` and `radv` (`database` starts with `multi-user.target`). The upstream `bmp.service.j2` has no `[Install]` section, and the pinned upstream `init_cfg.json` has no bmp FEATURE, so featured would never start it; the layer adds `WantedBy=sonic.target`.
- The templates of `lldp`, `snmp`, `pmon`, `gnmi` and `mgmt-framework` have no `[Install]` section; featured starts them from the FEATURE table. `featured.timer` starts featured about 90 seconds after boot, and these five FEATUREs are `delayed=True`, so featured starts them once port initialization is done (`PortInitDone`), or 180 seconds after it starts if that never happens. These five containers therefore appear about 90 seconds or more after boot.

`nat` and `sflow` are in the list too, but their FEATURE state is disabled by default, and featured masks them about 90 seconds after boot (section 8.3). The `t1` preset sets `type` to `LeafRouter`, which makes the `dhcp_relay` FEATURE disabled as well (section 3.10). An image being packaged does not mean that a container should exist for it (section 4).

`SONIC_PRELOAD_ENABLE_LOWPRI` defaults to `1` (`conf/layer.conf`), which also puts the LOW priority images into the Docker storage of the image (`/var/lib/docker`): `pmon`, `eventd`, `auditd`, `bmp-watchdog` and `gnmi-watchdog`. `macsec` is not packaged (upstream does not install `docker-macsec` by default); `fpm-frr` is CRITICAL. Setting it to `0` saves about 1.4 GB in the rootfs; in that case also remove `pmon.service` and `eventd.service` from `generated_services.conf`, otherwise they wait 60 seconds for their image and fail.

## 2. Core Services at a Glance

```bash
systemctl is-active database bgp swss syncd teamd sysmgr lldp snmp bmp

docker ps -a --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}'

for c in database bgp swss syncd teamd sysmgr lldp snmp bmp; do
    printf '\n=== %s ===\n' "$c"
    docker exec "$c" supervisorctl status 2>&1 || true
done
```

How to read the output:

- systemd-managed services should be `active`, and their containers `Up`. During the first 90 seconds or so after boot, `lldp` and `snmp` are `inactive`, which is normal (featured starts them, section 1). `docker ps -a` also lists a `nat` container that is `Exited (0)`: as upstream, `nat.service` starts with `sonic.target`, and featured then stops and masks it because its FEATURE is `disabled` (section 8.3).
- In `supervisorctl status`, long-running daemons should be `RUNNING`.
- One-shot programs such as `start`, `waitfor_lldp_ready` and `dependent-startup` can be `EXITED` once their work is done; check that the daemons after them started.
- `FATAL`, repeated `BACKOFF`, a critical program missing from the list, or an exited container need a look at the container logs and the supervisor log.

Boot log of all core services:

```bash
journalctl -b -u database -u bgp -u swss -u syncd -u teamd -u sysmgr -u lldp -u snmp -u bmp --no-pager
```

### 2.1 CoPP Rendering (copp-config Oneshot)

`copp-config` is a oneshot systemd unit, not a container. After it succeeds, `systemctl is-active copp-config` returns `inactive`, which is normal. Before swss starts, it renders CONFIG_DB into `/etc/sonic/copp_cfg.json`. If rendering fails, the unit exits non-zero and swss does not start (swss has `Requires=copp-config.service`).

```bash
systemctl show -p Type -p Result -p ExecMainStatus copp-config
systemctl is-enabled copp-config
systemctl show -p After -p Requires -p BindsTo copp-config
systemctl show -p After -p Requires swss
systemctl list-dependencies sonic.target --no-pager | grep -E 'copp-config|swss'
grep -n copp /etc/sonic/generated_services.conf
```

Expected:

- `Type=oneshot`, `Result=success`, `ExecMainStatus=0`.
- `is-enabled` is `enabled-runtime`: `systemd-sonic-generator` creates the symlink under `/run` from `generated_services.conf`.
- copp-config has `sonic.target` in `After` and `BindsTo` and depends on `database.service`; swss has `copp-config.service` in `Requires` and `After`.
- `list-dependencies sonic.target` lists `copp-config.service` and `swss.service`: as in the upstream template, swss is `WantedBy=sonic.target`. The `Requires=` and `After=` on copp-config come from the layer drop-in `swss.service.d/copp-config.conf`, which `systemctl cat swss` shows.

Check the rendered file and the order in which swss starts:

```bash
ls -l /etc/sonic/copp_cfg.json
python3 -m json.tool /etc/sonic/copp_cfg.json >/dev/null && echo "JSON OK"
diff <(sonic-cfggen -d -t /usr/share/sonic/templates/copp_cfg.j2 | python3 -m json.tool) \
     <(python3 -m json.tool /etc/sonic/copp_cfg.json) && echo "copp_cfg.json matches CONFIG_DB"
docker exec swss ls -l /etc/sonic/copp_cfg.json
python3 -c 'import json; d=json.load(open("/etc/sonic/copp_cfg.json")); print("COPP_GROUP", len(d["COPP_GROUP"]), "COPP_TRAP", len(d["COPP_TRAP"]))'
journalctl -b -o short-monotonic -u copp-config -u swss --no-pager | grep -E 'Starting|Started|Finished|Failed'
journalctl -b -u copp-config --no-pager
docker logs swss 2>&1 | grep -i copp | tail -n 20
```

Expected:

- `copp_cfg.json` exists, parses as JSON, and matches what `sonic-cfggen -d` renders now.
- The swss container sees the same file (`/etc/sonic` is mounted read-only into swss).
- `copp_cfg.json` has 8 `COPP_GROUP` and 11 `COPP_TRAP` entries, as rendered from the `t1` preset and `init_cfg.json`. These are counts in the JSON file, not CONFIG_DB key counts; do not compare them with `KEYS` in CONFIG_DB.
- The first `Finished Update CoPP configuration` comes before `Starting SONiC swss container service`. copp-config may run again later, which is normal: it is a oneshot unit without `RemainAfterExit`, so it returns to inactive. When featured starts, it runs `systemctl start` for every enabled feature, and because swss has `Requires=copp-config.service`, copp-config runs again. Both runs render the same result, and the file is replaced atomically with a rename.
- The journal shows no rendering error, and the swss log has no error about a missing `copp_cfg.json`.

Rendering failure test (maintenance window only): the test removes the template temporarily, which also stops swss through `Requires`. Restore the template and start swss manually afterwards.

```bash
sudo cp -a /etc/sonic/copp_cfg.json /root/copp_cfg.json.bak
sudo mv /usr/share/sonic/templates/copp_cfg.j2 /root/copp_cfg.j2.bak

sudo systemctl restart copp-config
systemctl show -p Result -p ExecMainStatus copp-config
cmp /etc/sonic/copp_cfg.json /root/copp_cfg.json.bak && echo "old copp_cfg.json kept"
systemctl is-active swss

sudo mv /root/copp_cfg.j2.bak /usr/share/sonic/templates/copp_cfg.j2
sudo rm -f /root/copp_cfg.json.bak
sudo systemctl restart copp-config
sudo systemctl start swss
```

Expected: `Result=exit-code`, a non-zero `ExecMainStatus`, the old `copp_cfg.json` is kept (`old copp_cfg.json kept` is printed), and swss is not `active`. After the restore, copp-config succeeds and swss is `active` again; then repeat the checks in section 2.

ARP trap check (needs the vendor components; do it before the L3 tests): without CoPP, ARP packets do not reach the CPU and ARP resolution between hosts fails, which shows up as `Destination Host Unreachable` or timeouts.

```bash
sonic-db-cli APPL_DB HGETALL 'COPP_TABLE:queue4_group2'
for k in $(sonic-db-cli ASIC_DB KEYS '*SAI_OBJECT_TYPE_HOSTIF_TRAP:*'); do
  echo "== $k"
  sonic-db-cli ASIC_DB HGETALL "$k"
done
show arp
```

Expected: `trap_action` of `COPP_TABLE:queue4_group2` is `copy`. In the HOSTIF_TRAP output, the objects whose `SAI_HOSTIF_TRAP_ATTR_TRAP_TYPE` is `SAI_HOSTIF_TRAP_TYPE_ARP_REQUEST`, `SAI_HOSTIF_TRAP_TYPE_ARP_RESPONSE` or `SAI_HOSTIF_TRAP_TYPE_IPV6_NEIGHBOR_DISCOVERY` have `SAI_HOSTIF_TRAP_ATTR_PACKET_ACTION` set to `SAI_PACKET_ACTION_COPY`. `show arp` is empty until hosts have communicated, which is normal; during the L3 tests it shows the host MACs. If `COPP_TABLE` does not exist, copp-config did not take effect; go back to the start of this section and check `copp_cfg.json`.

### 2.2 Platform Directory Mount (/usr/share/sonic/platform)

swss, syncd, database and the generic containers mount the host's `/usr/share/sonic/platform` read-only, as upstream. `platform-init` and the HwSKU lookup in the containers depend on this mount.

Note: a container is created with `docker create` when its service starts for the first time, and an existing container does not pick up new mounts. To apply them after an upgrade, remove the old containers and restart the services:

```bash
systemctl stop swss syncd database
docker rm -f swss syncd database
systemctl start database swss syncd
```

Check:

```bash
for c in database swss syncd; do
  echo "== $c"
  docker inspect -f '{{range .Mounts}}{{if eq .Destination "/usr/share/sonic/platform"}}{{.Source}} -> {{.Destination}} rw={{.RW}}{{end}}{{end}}' "$c"
done
docker exec swss ls /usr/share/sonic/platform/
```

Expected: all three containers print `/usr/share/sonic/platform -> /usr/share/sonic/platform rw=false`, and `ls` in the container lists the platform directory (not empty). If the output is empty, the host symlink is broken; check that the `device/<platform>` directory that `ls -l /usr/share/sonic/platform` points to exists.

`/etc/fips/fips_enable` is deliberately not mounted: the layer does not create this file, and mounting a path that does not exist on the host makes Docker create a directory there, which breaks later writes by hostcfgd.

## 3. Default Containers One by One

These states in `supervisorctl status` are normal and are not faults:

- One-shot programs that are `EXITED`: `dependent-startup`, `start`, `waitfor_lldp_ready`, `swssconfig`, `wait_for_link`, `enable_counters`, and `restore_neighbors` in swss (which exits at once unless this is a warm reboot).
- `gearsyncd` (swss) and `bmp` (bmp) have `autostart=false` and `autorestart=false`; `EXITED` is normal.
- `zsocket` (bgp) is also a one-shot program.
- `flushdb` in database runs once about 5 minutes after boot (`sleep 300`, then it flushes the unused DBs) and is `EXITED` afterwards.

`dependent-startup` exits after all of its `dependent_startup` programs have started. If `dependent-startup` in swss stays `RUNNING` and `restore_neighbors` is `STOPPED Not started`, see section 6.

### 3.1 Database / Redis

```bash
systemctl is-active database
docker exec database supervisorctl status
redis-cli ping
python3 -m json.tool /var/run/redis/sonic-db/database_config.json >/dev/null
sonic-db-cli CONFIG_DB GET CONFIG_DB_INITIALIZED
```

Expected: Redis answers `PONG`, the runtime JSON parses, and `CONFIG_DB_INITIALIZED` is `1`. The database configuration that `j2` renders must not be empty. To test the template manually on a single-ASIC image, set `DEV=""` and `NAMESPACE_ID=""`.

### 3.2 BGP / FRR

```bash
docker exec bgp supervisorctl status
docker exec bgp vtysh -c 'show ip route'
docker exec bgp vtysh -c 'show ip bgp summary'
show ip route
```

Expected: the `bgp` container is `Up` and the FRR daemons are `RUNNING`. The host's `show ip route` calls FRR through the `bgp` container; if the container does not exist, the typical error is `No such container: bgp`. Without BGP peers, only connected and local routes are normal, and the 54 neighbors of the `t1` preset stay in `Active` or `Connect`.

When the bgp container starts, the upstream `bgpd.main.conf.j2` renders from CONFIG_DB `router bgp`, `bgp router-id` (`bgp_router_id` in `DEVICE_METADATA`, or else the Loopback0 address), and `network` statements for the Loopback0 /32 and for the IPv4 prefix of every VLAN SVI. After adding or changing a VLAN or Loopback0 address, run `config save -y` and then `sudo systemctl restart bgp` so that the new prefix is advertised (section 3.2.2). eBGP needs no route policy: the template has `no bgp ebgp-requires-policy`.

bgpcfgd in the bgp container turns `BGP_NEIGHBOR` entries into FRR configuration. Until all of the conditions below hold, a neighbor only waits in bgpcfgd: it does not appear in FRR, and the CLI reports no error (logs: section 6). The `t1` preset meets all of them:

- `DEVICE_METADATA|localhost` has `bgp_asn` (`65100`) and `type` (`LeafRouter`).
- `LOOPBACK_INTERFACE|Loopback0` exists (`t1` also sets `10.1.0.1/32`, which FRR uses as its router-id).
- At least one interface has an IP address.

bgpcfgd makes the Loopback0 address the source address that zebra uses when it installs BGP routes (`set src`).

### 3.2.1 L3 Ping Across Subnets (No BGP)

Two hosts in different subnets connect to different VLANs on the switch. The switch is the gateway on each VLAN SVI (`Vlan<id>`) and forwards between them with connected routes; BGP is only needed to exchange routes dynamically. The ports, VLANs and addresses below are examples; use subnets that do not overlap the management network:

| Device | Address / interface |
| --- | --- |
| SONiC switch | VLAN 100: `192.168.10.1/24`, member `Ethernet0` (untagged) |
| SONiC switch | VLAN 200: `192.168.20.1/24`, member `Ethernet1` (untagged) |
| Host A | Linux, `192.168.10.2/24`, on `Ethernet0` |
| Host B | Linux, `192.168.20.2/24`, on `Ethernet1` |

In the `t1` preset every port is a routed port, and a port with an IP address cannot join a VLAN (`Error: Ethernet0 is a router interface!`). Look up the addresses of the two ports with `show ip interfaces` and remove them; removing the last address of a port also deletes its `INTERFACE|<port>` entry. Before you add the SVI addresses, check the members with `show vlan brief`. If a member command reports an error, fix it first; otherwise the SVI address cannot reach the hosts:

```bash
show ip interfaces
sudo config interface ip remove Ethernet0 10.0.0.0/31
sudo config interface ip remove Ethernet1 10.0.0.2/31

sudo config vlan add 100
sudo config vlan add 200
sudo config vlan member add 100 Ethernet0 --untagged
sudo config vlan member add 200 Ethernet1 --untagged

# check: Ethernet0 only in VLAN 100, Ethernet1 only in VLAN 200
show vlan brief
sonic-db-cli CONFIG_DB KEYS 'VLAN_MEMBER|*'

sudo config interface ip add Vlan100 192.168.10.1/24
sudo config interface ip add Vlan200 192.168.20.1/24

show interfaces status Ethernet0
show interfaces status Ethernet1
show ip route 192.168.10.0/24
show ip route 192.168.20.0/24
show arp
```

The upstream swss `docker-init` adds `arp_update`, `ndppd` and `wait_for_link` only when a VLAN exists (section 3.3). They are added the next time the swss container starts, for example after `config save -y` and a reboot; this test does not need them.

Host configuration (replace `<iface_a>` and `<iface_b>` with the real interface names):

```bash
# Host A
sudo ip addr add 192.168.10.2/24 dev <iface_a>
sudo ip route add 192.168.20.0/24 via 192.168.10.1
ping -c 4 192.168.10.1

# Host B
sudo ip addr add 192.168.20.2/24 dev <iface_b>
sudo ip route add 192.168.10.0/24 via 192.168.20.1
```

Check:

```bash
# Host A
ping -c 4 192.168.20.2

# Host B, reverse direction
ping -c 4 192.168.10.2
```

Expected: `show vlan brief` shows the right members for VLAN 100 and 200; `show ip route` shows `C` (connected) routes; both directions succeed 4/4 with TTL `63` (one L3 hop). On a Windows host, add the route with `route add` as Administrator; Windows `ping` takes the count with `-n` (`-c` selects a routing compartment).

If it fails, check in this order:

- L2 membership: in `show vlan brief`, Ethernet0 must be only in VLAN 100 and Ethernet1 only in VLAN 200.
- ARP on the way out: can host A reach `192.168.10.1`, and do `show arp` and `ip neigh` on the host show the peer MAC? If the members are right and ARP still fails, check the CoPP ARP trap (end of section 2.1).
- Return path: host B needs a route back to `192.168.10.0/24`. If packets reach B but A still times out, the return route is almost always missing.
- Forwarding: on the switch, `ip -4 route get 192.168.20.2` should go through `Vlan200`.

Notes:

- `From <local IP> Destination Host Unreachable` comes from the host itself: its ARP request for the gateway got no reply. It is not a reply from the remote host. Check the L2 membership and `show arp` first.
- The Windows firewall answers pings only from the local subnet by default. With a Windows host A, host A can ping host B but host B gets no reply until host A allows ICMP echo from other subnets: as Administrator, `netsh advfirewall firewall add rule name="SONiC test ICMPv4" protocol=icmpv4:8,any dir=in action=allow`; remove it after the test with `netsh advfirewall firewall delete rule name="SONiC test ICMPv4"`.
- This test only proves end-to-end L3 reachability, not forwarding by the ASIC, because forwarding by the CPU also passes a ping. To prove hardware forwarding, check the ASIC counters (for example `show interfaces counters`) or the route and next-hop objects in `ASIC_DB`.

### 3.2.2 BGP Dynamic Routing (Switch AS 65100 <-> Host B FRR AS 65001)

The other end of the BGP session is a **BGP speaker**; this test uses FRR on host B (Linux). Host A does not run BGP; it only needs a static route or default gateway to the switch. Host B advertises a remote prefix, `10.99.0.0/24`. The switch learns it through BGP, and host A reaches it through the switch. Complete the VLAN and SVI setup of section 3.2.1 first.

| Device | Role | Address / interface |
| --- | --- | --- |
| SONiC switch | BGP AS 65100 (`t1` preset), router-id `10.1.0.1` (Loopback0) | VLAN 100 `192.168.10.1/24`; VLAN 200 `192.168.20.1/24` (peer interface) |
| Host A | End host, no BGP | `192.168.10.2/24`, static route `10.99.0.0/24` via `192.168.10.1` |
| Host B | BGP speaker (FRR), AS 65001, router-id `10.255.0.2` | `192.168.20.2/24`; advertises dummy `10.99.0.1/24` |

Switch: upstream sonic-utilities has no `config bgp` command that adds a neighbor, so write CONFIG_DB directly; the peer is host B, `192.168.20.2`. The FRR templates use only `asn`, `name`, and the optional `keepalive`, `holdtime` and `admin_status`; the source address follows from Vlan200. `local_addr` is optional: when it is set, bgpcfgd waits until that address exists on a local interface before it applies the neighbor, and it is not written into FRR.

The `network` statements for the VLAN SVI prefixes are rendered when the bgp container starts (section 3.2). After setting the SVI addresses, save the configuration and restart bgp, so that the switch advertises `192.168.10.0/24` and `192.168.20.0/24` to B. Restarting bgp drops and re-establishes the BGP sessions; it does not affect swss.

```bash
sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' bgp_asn
sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' type
sonic-db-cli CONFIG_DB KEYS 'LOOPBACK_INTERFACE|*'

sudo sonic-db-cli CONFIG_DB HSET 'BGP_NEIGHBOR|192.168.20.2' asn 65001 name hostB
sudo config save -y
sudo systemctl restart bgp

# After about 30 seconds (container start and bgpcfgd), FRR should have
# router bgp, the networks and the neighbor
docker exec bgp vtysh -c 'show running-config' | grep -E 'router bgp|network|neighbor 192.168.20.2'
```

The first three commands should print `65100`, `LeafRouter`, and the keys `LOOPBACK_INTERFACE|Loopback0` and `LOOPBACK_INTERFACE|Loopback0|10.1.0.1/32`.

Host B (Linux; install FRR and enable bgpd). Since FRR 8, eBGP requires a route policy by default; `no bgp ebgp-requires-policy` turns that off, as the switch template does:

```bash
sudo apt install -y frr
sudo sed -i 's/^bgpd=no/bgpd=yes/' /etc/frr/daemons
sudo systemctl restart frr

# remote network to advertise
sudo ip link add dummy10 type dummy
sudo ip addr add 10.99.0.1/24 dev dummy10
sudo ip link set dummy10 up

sudo vtysh -c 'conf t' \
  -c 'router bgp 65001' \
  -c 'bgp router-id 10.255.0.2' \
  -c 'no bgp ebgp-requires-policy' \
  -c 'no bgp default ipv4-unicast' \
  -c 'neighbor 192.168.20.1 remote-as 65100' \
  -c 'address-family ipv4 unicast' \
  -c 'neighbor 192.168.20.1 activate' \
  -c 'network 10.99.0.0/24' \
  -c 'exit-address-family' \
  -c 'end' -c 'write memory'
```

Host A:

```bash
sudo ip route add 10.99.0.0/24 via 192.168.10.1
```

Check. On the switch, neighbor `192.168.20.2` should be `Established` and have received routes; `10.99.0.0/24` should be a B (BGP) route with next hop `192.168.20.2` on `Vlan200`, and APPL_DB has the same next hop and ifname. The switch advertises Loopback0 and each SVI prefix with `network` statements, so host B learns `192.168.10.0/24` through BGP (next hop `192.168.20.1`). Delete the static route that section 3.2.1 added on B first, so that you can see that the route comes from BGP:

```bash
# Switch
show ip bgp summary
show ip bgp neighbors 192.168.20.2 advertised-routes
show ip route 10.99.0.0/24
sonic-db-cli APPL_DB HGETALL 'ROUTE_TABLE:10.99.0.0/24'
sonic-db-cli ASIC_DB KEYS '*SAI_OBJECT_TYPE_ROUTE_ENTRY*' | grep 10.99.0.0

# Host B: the route back to host A must come from BGP
sudo ip route del 192.168.10.0/24 via 192.168.20.1
sudo vtysh -c 'show ip bgp summary'
sudo vtysh -c 'show ip bgp 192.168.10.0/24'
ip route show 192.168.10.0/24

# Host A: end to end
ping -c 4 10.99.0.1

# Host B: back to host A
ping -I 192.168.20.2 -c 4 192.168.10.2
```

Expected: the BGP session between the switch and host B is `Established`; `advertised-routes` contains `10.1.0.1/32`, `192.168.10.0/24` and `192.168.20.0/24`; on the switch, `show ip route 10.99.0.0/24` is a BGP route; on host B, `192.168.10.0/24` is `via 192.168.20.1 proto bgp`; host A reaches `10.99.0.1` 4/4 with TTL `63`. If `sudo ip route del` reports `No such process`, B had no static route; ignore it.

Other notes:

- Each BGP speaker needs its own router-id. If two hosts both use AS 65001, the switch passes the routes of one to the other with AS 65001 in the path, and the receiving host rejects them (AS path loop).
- Disable a neighbor that you do not need with `sudo config bgp shutdown neighbor <IP>`, or delete it with `sudo config bgp remove neighbor <IP>`.

If it fails, check in this order:

- FRR has no `neighbor 192.168.20.2`: the bgpcfgd conditions are not met; see "BGP_NEIGHBOR is written, but FRR has no neighbor" in section 6.
- The session is not `Established`: on the switch, run `docker exec bgp vtysh -c 'show ip bgp neighbors 192.168.20.2'` and check that `asn` in `sonic-db-cli CONFIG_DB HGETALL 'BGP_NEIGHBOR|192.168.20.2'` is `65001`; on host B, run `ss -tnp | grep 179` and check that the firewall of B does not block TCP 179.
- The switch has no `router bgp`: check that `sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' bgp_asn` returns a value.
- The session is up but there is no `10.99.0.0/24`: on host B, check `ip addr show dummy10` and `sudo vtysh -c 'show ip bgp'`; a `network` statement needs a matching local route.
- B does not learn `192.168.10.0/24`: on the switch, `docker exec bgp vtysh -c 'show running-config' | grep network` should show a `network` line for `192.168.10.0/24`. If it does not, bgp was not restarted after the SVI address was set (see the switch setup above).
- The switch has the route but ping fails: does host B have a route back to `192.168.10.0/24`; does `ip route` on host A have `10.99.0.0/24`; does `ip -4 route get 10.99.0.1` on the switch go through `Vlan200`; does `show arp` have `192.168.20.2`?
- The switch has the BGP route but the ASIC does not: if `ASIC_DB` does not have it, `fpmsyncd` or orchagent did not program the route; check `docker logs swss` and `docker logs bgp`.

Note: a successful ping in this section still does not prove forwarding by the ASIC; see section 3.2.1.

After the test, restore the `t1` preset configuration (or return to the factory configuration as described in section 0.2):

```bash
sudo config bgp remove neighbor 192.168.20.2
sudo config interface ip remove Vlan100 192.168.10.1/24
sudo config interface ip remove Vlan200 192.168.20.1/24
sudo config vlan member del 100 Ethernet0
sudo config vlan member del 200 Ethernet1
sudo config vlan del 100
sudo config vlan del 200
sudo config interface ip add Ethernet0 10.0.0.0/31
sudo config interface ip add Ethernet1 10.0.0.2/31
sudo config save -y
```

### 3.3 SWSS / Orchagent

```bash
docker exec swss supervisorctl status
docker exec swss cat /proc/1/cmdline | tr '\0' ' '; echo
show interfaces status
```

Check that `orchagent`, `portsyncd` and the SWSS managers that the platform needs are running. `dependent-startup` and `restore_neighbors` are `EXITED`: `restore_neighbors` exits at once unless this is a warm reboot, and `dependent-startup` exits after it. The swss `docker-init` is the upstream file; it adds `arp_update` (`RUNNING`), `ndppd` and `wait_for_link` (one-shot, `EXITED`) only when a VLAN exists. The `t1` preset has no VLAN, so their absence is normal. PID 1 of the container should be supervisord: the second command prints `python3 /usr/local/bin/supervisord`. The Yocto `supervisord` script starts with `#!/usr/bin/env python3`, so `/proc/1/comm` shows `python3`, which is normal. `show interfaces status` should read the DB and list the HwSKU ports; a port that is `Oper down` may just have no cable and does not by itself mean an SWSS fault. If `vlanmgrd` or `vxlanmgrd` is `FATAL`, check the MAC in `DEVICE_METADATA|localhost`, kernel bridge VLAN support, and the container logs.

### 3.4 Syncd / ASIC

```bash
docker exec syncd supervisorctl status syncd
show platform summary
show interfaces status
grep -o -E 'default_hugepagesz=[^ ]*|hugepages=[^ ]*' /proc/cmdline
grep -E 'Hugepagesize|HugePages_(Total|Free)' /proc/meminfo
ls -l /dev/mvdma
modinfo -n mvcpss
journalctl -b -u syncd --no-pager | grep -i 'hugepage'
dmesg | grep -i -E 'mvpci|coherent'
```

`syncd` being `RUNNING` only proves that the process is alive; also check that the platform and ASIC information can be read and that the interface data exists. To verify DMA and forwarding, connect a neighbor device and pass traffic (end of this section).

As upstream, libsai takes the DMA memory of the ASIC from hugepages. `mvcpss.ko` contains only the PCI and interrupt drivers, as upstream builds it for this platform, so there is no `/dev/mvdma`. libsai allocates 32 MiB DMA blocks with `mmap(MAP_HUGETLB)` and assumes that each block is physically contiguous, so the hugepages must be 32 MiB. If they are not, `syncd.sh` does not start syncd, so that the ASIC cannot write to the wrong memory. Expected:

- `/proc/cmdline` has `default_hugepagesz=32M hugepages=4` (section 0.1).
- `Hugepagesize: 32768 kB`; `HugePages_Total` is at least `4`, and `HugePages_Free` drops after syncd initializes (libsai raises `nr_hugepages` itself when it needs more).
- `/dev/mvdma` does not exist; the path printed by `modinfo -n mvcpss` ends with `kernel/extra/mvcpss.ko`.
- The syncd journal has no `ERROR: hugepage size is ... kB`.
- `dmesg` has an `mvpci ... Probing to PCI device` line and no `Fail to allocate coherent memory`.

Check DMA with packets that pass through the CPU: the ASIC traps ARP and ICMP to the CPU, and the replies of the CPU go back through the ASIC, so both directions use DMA. In the `t1` preset `Ethernet0` has `10.0.0.0/31`; connect a Linux host to `Ethernet0` and give it the other address of that /31, `10.0.0.1` (`Oper` in `show interfaces status` should be `up`). The switch also tries to open the `t1` BGP session to `10.0.0.1`; the host answers with a TCP reset, which does not affect the test:

```bash
# Switch
show interfaces status Ethernet0
# Host (Linux)
sudo ip addr add 10.0.0.1/31 dev <iface>
ping -c 4 10.0.0.0
# Switch
show arp
ping -c 4 10.0.0.1
show interfaces counters -i Ethernet0
```

Expected: both directions succeed 4/4; `show arp` lists the MAC and port of the host; `RX_OK` and `TX_OK` in the counters increase. A successful ping to the switch's own address shows that DMA works in both directions. If it fails, keep the output of `dmesg` and `docker logs syncd`. For forwarding between subnets, see section 3.2.1.

### 3.5 Teamd

```bash
docker exec teamd supervisorctl status
sonic-db-cli STATE_DB KEYS 'LAG_TABLE|*'
```

Check that the configured daemons such as `teammgrd` and `teamsyncd` are `RUNNING`. Without a LAG configuration, STATE_DB has no LAG entries, which is normal; with a LAG configured, also check `show interfaces portchannel` and test the members and traffic with the neighbor.

Stop and restart (maintenance window): `systemctl stop teamd` runs the upstream `/usr/local/bin/teamd.sh stop`. On a normal stop, it calls `/usr/bin/teamd.sh stop`, which stops the container with `docker stop -t 60`: teamd removes its PortChannels after SIGTERM and gets up to 60 seconds, as upstream. Only for a warm or fast reboot does it first send `USR1` or `USR2` to teamd to save the state to restore after the reboot. As upstream, the swss service script watches the teamd container with `docker-wait-any`, so stopping teamd also restarts swss, together with syncd and the services that depend on swss (bgp, radv, teamd and others); all ports go down for one to two minutes.

```bash
docker exec teamd sh -c 'command -v teamdctl teamnl'
time sudo systemctl stop teamd
sudo systemctl start teamd
# about 2 minutes later
systemctl is-active swss syncd teamd bgp radv
docker exec teamd supervisorctl status
```

Expected: `teamdctl` and `teamnl` have paths (from `libteam-utils`). A stop usually takes a few seconds; if every stop takes close to 60 seconds, teamd does not exit after SIGTERM; check `docker logs teamd` and `/var/log/teamd.log`. About 2 minutes later the five services are `active`, and `teammgrd` and `teamsyncd` are `RUNNING`. While swss restarts, `docker exec teamd ...` can return `SHUTDOWN_STATE` or `is not running`; do not run other `config` commands until `show interfaces status` lists the ports again (for example, `config vrf add` is written to CONFIG_DB, but the kernel VRF is not created while vrfmgrd is down).

PortChannel test (the kernel needs the team driver, section 8.7). A port with an IP address cannot join a PortChannel (`Ethernet2 has ip address configured`), so first remove the address that the `t1` preset gives `Ethernet2`; the example uses `Ethernet2` without a cable. The `config portchannel member add` line must run; otherwise the PortChannel has no member, and the later `member del` reports `is not a member`. The last three lines restore the configuration:

```bash
sudo config interface ip remove Ethernet2 10.0.0.4/31
sudo config portchannel add PortChannel01
sudo config portchannel member add PortChannel01 Ethernet2
show interfaces portchannel
ip -d link show PortChannel01
docker exec teamd teamdctl PortChannel01 state
# restore
sudo config portchannel member del PortChannel01 Ethernet2
sudo config portchannel del PortChannel01
sudo config interface ip add Ethernet2 10.0.0.4/31
```

Expected: `show interfaces portchannel` lists `PortChannel01` with protocol `LACP(A)` and member `Ethernet2` (shown as `Ethernet2(D)` without an LACP peer); the details of `ip -d link show PortChannel01` include `team`; the runner in `teamdctl ... state` is `lacp`, and `Ethernet2` is listed. Without an LACP peer, the PortChannel is `Dw` and the member is not selected, which is normal; a traffic test needs LACP on the peer as well.

### 3.6 Sysmgr

```bash
docker exec sysmgr supervisorctl status
```

Check that long-running programs such as `rebootbackend` are `RUNNING`. Initialization programs such as `start` may exit normally. Do not use a reboot as a routine smoke test.

### 3.7 LLDP

```bash
docker exec lldp supervisorctl status
lldpcli show chassis
lldpcli show neighbors
```

`lldpd`, `lldp-syncd` and `lldpmgrd` should be `RUNNING`. Without a neighbor that sends LLDP, an empty neighbor list is expected. If `lldpmgrd` is `FATAL`, first check that `DEVICE_METADATA|localhost` has a non-empty `hostname`, then read the traceback and logs.

### 3.8 SNMP

```bash
docker exec snmp supervisorctl status
docker exec snmp snmpget -v2c -c public -t 2 -r 1 \
  127.0.0.1 .1.3.6.1.2.1.1.1.0
```

Expected: `snmpd` and `snmp-subagent` are `RUNNING`, and `sysDescr.0` returns the version string. `public` is the default read-only community of the upstream `snmp.yml`; if it was changed on the device, use the configured value.

`snmpd.conf` serves `sysDescr.0` through `/usr/share/snmp/sysDescr_pass.py`, which the image build installs into the snmp container, as the upstream `python3 -m sonic_ax_impl install` does. If the query returns `No Such Instance`, check the script and its data file:

```bash
docker exec snmp ls -l /usr/share/snmp/sysDescr_pass.py /etc/ssw/sysDescription
```

If `sysDescr_pass.py` is missing, the snmp container was created from an older image (a container is created only on its first start, section 3.10); remove the old container and start snmp again.

### 3.9 BMP / OpenBMP

```bash
docker exec bmp supervisorctl status
awk 'NR == 1 || ($2 ~ /:1388$/ && $4 == "0A")' /proc/net/tcp
show bmp tables
show bmp bgp-neighbor-table
```

`1388` is TCP port 5000 in hexadecimal; state `0A` means LISTEN. A listening BMP port only proves that the collector started, not that there is BMP data. To verify end to end, a BMP-speaking BGP router must connect to TCP port 5000 on this switch. With a client connected, `/proc/net/tcp` has an ESTABLISHED (`01`) entry for local port 5000, and only then does `show bmp bgp-neighbor-table` have peer data.

`show bmp tables` shows the three settings in CONFIG_DB `BMP|table`. The image does not create this entry (upstream `init_cfg.json.j2` does not either), so all three show `false`, which is also what bmpcfgd applies. Commands such as `config bmp enable bgp-neighbor-table` write `BMP|table`, and bmpcfgd then restarts `openbmpd`.

The local FRR adds `bmp connect 127.0.0.1 port 5000` to the bgpd configuration only when the FEATURE table has `bmp` or `frr_bmp` set to `enabled`. Upstream `init_cfg.json.j2` creates neither, so by default the local bgpd does not connect to openbmpd, and `docker exec bgp vtysh -c 'show running-config' | grep 'bmp targets'` prints nothing, as upstream.

`docker-bmp-watchdog` is a separate watchdog image, not the OpenBMP listener; the `openbmpd` listener runs in the `docker-sonic-bmp` container. If the host has no `ss`, use the `/proc/net/tcp` check above; the BMP container may not have `ss` either.

### 3.10 Feature Containers (pmon, eventd, dhcp_relay, radv, gnmi, mgmt-framework)

The units of these six containers are the upstream `*.service.j2` templates and start as section 1 describes: `eventd`, `dhcp_relay` and `radv` with `sonic.target`; `pmon`, `gnmi` and `mgmt-framework` from featured, about 90 seconds after boot. The container name is the unit name, not an upstream name such as `platform-monitor` or `sonic-gnmi`.

A container is created with `docker create` only on its first start and is reused afterwards. After upgrading an existing system (instead of writing a fresh image), remove the old containers so that new mounts and run options take effect:

```bash
for c in pmon eventd dhcp_relay radv gnmi mgmt-framework; do docker rm -f "$c" 2>/dev/null || true; done
```

Startup and state:

```bash
systemctl is-active pmon eventd dhcp_relay radv gnmi mgmt-framework
docker ps -a --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}'
show feature status
```

The `FEATURE` table shown by `show feature status` comes from `init_cfg.json`. `pmon`, `eventd`, `radv`, `gnmi` and `mgmt-framework` are `enabled`, so their units keep running. The state of `dhcp_relay` is a template that depends on `type` in `DEVICE_METADATA`, and it is `enabled` only for ToR types. With the `t1` preset (`LeafRouter`) it is `disabled`, as on an upstream T1 device: the generator starts the unit at boot, and about 90 seconds later featured renders the state, writes `disabled` back to the FEATURE table, and stops and masks the unit (as in section 8.3). `enabled` only means that the unit runs, not that the feature is configured.

Check the supervisor programs one by one:

```bash
for c in pmon eventd dhcp_relay radv gnmi mgmt-framework; do
    printf '\n=== %s ===\n' "$c"
    docker exec "$c" supervisorctl status 2>&1 || docker logs --tail 30 "$c" 2>&1
done
```

Expectations and notes:

- **pmon**: runs with `--privileged` and mounts `/host/reboot-cause` and `/usr/share/sonic/device/pddf` (read-only). Which daemons run, such as `xcvrd`, `thermalctld` and `psud`, depends on platform support. **On a Marvell platform without pddf, pmon may repeatedly go into `BACKOFF` or exit.** `StartLimitBurst=3` limits the retries; in that case check `journalctl -u pmon` and `docker logs pmon` first. The supervisord template runs the platform daemons from `/usr/local/bin`, where upstream installs them with pip; the image links each of them there to `/usr/bin`. `chassis_db_init` and `stormond` should start, and `supervisor-proc-exit-listener` is `RUNNING`.
- **eventd**: `docker logs eventd` should have no `FATAL`, and the eventd program should be `RUNNING`.
- **dhcp_relay**: disabled with the `t1` preset (see above). Relaying needs a ToR `type` and a configured `DHCP_RELAY` table; a running container alone does not mean that the relay works. `dhcprelayd` and `supervisor-proc-exit-listener` are `RUNNING` (`/usr/local/bin/dhcprelayd` is a symlink as well).
- **radv**: sends router advertisements only after IPv6 addresses and RA are configured on a VLAN.
- **gnmi**: needs D-Bus (mounted). Its translib loads the YANG models listed in `/usr/models/yang/models_list` and the CVL schema in `/usr/sbin/schema`, both from `sonic-mgmt-common`. Run a Capabilities request from a gNMI client to confirm that the service works.
- **mgmt-framework**: mounts `/var/platform` (created before the unit starts) and `/etc` (read-only, as `/host_etc`). `rest-server` is `RUNNING`, and `docker exec mgmt-framework curl -sk https://127.0.0.1/restconf/data/ietf-yang-library:modules-state/module-set-id` returns `{"ietf-yang-library:module-set-id":"1.0.0"}`. As upstream, without a `REST_SERVER|default` entry the REST server uses a self-signed certificate on TCP 443 and does not authenticate clients; the Swagger UI is at `https://<switch IP>/ui/`.

Stop and restart:

```bash
sudo systemctl restart pmon
docker ps --format '{{.Names}}\t{{.Status}}' | grep -E 'pmon|eventd|dhcp_relay|radv|gnmi|mgmt-framework'
```

## 4. Packaged Images That Do Not Start by Default

The image may also contain the feature-specific images below. A baseline check should not require a container with the same name to be `Up`; start and test them only after enabling the feature. The six feature containers of section 3.10 start by default and are not in this table.

| Container | Condition | How to verify |
| --- | --- | --- |
| `sflow` | sFlow collector/agent configured; FEATURE disabled by default | Section 8.9 |
| `nat` | NAT pools/rules configured; FEATURE disabled by default | Inactive by default (section 8.3); after enabling it, `docker exec nat supervisorctl status`, check the NAT counters and state, and verify the translation with test traffic (kernel requirements: section 8.5) |
| `mux` | MUX cable/mode configured; the layer has no `mux.service` yet | systemd cannot start it until a unit is added; then `docker exec mux supervisorctl status`, check the MUX state, and test active/standby switchover |
| `dash-ha` | DPU/DASH HA configured | `docker exec dash-ha supervisorctl status`, and check the peer/state synchronization |
| `bmp-watchdog`, `gnmi-watchdog`, auditd images | Platform/feature options; in the image (LOWPRI=1) but without a unit | No systemd unit starts them yet; add a unit and a wrapper when needed |
| `macsec` | Not packaged (upstream does not install it by default) | Nothing to verify; enabling it needs a unit, a wrapper and image packaging |

## 5. Routing / Redis Localhost Check

The host reaches Redis over loopback. If the standard rules are missing, `redis-cli` can return `Network is unreachable` even though `lo` has `127.0.0.1`.

```bash
ip -4 rule show
ip -6 rule show
ip -4 route get 127.0.0.1
redis-cli ping
```

On single-ASIC SONiC, `vrfmgrd` may move the local lookup to priority 1001 instead of 0. If there is no `lookup local` rule at all, restore it temporarily:

```bash
ip -4 rule show | grep -q 'lookup local' || ip -4 rule add priority 1001 lookup local
ip -6 rule show | grep -q 'lookup local' || ip -6 rule add priority 1001 lookup local
redis-cli ping
```

The networkd drop-in `ManageForeignRoutingPolicyRules=no` keeps the foreign policy rules that SONiC manages; otherwise networkd removes the policy rules it did not create when it configures eth0. `00-sonic-unmanaged.network` keeps the interfaces that SONiC creates out of networkd (section 8.5). Reboot once to confirm that the rules persist.

## 6. Logs and Failure Triage

```bash
journalctl -b -u database -u bgp -u swss -u syncd -u teamd -u sysmgr -u lldp -u snmp -u bmp --no-pager
docker logs --tail 100 <container>
docker exec <container> supervisorctl status
systemctl --failed --no-legend
show logging | tail -n 50
show logging orchagent | tail -n 20
```

Logs take the upstream path. The rsyslog in each container uses the upstream `docker-base-bookworm/etc/rsyslog.conf`: it writes no local file and forwards every message over UDP to the host rsyslog (the containers are created with `SYSLOG_TARGET_IP=127.0.0.1`, port 514), tagged `<container>#<program>`, for example `swss#orchagent`. `rsyslog-config.service` renders the host `/etc/rsyslog.conf` from the upstream `rsyslog.conf.j2` (which also applies `SYSLOG_SERVER` and the other syslog settings). `/etc/rsyslog.d/00-sonic.conf` writes the FRR messages to `/var/log/frr/zebra.log` and `/var/log/frr/bgpd.log` and the teamd messages to `/var/log/teamd.log`; everything else goes to `/var/log/syslog` (`99-default.conf`). As on Debian, journald forwards to rsyslog (drop-in `ForwardToSyslog=yes`), so the host service messages are in `/var/log/syslog` too. `show logging` reads `/var/log/syslog`. `docker logs` only has the stdout and stderr of a container; read the syslog messages of its daemons with `show logging` or in `/var/log/syslog`.

Common symptoms:

- `Up` in `docker ps` does not mean that every daemon in the container is healthy.
- Judge `EXITED` in `supervisorctl` by the program type: one-shot initialization programs may exit normally; long-running daemons should not stay `EXITED` or `FATAL`.
- For Redis or template JSON errors, first check that `/var/run/redis/sonic-db/database_config.json` exists, is not empty and parses; single-ASIC template rendering needs `DEV=""` and `NAMESPACE_ID=""`.
- Failed base image services in `systemctl --failed` that have nothing to do with the target hardware are not SONiC failures; check which package provides each failed unit.
- `docker ps` shows no containers, and `show` or `sonic-db-cli` reports `Unable to connect to redis`: the database container did not come up. Check `docker ps -a` and `docker logs --tail 50 database`. `ModuleNotFoundError: No module named '_yang'` means that the `python3-yang` extension module has the file name of the wrong architecture (libyang notes in section 8.5); then `sonic-cfggen` cannot run, the database container exits right after it starts, and no other container can start.
- After the first boot, `show interfaces status` lists no ports, and `sonic-db-cli CONFIG_DB KEYS 'PORT|*'` is empty: the `config_db.json` generated by config-setup was not loaded (section 0.2). Check `journalctl -b -u config-setup`. `fails YANG validation` means that the file failed YANG validation; config-setup still sets `CONFIG_DB_INITIALIZED=1`, as upstream does. Fix `/etc/sonic/config_db.json`, then run `config reload /etc/sonic/config_db.json -y`.
- The SONiC services start long after boot: check that `docker.service` does not wait for `network-online.target`, and that `/var/lib/docker` is not an empty directory mounted over the Docker storage (section 8.4).
- `docker images` is empty, or a container service logs `Image ... not available after 60s`: `/var/lib/docker` is mounted over, or the build did not put the Docker storage into the image. `findmnt /var/lib/docker` should print nothing, and `/var/lib/docker/image/overlay2/repositories.json` should exist (section 8.4). Without the vendor components, the syncd image does not exist by design.
- Data from the previous boot appears after a reboot (for example settings that were never saved with `config save`, or old entries in `show ip route` or `show arp`): the database container is reused across reboots, and if Redis persists data (`appendonly yes` or save points), it loads every DB of the previous boot when it starts. Check with section 8.4 that `appendonly` is `no` and `save` is empty.
- syncd does not start, and `journalctl -u syncd` has `ERROR: hugepage size is 2048 kB, libsai DMA needs 32768 kB`: the kernel command line lacks the hugepage parameters of the upstream `installer.conf`; see section 0.1.
- swss (or another FEATURE container) exits with code 0 and does not restart: upstream restarts it through `/etc/systemd/system/<feature>.service.d/auto_restart.conf` (`Restart=always`), which featured writes. Check that `featured.timer` is enabled and has fired (section 8.6), and that the file exists.
- `sonic-hostservice` restarts in a loop (its `restart counter` keeps growing): check that `/etc/dbus-1/system.d/org.sonic.hostservice.conf` exists. The system bus does not let a service own any name by default, and without this policy `sonic-host-server` cannot own `org.SONiC.HostService`.
- `Failed to start Update logrotate configuration` (`logrotate-config.service`) at boot: check that `/usr/share/sonic/templates/` has `on_demand_archived_log_clean_up.j2`, which `rsyslog.j2` pulls in with `{% include %}`; without it, `sonic-cfggen` reports `TemplateNotFound`. `systemctl status logrotate-config` should show `active (exited)`.
- `supervisorctl status` in swss has no `arp_update`, `ndppd` or `wait_for_link`: normal without a VLAN (section 3.3). With a VLAN, check that PID 1 of the container is supervisord and not a bash process that is still running `docker-init`.
- The console keeps printing `audit: type=1334 ... prog-id=... op=LOAD`, `type=1325 ... comm="iptables"` and `kauditd_printk_skb: N callbacks suppressed`: journald in systemd 255 defaults to `Audit=yes` and turns on kernel auditing at boot; without auditd to receive the records, the kernel prints each of them to the console. Check that `auditd` is `active` (section 8.6).
- After configuring a PortChannel, `show interfaces portchannel` does not list it and `ip link show PortChannel01` does not exist, or after `config vrf add` there is no `Vrf01` device: the kernel lacks the team or VRF driver (`modinfo team vrf` finds nothing). The kernel needs `sonic-features.cfg` (section 8.7).
- `dependent-startup` in swss stays `RUNNING`, and `restore_neighbors` is `STOPPED Not started`: check that the swss container has `/usr/bin/restore_neighbors.py`. When the command of a program does not exist, supervisor refuses to start it and its state never changes, so `dependent-startup` keeps waiting. Only warm reboot uses `restore_neighbors`; nothing else is affected.
- The version in `show version` and in the SNMP/LLDP sysDescr differs from `DATETIME` in `/etc/build`: every image build should write `build_version` in `sonic_version.yml` (sections 8.1 and 8.5).
- BGP_NEIGHBOR is written, but FRR has no neighbor (`docker exec bgp vtysh -c 'show running-config'` has no `neighbor <IP>`), and the CLI reported no error: the bgpcfgd conditions are not met, and the neighbor waits in bgpcfgd (conditions: section 3.2). bgpcfgd logs this only at debug level, so syslog shows no reason. Check directly: `sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' bgp_asn`, `sonic-db-cli CONFIG_DB HGET 'DEVICE_METADATA|localhost' type`, `sonic-db-cli CONFIG_DB KEYS 'LOOPBACK_INTERFACE|*'`, and `sonic-db-cli CONFIG_DB KEYS '*INTERFACE|*|*'` (at least one interface address is needed). If `type` or `Loopback0` is missing, add it with `sudo sonic-db-cli CONFIG_DB HSET 'DEVICE_METADATA|localhost' type <type>` or `sudo config loopback add Loopback0`; bgpcfgd applies the neighbor as soon as the conditions hold. Other bgpcfgd messages are in `docker exec bgp grep bgpcfgd /var/log/syslog`.
- `show ip interfaces` shows a Loopback0 address that `ip -4 addr show Loopback0` does not have; VLAN member ports are missing from `ip link show master Bridge`; or Ethernet or PortChannel interfaces have addresses that are not in CONFIG_DB: systemd-networkd has taken over SONiC interfaces (section 8.5). Their SETUP in `networkctl list` is then not `unmanaged`. Check that `/usr/lib/systemd/network/00-sonic-unmanaged.network` exists and sorts before every other network file that matches `Type=ether`.
- The BMP listener is in LISTEN but there is no peer data: first check whether a BMP client is connected; without a sender, empty tables are normal.
- SNMP returns `No Such Instance`: tell apart UDP/161 reachability, the community and view, and whether `sysDescr_pass.py` exists.
- After `systemctl stop bgp`, `systemctl is-active bgp` prints `failed`: as upstream, `bgp.service` runs `write_standby.py --shutdown bgp` after it stops, and that program exits 1 on a platform that is not a DualToR, so the unit is recorded as failed. `systemctl start bgp` or `config reload` makes it `active` again.
- `/var/log/syslog` does not exist: check that `rsyslog` is `active` and that the image does not contain `busybox-syslog` (section 8.5).
- `rest-server` in mgmt-framework is `FATAL`: read the reason with `grep 'mgmt-framework#rest-server' /var/log/syslog | tail`; `docker exec mgmt-framework ls /usr/sbin/rest_server /usr/sbin/schema /usr/models/yang/models_list` must list all three (section 8.5).
- syslog has `memory_checker ... does not exist on device` every minute: `docker info -f '{{.CgroupDriver}} {{.CgroupVersion}}'` should print `systemd 2`, and `ls -d /sys/fs/cgroup/system.slice/docker-*.scope` should list the containers (section 8.5).
- The Iface column of `show arp` is `-`: nbrshow finds the port from the FDB entries in ASIC_DB; `show mac` should list the host MAC. If the FDB entry aged out, ping again and repeat.
- A serial console prints `timed out waiting for input: auto-logout` after being idle: as upstream, serial consoles log out after 15 idle minutes (`serial-config` renders `/etc/profile.d/tmout-env.sh` from `SERIAL_CONSOLE|POLICIES`). To change it, run `sudo config serial_console inactivity-timeout <minutes>` (`0` disables it), `sudo config save -y` and `sudo systemctl restart serial-config`, then log in again.

## 7. Restart Smoke Test

Run this only in a maintenance window; restarting database affects the other SONiC services.

```bash
systemctl restart database
systemctl is-active database bgp swss syncd teamd sysmgr lldp snmp bmp
redis-cli ping
for c in database bgp swss syncd teamd sysmgr lldp snmp bmp; do
    docker inspect -f '{{.Name}} {{.State.Status}}' "$c" 2>/dev/null || true
done
```

After the restart, repeat the copp-config checks of section 2.1 and the supervisor and function tests of section 3; do not judge recovery from `docker ps` alone.

`config reload` test (also only in a maintenance window). Upstream `config reload` runs `systemctl stop sonic.target`, reloads CONFIG_DB from `/etc/sonic/config_db.json`, and then runs `systemctl restart sonic.target`. Every container unit is `BindsTo=sonic.target`, so all of them stop and start again:

```bash
sudo config reload -y
systemctl is-active swss syncd bgp teamd sysmgr bmp radv eventd dhcp_relay
docker ps --format '{{.Names}}\t{{.Status}}'
# about 3 minutes later (featured starts the delayed features)
systemctl is-active lldp snmp pmon gnmi mgmt-framework
```

Expected: the first group is `active` when the reload finishes, and `docker ps` shows that the containers have just started (`Up` for seconds). featured restarts with `sonic.target` and waits for port initialization again, so the second group becomes `active` only after that, within about 3 minutes. On the restart, the upstream `swss.sh` clears APPL_DB, ASIC_DB, COUNTERS_DB and the other runtime DBs and restarts syncd and the dependent bgp, teamd and radv. systemd waits up to 90 seconds for each unit to stop (section 8.5).

## 8. Upstream Alignment Checks

After building and writing a new image, run this section in order. The expected values are derived from the layer contents; the real output takes precedence. When they differ, keep the output before drawing conclusions.

### 8.1 Configuration and Platform Files

```bash
ls -l /etc/sonic/init_cfg.json /etc/sonic/sonic_release /etc/sonic/fast-reboot_order /etc/sonic/warm-reboot_order /etc/sonic/swss_dependent /etc/sonic/sonic-environment
md5sum /etc/sonic/init_cfg.json
cat /etc/sonic/sonic-environment
ls /usr/share/sonic/device/arm64-marvell_rd98DX35xx_cn9131-r0/rd98DX35xx_cn9131/
sonic-db-cli CONFIG_DB KEYS 'PORT|*' | wc -l
grep DATETIME /etc/build
show version | grep 'SONiC Software Version'
```

Expected: the md5 of `init_cfg.json` is `aa7595f5944e6d10fa07e833b9dc8541`; `sonic-environment` has `PLATFORM=arm64-marvell_rd98DX35xx_cn9131-r0`, `HWSKU=rd98DX35xx_cn9131` and `ASIC_TYPE=marvell-prestera`; the HwSKU directory has `port_config.ini`, `profile.ini`, `sai.profile`, `ASK-*.xml`, `SAI-*.xml`, `buffers*.j2` and `qos.json.j2`, all identical to upstream; there are `54` ports; the version in `show version` is `SONiC.<DISTRO>-<DISTRO_VERSION>-<DATETIME>` (`SONIC_BUILD_VERSION`) and ends with the `DATETIME` of `/etc/build`.

### 8.2 913x Modules and sysctl

`marvell.conf` comes from the platform package and exists only with the vendor components.

```bash
cat /etc/modules-load.d/marvell.conf
lsmod | grep -E 'eeprom|mvcpss|psample'
journalctl -b -u systemd-modules-load --no-pager | grep -i 'failed'
ls /etc/sysctl.d/
sysctl net.ipv4.conf.all.forwarding net.ipv6.conf.all.forwarding
sysctl net.ipv4.neigh.default.gc_thresh3
sysctl net.ipv4.ip_local_port_range
systemctl is-active systemd-sysctl
```

Expected: `marvell.conf` lists `eeprom`, `mvcpss` and `psample`; `lsmod` shows all three; `systemd-modules-load` reports no `Failed to find module`. `eeprom` (the legacy driver) and `psample` come from the kernel fragment of the layer (section 8.7); `psample` is the genetlink channel that carries sampled sFlow packets to hsflowd. `/etc/sysctl.d/` has `sysctl-net.conf`, and with the vendor components also the platform's `98-sysctl.conf`. Both forwarding values are `1` (set by the upstream `sysctl-net.conf`). `gc_thresh3` is `4096`: `sysctl-net.conf` is applied after `98-sysctl.conf` and overrides it. `ip_local_port_range` is `32768` and `50001` separated by a tab, and `systemd-sysctl` is `active`.

### 8.3 NAT / sFlow (FEATURE Disabled by Default)

```bash
show feature status nat
show feature status sflow
systemctl is-active featured
systemctl is-enabled nat sflow
systemctl is-active nat sflow
```

Expected: both FEATURE states are `disabled`; `featured` is `active`; `is-enabled` is `masked` for both, and `is-active` is `inactive`. `nat.service` has `WantedBy=sonic.target`, so systemd-sonic-generator starts it at boot first. `featured.timer` starts featured about 90 seconds after boot, and featured stops, disables and masks the disabled features according to the FEATURE table (as upstream). The mask is stored in `/etc/systemd/system`, so later boots do not start them. If featured is `active` but `nat` is still `active`, check `journalctl -u featured`. With the `t1` preset, the same applies to `dhcp_relay` (section 3.10).

### 8.4 Docker Images and Storage

```bash
docker images --format '{{.Repository}}:{{.Tag}}' | sort
docker info --format '{{.Driver}} {{.DockerRootDir}}'
findmnt /var/lib/docker
df -h /
systemctl show -p After -p Wants -p ExecStartPre -p ExecStart docker
ip -4 addr show docker0
docker ps -a --format '{{.Names}} {{.CreatedAt}}'
docker exec database redis-cli -p 6379 CONFIG GET appendonly
docker exec database redis-cli -p 6379 CONFIG GET save
```

Expected:

- The images include `fpm-frr` (CRITICAL) and not `macsec`; with the vendor components there is also `syncd-mrvl-prestera`.
- `overlay2 /var/lib/docker`; `findmnt` prints nothing, which means that `/var/lib/docker` is on the rootfs and is not a tmpfs. The Docker storage was put there at build time (section 8.5), so nothing is unpacked at boot.
- `After` and `Wants` do not contain `network-online.target`; `ExecStartPre` is empty; `ExecStart` contains `--bip=240.127.1.1/24 --iptables=false --ipv6=true`.
- docker0 has `240.127.1.1/24` (the upstream value), not the Docker default `172.17.0.1/16`.
- The first boot after writing the image creates the containers; later boots reuse them (`docker start`), so `CreatedAt` does not change, as upstream.
- `appendonly` is `no` and `save` is empty: Redis keeps no data on disk, so the reused database container starts with empty DBs on every boot, as upstream (section 8.5).

### 8.5 Differences from Upstream

Intended differences and porting notes:

- As upstream, `config-setup` creates `config_db.json` on the first boot (section 0.2); the image does not contain it. `config-setup` and `config-setup.conf` come straight from the upstream checkout. `config-setup.service` is the upstream template without `config-topology.service`, because this platform has no `plugins/config-topology.sh` and that unit depends on database-chassis. `run-parts` is the debianutils version: busybox `run-parts` has no `--list`, so config-setup would skip every hook.
- The factory-default hook `10-platform-factory-config` is an extension point added by the layer. When a platform ships `<hwsku>/factory_config_db.json`, the hook creates `config_db.json` from it with `sonic-cfggen -H -k <hwsku> -j <file>` instead of the `default_sku` preset, and keeps `KEEP_BASIC_TABLES` for `factory keep-basic`. This layer does not ship a `factory_config_db.json`, so the upstream `t1` preset is used.
- At boot, `rd98dx35xx-cn9131-init` from the platform package reads the U-Boot `ethaddr` with `fw_printenv -n ethaddr` and writes it to `switchMacAddress` in `profile.ini` (upstream behavior; the upstream file has the placeholder `00:01:02:03:04:05`). If it cannot read the variable, it writes an empty value. Upstream `build_debian.sh` installs `libubootenv-tool` on arm64; likewise, the platform package pulls in `libubootenv-bin` (`fw_printenv` and `fw_setenv`), and `/etc/fw_env.config` is the upstream 913x file.
- The build SRCREVs are pinned in `conf/layer.conf`; AUTOREV is not used. They are the submodule commits of `SONIC_UPSTREAM_REV`, each checked to be reachable from the branch of its recipe.
- `sonic-libyang` has no SRCREV: it uses the Debian source `libyang_1.0.184-2` that upstream `src/libyang1/Makefile` names (pinned by SHA256), with the two Debian patches (`0001-pybuild`, `0002-swigpy37`) and the upstream `_FILE_OFFSET_BITS` setting. It produces `libyang.so.1`, the plugin directory `libyang1/`, `libyang-cpp1` and `python3-yang`. There are two differences from upstream. (1) SOVERSION stays 1, where upstream sets 2: SOVERSION 2 gives the same SONAME as the OE libyang 2.x (`libyang.so.2`), which `sonic-frr` depends on and which `sonic-config-engine-bookworm.inc` also installs in most containers, so the two would conflict. (2) The Python bindings stay enabled, where upstream Debian disables them, because the users of `python3-yang` need them.
- `sonic-libyang` builds the Python bindings with `python3targetconfig`, so the extension module has the name for the target (for example `_yang.cpython-312-aarch64-linux-gnu.so`). The Debian pybuild patch asks the build Python for `EXT_SUFFIX` and the header path; without this class it gets the `x86_64` name of the build host, `import yang` fails on the target, and so does `sonic-cfggen` (section 6).
- As upstream, the `sonic-host-services` units start their scripts from `/usr/local/bin/<script>`, where pip installs them on Debian. Yocto installs the scripts in `/usr/bin`, so the recipe creates matching symlinks in `/usr/local/bin`.
- `sysctl-net.conf` is installed without the quotes around values (`ip_local_port_range`). The upstream augtool merge into `/etc/sysctl.conf` drops the quotes; systemd-sysctl keeps them, the kernel rejects the quoted value, and `systemd-sysctl.service` fails.
- The containers are packaged at build time with `docker:25.0.5` (`SONIC_DOCKERD_IMAGE ?=` in `core-image-base.bbappend`; it can be overridden in `local.conf`). The docker-moby on the target is 25.0.x, and Docker Hub does not always publish a matching official tag.
- `mrvl-prestera-mvcpss` builds `mvcpss.ko` from the upstream `platform/marvell-prestera/mrvl-prestera/drivers/generic` with the sub-drivers that the upstream `sonic-platform-marvell` `debian/rules` selects for rd98dx35xx_cn9131 (`CONFIG_KM_MVPCI=y CONFIG_KM_MVINT=y`: no DMA, MBUS or ETH driver), and installs it in `kernel/extra/`. The upstream interrupt driver reuses its IRQ slot when syncd restarts and releases the MSI properly.
- The kernel parameters are those of the upstream `installer.conf`, `default_hugepagesz=32M hugepages=4 pci=noaer` (section 0.1). `pci=noaer` turns off AER reporting for every PCIe device, as upstream.
- The kernel is `linux-yocto`. `recipes-kernel/linux/files/sonic-features.cfg` adds the options that SONiC features use and that its default configuration leaves off, with the values of the Debian 6.1 kernel configuration that upstream uses: team (PortChannel), VRF (with `NET_L3_MASTER_DEV`), psample and tc sample (sFlow), ebtables, MACsec, MPLS, SRv6, multicast routing (FRR pimd), the iptables `limit` and `physdev` matches, the `NOTRACK` target that caclmgrd uses, hugetlbfs for the Marvell SAI DMA buffers, and the legacy `eeprom` driver. Upstream also carries a full cone NAT kernel patch (`Support-for-fullcone-nat.patch`), which the layer does not port. The NAT feature is disabled by default; before enabling it, port that patch and the matching upstream iptables changes, and enable `CONFIG_NF_CONNTRACK_EVENTS`, because `natsyncd` listens to conntrack events.
- As upstream, `ebtables-restore` loads `/etc/ebtables.filter.cfg` (upstream `files/image_config/ebtables`) after database starts. The kernel bridge then does not forward ARP, bridge group address and multicast/broadcast frames, which the ASIC has already forwarded, so the CPU does not send a second copy. The ebtables tools come from the meta-networking `ebtables` recipe; the bbappend of the layer adds the Debian names `ebtables-restore` and `ebtables-save`, which point to the legacy tools.
- As upstream `data/debian/install` does, `sonic-host-services` installs the D-Bus policy (`/etc/dbus-1/system.d/org.sonic.hostservice.conf`) and the AAA templates. It also installs the `featured`, `hostcfgd` and `aaastatsd` timers. Upstream enables all three; this layer enables only `featured.timer`. `hostcfgd` rewrites the PAM/AAA configuration (which affects login), and `aaastatsd` depends on hostcfgd, so both are installed but not enabled. Until hostcfgd is enabled, the settings that hostcfgd applies, such as `config aaa`, `config tacacs` and `config radius`, have no effect.
- `sonic-utilities` carries the sonic-utilities PR #4709 change, which upstream has not merged yet (`files/0001-show-bmp-tables-handle-missing-BMP-config.patch`): without `BMP|table`, `show bmp tables` fails with `KeyError: 'table'`. Drop the patch when the pinned sonic-utilities contains the fix.
- `docker-init.j2` of swss is identical to upstream.
- logrotate follows upstream. The host installs `logrotate` (OE recipe); `logrotate-config.service` renders `/etc/logrotate.d/rsyslog` from `rsyslog.j2` and `on_demand_archived_log_clean_up.j2`; `logrotate.timer.d/timerOverride.conf` runs the rotation every 10 minutes; `logrotate.service.d/logrotateOverride.conf` keeps the state file in `/dev/shm/logrotate/` (the directory comes from `tmpfiles.d/tmpfs-logrotate.conf`). After rotating `/var/log/swss/*.rec`, logrotate sends SIGHUP to orchagent. The other Debian package configurations that upstream overrides (`logrotate.d/apt`, `dpkg`, `alternatives`, `monit`, `btmp`, `wtmp`) are not installed; `btmp` and `wtmp` use the OE logrotate versions.
- poky defaults to `VOLATILE_LOG_DIR = "yes"`, which makes `/var/log` a symlink to the tmpfs `/var/volatile/log`: the logs are in RAM and are lost at reboot (upstream keeps `/var/log` in flash). `du -s /var/log` and `find /var/log` in the upstream cleanup script do not follow the symlink, and `du` always reports 0, so the cleanup of old files when space runs low never deletes anything; rotation and compression themselves work.
- As upstream `build_debian.sh` does, the host installs auditd (the `auditd` package of the meta-oe `audit` recipe) and `auditd.service.d/log-directory.conf`. The kernel audit records that journald turns on are written by auditd to `/var/log/audit/audit.log` (auditd rotates 5 files of 8 MB by default) instead of being printed to the console.
- As upstream `debian/swss.install` does, `sonic-swss` installs three more files. `/usr/bin/restore_neighbors.py` is a dependent-startup program of the swss container that restores neighbors after a warm reboot; the `pyroute2`, `netifaces` and `scapy` modules it needs are in the container (section 6). The bgp container runs `/usr/bin/bgp_eoiu_marker.py` only when `bgp_eoiu` is enabled in `WARM_RESTART|bgp`; it is a Python 2 program, which does not run upstream either. `/etc/swss/config.d/netbouncer.json` is an example that `swssconfig.sh` does not load.
- `python3-cryptography` needs the OpenSSL legacy provider when it loads its OpenSSL bindings, and raises `RuntimeError: OpenSSL 3.0's legacy provider failed to load` without it. The Debian `libssl3` used by the upstream containers contains the provider. OE splits it into `openssl-ossl-module-legacy`, which `libcrypto` only recommends, and the container images set `NO_RECOMMENDATIONS = "1"`, so recommendations are not installed. `python3-cryptography_%.bbappend` in the layer makes the provider a runtime dependency. `restore_neighbors.py` in swss uses it through scapy; without it, scapy leaves a dozen tracebacks in syslog every time swss starts.
- `sonic-version-config` renders `/etc/sonic/sonic_version.yml` from the upstream template. `core-image-base.bbappend` writes `build_version` (`SONIC_BUILD_VERSION`, by default `<DISTRO>-<DISTRO_VERSION>-<DATETIME>`) and `build_date` for every image build, so they match `DATETIME` in `/etc/build`; upstream `build_debian.sh` also generates the file for every image. `kernel_version` is `yocto` and `debian_version` is `12`; these are fixed values of the recipe.
- `sonic-frr` is built with `--enable-multipath=514`, as the upstream sonic-frr patch `0016` sets it in `debian/rules`. `maximum_paths` in the upstream `constants.yml` is also 514, and the FRR template renders `maximum-paths 514`; if the FRR multipath limit is lower, bgpd rejects these lines.
- poky's `80-wired.network` (systemd-conf) matches every Ethernet-type link with `Type=ether` and enables DHCP on it. The Ethernet TAP interfaces that SAI creates, the PortChannel devices of teamd, the Loopback devices of intfmgrd and the `dummy` device of vlanmgrd (both are dummy devices), and the VRF devices have no udev `DEVTYPE`, so networkd treats them as `ether` and takes them over. It then runs DHCP and IPv6 router solicitation on them and removes their bridge or team master. Every time it configures these interfaces (after udev initialization, on `networkctl reconfigure`, when networkd restarts), it also deletes the addresses and routes that it did not create, for example the Loopback0 address and the `proto bgp` routes. Upstream SONiC does not use systemd-networkd. The layer installs `/usr/lib/systemd/network/00-sonic-unmanaged.network`, which matches the interfaces that SONiC creates by name (`Ethernet*`, `PortChannel*`, `Vlan*`, `Bridge`, `dummy`, `Loopback*`, `Vrf*`) and sets `Unmanaged=yes`. networkd uses the first matching file, so this file must sort before every other file that matches `Type=ether`. eth0 stays under networkd.
- The Docker storage is built into `/var/lib/docker` of the rootfs. An upstream image carries `dockerfs.tar.gz`, which the installer unpacks to disk, so dockerd uses it directly at boot. A Yocto image is written to the disk as a whole, without an installation step, so the build unpacks the storage instead (`sonic_install_docker_storage` in `core-image-base.bbappend`). The containers are kept across reboots, as upstream. The Docker storage takes about 6 GB.
- `/etc/systemd/system/docker.service.d/docker.service.conf` configures dockerd as the upstream `files/docker/docker.service.conf` does: `--storage-driver=overlay2 --bip=240.127.1.1/24 --iptables=false --ipv6=true --fixed-cidr-v6=fd00::/80`, and `GODEBUG=netdns=cgo`. The difference from upstream: upstream uses `-H unix://`, while here `docker.socket` starts dockerd, so `-H fd://` and `--containerd=/run/containerd/containerd.sock` stay. With the Docker defaults, docker0 has `172.17.0.1/16`, and dockerd creates iptables rules and loads `br_netfilter`, so the packets that the kernel `Bridge` forwards also pass through iptables. With `--iptables=false`, containers that do not use the host network have no NAT and cannot reach outside networks; all SONiC containers use the host network.
- SONiC does not wait for `network-online.target`. The upstream `database.service` has no such dependency, and the upstream image also disables `systemd-networkd-wait-online` and brings eth0 up without waiting for DHCP, so `After=network-online.target` in `docker.service` causes no delay there. With wait-online enabled, the target waits until its 120 second timeout when a managed link, such as an eth0 without a cable, has no carrier. The layer removes the dependency from `database.service`, and `docker-moby_%.bbappend` removes it from `After=` and `Wants=` of `docker.service`; other services that depend on it are not changed.
- The container images keep the `.pyc` files that their packages ship. The upstream Debian packages compile the bytecode when they are installed (upstream only deletes `__pycache__` in docker-snmp at build time). Without the `.pyc` files, the Python programs of every container compile their modules again when the container is first started: for example, `import bgpcfgd.main` took about 0.6 seconds with `.pyc` files and about 2.7 seconds without them on a CN9131 system. Each image grows by about 25 to 35 MB, about 0.7 GB in total. The packages of a few modules (for example `dash_api`) ship no `.pyc` files; they are compiled on first use and stay in the container.
- As upstream, the Redis of the database container keeps no data on disk: `save ""`, `appendonly no`, and also `syslog-enabled no`. Upstream changes the Debian `redis.conf` with `sed` in its Dockerfile (Debian's default is already `appendonly no`). `patch_redis_conf` in the layer applies the same `sed` edits, but the OE `redis.conf` has save points, `appendonly yes` and `syslog-enabled yes`, which those edits do not touch, so it sets the three values explicitly and checks the result at build time. The database container is reused across reboots; if Redis persisted data, it would load every DB of the previous boot when it starts, and it would keep writing the AOF to disk.

- The container units are rendered at build time from the upstream `files/build_templates/*.service.j2` templates (`sonic-container-services` renders them with jinja2, with `multi_instance=false` and `sonic_asic_platform=marvell-prestera`), and their control scripts are the upstream `files/scripts/*.sh`, installed in `/usr/local/bin`. `/usr/bin/<service>.sh` is the layer script that creates and starts the container, the single-ASIC equivalent of what the upstream `docker_image_ctl.j2` generates; its `docker create` options are the upstream ones (`--net=host`, the hwsku and platform directory mounts, the `NAMESPACE_*` and `SYSLOG_TARGET_IP` environment variables, and the run options of `rules/docker-*.mk`). Differences from upstream: (1) the upstream `bmp.service.j2` has no `[Install]` section, and the pinned upstream `init_cfg.json` has no bmp FEATURE, so featured never starts it; the layer adds `WantedBy=sonic.target`, and the build fails if upstream adds an `[Install]` section later. (2) The layer drop-in `swss.service.d/copp-config.conf` adds `Requires=` and `After=copp-config.service` to swss (section 2.1). (3) Every container unit has the drop-in `sonic-timeout-stop.conf` (`TimeoutStopSec=90s`). The upstream units rely on the Debian default stop timeout of 90 seconds; a base image may lower `DefaultTimeoutStopSec`, and systemd then kills a container before syncd has shut down or teamd has sent its last LACP frames.
- As upstream, `bgp.service` runs `write_standby.py --shutdown bgp` after it stops. That program exits 1 on a platform that is not a DualToR, so bgp is `failed` after `systemctl stop bgp` (section 6).
- Logs follow upstream (section 6). The container rsyslog uses the upstream `docker-base-bookworm/etc` files `rsyslog.conf`, `rsyslog.d/supervisor.conf` and `supervisor/supervisord.conf`; it forwards everything to the host, and the container only gets the `$WorkDirectory` `/var/spool/rsyslog`. As upstream, the host runs rsyslog instead of the busybox syslogd (`PACKAGE_EXCLUDE` removes `busybox-syslog`, which `packagegroup-core-boot` recommends). `rsyslog_%.bbappend` follows the upstream `build_debian.sh`: `ExecStart` becomes `rsyslogd -n` (without `-iNONE`, because logrotate and monit use `/var/run/rsyslogd.pid`), the OE unit no longer depends on `network-online.target` (the Debian unit does not), the OE `logrotate.d/logrotate.rsyslog` is removed (`/var/log/syslog` is rotated by the `/etc/logrotate.d/rsyslog` that `logrotate-config` generates), and `/var/spool/rsyslog` is created. `rsyslog-config.service` is in `generated_services.conf`. `rsyslog.d/00-sonic.conf` is rendered at build time as upstream does, and `99-default.conf` and the `*.json` files are installed as upstream. Upstream also turns bgpd syslog messages into `sonic-events-bgp` events through `rsyslog_plugin` (omprog); the host sonic-rsyslog-plugin is not ported, so `00-sonic.conf` is rendered with `include_system_eventd=n`. journald: upstream replaces the Debian `journald.conf` with its own (`SystemMaxUse=50M`, `RuntimeMaxUse=50M`); here the base image file stays, and the upstream settings are the drop-in `/etc/systemd/journald.conf.d/50-sonic.conf`. `50-sonic-forward-to-syslog.conf` adds `ForwardToSyslog=yes`, the Debian default (systemd 255 defaults to no).
- pmon and dhcp_relay: upstream installs the Python daemons with pip in `/usr/local/bin`, while Yocto installs them in `/usr/bin`. At image build time, every `/usr/local/bin/<daemon>` that the supervisord templates use is linked to `/usr/bin/<daemon>` (the build fails if `/usr/bin/<daemon>` does not exist), and `supervisor-proc-exit-listener` is installed as the upstream `rules/docker-*.mk` do. The files of these two containers, and those of snmp, bmp and sflow, come straight from the upstream checkout; the layer keeps no copies. `docker_init.j2` of pmon is rendered with jinja2.
- sFlow: `hsflowd` is built as the upstream `src/sflow/hsflowd` builds it: tag `v2.0.51-26` (`SRCREV` is the commit of that tag), the upstream patches 0001 to 0004, and `FEATURES=SONIC` (`mod_sonic`, `mod_psample`, `mod_docker` and `mod_dropmon`). `/etc/hsflowd.conf` is the patched `hsflowd.conf.sonic`. As upstream, docker-sflow is built on the swss layer (which provides `sflowmgrd`) and adds `dmidecode`, `libmnl` and the Debian `service` script (`init-system-helpers-service`; sflowmgrd controls hsflowd with `service hsflowd restart|stop`). The difference from upstream: upstream installs the Debian init script of hsflowd, which needs `/lib/lsb/init-functions` and starts the daemon with start-stop-daemon; here the generic init script of hsflowd is installed (it starts the daemon with `su - root -c`), with `-c /var/log/hsflowd.crash` added as the upstream `DAEMON_ARGS` do. `hsflowd.conf` enables the drop monitor (`dropmon { ... hw=on }`), which needs `CONFIG_NET_DROP_MONITOR` (and therefore kernel tracepoints); `sonic-features.cfg` does not enable it, and without it the dropmon module cannot attach. sFlow sampling uses psample and is not affected. The `LICENSE` file of the hsflowd source only points to http://sflow.net/license.html, so the recipe keeps `LICENSE = "CLOSED"`.
- System health: `sonic-system-health` (the upstream `src/system-health`, with the `health_checker` package and `healthd`; `/usr/local/bin/healthd` is a symlink), and `system-health.service` is in `generated_services.conf`. healthd checks the services through monit, so monit 5.20.0 is installed as upstream builds it: from the Debian monit repository tag `debian/1%5.20.0-6` that the upstream `src/monit/Makefile` uses, with the upstream patches 0001 to 0003 and the Debian patches, and `--sysconfdir=/etc/monit`. The layer recipe takes precedence over the meta-oe monit 5.33. `/etc/monit/monitrc`, `conf.d/sonic-host` and the checkers (`container_checker`, `memory_checker` and others) come from upstream, and monit keeps its state in `/dev/shm/monit`. Differences: Debian starts monit with an init script; here the `monit.service` of the monit source starts it (`monit -I`, `multi-user.target`). The upstream `logrotate.d/monit` is not installed (`monitrc` logs to syslog with `set logfile syslog`). monit is licensed under AGPL-3.0. `sonic-utilities` links every script in `/usr/local/bin`, where `conf.d/sonic-host` and others run them.
- cgroup: the upstream 202505 installer adds `systemd.unified_cgroup_hierarchy=0` (cgroup v1) to the kernel command line (`platform/marvell-prestera/platform_arm64.conf`). This image keeps the cgroup v2 hierarchy of systemd 255; on cgroup v2, dockerd defaults to the systemd cgroup driver, and a container lives in `/sys/fs/cgroup/system.slice/docker-<id>.scope`. The 202505 `memory_checker` reads cgroup v1 files, so `sonic-image-config` applies the `memory_checker` part of upstream commit `04d6ad234c97` ("Disable cgroups v1", with which upstream moved to cgroup v2): `files/0001-memory_checker-read-the-cgroup-v2-memory-files.patch`. Drop the patch when the pinned upstream contains that commit.
- Platform API: `show system-health summary` and `detail` call `Chassis.initizalize_system_led()` and `get_status_led()`, and healthd calls `set_status_led()` on every check. The upstream `sonic_platform/chassis.py` of rd98dx35xx_cn9131 implements none of them (`ChassisBase` lacks the first and raises `NotImplementedError` for the others), so upstream `show system-health` fails on this platform as well. `files/0001-chassis-add-the-system-LED-methods.patch` adds them: the platform API controls no status LED on this board, so `get_status_led()` returns `N/A`, as several upstream platforms without one do (Nokia ixr7220h5-32d, Ragile, Tencent).
- Platform init service: the upstream `rd98dx35xx-cn9131-init.service` has the default `Type=simple` and no `RemainAfterExit`, so it goes `inactive (dead)` once `rd98dx35xx-cn9131-init.sh` has written the MAC address and exited. The system-health sysmonitor checks every service enabled in `multi-user.target.wants` and `sonic.target.wants`, and every enabled feature; it reports this service as `Down` (`Inactive`), so the system never becomes ready, on upstream as well. `files/0002-service-keep-the-init-service-active-after-it-exits.patch` adds `RemainAfterExit=yes`, as the upstream sysready change (#8889) did for `determine-reboot-cause.service`.
- mgmt-framework and gnmi: `sonic-mgmt-common` and `sonic-mgmt-framework` install their files to the paths of the upstream `debian/*.install`. rest-server.sh runs `/usr/sbin/rest_server` and `/usr/sbin/generate_cert`; CVL loads `*.yin` from `CVL_SCHEMA_PATH=/usr/sbin/schema` (set by both rest-server.sh and gnmi-native.sh); translib loads the YANG files listed in `/usr/models/yang/models_list` from `/usr/models/yang`; the Swagger UI is in `/etc/rest_server/ui`; the klish CLI is in `/usr/sbin/cli` (the host `sonic-cli` runs its `clish_start`, with the libraries in `/usr/sbin/cli/.libs`).
- `scripts/nbrshow` in the sonic-utilities copy is the upstream version. The remaining differences of that copy from the pinned upstream: `config/main.py` drops the `autocompletion=` argument of click arguments (click 8 removed it; upstream uses click 7) and loads `sonic-cfggen` on first use; `config/config_mgmt.py` finds `sonic-cfggen` with `shutil.which`; `show version` prints defaults when the version file or the platform information is missing; `utilities_common/chassis.py` ignores `OSError` from `is_smartswitch()` and `is_dpu()`; and `sonic-utilities-data/templates/docker_image_ctl.j2` is added. Compare them again when updating.
- NTP: upstream uses chrony; `config ntp add/del` and hostcfgd run `systemctl restart chrony`, and `show ntp` runs `chronyc`. The layer uses the meta-networking chrony 4.5 (upstream bookworm has 4.3) with the Debian `chrony.service` (tag `debian/4.3-2+deb12u1`) and the `/etc/chrony/` layout, applied by `chrony_%.bbappend`. Differences: this chronyd is built without privilege dropping, so `User=_chrony` is removed; `DAEMON_OPTS` in `/etc/default/chrony` is `-f /etc/chrony/chrony.conf` (Debian uses `-F 1`; the seccomp filter is not built in, and the Debian chronyd reads `/etc/chrony/chrony.conf` by default). `sonic-image-config` installs the upstream `override.conf`, `chrony-config.sh`, `chronyd-starter.sh`, `chrony.conf.j2`, `chrony.keys.j2` and `check_ntp_status.sh`, and `chrony.service` starts with `sonic.target`. On Debian, chrony and systemd-timesyncd conflict, so a drop-in keeps `systemd-timesyncd` from starting while `/usr/sbin/chronyd` exists. chrony also conflicts with the `ntp` package; do not install both. As upstream, CONFIG_DB has no NTP server by default, so the clock is not synchronized until one is added with `config ntp add`.
- `sudo` is installed (`core-image-base.bbappend`), as upstream `build_debian.sh` does: `config reload`, `config sflow enable` and other commands run programs through sudo.
- Known difference: with poky's volatile `/var/log` (see the `VOLATILE_LOG_DIR` note above), the container logs now also go to the host `/var/log/syslog` in RAM. Rotation and compression work, but old archives are only removed at reboot.
- The `state` field of mux in `init_cfg.json` contains an unrendered Jinja string (the same as the upstream file); how `show feature status mux` displays it still needs to be checked.

Host service porting status (source: the upstream `files/image_config` and `files/build_templates`, installed to the upstream paths by the `sonic-image-config` recipe):

- Started at boot (in `generated_services.conf`): hostname-config, banner-config, serial-config, warmboot-finalizer, logrotate-config, rsyslog-config, system-health. chrony starts with `sonic.target`, monit with `multi-user.target`.
- Installed but not started at boot: interfaces-config, resolv-config, backend-acl, watchdog-control, tacacs-config (its timer is not enabled either), pcie-check. Add them to `generated_services.conf` after their dependencies and behavior have been checked.
- Deliberately skipped (for chassis, DPU and dual-ToR systems; the target is a standalone fixed-port switch): midplane-network-npu/dpu, database-chassis, config-chassisdb, config-topology (depends on database-chassis), dash-ha@, mux, macsec@.
- Not ported: the host sonic-rsyslog-plugin (the part of `00-sonic.conf` that passes bgpd events to eventd).

### 8.6 Host Service Startup Check

```bash
systemctl is-enabled hostname-config banner-config serial-config warmboot-finalizer logrotate-config rsyslog-config system-health
systemctl is-enabled interfaces-config resolv-config backend-acl watchdog-control tacacs-config pcie-check
systemctl is-active config-setup determine-reboot-cause process-reboot-cause caclmgrd procdockerstatsd sonic-hostservice
systemctl is-enabled featured.timer hostcfgd.timer aaastatsd.timer
systemctl is-active auditd logrotate.timer rsyslog monit chrony
systemctl list-timers logrotate.timer --no-pager
head -n 3 /etc/logrotate.d/rsyslog
systemctl --failed --no-legend
```

Expected: the first line prints `enabled-runtime` for each unit (systemd-sonic-generator creates the enable symlinks under `/run`). The second line prints `disabled`, or `static` for `resolv-config` and `tacacs-config` (their units have no `[Install]` section); both mean that the unit deliberately does not start at boot. The third line prints `active` for each unit; `sonic-hostservice` is `Type=dbus` and is started by `gnmi` or `mgmt-framework`. The fourth line prints `enabled`, `disabled`, `disabled` (section 8.5). `auditd`, `logrotate.timer`, `rsyslog`, `monit` and `chrony` are `active`, and the next run in `list-timers` is less than 10 minutes away. `/etc/logrotate.d/rsyslog` is generated by `logrotate-config` and starts with the upstream comment and `/var/log/mail.info`. `--failed` should not list any of these services.

If `interfaces-config` or `resolv-config` is started manually and the network misbehaves afterwards, check `/etc/resolv.conf` and the interface configuration first.

### 8.7 SONiC Kernel Features

```bash
modinfo -n team team_mode_loadbalance vrf psample act_sample cls_matchall ebtables ebt_vlan macsec mpls_router eeprom
ebtables -L FORWARD
sudo config vrf add Vrf01
ip -d link show Vrf01
sudo config vrf del Vrf01
```

Expected: `modinfo` prints a `/lib/modules/<kver>/kernel/...` path for every module (a kernel without the option reports `Module ... not found`). `ebtables -L FORWARD` has 4 DROP rules: `-d BGA`, `-p ARP`, `-p 802_1Q --vlan-encap ARP` and `-d Multicast`. If there are no rules, check `journalctl -u database` for `ebtables-restore ... failed`. The details of `ip -d link show Vrf01` include `vrf table`, with a table number that vrfmgrd allocates from 1001 up; deleting it prints `VRF Vrf01 deleted and all associated IP addresses removed.`, and `Vrf01` is gone. For the PortChannel test, see section 3.5.

### 8.8 Boot Time

If the image does not include `systemd-analyze`, measure with the monotonic timestamps (seconds since boot) of the journal and the kernel log:

```bash
journalctl -b -o short-monotonic --no-pager -u docker | grep -E 'Starting|Started'
journalctl -b -o short-monotonic --no-pager -u database -u swss -u syncd | grep -E 'Starting|Started'
dmesg | grep -m1 'mvpci'
dmesg | grep -m1 'device Ethernet0 entered'
dmesg | grep -m1 -E 'Ethernet[0-9]+: link becomes ready'
free -m
```

Expected: `docker` neither unpacks a Docker storage nor waits for `network-online.target` when it starts (section 8.5). The first boot after writing the image creates the containers and is slower than later boots.

### 8.9 Logging, Units, System Health, NTP and sFlow

Run these after writing a new image. Section 8.5 describes the differences from upstream.

Logging (section 6):

```bash
systemctl is-active rsyslog rsyslog-config
systemctl show -p ExecStart rsyslog | grep -o 'rsyslogd[^;]*'
ls -l /var/run/rsyslogd.pid /etc/rsyslog.d/00-sonic.conf
logger -t sonic-test "from host"
docker exec swss logger -t sonic-test "from swss"
systemd-cat -t sonic-test echo "from journald"
sleep 2; grep sonic-test /var/log/syslog
docker exec swss ls /var/log
show logging | tail -n 5
```

Expected: both units are `active`; `ExecStart` is `rsyslogd -n`, and the pid file exists. `/var/log/syslog` has three lines, tagged `sonic-test:`, `swss#sonic-test:` and `sonic-test` (forwarded by journald). `/var/log` in the container has directories such as `supervisor` but no `syslog`. `show logging` prints the last lines of `/var/log/syslog`.

Units and `config reload` (sections 1 and 7):

```bash
systemctl list-dependencies sonic.target --plain --no-pager | grep -E 'swss|syncd|bgp|teamd|sysmgr|bmp|radv|eventd|dhcp_relay|chrony|featured'
systemctl show -p TimeoutStopUSec swss syncd teamd
systemctl cat swss | grep -E '^# |copp-config|TimeoutStopSec'
ls -l /usr/local/bin/swss.sh /usr/local/bin/syncd.sh /usr/bin/swss.sh
```

Expected: the dependencies of `sonic.target` include the units above; `TimeoutStopUSec` is `1min 30s`; `systemctl cat swss` shows the unit and two drop-ins (`copp-config.conf` and `sonic-timeout-stop.conf`). `/usr/local/bin/*.sh` are the upstream service scripts, and `/usr/bin/swss.sh` is the container creation script. Test `config reload` as section 7 describes.

pmon and dhcp_relay (section 3.10):

```bash
docker exec pmon ls -l /usr/local/bin
docker exec pmon supervisorctl status
docker exec dhcp_relay supervisorctl status
```

Expected: `/usr/local/bin` in pmon has symlinks such as `chassisd`, `ledd`, `psud` and `xcvrd`; `supervisor-proc-exit-listener` is `RUNNING`, and no program is `STOPPED Not started` (daemons that `pmon_daemon_control.json` turns off are not listed). When the dhcp_relay FEATURE is enabled, `dhcprelayd` is `RUNNING`.

System health and monit:

```bash
systemctl is-active monit system-health
sudo monit summary
sudo show system-health summary
sudo show system-health detail
show system-health sysready-status
```

Expected: `monit` and `system-health` are `active`. monit does not check anything during the first 5 minutes after it starts (`start delay 300` in `monitrc`), so `monit summary` shows `Initializing` or `Not monitored`; after that, it shows `Running`, `Accessible` and `Status ok`. `show system-health summary` needs root and shows the state of `Services` and `Hardware`; `System status LED` is `N/A`, because the platform API controls no status LED on this board (section 8.5). For `Not OK`, `detail` shows which item it is. The hardware result depends on the PSU, fan and temperature support of the platform API. `grep memory_checker /var/log/syslog` shows no `does not exist on device` error (monit runs `memory_checker` every minute for snmp, gnmi and bmp). `sysready-status` prints `System is ready` when every service in its table is `OK`. The table also lists the services of the base image: a service that has failed, or a `Type=simple` service whose program has exited without `RemainAfterExit=yes`, is `Down` and keeps the system not ready. sysmonitor writes `SYSTEM_READY|SYSTEM_STATE` to STATE_DB only when the state changes, so the key does not exist until the system has been ready once. hsflowd waits for it (see sFlow below). Upstream lets a platform exclude services with `services_to_ignore` in its `system_health_monitoring_config.json`, by unit name (for example `foo.service`).

NTP (chrony):

```bash
systemctl is-active chrony systemd-timesyncd
show ntp
sudo config ntp add <NTP server IP>
grep -E '^(server|pool)' /etc/chrony/chrony.conf
show ntp
```

Expected: `chrony` is `active`, and `systemd-timesyncd` is `inactive` (it does not start while chrony is installed). Before a server is added, `show ntp` lists no source and the clock is not synchronized. `config ntp add` writes `NTP_SERVER` and restarts chrony; `chrony.conf` then has `server <IP> iburst`, and `show ntp` marks the source `^*` once it is synchronized. Run `config save -y` to keep the setting.

sFlow (FEATURE disabled by default):

```bash
sudo config feature state sflow enabled
sleep 15
docker exec sflow supervisorctl status
sudo config sflow collector add collector1 <collector IP>
sudo config sflow enable
show sflow
docker exec sflow service hsflowd status
show system-health sysready-status brief
sleep 10
docker exec sflow cat /etc/hsflowd.auto
```

Expected: `config feature state` makes featured unmask and start sflow; `sflowmgrd` and `port_index_mapper` are `RUNNING`. `config sflow enable` prints `The unit files have no installation config ...`, as upstream does (`sflow.service` has no `[Install]` section); ignore it. After `config sflow enable`, sflowmgrd starts hsflowd with `service hsflowd restart`, `service hsflowd status` reports `running`, and `/etc/hsflowd.auto` has a `collector=<collector IP>/6343` line. hsflowd empties `/etc/hsflowd.auto` when it starts, and its `mod_sonic` reads the sFlow configuration only after `SYSTEM_READY|SYSTEM_STATE` in STATE_DB is `UP`; it waits at most 180 seconds for it (`waitReady` of the upstream hsflowd). When the system is ready, the file has the configuration within a few seconds. When `sysready-status` prints `System is not ready`, every start of hsflowd (`config sflow enable`, `config reload`, a reboot) applies the configuration about 3 minutes later, and the file stays empty until then. Keep this order: while the sflow FEATURE is disabled, featured has masked the unit, and the `systemctl enable sflow` that `config sflow enable` runs fails. Use a host that the switch routes to as the collector (for example host B of section 3.2.1). On the collector, check with `sflowtool`, or with `tcpdump -ni <iface> udp port 6343`, that sFlow datagrams arrive (a counter sample every 20 seconds); flow samples need packet sampling support in the SAI and traffic through the ports, so judge by the samples that actually arrive. Restore afterwards:

```bash
sudo config sflow disable
sudo config sflow collector del collector1
sudo config feature state sflow disabled
```
