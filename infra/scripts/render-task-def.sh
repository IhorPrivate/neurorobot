#!/usr/bin/env bash
# Renders the input of register-task-definition from a live task definition. Class V.
#
# Usage: render-task-def.sh CONTAINER IMAGE < describe-task-definition-output.json
#   (describe-task-definition must have been called with --include TAGS)
# Output: .taskDefinition without taskDefinitionArn, revision, status, requiresAttributes,
#         compatibilities, registeredAt, registeredBy, deregisteredAt; only CONTAINER's image
#         replaced; "tags" copied from the input when non-empty.
# Exit codes:
#   0  printed
#   2  bad arguments, empty IMAGE, input not JSON, or CONTAINER not found exactly once
set -euo pipefail

if [ "$#" -ne 2 ] || [ -z "$1" ] || [ -z "$2" ]; then
  echo "usage: render-task-def.sh CONTAINER IMAGE < json" >&2
  exit 2
fi
container="$1"
image="$2"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
cat > "$tmp/in.json"

if ! jq -e . "$tmp/in.json" >/dev/null 2>&1; then
  echo "stdin is not JSON" >&2
  exit 2
fi
count="$(jq --arg c "$container" '[.taskDefinition.containerDefinitions[]? | select(.name == $c)] | length' "$tmp/in.json")"
if [ "$count" != "1" ]; then
  echo "container $container found $count times, expected once" >&2
  exit 2
fi
jq --arg c "$container" --arg img "$image" '
  (.tags // []) as $tags
  | .taskDefinition
  | del(.taskDefinitionArn, .revision, .status, .requiresAttributes, .compatibilities,
        .registeredAt, .registeredBy, .deregisteredAt)
  | .containerDefinitions |= map(if .name == $c then .image = $img else . end)
  | if ($tags | length) > 0 then . + {tags: $tags} else . end
' "$tmp/in.json"
