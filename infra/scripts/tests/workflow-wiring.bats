#!/usr/bin/env bats
# Wiring between the workflows, the scripts and the Terraform outputs: T37, T38

load helpers

setup() {
  common_setup
  PIPELINES="cd infra-up infra-down"
}

# call_args FILE SCRIPT: one line per call of infra/scripts/SCRIPT in FILE, holding the number of its arguments
call_args() {
  local file="$1" script="$2" rest
  grep -F "infra/scripts/$script" "$file" | while IFS= read -r line; do
    rest="${line#*infra/scripts/"$script"}"
    rest="${rest%%[|>&;]*}"
    rest="${rest%%\)*}"
    printf '%s' "$rest" | xargs -n1 printf '%s\n' | grep -c . || true
  done
}

@test "T37a every script path named in a workflow exists and is executable" {
  # goes red when a workflow names a script that was renamed or lost its executable bit
  found=0
  for wf in $PIPELINES; do
    for path in $(grep -oE 'infra/scripts/[A-Za-z0-9_/.-]+\.sh' "$WORKFLOWS/$wf.yml" | sort -u); do
      found=$((found + 1))
      [ -f "$REPO_ROOT/$path" ] || { echo "$wf names $path, which does not exist"; return 1; }
      [ -x "$REPO_ROOT/$path" ] || { echo "$wf names $path, which is not executable"; return 1; }
    done
  done
  [ "$found" -ge 15 ]
}

@test "T37b deploy-service.sh is called with its six arguments" {
  # goes red when an argument is dropped or added in a workflow call
  n=0
  for wf in $PIPELINES; do
    for count in $(call_args "$WORKFLOWS/$wf.yml" deploy-service.sh); do
      n=$((n + 1))
      [ "$count" -eq 6 ] || { echo "$wf: deploy-service.sh with $count arguments"; return 1; }
    done
  done
  [ "$n" -ge 2 ]
}

@test "T37c wait-service.sh is called with its four arguments" {
  # goes red when an argument is dropped or added in a workflow call
  n=0
  for wf in $PIPELINES; do
    for count in $(call_args "$WORKFLOWS/$wf.yml" wait-service.sh); do
      n=$((n + 1))
      [ "$count" -eq 4 ] || { echo "$wf: wait-service.sh with $count arguments"; return 1; }
    done
  done
  [ "$n" -ge 2 ]
}

@test "T37d health-check.sh is called with a URL and at most two numbers" {
  # goes red when a call has no URL or more than three arguments
  n=0
  for wf in $PIPELINES; do
    for count in $(call_args "$WORKFLOWS/$wf.yml" health-check.sh); do
      n=$((n + 1))
      [ "$count" -ge 1 ] && [ "$count" -le 3 ] || { echo "$wf: health-check.sh with $count arguments"; return 1; }
    done
  done
  [ "$n" -ge 2 ]
}

@test "T38 every Terraform output read by the workflows and db-dump.sh is declared in outputs.tf" {
  # goes red when a workflow reads an output that feature 17 does not declare, for example .cluster_name.value
  names="$(
    {
      grep -ohE '\.[a-z][a-z0-9_]*\.value' "$WORKFLOWS/infra-up.yml" "$WORKFLOWS/infra-down.yml" "$SCRIPTS/db-dump.sh" | sed -E 's/^\.//; s/\.value$//'
      # the pairs of the loop in infra-up.yml: <variable>=<output name>
      grep -E 'for pair in ' "$WORKFLOWS/infra-up.yml" | tr ' ' '\n' | grep -E '^[a-z_]+=[a-z_]+$' | cut -d= -f2
      grep -ohE 'terraform [^|]* output (-[a-z]+ )*[a-z][a-z0-9_]*' "$WORKFLOWS/infra-up.yml" "$WORKFLOWS/infra-down.yml" | awk '{print $NF}' | grep -v '^json$'
    } | sort -u
  )"
  [ "$(wc -l <<< "$names")" -ge 8 ]
  for name in $names; do
    grep -qE "^output \"$name\" \{" "$REPO_ROOT/infra/terraform/env/outputs.tf" || { echo "output $name is not declared in outputs.tf"; return 1; }
  done
  # the extraction found the ones that matter
  for must in app_url ecs_cluster_name backend_service_name bastion_instance_id db_secret_arn dump_bucket; do
    grep -qx "$must" <<< "$names" || { echo "extraction missed $must"; return 1; }
  done
}

@test "T43a the scheduled recheck of destroy stops on a ttl that is no longer expired" {
  # goes red when recheck does not decide from a fresh env-status.sh (an extended environment would be destroyed)
  reply_cluster_ttl 2099-01-01T00:00:00Z
  export CLUSTER=neurorobot-demo GITHUB_EVENT_NAME=schedule
  run --separate-stderr run_step infra-down destroy recheck
  [ "$status" -eq 0 ]
  [ "$(output_value proceed)" = "false" ]
  [[ "$output" == *"::notice"* ]]
  [ "$(calls '^aws ecs describe-clusters --clusters neurorobot-demo ')" -eq 1 ]
}

@test "T43b the scheduled recheck of destroy proceeds on an expired ttl" {
  # goes red when recheck always stops
  reply_cluster_ttl 2000-01-01T00:00:00Z
  export CLUSTER=neurorobot-demo GITHUB_EVENT_NAME=schedule
  run --separate-stderr run_step infra-down destroy recheck
  [ "$status" -eq 0 ]
  [ "$(output_value proceed)" = "true" ]
}

@test "T43c the scheduled recheck of destroy fails when the status cannot be read" {
  # goes red when an AWS error lets the destroy go on
  reply_exit ecs.describe-clusters.1 254
  export CLUSTER=neurorobot-demo GITHUB_EVENT_NAME=schedule
  run --separate-stderr run_step infra-down destroy recheck
  [ "$status" -ne 0 ]
  [ "$(output_value proceed)" != "true" ]
}

@test "T45a the status step of cd fails on an AWS error" {
  # goes red when the step hides the exit code of env-status.sh (echo "status=$(...)")
  reply_exit ecs.describe-clusters.1 254
  export CLUSTER=neurorobot-demo
  run --separate-stderr run_step cd deploy status
  [ "$status" -ne 0 ]
}

@test "T45b the status step of cd fails on a malformed ttl tag" {
  # goes red when exit 2 of env-status.sh is hidden
  reply_fixture ecs.describe-clusters.1 clusters-active-ttl-malformed.json
  export CLUSTER=neurorobot-demo
  run --separate-stderr run_step cd deploy status
  [ "$status" -ne 0 ]
}

@test "T45c the status step of cd writes the status" {
  # goes red when the output line is lost
  reply_cluster_ttl 2000-01-01T00:00:00Z
  export CLUSTER=neurorobot-demo
  run --separate-stderr run_step cd deploy status
  [ "$status" -eq 0 ]
  [ "$(output_value status)" = "expired" ]
}
