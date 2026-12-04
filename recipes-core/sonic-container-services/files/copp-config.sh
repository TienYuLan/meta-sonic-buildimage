#!/bin/bash

set -euo pipefail

TEMPLATE=/usr/share/sonic/templates/copp_cfg.j2
OUT=/etc/sonic/copp_cfg.json

# Render to a temp file and validate it before replacing the live config, so a
# failed render leaves the previous copp_cfg.json in place and exits non-zero.
tmp=$(mktemp /etc/sonic/.copp_cfg.json.XXXXXX)
trap 'rm -f "$tmp"' EXIT

sonic-cfggen -d -t "$TEMPLATE" > "$tmp"
python3 -m json.tool "$tmp" > /dev/null
chmod 0644 "$tmp"
mv -f "$tmp" "$OUT"
