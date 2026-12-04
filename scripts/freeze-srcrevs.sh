#!/bin/bash
# Freeze all AUTOREV recipes in conf/layer.conf.
# Run from the Yocto build directory AFTER sourcing the build environment:
#
#   cd /path/to/yocto-workspace
#   source poky/oe-init-build-env build
#   bash ../meta-sonic-buildimage/scripts/freeze-srcrevs.sh

set -euo pipefail

LAYER_CONF="$(dirname "$0")/../conf/layer.conf"
LAYER_CONF="$(realpath "$LAYER_CONF")"

if ! command -v bitbake >/dev/null 2>&1; then
    echo "ERROR: bitbake not found. Source the Yocto environment first." >&2
    exit 1
fi

if [ ! -f "$LAYER_CONF" ]; then
    echo "ERROR: conf/layer.conf not found at $LAYER_CONF" >&2
    exit 1
fi

echo "Freezing SRCREVs into: $LAYER_CONF"
echo ""

# stub_pn:recipe_name:SRCREV_varname
RECIPE_MAP=(
    "sonic-sairedis:sonic-sairedis:SRCREV"
    "sonic-swss-common:sonic-swss-common:SRCREV"
    "sonic-swss:sonic-swss:SRCREV_swss"
    "sonic-gnmi:sonic-gnmi:SRCREV_gnmi"
    "sonic-mgmt-common:sonic-mgmt-common:SRCREV"
    "sonic-mgmt-framework:sonic-mgmt-framework:SRCREV_mgmtframework"
    "sonic-host-services:sonic-host-services:SRCREV"
    "dash-api:dash-api:SRCREV"
    "sonic-libyang:sonic-libyang:SRCREV"
    "sonic-py-common:sonic-py-common:SRCREV"
    "sonic-platform-common:sonic-platform-common:SRCREV"
    "sonic-platform-daemons:sonic-xcvrd:SRCREV"
    "sonic-snmpagent:sonic-snmpagent:SRCREV"
    "sonic-dash-ha:sonic-dash-ha:SRCREV"
    "dhcpmon:dhcpmon:SRCREV"
)

FAILED=()

for entry in "${RECIPE_MAP[@]}"; do
    stub_pn="${entry%%:*}"
    rest="${entry#*:}"
    recipe="${rest%%:*}"
    varname="${rest##*:}"

    echo -n "  $stub_pn ($recipe / $varname) ... "

    raw="$(bitbake -e "$recipe" 2>/dev/null | grep "^${varname}=" | head -1 || true)"

    if [ -z "$raw" ]; then
        echo "SKIP (recipe not found or not fetched)"
        FAILED+=("$stub_pn")
        continue
    fi

    hash="$(echo "$raw" | sed 's/.*="\(.*\)"/\1/')"

    if [ -z "$hash" ] || [ "$hash" = "\${AUTOREV}" ]; then
        echo "SKIP (still AUTOREV – run: bitbake -c fetch $recipe)"
        FAILED+=("$stub_pn")
        continue
    fi

    echo "$hash"
    # Uncomment stub and fill hash; handles variable spacing in stubs
    sed -i "s|^# SRCREV_pn-${stub_pn}[[:space:]]*=.*|SRCREV_pn-${stub_pn} = \"${hash}\"|" "$LAYER_CONF"
done

echo ""
if [ ${#FAILED[@]} -gt 0 ]; then
    echo "WARNING: Not frozen: ${FAILED[*]}"
    echo "  Fetch first: bitbake -c fetch <recipe> then rerun this script."
fi

echo ""
echo "Current SRCREV state in $LAYER_CONF:"
grep "SRCREV_pn" "$LAYER_CONF"
