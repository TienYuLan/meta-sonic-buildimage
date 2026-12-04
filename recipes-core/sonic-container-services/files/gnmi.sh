#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh gnmi docker-sonic-gnmi:latest gnmi "${1:-}"
