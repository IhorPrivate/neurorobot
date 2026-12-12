#!/usr/bin/env bats
# deploy-state.sh: T16, T17

load helpers

setup() {
  common_setup
  TD7="arn:aws:ecs:eu-central-1:123456789012:task-definition/neurorobot-demo-backend:7"
}

state_of() { # fixture expected
  run --separate-stderr "$SCRIPTS/deploy-state.sh" "$2" < "$FIXTURES/$1"
}

@test "T16a one COMPLETED deployment with running equal to desired is done" {
  # goes red when done depends on anything but the full condition
  state_of services-done.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "done" ]
}

@test "T16b a PRIMARY IN_PROGRESS deployment next to an ACTIVE one is in_progress" {
  # goes red when a second deployment is ignored
  state_of services-in-progress.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "in_progress" ]
}

@test "T16c running below desired is in_progress even when the rollout is COMPLETED" {
  # goes red when done is returned for COMPLETED regardless of the counts
  state_of services-running-lt-desired.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "in_progress" ]
}

@test "T16d no service is missing" {
  # goes red when an empty services list is read as healthy
  state_of services-missing.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "missing" ]
}

@test "T16e a dash takes the PRIMARY deployment as the expected one" {
  # goes red when - is compared as a literal ARN
  state_of services-done.json -
  [ "$output" = "done" ]
  state_of services-in-progress.json -
  [ "$output" = "in_progress" ]
  state_of services-rolled-back.json -
  [ "$output" = "done" ]
}

@test "T16f input that is not JSON exits 2" {
  # goes red when stdin is not validated
  run --separate-stderr "$SCRIPTS/deploy-state.sh" "$TD7" <<< "not json"
  [ "$status" -eq 2 ]
  [ -z "$output" ]
}

@test "T17a a FAILED PRIMARY rollout is failed" {
  # goes red when FAILED is read as in_progress
  state_of services-failed.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "failed" ]
}

@test "T17b a PRIMARY deployment with another task definition is rolled_back" {
  # goes red when the task-definition comparison is skipped (the rollback would read as done)
  state_of services-rolled-back.json "$TD7"
  [ "$status" -eq 0 ]
  [ "$output" = "rolled_back" ]
}
