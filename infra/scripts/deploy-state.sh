#!/usr/bin/env bash
# Classifies the rollout of an ECS service. Class V.
#
# Usage: deploy-state.sh EXPECTED_ARN|- < describe-services-output.json
#   "-" takes the PRIMARY deployment's task definition as the expected one.
# Output: missing (no service or not ACTIVE) | rolled_back (PRIMARY task definition is not EXPECTED)
#         | failed (PRIMARY rolloutState FAILED) | done (PRIMARY COMPLETED, one deployment,
#         runningCount == desiredCount) | in_progress
# Exit codes:
#   0  printed
#   2  bad arguments, or stdin is not JSON
set -euo pipefail

if [ "$#" -ne 1 ] || [ -z "$1" ]; then
  echo "usage: deploy-state.sh EXPECTED_ARN|- < json" >&2
  exit 2
fi
expected="$1"
input="$(cat)"
if ! jq -e . >/dev/null 2>&1 <<<"$input"; then
  echo "stdin is not JSON" >&2
  exit 2
fi
jq -r --arg expected "$expected" '
  (.services[0] // null) as $s
  | if $s == null or $s.status != "ACTIVE" then "missing"
    else
      ([$s.deployments[]? | select(.status == "PRIMARY")][0]) as $p
      | if $p == null then "in_progress"
        elif ($expected != "-" and $p.taskDefinition != $expected) then "rolled_back"
        elif $p.rolloutState == "FAILED" then "failed"
        elif $p.rolloutState == "COMPLETED"
             and ($s.deployments | length) == 1
             and $s.runningCount == $s.desiredCount then "done"
        else "in_progress"
        end
    end
' <<<"$input"
