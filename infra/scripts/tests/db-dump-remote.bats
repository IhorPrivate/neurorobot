#!/usr/bin/env bats
# remote/db-dump-remote.sh: T27, T28

load helpers

setup() {
  common_setup
  export DB_HOST=neurorobot-demo.cabcdefghijk.eu-central-1.rds.amazonaws.com
  export DB_PORT=5432
  export DB_NAME=neurorobot
  export DB_USER=neurorobot
  export DB_SECRET_ARN='arn:aws:secretsmanager:eu-central-1:123456789012:secret:rds!db-0a1b2c3d-GhIjKl'
  export DUMP_BUCKET=B
  export DUMP_KEY=K
  export AWS_REGION=eu-central-1
  reply secretsmanager.get-secret-value.1 '{"username": "neurorobot", "password": "s3cret"}'
  reply psql.1 "180001"
  reply s3.cp.1 ""
  reply s3api.head-object.1 "1234"
}

client() { # pg_dump --version text
  reply pg_dump.version.1 "$1"
}

@test "T27a a client major below the server major exits 3 and uploads nothing" {
  # goes red when the comparison is the wrong way round (older client passes)
  client "pg_dump (PostgreSQL) 17.6"
  run "$SCRIPTS/remote/db-dump-remote.sh"
  [ "$status" -eq 3 ]
  [ "$(calls '^aws s3 cp')" -eq 0 ]
  [ "$(calls '^pg_dump -Fc')" -eq 0 ]
}

@test "T27b client 18.1 against server 180001 dumps with -Fc to s3://B/K" {
  # goes red when the format flag or the target differ
  client "pg_dump (PostgreSQL) 18.1"
  run "$SCRIPTS/remote/db-dump-remote.sh"
  [ "$status" -eq 0 ]
  [ "$(calls '^pg_dump -Fc ')" -eq 1 ]
  [ "$(calls '^aws s3 cp - s3://B/K$')" -eq 1 ]
  [ "$(cat "$STUB_DIR/stdin-s3.cp")" = "PGDMP" ]
}

@test "T27c a client newer than the server is allowed" {
  # goes red when the check demands equal majors
  client "pg_dump (PostgreSQL) 19.0"
  run "$SCRIPTS/remote/db-dump-remote.sh"
  [ "$status" -eq 0 ]
}

@test "T28a a pg_dump that fails after writing bytes fails the script" {
  # goes red when pipefail is removed (the upload of a truncated dump would count as done)
  client "pg_dump (PostgreSQL) 18.1"
  reply pg_dump.dump.1 "PGDMP"
  reply_exit pg_dump.dump.1 1
  run "$SCRIPTS/remote/db-dump-remote.sh"
  [ "$status" -ne 0 ]
  [[ "$output" != *"dump uploaded"* ]]
}

@test "T28b an empty uploaded object exits 4" {
  # goes red when the size check is removed
  client "pg_dump (PostgreSQL) 18.1"
  reply s3api.head-object.1 "0"
  run "$SCRIPTS/remote/db-dump-remote.sh"
  [ "$status" -eq 4 ]
  [[ "$output" != *"dump uploaded"* ]]
}
