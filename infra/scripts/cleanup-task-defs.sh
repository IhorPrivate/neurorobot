#!/usr/bin/env bash
# Remove every task-definition revision of the given families (they outlive `terraform destroy`).
#
# Usage: cleanup-task-defs.sh FAMILY...
# Steps per family: deregister each ACTIVE revision, then delete each INACTIVE revision
# (delete-task-definitions, batches of at most 10).
# Class A: logs to stdout, the exit code is the result.
# Exit codes:
#   0  done
#   1  an AWS call failed
#   2  no family given or a family name is malformed (before any AWS call)
set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "usage: cleanup-task-defs.sh FAMILY..." >&2
  exit 2
fi
for family in "$@"; do
  if [[ ! "$family" =~ ^[A-Za-z0-9_-]{1,255}$ ]]; then
    echo "bad family name: $family" >&2
    exit 2
  fi
done

list_arns() { # family status
  local token="" page
  while :; do
    if [[ -n "$token" ]]; then
      page=$(aws ecs list-task-definitions --family-prefix "$1" --status "$2" --starting-token "$token" --output json) || return 1
    else
      page=$(aws ecs list-task-definitions --family-prefix "$1" --status "$2" --output json) || return 1
    fi
    jq -r '.taskDefinitionArns[]?' <<< "$page"
    token=$(jq -r '.NextToken // empty' <<< "$page")
    [[ -z "$token" ]] && break
  done
}

for family in "$@"; do
  echo "family $family: deregistering ACTIVE revisions"
  active=$(list_arns "$family" ACTIVE) || { echo "::error::list ACTIVE failed for $family"; exit 1; }
  while IFS= read -r arn; do
    [[ -z "$arn" ]] && continue
    aws ecs deregister-task-definition --task-definition "$arn" --output json > /dev/null \
      || { echo "::error::deregister failed: $arn"; exit 1; }
    echo "deregistered $arn"
  done <<< "$active"

  echo "family $family: deleting INACTIVE revisions"
  inactive=$(list_arns "$family" INACTIVE) || { echo "::error::list INACTIVE failed for $family"; exit 1; }
  batch=()
  flush() {
    [[ ${#batch[@]} -eq 0 ]] && return 0
    local out failures
    out=$(aws ecs delete-task-definitions --task-definitions "${batch[@]}" --output json) \
      || { echo "::error::delete-task-definitions failed"; return 1; }
    failures=$(jq -r '(.failures // [])[] | "\(.arn): \(.reason)"' <<< "$out")
    [[ -n "$failures" ]] && echo "::warning::not deleted: $failures"
    echo "deleted ${#batch[@]} revision(s)"
    batch=()
  }
  while IFS= read -r arn; do
    [[ -z "$arn" ]] && continue
    batch+=("$arn")
    if [[ ${#batch[@]} -ge 10 ]]; then flush || exit 1; fi
  done <<< "$inactive"
  flush || exit 1
done
echo "task definitions cleaned"
