#!/usr/bin/env bash
# Dump the demo database through the bastion (SSM send-command) into the dumps bucket.
#
# Usage: db-dump.sh OUTPUTS_JSON [TIMESTAMP]
#   OUTPUTS_JSON  `terraform output -json` of the env stack
#   TIMESTAMP     YYYYMMDDTHHMMSSZ, default: now (key dumps/demo/<TIMESTAMP>.dump)
# Env:   FORCE         true turns every failure into a warning and exit 0 (default false)
#        POLL_SECONDS  sleep between polls (default 15)
# Output (class O): dump=done|skipped|forced and dump_uri=s3://<bucket>/<key> in $GITHUB_OUTPUT;
#   workflow commands on stdout. Without bastion_instance_id in OUTPUTS_JSON: dump=skipped, no AWS call.
# Exit codes:
#   0  done or skipped, or any failure with FORCE=true (dump=forced)
#   1  dump failed
#   2  bad input (before any AWS call), or GITHUB_OUTPUT unset
set -euo pipefail

if [[ -z "${GITHUB_OUTPUT:-}" ]]; then
  echo "GITHUB_OUTPUT is not set" >&2
  exit 2
fi

force="${FORCE:-false}"
poll="${POLL_SECONDS:-15}"
here="$(dirname "${BASH_SOURCE[0]}")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

run() { # the dump itself; returns 0, 1 failure, 2 bad input
  if [[ $# -lt 1 || $# -gt 2 ]]; then
    echo "usage: db-dump.sh OUTPUTS_JSON [TIMESTAMP]" >&2
    return 2
  fi
  local outputs="$1" ts
  ts="${2:-$(date -u +%Y%m%dT%H%M%SZ)}"
  if [[ ! -f "$outputs" ]] || ! jq -e 'type == "object"' "$outputs" > /dev/null 2>&1; then
    echo "not a terraform outputs file: $outputs" >&2
    return 2
  fi
  if [[ ! "$ts" =~ ^[0-9]{8}T[0-9]{6}Z$ ]]; then
    echo "bad TIMESTAMP: $ts" >&2
    return 2
  fi
  if ! jq -e '.bastion_instance_id.value | strings | length > 0' "$outputs" > /dev/null 2>&1; then
    echo "::notice title=No database dump::no bastion_instance_id in the outputs, nothing to dump"
    echo "dump=skipped" >> "$GITHUB_OUTPUT"
    return 0
  fi

  local host port name user secret bucket region instance
  host=$(jq -r '.db_address.value // empty' "$outputs")
  port=$(jq -r '.db_port.value // empty' "$outputs")
  name=$(jq -r '.db_name.value // empty' "$outputs")
  user=$(jq -r '.db_username.value // empty' "$outputs")
  secret=$(jq -r '.db_secret_arn.value // empty' "$outputs")
  bucket=$(jq -r '.dump_bucket.value // empty' "$outputs")
  region=$(jq -r '.aws_region.value // empty' "$outputs")
  instance=$(jq -r '.bastion_instance_id.value' "$outputs")

  local bad=0
  check() { [[ "$2" =~ $3 ]] || { echo "bad $1: '$2'" >&2; bad=1; }; }
  check db_address "$host" '^[a-z0-9.-]+$'
  check db_port "$port" '^[0-9]{2,5}$'
  check db_name "$name" '^[a-z_][a-z0-9_]{0,62}$'
  check db_username "$user" '^[a-z_][a-z0-9_]{0,62}$'
  check db_secret_arn "$secret" '^arn:aws[a-z-]*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@!-]+$'
  check dump_bucket "$bucket" '^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$'
  check aws_region "$region" '^[a-z]{2}(-[a-z]+)+-[0-9]$'
  check bastion_instance_id "$instance" '^i-[0-9a-f]{8,17}$'
  [[ $bad -eq 0 ]] || return 2

  local key="dumps/demo/$ts.dump" i state
  export AWS_REGION="$region" AWS_DEFAULT_REGION="$region"

  echo "waiting for the bastion $instance to be reachable through SSM"
  state=""
  for ((i = 1; i <= 12; i++)); do
    state=$(aws ssm describe-instance-information --filters "Key=InstanceIds,Values=$instance" --output json \
      | jq -r '.InstanceInformationList[0].PingStatus // "Missing"') || state="Error"
    [[ "$state" == "Online" ]] && break
    echo "ssm ping status: $state (poll $i of 12)"
    ((i < 12)) && sleep "$poll"
  done
  if [[ "$state" != "Online" ]]; then
    echo "::error::bastion not Online in SSM (last status: $state)"
    return 1
  fi

  {
    for pair in "DB_HOST=$host" "DB_PORT=$port" "DB_NAME=$name" "DB_USER=$user" "DB_SECRET_ARN=$secret" \
      "DUMP_BUCKET=$bucket" "DUMP_KEY=$key" "AWS_REGION=$region"; do
      printf "export %s='%s'\n" "${pair%%=*}" "${pair#*=}"
    done
    cat "$here/remote/db-dump-remote.sh"
  } > "$work/commands.sh"
  jq -n --rawfile script "$work/commands.sh" '{commands: [$script], executionTimeout: ["1800"]}' > "$work/parameters.json"  || return 1

  local command_id
  command_id=$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript \
    --parameters "file://$work/parameters.json" --output json | jq -r '.Command.CommandId') || return 1
  echo "ssm command $command_id sent"

  local invocation
  while :; do
    sleep "$poll"
    invocation=$(aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance" --output json) \
      || { echo "::error::get-command-invocation failed"; return 1; }
    state=$(jq -r '.Status' <<< "$invocation")
    case "$state" in
      Success | Failed | Cancelled | TimedOut) break ;;
      *) echo "command status: $state" ;;
    esac
  done
  echo "--- stdout of the dump command ---"
  jq -r '.StandardOutputContent // ""' <<< "$invocation"
  echo "--- stderr of the dump command ---"
  jq -r '.StandardErrorContent // ""' <<< "$invocation"
  if [[ "$state" != "Success" ]]; then
    echo "::error::database dump ended with status $state"
    return 1
  fi
  {
    echo "dump=done"
    echo "dump_uri=s3://$bucket/$key"
  } >> "$GITHUB_OUTPUT"
  echo "dump written to s3://$bucket/$key"
}

rc=0
run "$@" || rc=$?
if [[ $rc -ne 0 && "$force" == "true" ]]; then
  echo "::warning title=Dump failed, forced::database dump failed (exit $rc); continuing because force is set"
  echo "dump=forced" >> "$GITHUB_OUTPUT"
  exit 0
fi
exit "$rc"
