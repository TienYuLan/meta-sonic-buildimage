#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh snmp docker-snmp:latest snmp "${1:-}"
