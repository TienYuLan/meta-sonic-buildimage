#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh sysmgr docker-sysmgr:latest sysmgr "${1:-}"
