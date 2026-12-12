#!/usr/bin/env bats
# leftover-filter.sh: T30

load helpers

setup() {
  common_setup
  : > "$BATS_TEST_TMPDIR/ignore.txt"
  ALB="arn:aws:elasticloadbalancing:eu-central-1:123456789012:loadbalancer/app/neurorobot-demo/50dc6c495c0c9188"
  INST="arn:aws:ec2:eu-central-1:123456789012:instance/i-0123456789abcdef0"
  SNAP="arn:aws:rds:eu-central-1:123456789012:snapshot:manual-before-demo"
  SEC="arn:aws:secretsmanager:eu-central-1:123456789012:secret:rds!db-0a1b2c3d-1111-2222-3333-444455556666-GhIjKl"
}

filter() { # fixture [ignore file]
  run --separate-stderr "$SCRIPTS/leftover-filter.sh" "${2:-$BATS_TEST_TMPDIR/ignore.txt}" < "$FIXTURES/$1"
}

@test "T30a an ALB ARN is left and the exit code is 1" {
  # goes red when exit 0 is returned although a left line exists
  filter tagging-alb.json
  [ "$status" -eq 1 ]
  [ "$output" = "left $ALB" ]
}

@test "T30b an ARN listed in the ignore file is ignored" {
  # goes red when the ignore file is not consulted
  filter tagging-instance.json "$FIXTURES/ignore-instance.txt"
  [ "$status" -eq 0 ]
  [ "$output" = "ignored $INST" ]
}

@test "T30c a hand-made RDS snapshot and an RDS-managed secret are warnings with exit 0" {
  # goes red when a warning counts as left
  filter tagging-warn.json
  [ "$status" -eq 0 ]
  [ "$output" = "warn $SNAP
warn $SEC" ]
}

@test "T30d a mixed list is classified per ARN and exits 1" {
  # goes red when one class swallows another
  filter tagging-mixed.json "$FIXTURES/ignore-instance.txt"
  [ "$status" -eq 1 ]
  [ "$output" = "left $ALB
ignored $INST
warn $SNAP" ]
}

@test "T30e an empty list prints nothing and exits 0" {
  # goes red when an empty answer is an error
  filter tagging-empty.json
  [ "$status" -eq 0 ]
  [ -z "$output" ]
}

@test "T30f input that is not JSON exits 2" {
  # goes red when stdin is not validated
  run --separate-stderr "$SCRIPTS/leftover-filter.sh" "$BATS_TEST_TMPDIR/ignore.txt" <<< "not json"
  [ "$status" -eq 2 ]
}

@test "T30g a missing ignore file exits 2" {
  # goes red when the ignore file is optional
  run --separate-stderr "$SCRIPTS/leftover-filter.sh" "$BATS_TEST_TMPDIR/nope.txt" < "$FIXTURES/tagging-empty.json"
  [ "$status" -eq 2 ]
}
