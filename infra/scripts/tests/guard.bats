#!/usr/bin/env bats
# guard.sh: T01-T04

load helpers

ARN='arn:aws:iam::123456789012:role/neurorobot-github-deploy'

setup() {
  common_setup
  export GITHUB_WORKFLOW=infra-up
  export GITHUB_REF=refs/heads/main
  export AWS_DEPLOY_ROLE_ARN="$ARN"
  export AWS_REGION=eu-central-1
  export TF_STATE_BUCKET=neurorobot-tfstate-123456789012
}

@test "T01 valid variables on main write configured=true" {
  # goes red when configured=false is written unconditionally
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 0 ]
  [ "$(cat "$GITHUB_OUTPUT")" = "configured=true" ]
}

@test "T02 empty variables write configured=false with a notice naming exactly the missing ones" {
  # goes red when a missing variable exits non-zero
  export AWS_REGION=""
  unset TF_STATE_BUCKET
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 0 ]
  [ "$(cat "$GITHUB_OUTPUT")" = "configured=false" ]
  [[ "$output" == *"::notice title=AWS not configured::infra-up skipped: repository variable(s) AWS_REGION TF_STATE_BUCKET not set"* ]]
  [[ "$output" != *"AWS_DEPLOY_ROLE_ARN"* ]]
}

@test "T03a malformed role ARN exits 1 with ::error::" {
  # goes red when the ARN pattern check is dropped
  export AWS_DEPLOY_ROLE_ARN="arn:aws:iam::12345:role/x"
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 1 ]
  [[ "$output" == *"::error::"*"AWS_DEPLOY_ROLE_ARN"* ]]
}

@test "T03b malformed region exits 1 with ::error::" {
  # goes red when the region pattern check is dropped
  export AWS_REGION="Europe"
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 1 ]
  [[ "$output" == *"::error::"*"AWS_REGION"* ]]
}

@test "T03c malformed bucket exits 1 with ::error::" {
  # goes red when the bucket pattern check is dropped
  export TF_STATE_BUCKET="Bad_Bucket"
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 1 ]
  [[ "$output" == *"::error::"*"TF_STATE_BUCKET"* ]]
}

@test "T03d GITHUB_OUTPUT unset exits 2" {
  # goes red when the script runs without a place to write its decision
  run env -u GITHUB_OUTPUT "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN
  [ "$status" -eq 2 ]
}

@test "T04 a ref other than main writes configured=false and the Not main notice" {
  # goes red when the ref comparison is removed
  export GITHUB_REF=refs/heads/feature/x
  run "$SCRIPTS/guard.sh" AWS_DEPLOY_ROLE_ARN AWS_REGION TF_STATE_BUCKET
  [ "$status" -eq 0 ]
  [ "$(cat "$GITHUB_OUTPUT")" = "configured=false" ]
  [[ "$output" == *"::notice title=Not main::"* ]]
}
