#!/usr/bin/env bats
# deploy-service.sh: T19

load helpers

setup() {
  common_setup
  NEW_ARN="arn:aws:ecs:eu-central-1:123456789012:task-definition/neurorobot-demo-backend:4"
  IMAGE="123456789012.dkr.ecr.eu-central-1.amazonaws.com/neurorobot-demo-backend:0123456789abcdef0123456789abcdef01234567"
  reply_fixture ecs.describe-task-definition.1 task-def-backend.json
  reply ecs.register-task-definition.1 "{\"taskDefinition\": {\"taskDefinitionArn\": \"$NEW_ARN\", \"revision\": 4}}"
  reply ecs.update-service.1 '{"service": {"serviceName": "neurorobot-demo-backend"}}'
}

line_of() { # first line number of the stub log matching the pattern
  grep -nE -- "$1" "$STUB_LOG" | head -n 1 | cut -d: -f1
}

deploy() {
  run "$SCRIPTS/deploy-service.sh" neurorobot-demo neurorobot-demo-backend neurorobot-demo-backend backend "$IMAGE" 60
}

@test "T19a describe, register, update and describe-services run in that order" {
  # goes red when a step is missing or out of order
  jq --arg a "$NEW_ARN" '.services[0].deployments[0].taskDefinition = $a' "$FIXTURES/services-done.json" > "$STUB_DIR/ecs.describe-services.1"
  deploy
  [ "$status" -eq 0 ]
  a="$(line_of '^aws ecs describe-task-definition --task-definition neurorobot-demo-backend --include TAGS')"
  b="$(line_of '^aws ecs register-task-definition --cli-input-json file://')"
  c="$(line_of '^aws ecs update-service --cluster neurorobot-demo --service neurorobot-demo-backend')"
  d="$(line_of '^aws ecs describe-services')"
  [ -n "$a" ] && [ -n "$b" ] && [ -n "$c" ] && [ -n "$d" ]
  [ "$a" -lt "$b" ] && [ "$b" -lt "$c" ] && [ "$c" -lt "$d" ]
}

@test "T19b the registered file equals the render output" {
  # goes red when the file sent to register-task-definition is not what render-task-def.sh prints
  jq --arg a "$NEW_ARN" '.services[0].deployments[0].taskDefinition = $a' "$FIXTURES/services-done.json" > "$STUB_DIR/ecs.describe-services.1"
  deploy
  [ "$status" -eq 0 ]
  expected="$("$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURES/task-def-backend.json" | jq -S .)"
  [ "$(jq -S . "$STUB_DIR/captured-1")" = "$expected" ]
}

@test "T19c update-service gets the ARN returned by register, not the family" {
  # goes red when the family is passed to update-service
  jq --arg a "$NEW_ARN" '.services[0].deployments[0].taskDefinition = $a' "$FIXTURES/services-done.json" > "$STUB_DIR/ecs.describe-services.1"
  deploy
  [ "$status" -eq 0 ]
  [ "$(calls "^aws ecs update-service .*--task-definition $NEW_ARN( |\$)")" -eq 1 ]
  [[ "$output" == *"$NEW_ARN"* ]]
}

@test "T19d a rolled-back deployment exits 1" {
  # goes red when the wait does not compare with the new ARN
  reply_fixture ecs.describe-services.1 services-rolled-back.json
  deploy
  [ "$status" -eq 1 ]
}
