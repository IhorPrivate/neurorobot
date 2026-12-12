#!/usr/bin/env bats
# wait-service.sh: T18

load helpers

setup() {
  common_setup
  TD7="arn:aws:ecs:eu-central-1:123456789012:task-definition/neurorobot-demo-backend:7"
}

@test "T18a in_progress then done exits 0 after two looks" {
  # goes red when the first in_progress answer ends the wait or done is not reached
  reply_fixture ecs.describe-services.1 services-in-progress.json
  reply_fixture ecs.describe-services.2 services-done.json
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend "$TD7" 60
  [ "$status" -eq 0 ]
  [ "$(calls '^aws ecs describe-services --cluster neurorobot-demo --services neurorobot-demo-backend')" -eq 2 ]
}

@test "T18b rolled_back exits 1 and prints the last 10 service events" {
  # goes red when rolled_back exits 0, or the events are not printed or not limited to 10
  reply_fixture ecs.describe-services.1 services-rolled-back.json
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend "$TD7" 60
  [ "$status" -eq 1 ]
  [[ "$output" == *"event-01"* ]]
  [[ "$output" == *"event-10"* ]]
  [[ "$output" != *"event-11"* ]]
}

@test "T18c a failed rollout exits 1" {
  # goes red when FAILED is waited out
  reply_fixture ecs.describe-services.1 services-failed.json
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend "$TD7" 60
  [ "$status" -eq 1 ]
}

@test "T18d a missing service exits 1" {
  # goes red when missing is treated as in_progress until the time-out
  reply_fixture ecs.describe-services.1 services-missing.json
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend "$TD7" 60
  [ "$status" -eq 1 ]
}

@test "T18e always in_progress with TIMEOUT_SECONDS=0 exits 3 with the events" {
  # goes red when the time-out does not end the wait or exits another code
  reply_fixture ecs.describe-services.1 services-in-progress.json
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend "$TD7" 0
  [ "$status" -eq 3 ]
  [[ "$output" == *"::error::"* ]]
  [[ "$output" == *"event-10"* ]]
}

@test "T18f missing arguments exit 2 before any AWS call" {
  # goes red when the argument check is removed
  run "$SCRIPTS/wait-service.sh"
  [ "$status" -eq 2 ]
  run "$SCRIPTS/wait-service.sh" neurorobot-demo neurorobot-demo-backend - abc
  [ "$status" -eq 2 ]
  [ "$(calls '^aws')" -eq 0 ]
}
