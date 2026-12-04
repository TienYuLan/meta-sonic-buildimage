#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh pmon docker-platform-monitor:latest pmon "${1:-}"
