#!/usr/bin/env bats
# Policy of the workflows: T35, T36

load helpers

setup() {
  common_setup
  ALL="cd infra-up infra-down infra-lint"
  AWS_WORKFLOWS="cd infra-up infra-down"
}

@test "T35a the top-level permissions of every workflow are exactly contents: read" {
  # goes red when id-token: write (or anything else) is added at the top level
  for wf in $ALL; do
    [ "$(wf_json "$wf" | jq -c '.permissions')" = '{"contents":"read"}' ] || { echo "$wf: top-level permissions"; return 1; }
  done
}

@test "T35b id-token: write only on jobs with environment aws, behind the guard" {
  # goes red when a job gets id-token: write without environment aws, without needs guard, or without the configured condition
  for wf in $AWS_WORKFLOWS; do
    json="$(wf_json "$wf")"
    bad="$(jq -r '
      .jobs as $jobs
      | $jobs | to_entries[]
      | select(.value.permissions["id-token"] == "write")
      | select(
          (.value.environment != "aws")
          or (((.value.needs // []) | if type == "string" then [.] else . end) | index("guard") | not)
          # the condition names the guard output itself, or comes through a needed job that has it (destroy needs check)
          or (((.value.if // "") | contains("needs.guard.outputs.configured") | not)
              and ([((.value.needs // []) | if type == "string" then [.] else . end)[] as $n
                    | select($n != "guard")
                    | ($jobs[$n].if // "") | contains("needs.guard.outputs.configured")] | any | not))
        )
      | .key' <<< "$json")"
    [ -z "$bad" ] || { echo "$wf: job(s) $bad"; return 1; }
    # and at least one job has it: the check above would pass on a workflow with none
    [ "$(jq '[.jobs[] | select(.permissions["id-token"] == "write")] | length' <<< "$json")" -ge 1 ]
  done
}

@test "T35c every job with environment aws has id-token: write and contents: read only" {
  # goes red when an AWS job loses the OIDC permission or gains another one
  for wf in $AWS_WORKFLOWS; do
    bad="$(wf_json "$wf" | jq -r '.jobs | to_entries[] | select(.value.environment == "aws") | select(.value.permissions != {"contents": "read", "id-token": "write"}) | .key')"
    [ -z "$bad" ] || { echo "$wf: job(s) $bad"; return 1; }
  done
}

@test "T35d guard jobs have no environment and no id-token" {
  # goes red when a guard job can reach AWS
  for wf in $AWS_WORKFLOWS; do
    json="$(wf_json "$wf")"
    [ "$(jq '.jobs.guard | has("environment")' <<< "$json")" = "false" ]
    [ "$(jq '.jobs.guard.permissions["id-token"] // "none"' <<< "$json")" = '"none"' ]
  done
}

@test "T35e no workflow uses secrets or long-lived AWS keys" {
  # goes red when secrets. or aws-access-key-id appears in any of the four files
  for wf in $ALL; do
    if grep -nE 'secrets\.|aws-access-key-id|AWS_SECRET_ACCESS_KEY' "$WORKFLOWS/$wf.yml"; then
      echo "$wf: secret or key"
      return 1
    fi
  done
}

@test "T36a cd and infra-up queue in the group aws-env-demo without cancelling" {
  # goes red when cancel-in-progress becomes true (a deploy would cut a destroy short) or the group changes
  for wf in cd infra-up; do
    json="$(wf_json "$wf")"
    [ "$(jq -r '.concurrency.group' <<< "$json")" = "aws-env-demo" ]
    [ "$(jq '.concurrency."cancel-in-progress"' <<< "$json")" = "false" ]
  done
}

@test "T36b infra-down has the group on the job destroy only" {
  # goes red when check or guard queue behind a deploy, or destroy loses the group
  json="$(wf_json infra-down)"
  [ "$(jq 'has("concurrency")' <<< "$json")" = "false" ]
  [ "$(jq 'has("concurrency")' <<< "$(jq '.jobs.check' <<< "$json")")" = "false" ]
  [ "$(jq 'has("concurrency")' <<< "$(jq '.jobs.guard' <<< "$json")")" = "false" ]
  [ "$(jq -r '.jobs.destroy.concurrency.group' <<< "$json")" = "aws-env-demo" ]
  [ "$(jq '.jobs.destroy.concurrency."cancel-in-progress"' <<< "$json")" = "false" ]
}

@test "T36c every job of every workflow has timeout-minutes" {
  # goes red when a job can hang for the default six hours
  for wf in $ALL; do
    bad="$(wf_json "$wf" | jq -r '.jobs | to_entries[] | select(.value["timeout-minutes"] == null) | .key')"
    [ -z "$bad" ] || { echo "$wf: no timeout on $bad"; return 1; }
  done
}

@test "T36d every action outside actions/ is pinned to 40 hex characters with a version comment" {
  # goes red when a third-party action is pinned by tag
  for wf in $ALL; do
    bad="$(grep -E '^\s*(- )?uses:' "$WORKFLOWS/$wf.yml" | grep -vE 'uses: *actions/' | grep -vE 'uses: *[A-Za-z0-9_./-]+@[0-9a-f]{40} +# v[0-9]' || true)"
    [ -z "$bad" ] || { echo "$wf: $bad"; return 1; }
  done
}

@test "T36e infra-down is scheduled once a day" {
  # goes red when the cron differs from 17 3 * * * (once a day, UTC), for example the three-hourly 23 */3 * * *
  [ "$(wf_json infra-down | jq -r '.on.schedule[0].cron')" = "17 3 * * *" ]
}

@test "T36f the inputs are ttl, confirm and force as the plan says" {
  # goes red when an input is renamed, retyped or loses its default
  up="$(wf_json infra-up | jq -c '.on.workflow_dispatch.inputs.ttl | {type, required, default}')"
  [ "$up" = '{"type":"string","required":true,"default":"48h"}' ]
  confirm="$(wf_json infra-down | jq -c '.on.workflow_dispatch.inputs.confirm | {type, required}')"
  [ "$confirm" = '{"type":"string","required":true}' ]
  force="$(wf_json infra-down | jq -c '.on.workflow_dispatch.inputs.force | {type, default}')"
  [ "$force" = '{"type":"boolean","default":false}' ]
}

@test "T36g cd runs on push to main and by dispatch" {
  # goes red when cd runs on another branch
  json="$(wf_json cd)"
  [ "$(jq -c '.on.push.branches' <<< "$json")" = '["main"]' ]
  [ "$(jq '.on | has("workflow_dispatch")' <<< "$json")" = "true" ]
}

@test "T42 every re-assume step assumes the deploy role with the pinned action of the first one" {
  # goes red when a credentials-* step loses role-to-assume or the region, or uses another action or pin
  n=0
  for wf in $AWS_WORKFLOWS; do
    json="$(wf_json "$wf")"
    for job in $(jq -r '.jobs | keys[]' <<< "$json"); do
      first="$(jq -r --arg j "$job" '[.jobs[$j].steps[]? | select(.id == "credentials") | .uses][0] // empty' <<< "$json")"
      [ -n "$first" ] || continue
      while IFS= read -r step; do
        [ -n "$step" ] || continue
        n=$((n + 1))
        [ "$(jq -r '.uses' <<< "$step")" = "$first" ] || { echo "$wf/$job: $step"; return 1; }
        [ "$(jq -r '.with["role-to-assume"]' <<< "$step")" = '${{ vars.AWS_DEPLOY_ROLE_ARN }}' ] || { echo "$wf/$job: role of $step"; return 1; }
        [ "$(jq -r '.with["aws-region"]' <<< "$step")" = '${{ vars.AWS_REGION }}' ] || { echo "$wf/$job: region of $step"; return 1; }
      done < <(jq -c --arg j "$job" '.jobs[$j].steps[] | select((.id // "") | startswith("credentials-"))' <<< "$json")
    done
  done
  [ "$n" -ge 3 ]
}
