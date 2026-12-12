#!/usr/bin/env bash
# Decide whether infra-down destroys the environment.
#
# Usage: down-decision.sh EVENT STATUS CONFIRM
#   EVENT    schedule | workflow_dispatch
#   STATUS   absent | none | active | expired (output of env-status.sh)
#   CONFIRM  the `confirm` input (may be empty)
# Output (class O): appends proceed=true|false and status=<STATUS> to $GITHUB_OUTPUT;
#   a ::notice:: on stdout saying why when proceed is false.
#   schedule: proceed only for expired. workflow_dispatch: proceed only when CONFIRM is
#   `demo`, for any STATUS (so `absent` still runs the leftover check).
# Exit codes:
#   0  decision written
#   2  wrong argument count, unknown EVENT, or GITHUB_OUTPUT unset
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: down-decision.sh EVENT STATUS CONFIRM" >&2
  exit 2
fi
if [[ -z "${GITHUB_OUTPUT:-}" ]]; then
  echo "GITHUB_OUTPUT is not set" >&2
  exit 2
fi

event="$1"
status="$2"
confirm="$3"
proceed=false
reason=""

case "$event" in
  schedule)
    if [[ "$status" == "expired" ]]; then
      proceed=true
    else
      reason="scheduled run: environment status is '$status', only an expired environment is destroyed"
    fi
    ;;
  workflow_dispatch)
    if [[ "$confirm" == "demo" ]]; then
      proceed=true
    else
      reason="confirmation is not 'demo', nothing destroyed"
    fi
    ;;
  *)
    echo "unknown event: $event" >&2
    exit 2
    ;;
esac

if [[ "$proceed" == "false" ]]; then
  echo "::notice title=infra-down skipped::$reason"
fi
{
  echo "proceed=$proceed"
  echo "status=$status"
} >> "$GITHUB_OUTPUT"
