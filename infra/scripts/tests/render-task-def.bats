#!/usr/bin/env bats
# render-task-def.sh: T13, T14, T15

load helpers

setup() {
  common_setup
  FIXTURE="$FIXTURES/task-def-backend.json"
  IMAGE="123456789012.dkr.ecr.eu-central-1.amazonaws.com/neurorobot-demo-backend:0123456789abcdef0123456789abcdef01234567"
}

@test "T13a only the image of the named container is replaced" {
  # goes red when .image is set on every container, or any other field changes
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 0 ]
  [ "$(jq -r '.containerDefinitions[0].image' <<< "$output")" = "$IMAGE" ]
  # the other container keeps its image
  [ "$(jq -r '.containerDefinitions[1].image' <<< "$output")" = "public.ecr.aws/docker/library/busybox:1.37" ]
  # everything else equals the live task definition minus the fields register-task-definition refuses
  expected="$(jq -S 'del(.taskDefinition.taskDefinitionArn, .taskDefinition.revision, .taskDefinition.status, .taskDefinition.requiresAttributes, .taskDefinition.compatibilities, .taskDefinition.registeredAt, .taskDefinition.registeredBy)
    | .taskDefinition | del(.containerDefinitions[0].image)' "$FIXTURE")"
  actual="$(jq -S 'del(.tags) | del(.containerDefinitions[0].image)' <<< "$output")"
  [ "$actual" = "$expected" ]
}

@test "T13b the Terraform-owned fields of the backend container survive" {
  # goes red when environment, secrets, health check, logging, memory or ports are lost
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 0 ]
  out="$output"
  [ "$(jq '.containerDefinitions[0].environment | length' <<< "$out")" -eq 7 ]
  [ "$(jq '.containerDefinitions[0].secrets | length' <<< "$out")" -eq 3 ]
  [ "$(jq '.containerDefinitions[0].healthCheck.startPeriod' <<< "$out")" -eq 60 ]
  [ "$(jq -r '.containerDefinitions[0].logConfiguration.logDriver' <<< "$out")" = "awslogs" ]
  [ "$(jq '.containerDefinitions[0].memory' <<< "$out")" -eq 1024 ]
  [ "$(jq -c '.containerDefinitions[0].portMappings' <<< "$out")" = '[{"containerPort":8080,"hostPort":0,"protocol":"tcp"}]' ]
  [ "$(jq -r '.family' <<< "$out")" = "neurorobot-demo-backend" ]
  [ "$(jq -r '.taskRoleArn' <<< "$out")" = "arn:aws:iam::123456789012:role/neurorobot-demo-backend-task" ]
  [ "$(jq -r '.executionRoleArn' <<< "$out")" = "arn:aws:iam::123456789012:role/neurorobot-demo-task-execution" ]
  [ "$(jq -r '.networkMode' <<< "$out")" = "bridge" ]
}

@test "T14a the output has none of the fields that only describe a registered revision" {
  # goes red when revision (or another read-only field) is kept
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 0 ]
  for key in taskDefinitionArn revision status requiresAttributes compatibilities registeredAt registeredBy deregisteredAt; do
    [ "$(jq --arg k "$key" 'has($k)' <<< "$output")" = "false" ]
  done
}

@test "T14b every top-level key is an input key of RegisterTaskDefinition" {
  # goes red when a key that register-task-definition rejects is left in
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 0 ]
  allowed='["family","taskRoleArn","executionRoleArn","networkMode","containerDefinitions","volumes","placementConstraints","requiresCompatibilities","cpu","memory","tags","pidMode","ipcMode","proxyConfiguration","inferenceAccelerators","ephemeralStorage","runtimePlatform","enableFaultInjection"]'
  [ "$(jq --argjson a "$allowed" 'keys - $a | length' <<< "$output")" -eq 0 ]
}

@test "T14c the tags of the input are copied" {
  # goes red when tags are dropped (the leftover check would not find the revision)
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 0 ]
  [ "$(jq -cS '.tags' <<< "$output")" = "$(jq -cS '.tags' "$FIXTURE")" ]
  [ "$(jq '.tags | length' <<< "$output")" -eq 2 ]
}

@test "T15a an unknown container exits 2 with nothing on stdout" {
  # goes red when the container count check is skipped
  run --separate-stderr "$SCRIPTS/render-task-def.sh" worker "$IMAGE" < "$FIXTURE"
  [ "$status" -eq 2 ]
  [ -z "$output" ]
}

@test "T15b a container name found twice exits 2 with nothing on stdout" {
  # goes red when the check accepts more than one match
  jq '.taskDefinition.containerDefinitions += [.taskDefinition.containerDefinitions[0]]' "$FIXTURE" > "$BATS_TEST_TMPDIR/twice.json"
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "$IMAGE" < "$BATS_TEST_TMPDIR/twice.json"
  [ "$status" -eq 2 ]
  [ -z "$output" ]
}

@test "T15c an empty image exits 2 with nothing on stdout" {
  # goes red when an empty image is written into the revision
  run --separate-stderr "$SCRIPTS/render-task-def.sh" backend "" < "$FIXTURE"
  [ "$status" -eq 2 ]
  [ -z "$output" ]
}
