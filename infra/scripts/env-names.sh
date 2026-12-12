#!/usr/bin/env bash
# Prints the frozen names of the demo environment as key=value lines. Class V.
#
# Usage: env-names.sh [ACCOUNT_ID REGION]
#   With both arguments also prints registry=<account>.dkr.ecr.<region>.amazonaws.com
# Exit codes:
#   0  printed
#   2  account not 12 digits, bad region, or only one argument
set -euo pipefail

if [ "$#" -ne 0 ] && [ "$#" -ne 2 ]; then
  echo "usage: env-names.sh [ACCOUNT_ID REGION]" >&2
  exit 2
fi
if [ "$#" -eq 2 ]; then
  account="$1"
  region="$2"
  if ! [[ "$account" =~ ^[0-9]{12}$ ]]; then
    echo "account id must be 12 digits" >&2
    exit 2
  fi
  if ! [[ "$region" =~ ^[a-z]{2}(-[a-z]+)+-[0-9]$ ]]; then
    echo "bad region: $region" >&2
    exit 2
  fi
fi

cat <<NAMES
app=neurorobot
env=demo
cluster=neurorobot-demo
backend_service=neurorobot-demo-backend
frontend_service=neurorobot-demo-frontend
backend_family=neurorobot-demo-backend
frontend_family=neurorobot-demo-frontend
backend_container=backend
frontend_container=frontend
backend_repo=neurorobot-demo-backend
frontend_repo=neurorobot-demo-frontend
alb_name=neurorobot-demo
dump_prefix=dumps/demo/
NAMES
if [ "$#" -eq 2 ]; then
  echo "registry=${1}.dkr.ecr.${2}.amazonaws.com"
fi
