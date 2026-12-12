#!/usr/bin/env bash
# Check that nothing tagged app=neurorobot, env=demo is left after destroy.
#
# Usage: leftovers.sh [DOMAIN_NAME]
# Env:   RETRY_SECONDS      seconds between attempts (default 30)
#        LEFTOVER_ATTEMPTS  attempts (default 10; the tagging API is eventually consistent)
# Each attempt lists all pages of `resourcegroupstaggingapi get-resources` for the two tags.
# Ignored: instances tagged so in state `terminated` and cluster neurorobot-demo when INACTIVE.
# With DOMAIN_NAME: also fails while an A record named DOMAIN_NAME. is in its hosted zone.
# Class A: logs to stdout, the exit code is the result.
# Exit codes:
#   0  nothing left (warnings printed)
#   1  leftovers listed, or an AWS error
#   2  bad DOMAIN_NAME or numeric env (before any AWS call)
set -euo pipefail

domain="${1:-}"
retry="${RETRY_SECONDS:-30}"
attempts="${LEFTOVER_ATTEMPTS:-10}"
if [[ $# -gt 1 || ! "$retry" =~ ^[0-9]+$ || ! "$attempts" =~ ^[1-9][0-9]*$ ]]; then
  echo "usage: leftovers.sh [DOMAIN_NAME]" >&2
  exit 2
fi
if [[ -n "$domain" && ! "$domain" =~ ^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$ ]]; then
  echo "bad DOMAIN_NAME: $domain" >&2
  exit 2
fi

here="$(dirname "${BASH_SOURCE[0]}")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

fetch_resources() { # writes $work/resources.json
  local token="" page
  echo '{"ResourceTagMappingList":[]}' > "$work/resources.json"
  while :; do
    if [[ -n "$token" ]]; then
      page=$(aws resourcegroupstaggingapi get-resources --tag-filters Key=app,Values=neurorobot Key=env,Values=demo \
        --pagination-token "$token" --output json) || return 1
    else
      page=$(aws resourcegroupstaggingapi get-resources --tag-filters Key=app,Values=neurorobot Key=env,Values=demo \
        --output json) || return 1
    fi
    jq -s '{ResourceTagMappingList: (.[0].ResourceTagMappingList + .[1].ResourceTagMappingList)}' \
      "$work/resources.json" <(echo "$page") > "$work/merged.json"
    mv "$work/merged.json" "$work/resources.json"
    token=$(jq -r '.PaginationToken // empty' <<< "$page")
    [[ -z "$token" ]] && break
  done
}

build_ignore_file() { # writes $work/ignore.txt
  local instances cluster account region
  : > "$work/ignore.txt"
  instances=$(aws ec2 describe-instances --filters Name=tag:app,Values=neurorobot Name=tag:env,Values=demo \
    Name=instance-state-name,Values=terminated --output json) || return 1
  region="${AWS_REGION:-${AWS_DEFAULT_REGION:-}}"
  account=$(aws sts get-caller-identity --output json | jq -r '.Account') || return 1
  jq -r --arg r "$region" --arg a "$account" \
    '.Reservations[].Instances[] | "arn:aws:ec2:\($r):\($a):instance/\(.InstanceId)"' <<< "$instances" >> "$work/ignore.txt"
  cluster=$(aws ecs describe-clusters --clusters neurorobot-demo --output json) || return 1
  jq -r '.clusters[]? | select(.status == "INACTIVE") | .clusterArn' <<< "$cluster" >> "$work/ignore.txt"
}

status=1
for ((i = 1; i <= attempts; i++)); do
  fetch_resources || { echo "::error::get-resources failed"; exit 1; }
  build_ignore_file || { echo "::error::cannot build the ignore list"; exit 1; }
  rc=0
  report=$("$here/leftover-filter.sh" "$work/ignore.txt" < "$work/resources.json") || rc=$?
  if [[ $rc -eq 0 ]]; then
    grep '^warn ' <<< "$report" | sed 's/^warn /::warning::kept on purpose: /' || true
    status=0
    break
  fi
  if [[ $rc -ne 1 ]]; then
    echo "::error::leftover-filter failed with $rc"
    exit 1
  fi
  echo "attempt $i of $attempts: resources still listed"
  grep '^left ' <<< "$report" || true
  if ((i < attempts)); then sleep "$retry"; fi
done

if [[ $status -ne 0 ]]; then
  echo "::error::resources tagged app=neurorobot env=demo are left: delete them by hand, then run infra-down again"
  exit 1
fi

if [[ -n "$domain" ]]; then
  zones=$(aws route53 list-hosted-zones-by-name --dns-name "$domain" --output json) || { echo "::error::route53 list failed"; exit 1; }
  zone_id=$(jq -r --arg d "$domain." '[.HostedZones[] | select(.Name == $d)][0].Id // empty' <<< "$zones")
  if [[ -n "$zone_id" ]]; then
    records=$(aws route53 list-resource-record-sets --hosted-zone-id "$zone_id" --output json) || { echo "::error::route53 list failed"; exit 1; }
    if jq -e --arg d "$domain." '.ResourceRecordSets[] | select(.Type == "A" and .Name == $d)' <<< "$records" > /dev/null; then
      echo "::error::A record $domain. is still in the hosted zone"
      exit 1
    fi
  fi
fi
echo "nothing is left"
