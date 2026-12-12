#!/usr/bin/env bats
# env-status.sh: T10

load helpers

setup() {
  common_setup
}

status_with() { # fixture
  reply_fixture ecs.describe-clusters.1 "$1"
  run --separate-stderr "$SCRIPTS/env-status.sh" neurorobot-demo "$NOW_FIXED"
}

@test "T10a a missing cluster is absent" {
  # goes red when a failures entry is not treated as absent
  status_with clusters-missing.json
  [ "$status" -eq 0 ]
  [ "$output" = "absent" ]
}

@test "T10b an INACTIVE cluster is absent" {
  # goes red when INACTIVE is treated as present
  status_with clusters-inactive.json
  [ "$status" -eq 0 ]
  [ "$output" = "absent" ]
}

@test "T10c an ACTIVE cluster without a ttl tag is none" {
  # goes red when a missing tag is read as expired or active
  status_with clusters-active-no-ttl.json
  [ "$status" -eq 0 ]
  [ "$output" = "none" ]
}

@test "T10d a past ttl tag is expired" {
  # goes red when the tag is ignored
  status_with clusters-active-ttl-past.json
  [ "$status" -eq 0 ]
  [ "$output" = "expired" ]
}

@test "T10e a future ttl tag is active" {
  # goes red when a future tag is reported expired
  status_with clusters-active-ttl-future.json
  [ "$status" -eq 0 ]
  [ "$output" = "active" ]
}

@test "T10f the AWS call asks for the tags of the named cluster" {
  # goes red when --include TAGS is dropped (the tags would not come back)
  status_with clusters-active-ttl-future.json
  [ "$(calls '^aws ecs describe-clusters --clusters neurorobot-demo --include TAGS')" -eq 1 ]
}

@test "T10g a malformed ttl tag exits 2" {
  # goes red when the tag value is not validated
  status_with clusters-active-ttl-malformed.json
  [ "$status" -eq 2 ]
}

@test "T10h an AWS error exits 1" {
  # goes red when a failed call is read as an empty answer
  reply_exit ecs.describe-clusters.1 254
  run --separate-stderr "$SCRIPTS/env-status.sh" neurorobot-demo "$NOW_FIXED"
  [ "$status" -eq 1 ]
}
