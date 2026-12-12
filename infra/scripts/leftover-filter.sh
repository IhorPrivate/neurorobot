#!/usr/bin/env bash
# Classify the resources the tagging API still reports for the environment.
#
# Usage: leftover-filter.sh IGNORE_FILE < get-resources.json
#   IGNORE_FILE  file with one ARN per line (resources that are gone but still listed)
#   stdin        output of `aws resourcegroupstaggingapi get-resources`
# Stdout (class V), one line per ARN of .ResourceTagMappingList[].ResourceARN:
#   ignored <arn>  listed in IGNORE_FILE
#   warn <arn>     hand-made RDS snapshot (:rds:...:snapshot:) or RDS-managed secret (:secret:rds!)
#   left <arn>     anything else
# Exit codes:
#   0  no `left` line
#   1  at least one `left` line
#   2  IGNORE_FILE missing or stdin is not JSON of the expected shape
set -euo pipefail

if [[ $# -ne 1 || ! -f "$1" ]]; then
  echo "usage: leftover-filter.sh IGNORE_FILE < get-resources.json (IGNORE_FILE must exist)" >&2
  exit 2
fi
ignore_file="$1"

arns=$(jq -r '.ResourceTagMappingList[].ResourceARN' 2>/dev/null) || {
  echo "stdin is not the JSON of get-resources" >&2
  exit 2
}

left=0
while IFS= read -r arn; do
  [[ -z "$arn" ]] && continue
  if grep -Fxq -- "$arn" "$ignore_file"; then
    echo "ignored $arn"
  elif [[ "$arn" =~ :rds:[^:]*:[0-9]*:snapshot: || "$arn" == *":secret:rds!"* ]]; then
    echo "warn $arn"
  else
    echo "left $arn"
    left=1
  fi
done <<< "$arns"

exit "$left"
