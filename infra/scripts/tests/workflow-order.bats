#!/usr/bin/env bats
# Order of the steps in the pipelines: T33

load helpers

setup() {
  common_setup
}

# assert_order WORKFLOW JOB ID... : every id exists in the job and they appear in the given order
assert_order() {
  local wf="$1" job="$2" json prev=-1 pos id
  shift 2
  json="$(wf_json "$wf")"
  for id in "$@"; do
    pos="$(jq --arg j "$job" --arg id "$id" '[.jobs[$j].steps[] | .id // ""] | index($id)' <<< "$json")"
    [ "$pos" != "null" ] || { echo "$wf/$job: no step with id $id"; return 1; }
    [ "$pos" -gt "$prev" ] || { echo "$wf/$job: step $id is not after the step before it"; return 1; }
    prev="$pos"
  done
}

@test "T33a infra-up runs ttl, credentials, ecr, bake, apply, both waits and the health check in order" {
  # goes red when apply moves before bake, or a step is renamed
  assert_order infra-up up ttl credentials ecr bake apply wait-backend wait-frontend health
}

@test "T33b infra-up has the remaining frozen step ids" {
  # goes red when names, refs, init or outputs lose their id
  assert_order infra-up up credentials names refs init ecr
  assert_order infra-up up apply outputs wait-backend
}

@test "T33c infra-down destroy dumps before it destroys and checks leftovers last" {
  # goes red when destroy moves before dump
  assert_order infra-down destroy credentials init outputs dump destroy cleanup leftovers
}

@test "T33d infra-down check reads the status before it decides" {
  # goes red when decision moves before status
  assert_order infra-down check credentials names status decision
}

@test "T33e cd reads the status before it builds, deploys the backend before the frontend and checks health last" {
  # goes red when the frontend deploys first or the build moves before the status
  assert_order cd deploy credentials names status refs bake deploy-backend deploy-frontend url health
}

@test "T33f every guard job has the step id guard" {
  # goes red when a guard step is renamed (the job output would be empty and every AWS job skipped)
  for wf in cd infra-up infra-down; do
    assert_order "$wf" guard guard
  done
}

@test "T41 the deploy role is assumed again before apply, before the waits and before destroy" {
  # goes red when a re-assume step is removed or moved (a role session lasts one hour, up may run 90 minutes)
  assert_order infra-up up bake credentials-apply apply
  assert_order infra-up up outputs credentials-wait wait-backend
  assert_order infra-down destroy dump credentials-destroy destroy
}

@test "T44 destroy re-reads the ttl on schedule first and every later step but the summary obeys it" {
  # goes red when recheck moves after init, loses its schedule condition, or a later step runs although it said stop
  assert_order infra-down destroy credentials recheck init
  json="$(wf_json infra-down)"
  [ "$(jq -r '.jobs.destroy.steps[] | select(.id == "recheck") | .if' <<< "$json")" = "github.event_name == 'schedule'" ]
  bad="$(jq -r '
    .jobs.destroy.steps as $s
    | ([$s[] | .id // ""] | index("recheck")) as $r
    | $s[($r + 1):][]
    | select(.name != "Summary")
    | select((.if // "") != "steps.recheck.outputs.proceed != '"'"'false'"'"'")
    | (.id // .uses // .name)' <<< "$json")"
  [ -z "$bad" ] || { echo "steps without the recheck condition: $bad"; return 1; }
  [ "$(jq '[.jobs.destroy.steps[] | select(.if == "steps.recheck.outputs.proceed != '"'"'false'"'"'")] | length' <<< "$json")" -ge 7 ]
}
