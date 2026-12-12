#!/usr/bin/env bash
# Dump the demo database to S3. Runs on the bastion as root (Amazon Linux 2023: aws, python3,
# pg_dump, psql; no jq). Sent by db-dump.sh through SSM with the variables below exported.
#
# Env (all required): DB_HOST DB_PORT DB_NAME DB_USER DB_SECRET_ARN DUMP_BUCKET DUMP_KEY AWS_REGION
# Class A: logs to stdout, the exit code is the result.
# Exit codes:
#   0  dump uploaded and verified non-empty
#   3  pg_dump major version is lower than the server's (nothing uploaded)
#   4  the uploaded object is empty
#   other non-zero: a failed command (set -e, pipefail)
set -euo pipefail

: "${DB_HOST:?}" "${DB_PORT:?}" "${DB_NAME:?}" "${DB_USER:?}" "${DB_SECRET_ARN:?}" "${DUMP_BUCKET:?}" "${DUMP_KEY:?}" "${AWS_REGION:?}"
export AWS_REGION AWS_DEFAULT_REGION="$AWS_REGION"

PGPASSWORD=$(aws secretsmanager get-secret-value --secret-id "$DB_SECRET_ARN" --query SecretString --output text \
  | python3 -c 'import json,sys;print(json.load(sys.stdin)["password"])')
export PGPASSWORD

client_major=$(pg_dump --version | sed -E 's/^[^0-9]*([0-9]+).*/\1/')
server_num=$(psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" -tAc 'SHOW server_version_num')
server_major=$((server_num / 10000))
echo "pg_dump major $client_major, server major $server_major"
if ((client_major < server_major)); then
  echo "pg_dump $client_major is older than server $server_major: refusing to dump" >&2
  exit 3
fi

pg_dump -Fc -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" | aws s3 cp - "s3://$DUMP_BUCKET/$DUMP_KEY"

size=$(aws s3api head-object --bucket "$DUMP_BUCKET" --key "$DUMP_KEY" --query ContentLength --output text)
if [[ ! "$size" =~ ^[0-9]+$ || "$size" -le 0 ]]; then
  echo "uploaded object is empty" >&2
  exit 4
fi
echo "dump uploaded: s3://$DUMP_BUCKET/$DUMP_KEY ($size bytes)"
