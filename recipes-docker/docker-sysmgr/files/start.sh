#!/usr/bin/env bash
# Minimal sysmgr container init: create runtime state and exit so rebootbackend can start.
mkdir -p /var/sonic
echo "# Config files managed by sonic-config-engine" > /var/sonic/config_status
