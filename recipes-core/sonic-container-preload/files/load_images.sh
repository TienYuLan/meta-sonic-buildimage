#!/bin/sh
set -eu

IMAGES_DIR="/usr/share/sonic/images"
MODE="${1:---all}"

# Tunables (override via environment or systemd drop-in)
CRITICAL_IMAGES="${SONIC_IMAGE_PRELOAD_CRITICAL:-database orchagent syncd-mrvl-prestera fpm-frr}"
HIGH_IMAGES="${SONIC_IMAGE_PRELOAD_HIGH:-teamd sysmgr lldp}"
NORMAL_IMAGES="${SONIC_IMAGE_PRELOAD_NORMAL:-dhcp-relay snmp sonic-bmp sflow nat mux router-advertiser dash-ha sonic-gnmi sonic-mgmt-framework}"
LOW_IMAGES="${SONIC_IMAGE_PRELOAD_LOW:-auditd auditd-watchdog bmp-watchdog gnmi-watchdog platform-monitor eventd}"
LOWPRI_ENABLED="${SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI:-1}"

# Default concurrency is 1 for all tiers; safe on constrained hardware.
# Increase via env vars on machines with sufficient RAM (>=1.5 GB free/job).
CRITICAL_JOBS="${SONIC_IMAGE_LOAD_CRITICAL_JOBS:-1}"
HIGH_JOBS="${SONIC_IMAGE_LOAD_HIGH_JOBS:-1}"
NORMAL_JOBS="${SONIC_IMAGE_LOAD_NORMAL_JOBS:-1}"
LOW_JOBS="${SONIC_IMAGE_LOAD_LOW_JOBS:-1}"

# Helpers
normalize_jobs() {
  case "$1" in
    ""|*[!0-9]*) echo "${2:-1}" ;;
    0) echo 1 ;;
    *) echo "$1" ;;
  esac
}

normalize_bool() {
  case "$1" in
    1|true|TRUE|yes|YES|on|ON|enable|ENABLE|enabled|ENABLED) echo 1 ;;
    0|false|FALSE|no|NO|off|OFF|disable|DISABLE|disabled|DISABLED) echo 0 ;;
    *) echo "${2:-1}" ;;
  esac
}

CRITICAL_JOBS="$(normalize_jobs "$CRITICAL_JOBS" 1)"
HIGH_JOBS="$(normalize_jobs "$HIGH_JOBS" 1)"
NORMAL_JOBS="$(normalize_jobs "$NORMAL_JOBS" 1)"
LOW_JOBS="$(normalize_jobs "$LOW_JOBS" 1)"
LOWPRI_ENABLED="$(normalize_bool "$LOWPRI_ENABLED" 1)"

# Returns 0 when running inside a hypervisor or container.
is_virtual_env() {
  if command -v systemd-detect-virt >/dev/null 2>&1; then
    case "$(systemd-detect-virt 2>/dev/null || true)" in
      none|"") return 1 ;;
    esac
    return 0
  fi
  grep -qm1 "hypervisor" /proc/cpuinfo 2>/dev/null && return 0
  return 1
}

available_mem_kb() {
  awk '/^MemAvailable:/{print $2; exit}' /proc/meminfo 2>/dev/null || echo 0
}

# Cap to 1 in virtual environments or when free RAM < 1.5 GB.
cap_jobs() {
  local jobs="$1" avail
  avail="$(available_mem_kb)"
  if is_virtual_env; then
    echo "NOTE: virtual env - capping jobs to 1" >&2; echo 1; return
  fi
  if [ "$avail" -lt 1572864 ]; then
    echo "NOTE: low memory (${avail} kB) - capping jobs to 1" >&2; echo 1; return
  fi
  echo "$jobs"
}

CRITICAL_JOBS="$(cap_jobs "$CRITICAL_JOBS")"
HIGH_JOBS="$(cap_jobs "$HIGH_JOBS")"
NORMAL_JOBS="$(cap_jobs "$NORMAL_JOBS")"
LOW_JOBS="$(cap_jobs "$LOW_JOBS")"

canonical_name() {
  local n="${1#docker-}"
  case "$n" in *.tar.gz) n="${n%.tar.gz}" ;; *.tar) n="${n%.tar}" ;; esac
  echo "$n"
}

name_in_list() {
  local target; target="$(canonical_name "$1")"
  for item in $2; do
    [ "$target" = "$(canonical_name "$item")" ] && return 0
  done
  return 1
}

get_repo_tag() {
  tar -xOf "$1" manifest.json 2>/dev/null \
    | tr -d "\n" \
    | sed -n 's/.*"RepoTags"[[:space:]]*:[[:space:]]*\[[[:space:]]*"\([^"]*\)".*/\1/p'
}

load_one_image() {
  local img="$1"
  [ -f "$img" ] || return 0
  local repo_tag; repo_tag="$(get_repo_tag "$img" || true)"
  if [ -n "$repo_tag" ] && docker image inspect "$repo_tag" >/dev/null 2>&1; then
    echo "Skipping $img (already loaded: $repo_tag)"; return 0
  fi
  echo "Loading $img ..."
  docker load -i "$img" >/dev/null
}

resolve_image_path() {
  local name; name="$(canonical_name "$1")"
  # Prefer compressed archives produced by do_bundle_sonic_containers.
  for ext in tar.gz tar; do
    [ -f "$IMAGES_DIR/$name.$ext" ] && echo "$IMAGES_DIR/$name.$ext" && return 0
  done
  return 1
}

load_named_tier() {
  local tier_name="$1" names="$2" jobs="$3"
  [ -n "$names" ] || return 0
  echo "Loading $tier_name images (jobs: $jobs) ..."
  local active=0
  for name in $names; do
    local img; img="$(resolve_image_path "$name" || true)"
    if [ -z "$img" ]; then
      echo "WARNING: image not found: $name" >&2; continue
    fi
    load_one_image "$img" &
    active=$((active + 1))
    if [ "$active" -ge "$jobs" ]; then wait; active=0; fi
  done
  wait
}

load_critical_images() {
  load_named_tier "critical" "$CRITICAL_IMAGES" "$CRITICAL_JOBS"
}

load_deferred_images() {
  echo "Loading deferred SONiC Docker containers ..."
  load_named_tier "high" "$HIGH_IMAGES" "$HIGH_JOBS"
  load_named_tier "normal" "$NORMAL_IMAGES" "$NORMAL_JOBS"
  if [ "$LOWPRI_ENABLED" = "1" ]; then
    load_named_tier "low" "$LOW_IMAGES" "$LOW_JOBS"
  else
    echo "Skipping low images (SONIC_IMAGE_PRELOAD_ENABLE_LOWPRI=$LOWPRI_ENABLED)"
  fi
}

case "$MODE" in
  --critical) load_critical_images ;;
  --deferred) load_deferred_images ;;
  --all) load_critical_images; load_deferred_images ;;
  *) echo "Usage: $0 [--critical|--deferred|--all]" >&2; exit 2 ;;
esac
