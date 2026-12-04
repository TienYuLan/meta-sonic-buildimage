#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh radv docker-router-advertiser:latest radv "${1:-}"
