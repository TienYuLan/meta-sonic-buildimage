#!/bin/bash
set -eu
exec /usr/bin/sonic-container-generic.sh eventd docker-eventd:latest eventd "${1:-}"
