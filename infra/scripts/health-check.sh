#!/usr/bin/env bash
# Checks the public site through the load balancer. Class A.
#
# Usage: health-check.sh BASE_URL [ATTEMPTS=30] [INTERVAL=10]
#   An attempt passes when BASE/healthz answers a body containing "ok" and BASE/api/v1/csrf
#   answers 2xx (the backend is reached through the ALB, not only nginx). Sleeps INTERVAL between attempts.
# Exit codes:
#   0  healthy
#   1  attempts used up
#   2  bad arguments (curl is never called)
set -euo pipefail

if [ "$#" -lt 1 ] || [ "$#" -gt 3 ]; then
  echo "usage: health-check.sh BASE_URL [ATTEMPTS] [INTERVAL]" >&2
  exit 2
fi
base="$1"
attempts="${2:-30}"
interval="${3:-10}"
if ! [[ "$base" =~ ^https?://[A-Za-z0-9.-]+(:[0-9]+)?$ ]]; then
  echo "bad base URL: $base" >&2
  exit 2
fi
if ! [[ "$attempts" =~ ^[1-9][0-9]*$ ]] || ! [[ "$interval" =~ ^[0-9]+$ ]]; then
  echo "attempts must be a positive integer and interval a non-negative integer" >&2
  exit 2
fi

for ((i = 1; i <= attempts; i++)); do
  body=""
  if body="$(curl -fsS -m 10 "$base/healthz")" && [[ "$body" == *ok* ]] \
    && curl -fsS -m 10 -o /dev/null "$base/api/v1/csrf"; then
    echo "healthy after $i attempt(s): $base"
    exit 0
  fi
  echo "attempt $i/$attempts failed for $base"
  if [ "$i" -lt "$attempts" ]; then
    sleep "$interval"
  fi
done
echo "::error::$base not healthy after $attempts attempts"
exit 1
