#!/usr/bin/env bash
# Rolls one ECS service to a new image through a new task-definition revision. Class A.
#
# Usage: deploy-service.sh CLUSTER SERVICE FAMILY CONTAINER IMAGE TIMEOUT_SECONDS
#   describe-task-definition (--include TAGS) -> render-task-def.sh -> register-task-definition
#   -> update-service with the new ARN -> wait-service.sh with the new ARN.
# Exit codes: those of wait-service.sh (0 done, 1 failed or rolled back, 3 time-out);
#   2 bad arguments; other non-zero when an AWS call fails.
set -euo pipefail

if [ "$#" -ne 6 ] || [ -z "$1" ] || [ -z "$2" ] || [ -z "$3" ] || [ -z "$4" ] || [ -z "$5" ] \
  || ! [[ "$6" =~ ^[0-9]+$ ]]; then
  echo "usage: deploy-service.sh CLUSTER SERVICE FAMILY CONTAINER IMAGE TIMEOUT_SECONDS" >&2
  exit 2
fi
cluster="$1"
service="$2"
family="$3"
container="$4"
image="$5"
timeout="$6"
here="$(dirname "${BASH_SOURCE[0]}")"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT

aws ecs describe-task-definition --task-definition "$family" --include TAGS --output json > "$tmp/live.json"
"$here/render-task-def.sh" "$container" "$image" < "$tmp/live.json" > "$tmp/new.json"
aws ecs register-task-definition --cli-input-json "file://$tmp/new.json" --output json > "$tmp/registered.json"
arn="$(jq -r '.taskDefinition.taskDefinitionArn' "$tmp/registered.json")"
if [ -z "$arn" ] || [ "$arn" = "null" ]; then
  echo "::error::register-task-definition returned no ARN"
  exit 1
fi
echo "registered task definition $arn with image $image"
aws ecs update-service --cluster "$cluster" --service "$service" --task-definition "$arn" --output json > /dev/null
"$here/wait-service.sh" "$cluster" "$service" "$arn" "$timeout"
