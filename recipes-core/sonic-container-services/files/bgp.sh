#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh bgp docker-fpm-frr:latest bgp "${1:-}"
