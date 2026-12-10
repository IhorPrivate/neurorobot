#!/usr/bin/env bats
# The Bake definition shared by cd.yml, infra-up.yml and ci.yml: T39

load helpers

setup() {
  common_setup
  SHA=0123456789abcdef0123456789abcdef01234567
  REGISTRY=123456789012.dkr.ecr.eu-central-1.amazonaws.com
  CREATED=2026-12-10T10:00:00+00:00
  # the images as image-refs.sh computes them
  eval "$("$SCRIPTS/image-refs.sh" "$REGISTRY" "$SHA" | sed -E 's/^([a-z_]+)=(.*)$/\1="\2"/')"
  mkdir -p "$BATS_TEST_TMPDIR/env"
  for example in "$REPO_ROOT"/infra/compose/env/*.env.example; do
    cp "$example" "$BATS_TEST_TMPDIR/env/$(basename "${example%.example}")"
  done
}

# bake_print WORKFLOW: the JSON printed by docker buildx bake --print with the targets and set lines of WORKFLOW's bake step
bake_print() {
  local json step targets set_lines=() line
  json="$(wf_json "$1")"
  step="$(jq -c '[.jobs[].steps[] | select(.id == "bake")][0]' <<< "$json")"
  targets="$(jq -r '.with.targets' <<< "$step" | tr ',' ' ')"
  while IFS= read -r line; do
    [ -n "$line" ] || continue
    line="${line//\$\{\{ steps.refs.outputs.backend_image \}\}/$backend_image}"
    line="${line//\$\{\{ steps.refs.outputs.frontend_image \}\}/$frontend_image}"
    line="${line//\$\{\{ steps.refs.outputs.tag \}\}/$tag}"
    line="${line//\$\{\{ github.sha \}\}/$SHA}"
    line="${line//\$\{\{ steps.refs.outputs.created \}\}/$CREATED}"
    [[ "$line" != *'${{'* ]] || { echo "unresolved expression in set line: $line" >&2; return 1; }
    set_lines+=(--set "$line")
  done < <(jq -r '.with.set' <<< "$step")
  # shellcheck disable=SC2086 # the targets are a word list on purpose
  ENV_DIR="$BATS_TEST_TMPDIR/env" docker buildx bake --print -f "$REPO_ROOT/infra/compose/docker-compose.yml" "${set_lines[@]}" $targets
}

@test "T39a cd.yml resolves the targets backend and frontend only" {
  # goes red when a target such as postgres is added to the targets of the workflow
  run --separate-stderr bake_print cd
  [ "$status" -eq 0 ]
  [ "$(jq -c '.target | keys' <<< "$output")" = '["backend","frontend"]' ]
}

@test "T39b cd.yml builds for linux/amd64 only" {
  # goes red when the platform becomes linux/arm64 (the ECS instances are x86)
  run --separate-stderr bake_print cd
  [ "$status" -eq 0 ]
  [ "$(jq -c '[.target[].platforms]' <<< "$output")" = '[["linux/amd64"],["linux/amd64"]]' ]
}

@test "T39c cd.yml tags the images as image-refs.sh names them" {
  # goes red when a tag differs from <registry>/neurorobot-demo-<service>:<sha>
  run --separate-stderr bake_print cd
  [ "$status" -eq 0 ]
  [ "$(jq -c '.target.backend.tags' <<< "$output")" = "[\"$backend_image\"]" ]
  [ "$(jq -c '.target.frontend.tags' <<< "$output")" = "[\"$frontend_image\"]" ]
}

@test "T39d cd.yml passes the sha and the commit time as build arguments" {
  # goes red when REVISION, VERSION or CREATED is not passed to a target
  run --separate-stderr bake_print cd
  [ "$status" -eq 0 ]
  for target in backend frontend; do
    [ "$(jq -r --arg t "$target" '.target[$t].args.REVISION' <<< "$output")" = "$SHA" ]
    [ "$(jq -r --arg t "$target" '.target[$t].args.VERSION' <<< "$output")" = "$SHA" ]
    [ "$(jq -r --arg t "$target" '.target[$t].args.CREATED' <<< "$output")" = "$CREATED" ]
  done
}

@test "T39e infra-up.yml builds the same targets, platform and tags" {
  # goes red when infra-up and cd drift apart
  run --separate-stderr bake_print infra-up
  [ "$status" -eq 0 ]
  [ "$(jq -c '.target | keys' <<< "$output")" = '["backend","frontend"]' ]
  [ "$(jq -c '[.target[].platforms]' <<< "$output")" = '[["linux/amd64"],["linux/amd64"]]' ]
  [ "$(jq -c '.target.backend.tags' <<< "$output")" = "[\"$backend_image\"]" ]
  [ "$(jq -r '.target.frontend.args.REVISION' <<< "$output")" = "$SHA" ]
}
