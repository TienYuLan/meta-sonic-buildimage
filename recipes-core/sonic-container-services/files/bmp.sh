#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh bmp docker-sonic-bmp:latest bmp "${1:-}"
