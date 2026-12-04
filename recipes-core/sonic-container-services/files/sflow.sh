#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh sflow docker-sflow:latest sflow "${1:-}"
