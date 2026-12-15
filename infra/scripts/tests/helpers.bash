# Shared setup of the bats tests of the pipeline scripts. Loaded with `load helpers`.
# Nothing here reaches AWS or the network: aws, curl, pg_dump and psql are the stubs in ./stubs.

bats_require_minimum_version 1.5.0

REPO_ROOT="$(cd "$BATS_TEST_DIRNAME/../../.." && pwd)"
SCRIPTS="$REPO_ROOT/infra/scripts"
FIXTURES="$BATS_TEST_DIRNAME/fixtures"
WORKFLOWS="$REPO_ROOT/.github/workflows"
export REPO_ROOT SCRIPTS FIXTURES WORKFLOWS

# A fixed clock for every test that takes NOW
export NOW_FIXED="2026-12-10T10:00:00Z"

common_setup() {
  export STUB_DIR="$BATS_TEST_TMPDIR/stub"
  export STUB_LOG="$BATS_TEST_TMPDIR/stub.log"
  export GITHUB_OUTPUT="$BATS_TEST_TMPDIR/github_output"
  mkdir -p "$STUB_DIR"
  : > "$STUB_LOG"
  : > "$GITHUB_OUTPUT"
  export PATH="$BATS_TEST_DIRNAME/stubs:$PATH"
  export POLL_SECONDS=0
  export RETRY_SECONDS=0
  unset DOMAIN_NAME FORCE AWS_REGION AWS_DEFAULT_REGION LEFTOVER_ATTEMPTS MAX_TTL_HOURS GUARD_ALLOWED_REF GITHUB_REF GITHUB_WORKFLOW
}

# reply NAME TEXT: the stub answers NAME with TEXT (NAME is <service>.<operation>.<k>, curl.<suffix>.<k>, ...)
reply() {
  printf '%s' "$2" > "$STUB_DIR/$1"
}

# reply_fixture NAME FILE: the stub answers NAME with the content of fixtures/FILE
reply_fixture() {
  cp "$FIXTURES/$2" "$STUB_DIR/$1"
}

# reply_exit NAME CODE: the stub exits with CODE on NAME (the answer file, if any, is still printed)
reply_exit() {
  printf '%s' "$2" > "$STUB_DIR/$1.exit"
}

# calls PATTERN: number of stub log lines matching the extended regex PATTERN
calls() {
  grep -cE -- "$1" "$STUB_LOG" || true
}

# output_value KEY: the value of the last KEY=value line of $GITHUB_OUTPUT
output_value() {
  grep -E "^$1=" "$GITHUB_OUTPUT" | tail -n 1 | cut -d= -f2-
}

# --- workflows -------------------------------------------------------------------------------

# wf_json NAME: the workflow .github/workflows/NAME.yml as JSON on stdout. Needs mikefarah yq v4.
# TEST_YQ_PYTHON=1 allows the python yq of a developer machine (its YAML 1.1 `on:` key is mapped back).
wf_json() {
  local file="$WORKFLOWS/$1.yml"
  if yq --version 2> /dev/null | grep -q 'mikefarah/yq.* version v4'; then
    yq -o=json '.' "$file"
  elif [[ "${TEST_YQ_PYTHON:-}" == "1" ]]; then
    yq '.' "$file" | jq 'with_entries(if .key == "true" then .key = "on" else . end)'
  else
    echo "mikefarah yq v4 is required, found: $(yq --version 2>&1 | head -n 1)" >&2
    return 1
  fi
}

# step_run WF JOB ID: the `run:` text of the step ID of JOB in .github/workflows/WF.yml (empty when there is none)
step_run() {
  wf_json "$1" | jq -r --arg j "$2" --arg id "$3" '.jobs[$j].steps[] | select(.id == $id) | .run // empty'
}

# run_step WF JOB ID: runs that text from the repository root as the runner does (no shell: set, so bash -e without
# pipefail); 98 when missing
run_step() {
  local script
  script="$(step_run "$1" "$2" "$3")"
  [ -n "$script" ] || { echo "$1/$2: no run text for step $3" >&2; return 98; }
  (cd "$REPO_ROOT" && bash --noprofile --norc -e -c "$script")
}

# reply_cluster_ttl TTL: the stub answers describe-clusters with an ACTIVE cluster whose ttl tag is TTL
reply_cluster_ttl() {
  jq --arg t "$1" '(.clusters[0].tags[] | select(.key == "ttl") | .value) = $t' \
    "$FIXTURES/clusters-active-ttl-past.json" > "$STUB_DIR/ecs.describe-clusters.1"
}
