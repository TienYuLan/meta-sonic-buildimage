#!/bin/bash
# Container control for teamd. Warm and fast reboot handling is upstream
# files/scripts/teamd.sh, installed as /usr/local/bin/teamd.sh, which calls this.
set -eu
exec /usr/bin/sonic-container-generic.sh teamd docker-teamd:latest teamd "${1:-}"
