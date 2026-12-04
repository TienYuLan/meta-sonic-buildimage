#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh nat docker-nat:latest nat "${1:-}"
