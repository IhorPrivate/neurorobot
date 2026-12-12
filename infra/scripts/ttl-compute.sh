#!/usr/bin/env bash
# Compute the expiry time of an environment from the `ttl` input of infra-up.
#
# Usage: ttl-compute.sh INPUT [NOW]
#   INPUT  <n>h, <n>d (added to NOW) or an RFC 3339 UTC time (YYYY-MM-DDTHH:MM:SSZ, used as is)
#   NOW    RFC 3339 UTC time, default: the current time
# Env:     MAX_TTL_HOURS  longest lifetime in hours (default 168)
# Stdout:  the expiry as %Y-%m-%dT%H:%M:%SZ (class V: nothing else on stdout)
# Exit codes:
#   0  printed the expiry
#   2  INPUT or NOW malformed, expiry not after NOW, or more than MAX_TTL_HOURS after NOW
set -euo pipefail

if [[ $# -lt 1 || $# -gt 2 ]]; then
  echo "usage: ttl-compute.sh INPUT [NOW]" >&2
  exit 2
fi

input="$1"
rfc='^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$'
max_hours="${MAX_TTL_HOURS:-168}"

if [[ $# -eq 2 ]]; then
  now_text="$2"
  if [[ ! "$now_text" =~ $rfc ]] || ! now=$(date -u -d "$now_text" +%s 2>/dev/null); then
    echo "NOW is not an RFC 3339 UTC time: $now_text" >&2
    exit 2
  fi
else
  now=$(date -u +%s)
fi

if [[ "$input" =~ ^[1-9][0-9]*[hd]$ ]]; then
  number="${input%[hd]}"
  if [[ ${#number} -gt 6 ]]; then
    echo "ttl too large: $input" >&2
    exit 2
  fi
  unit="${input: -1}"
  if [[ "$unit" == "h" ]]; then
    seconds=$((number * 3600))
  else
    seconds=$((number * 86400))
  fi
  expiry=$((now + seconds))
elif [[ "$input" =~ $rfc ]]; then
  if ! expiry=$(date -u -d "$input" +%s 2>/dev/null) || [[ "$(date -u -d "@$expiry" +%Y-%m-%dT%H:%M:%SZ)" != "$input" ]]; then
    echo "not a valid time: $input" >&2
    exit 2
  fi
else
  echo "ttl must be <n>h, <n>d or an RFC 3339 UTC time like 2026-12-31T18:00:00Z: $input" >&2
  exit 2
fi

if ((expiry <= now)); then
  echo "ttl is not in the future: $input" >&2
  exit 2
fi
if ((expiry - now > max_hours * 3600)); then
  echo "ttl is more than ${max_hours}h ahead: $input" >&2
  exit 2
fi

date -u -d "@$expiry" +%Y-%m-%dT%H:%M:%SZ
