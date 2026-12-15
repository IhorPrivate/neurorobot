#!/usr/bin/env bash
# Waits until an ECS service has finished its rollout. Class A.
#
# Usage: wait-service.sh CLUSTER SERVICE EXPECTED_ARN|- TIMEOUT_SECONDS
#   Polls describe-services every POLL_SECONDS (default 15); TIMEOUT_SECONDS=0 means one look.
#   On failure or time-out prints the last 10 service events.
# Exit codes:
#   0  rollout done
#   1  failed, rolled_back or missing
#   2  bad arguments
#   3  time-out
set -euo pipefail

if [ "$#" -ne 4 ] || [ -z "$1" ] || [ -z "$2" ] || [ -z "$3" ] || ! [[ "$4" =~ ^[0-9]+$ ]]; then
  echo "usage: wait-service.sh CLUSTER SERVICE EXPECTED_ARN|- TIMEOUT_SECONDS" >&2
  exit 2
fi
cluster="$1"
service="$2"
expected="$3"
timeout="$4"
here="$(dirname "${BASH_SOURCE[0]}")"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

print_events() {
  jq -r '(.services[0].events // [])[:10][] | .message' "$tmp/last.json" 2>/dev/null || true
}

start="$(date +%s)"
state="in_progress"
while true; do
  if aws ecs describe-services --cluster "$cluster" --services "$service" --output json > "$tmp/last.json"; then
    state="$("$here/deploy-state.sh" "$expected" < "$tmp/last.json")"
  else
    echo "describe-services failed, retrying" >&2
    state="in_progress"
    echo '{}' > "$tmp/last.json"
  fi
  echo "service $service: $state"
  case "$state" in
    done) exit 0 ;;
    failed | rolled_back | missing)
      echo "last service events:"
      print_events
      exit 1
      ;;
  esac
  elapsed=$(( $(date +%s) - start ))
  if [ "$elapsed" -ge "$timeout" ]; then
    echo "::error::service $service not stable after ${timeout}s"
    echo "last service events:"
    print_events
    exit 3
  fi
  sleep "${POLL_SECONDS:-15}"
done
