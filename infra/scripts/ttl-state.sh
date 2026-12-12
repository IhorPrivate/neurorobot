#!/usr/bin/env bash
# Compares a TTL with the current time. Class V.
#
# Usage: ttl-state.sh TTL [NOW]
#   TTL is "none" or RFC 3339 UTC (YYYY-MM-DDTHH:MM:SSZ); NOW defaults to the current UTC time.
# Output: none | active (NOW < TTL) | expired (NOW >= TTL)
# Exit codes:
#   0  printed
#   2  wrong argument count, or TTL or NOW malformed
set -euo pipefail

if [ "$#" -lt 1 ] || [ "$#" -gt 2 ]; then
  echo "usage: ttl-state.sh TTL [NOW]" >&2
  exit 2
fi
ttl="$1"
now="${2:-$(date -u +%Y-%m-%dT%H:%M:%SZ)}"
rfc='^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$'

if [ "$ttl" != "none" ] && ! [[ "$ttl" =~ $rfc ]]; then
  echo "malformed TTL: $ttl" >&2
  exit 2
fi
if ! [[ "$now" =~ $rfc ]]; then
  echo "malformed NOW: $now" >&2
  exit 2
fi
if [ "$ttl" = "none" ]; then
  echo none
  exit 0
fi
ttl_epoch="$(date -u -d "$ttl" +%s)" || exit 2
now_epoch="$(date -u -d "$now" +%s)" || exit 2
if [ "$now_epoch" -lt "$ttl_epoch" ]; then
  echo active
else
  echo expired
fi
