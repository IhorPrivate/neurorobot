#!/usr/bin/env bash
# Reads the state of the demo environment from the ECS cluster. Class V.
#
# Usage: env-status.sh CLUSTER [NOW]
#   Calls: aws ecs describe-clusters --clusters CLUSTER --include TAGS
# Output: absent (no cluster or status not ACTIVE) | none | active | expired (tag "ttl", see ttl-state.sh)
# Exit codes:
#   0  printed
#   1  AWS call failed
#   2  bad arguments, or the ttl tag is malformed
set -euo pipefail

if [ "$#" -lt 1 ] || [ "$#" -gt 2 ] || [ -z "$1" ]; then
  echo "usage: env-status.sh CLUSTER [NOW]" >&2
  exit 2
fi
cluster="$1"
now_args=()
if [ "$#" -eq 2 ]; then
  now_args=("$2")
fi
here="$(dirname "${BASH_SOURCE[0]}")"

if ! response="$(aws ecs describe-clusters --clusters "$cluster" --include TAGS --output json)"; then
  echo "aws ecs describe-clusters failed" >&2
  exit 1
fi
status="$(jq -r '.clusters[0].status // "MISSING"' <<<"$response")"
if [ "$status" != "ACTIVE" ]; then
  echo absent
  exit 0
fi
ttl="$(jq -r '[.clusters[0].tags[]? | select(.key == "ttl") | .value][0] // "none"' <<<"$response")"
"$here/ttl-state.sh" "$ttl" "${now_args[@]}"
