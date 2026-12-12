#!/usr/bin/env bats
# db-dump.sh: T24, T25, T26

load helpers

setup() {
  common_setup
  TS=20261210T100000Z
  INSTANCE=i-0123456789abcdef0
}

online_and_success() {
  reply_fixture ssm.describe-instance-information.1 ssm-online.json
  reply_fixture ssm.send-command.1 ssm-send-command.json
  reply_fixture ssm.get-command-invocation.1 ssm-invocation-success.json
}

@test "T24a send-command targets the bastion with AWS-RunShellScript" {
  # goes red when another instance or document is used
  online_and_success
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 0 ]
  [ "$(calls "^aws ssm send-command --instance-ids $INSTANCE --document-name AWS-RunShellScript --parameters file://")" -eq 1 ]
}

@test "T24b the parameters file holds the export lines, the key and the remote script" {
  # goes red when demo/ is dropped from the key, a value is not exported, or the remote script is not sent
  online_and_success
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 0 ]
  params="$STUB_DIR/captured-1"
  [ "$(jq -r '.commands | length' "$params")" -eq 1 ]
  [ "$(jq -r '.executionTimeout[0]' "$params")" = "1800" ]
  script="$(jq -r '.commands[0]' "$params")"
  [[ "$script" == *"export DUMP_KEY='dumps/demo/$TS.dump'"* ]]
  [[ "$script" == *"export DUMP_BUCKET='neurorobot-dumps-123456789012'"* ]]
  [[ "$script" == *"export DB_HOST='neurorobot-demo.cabcdefghijk.eu-central-1.rds.amazonaws.com'"* ]]
  [[ "$script" == *"export DB_PORT='5432'"* ]]
  [[ "$script" == *"export DB_NAME='neurorobot'"* ]]
  [[ "$script" == *"export DB_USER='neurorobot'"* ]]
  [[ "$script" == *"export DB_SECRET_ARN='arn:aws:secretsmanager:eu-central-1:123456789012:secret:rds!db-"* ]]
  [[ "$script" == *"export AWS_REGION='eu-central-1'"* ]]
  [[ "$script" == *"$(cat "$SCRIPTS/remote/db-dump-remote.sh")"* ]]
}

@test "T24c the result is dump=done with the s3 URI of the object" {
  # goes red when the URI or the key differ from dumps/demo/<timestamp>.dump
  online_and_success
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 0 ]
  [ "$(output_value dump)" = "done" ]
  [ "$(output_value dump_uri)" = "s3://neurorobot-dumps-123456789012/dumps/demo/$TS.dump" ]
}

@test "T25a a Failed invocation exits 1 and prints the remote stderr" {
  # goes red when Failed is treated as success
  reply_fixture ssm.describe-instance-information.1 ssm-online.json
  reply_fixture ssm.send-command.1 ssm-send-command.json
  reply_fixture ssm.get-command-invocation.1 ssm-invocation-failed.json
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 1 ]
  [[ "$output" == *"pg_dump 17 is older than server 18: refusing to dump"* ]]
  [ -z "$(output_value dump)" ]
}

@test "T25b the same failure with FORCE=true exits 0 with a warning and dump=forced" {
  # goes red when FORCE is ignored
  reply_fixture ssm.describe-instance-information.1 ssm-online.json
  reply_fixture ssm.send-command.1 ssm-send-command.json
  reply_fixture ssm.get-command-invocation.1 ssm-invocation-failed.json
  FORCE=true run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 0 ]
  [[ "$output" == *"::warning"* ]]
  [ "$(output_value dump)" = "forced" ]
}

@test "T25c an instance that is never Online in SSM exits 1 without sending a command" {
  # goes red when the wait for Online is skipped or never fails
  reply_fixture ssm.describe-instance-information.1 ssm-connection-lost.json
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 1 ]
  [ "$(calls '^aws ssm send-command')" -eq 0 ]
  [ "$(calls '^aws ssm describe-instance-information')" -eq 12 ]
}

@test "T25d a command that stays InProgress and then succeeds is waited for" {
  # goes red when the first non-final status is read as the result
  reply_fixture ssm.describe-instance-information.1 ssm-online.json
  reply_fixture ssm.send-command.1 ssm-send-command.json
  reply_fixture ssm.get-command-invocation.1 ssm-invocation-in-progress.json
  reply_fixture ssm.get-command-invocation.2 ssm-invocation-success.json
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-valid.json" "$TS"
  [ "$status" -eq 0 ]
  [ "$(calls '^aws ssm get-command-invocation')" -eq 2 ]
}

@test "T26a outputs without a bastion give dump=skipped, a notice and no AWS call" {
  # goes red when an environment that is not there is dumped, or the skip is not announced
  run "$SCRIPTS/db-dump.sh" "$FIXTURES/outputs-empty.json" "$TS"
  [ "$status" -eq 0 ]
  [ "$(output_value dump)" = "skipped" ]
  [[ "$output" == *"::notice"* ]]
  [ "$(calls '^aws')" -eq 0 ]
}

@test "T26b a db_name with shell syntax exits 2 and nothing is sent" {
  # goes red when the db_name pattern check is removed
  jq '.db_name.value = "x;rm -rf /"' "$FIXTURES/outputs-valid.json" > "$BATS_TEST_TMPDIR/bad.json"
  run "$SCRIPTS/db-dump.sh" "$BATS_TEST_TMPDIR/bad.json" "$TS"
  [ "$status" -eq 2 ]
  [ "$(calls '^aws')" -eq 0 ]
}

@test "T26c a malformed secret ARN exits 2 and nothing is sent" {
  # goes red when the secret ARN pattern check is removed
  jq '.db_secret_arn.value = "arn:aws:secretsmanager:eu-central-1:1:secret:x'"'"'; id #"' "$FIXTURES/outputs-valid.json" > "$BATS_TEST_TMPDIR/bad.json"
  run "$SCRIPTS/db-dump.sh" "$BATS_TEST_TMPDIR/bad.json" "$TS"
  [ "$status" -eq 2 ]
  [ "$(calls '^aws')" -eq 0 ]
}

@test "T26d bad input is turned into dump=forced by FORCE=true" {
  # goes red when FORCE does not cover bad input
  jq '.db_name.value = "x;rm -rf /"' "$FIXTURES/outputs-valid.json" > "$BATS_TEST_TMPDIR/bad.json"
  FORCE=true run "$SCRIPTS/db-dump.sh" "$BATS_TEST_TMPDIR/bad.json" "$TS"
  [ "$status" -eq 0 ]
  [ "$(output_value dump)" = "forced" ]
  [ "$(calls '^aws')" -eq 0 ]
}
