#!/usr/bin/env bash
# Decides whether an AWS workflow may run. Class O: appends to $GITHUB_OUTPUT.
#
# Usage: guard.sh VAR_NAME...
#   env: the named variables, GITHUB_REF, GUARD_ALLOWED_REF (default refs/heads/main),
#        GITHUB_WORKFLOW, GITHUB_OUTPUT
# Output: configured=true|false; on false a ::notice:: says why.
# Exit codes:
#   0  decision written (true or false)
#   1  a set variable is malformed (::error::)
#   2  no arguments, or GITHUB_OUTPUT unset
set -euo pipefail

if [ "$#" -lt 1 ] || [ -z "${GITHUB_OUTPUT:-}" ]; then
  echo "usage: guard.sh VAR_NAME... (GITHUB_OUTPUT must be set)" >&2
  exit 2
fi

workflow="${GITHUB_WORKFLOW:-workflow}"
ref="${GITHUB_REF:-}"
allowed="${GUARD_ALLOWED_REF:-refs/heads/main}"

pattern_for() {
  case "$1" in
    AWS_DEPLOY_ROLE_ARN) echo '^arn:aws[a-z-]*:iam::[0-9]{12}:role/[A-Za-z0-9+=,.@_/-]+$' ;;
    AWS_REGION) echo '^[a-z]{2}(-[a-z]+)+-[0-9]$' ;;
    TF_STATE_BUCKET) echo '^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$' ;;
    *) echo '.' ;;
  esac
}

missing=()
malformed=0
for name in "$@"; do
  if ! [[ "$name" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]]; then
    echo "invalid variable name: $name" >&2
    exit 2
  fi
  value="${!name:-}"
  if [ -z "$value" ]; then
    missing+=("$name")
    continue
  fi
  pattern="$(pattern_for "$name")"
  if ! [[ "$value" =~ $pattern ]]; then
    echo "::error::repository variable $name is malformed"
    malformed=1
  fi
done

if [ "$malformed" -ne 0 ]; then
  exit 1
fi

if [ "${#missing[@]}" -gt 0 ]; then
  echo "configured=false" >> "$GITHUB_OUTPUT"
  echo "::notice title=AWS not configured::${workflow} skipped: repository variable(s) ${missing[*]} not set"
  exit 0
fi

if [ "$ref" != "$allowed" ]; then
  echo "configured=false" >> "$GITHUB_OUTPUT"
  echo "::notice title=Not main::${workflow} runs only on ${allowed}, not ${ref}"
  exit 0
fi

echo "configured=true" >> "$GITHUB_OUTPUT"
