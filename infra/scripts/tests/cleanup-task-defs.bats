#!/usr/bin/env bats
# cleanup-task-defs.sh: T29

load helpers

setup() {
  common_setup
  reply_fixture ecs.list-task-definitions.1 list-task-definitions-active.json
  reply_fixture ecs.list-task-definitions.2 list-task-definitions-inactive.json
  reply_fixture ecs.list-task-definitions.3 list-task-definitions-empty.json
  reply_fixture ecs.deregister-task-definition.1 deregister-task-definition.json
  reply_fixture ecs.delete-task-definitions.1 delete-task-definitions.json
}

@test "T29a three ACTIVE revisions are deregistered" {
  # goes red when ACTIVE revisions are skipped
  run "$SCRIPTS/cleanup-task-defs.sh" fam-a fam-b
  [ "$status" -eq 0 ]
  [ "$(calls '^aws ecs deregister-task-definition ')" -eq 3 ]
}

@test "T29b twelve INACTIVE revisions are deleted in two batches of 10 and 2" {
  # goes red when the batch size is 100 (one call) or above the API limit of 10
  run "$SCRIPTS/cleanup-task-defs.sh" fam-a fam-b
  [ "$status" -eq 0 ]
  [ "$(calls '^aws ecs delete-task-definitions ')" -eq 2 ]
  sizes="$(grep '^aws ecs delete-task-definitions ' "$STUB_LOG" | sed -E 's/^aws ecs delete-task-definitions --task-definitions //; s/ --output json$//' | awk '{print NF}' | paste -sd, -)"
  [ "$sizes" = "10,2" ]
}

@test "T29c every family is listed for both statuses" {
  # goes red when a family or a status is not asked for
  run "$SCRIPTS/cleanup-task-defs.sh" fam-a fam-b
  [ "$status" -eq 0 ]
  for fam in fam-a fam-b; do
    for st in ACTIVE INACTIVE; do
      [ "$(calls "^aws ecs list-task-definitions --family-prefix $fam --status $st")" -eq 1 ]
    done
  done
}

@test "T29d an AWS error exits 1" {
  # goes red when a failed deregister is ignored
  reply_exit ecs.deregister-task-definition.1 255
  run "$SCRIPTS/cleanup-task-defs.sh" fam-a fam-b
  [ "$status" -eq 1 ]
}
