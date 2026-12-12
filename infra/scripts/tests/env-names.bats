#!/usr/bin/env bats
# env-names.sh: T05

load helpers

setup() {
  common_setup
}

EXPECTED='app=neurorobot
env=demo
cluster=neurorobot-demo
backend_service=neurorobot-demo-backend
frontend_service=neurorobot-demo-frontend
backend_family=neurorobot-demo-backend
frontend_family=neurorobot-demo-frontend
backend_container=backend
frontend_container=frontend
backend_repo=neurorobot-demo-backend
frontend_repo=neurorobot-demo-frontend
alb_name=neurorobot-demo
dump_prefix=dumps/demo/'

@test "T05a prints exactly the 13 frozen names" {
  # goes red when any name differs, for example -frontend becomes -web
  run --separate-stderr "$SCRIPTS/env-names.sh"
  [ "$status" -eq 0 ]
  [ "$output" = "$EXPECTED" ]
  [ "${#lines[@]}" -eq 13 ]
}

@test "T05b with account and region also prints the registry" {
  # goes red when the registry line is missing or malformed
  run --separate-stderr "$SCRIPTS/env-names.sh" 123456789012 eu-central-1
  [ "$status" -eq 0 ]
  [ "$output" = "$EXPECTED
registry=123456789012.dkr.ecr.eu-central-1.amazonaws.com" ]
}

@test "T05c a bad account or region exits 2 and prints nothing" {
  # goes red when the account or region is not validated
  run --separate-stderr "$SCRIPTS/env-names.sh" 12345 eu-central-1
  [ "$status" -eq 2 ]
  [ -z "$output" ]
  run --separate-stderr "$SCRIPTS/env-names.sh" 123456789012 "EU Central"
  [ "$status" -eq 2 ]
  [ -z "$output" ]
}
