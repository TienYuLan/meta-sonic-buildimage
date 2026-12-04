#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh dhcp_relay docker-dhcp-relay:latest dhcp_relay "${1:-}"
