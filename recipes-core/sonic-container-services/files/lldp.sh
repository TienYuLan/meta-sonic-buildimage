#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh lldp docker-lldp:latest lldp "${1:-}"
