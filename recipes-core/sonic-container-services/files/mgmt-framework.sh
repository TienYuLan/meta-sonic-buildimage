#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh mgmt-framework docker-sonic-mgmt-framework:latest mgmt-framework "${1:-}"
