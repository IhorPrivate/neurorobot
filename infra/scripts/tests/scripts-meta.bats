#!/usr/bin/env bats
# Hygiene of every script under infra/scripts: T32 (shellcheck and actionlint run as steps of infra-lint.yml)

load helpers

setup() {
  common_setup
}

all_scripts() {
  find "$SCRIPTS" -path "$SCRIPTS/tests" -prune -o -type f -name '*.sh' -print | sort
}

@test "T32a there are scripts to check" {
  # goes red when the find pattern misses every script (the other T32 tests would pass on nothing)
  [ "$(all_scripts | wc -l)" -ge 18 ]
}

@test "T32b every script is executable and committed as mode 100755" {
  # goes red when one script loses its executable bit
  for f in $(all_scripts); do
    [ -x "$f" ] || { echo "not executable: $f"; return 1; }
  done
  if git -C "$REPO_ROOT" rev-parse --is-inside-work-tree > /dev/null 2>&1; then
    bad="$(git -C "$REPO_ROOT" ls-files -s -- 'infra/scripts/*.sh' 'infra/scripts/remote/*.sh' | grep -v '^100755 ' || true)"
    [ -z "$bad" ] || { echo "not mode 100755: $bad"; return 1; }
  fi
}

@test "T32c every script passes bash -n" {
  # goes red when a script has a syntax error
  for f in $(all_scripts); do
    bash -n "$f" || { echo "syntax error: $f"; return 1; }
  done
}

@test "T32d every script starts with the env bash shebang and sets strict mode" {
  # goes red when set -euo pipefail or the shebang is dropped
  for f in $(all_scripts); do
    [ "$(head -n 1 "$f")" = "#!/usr/bin/env bash" ] || { echo "shebang: $f"; return 1; }
    grep -q '^set -euo pipefail$' "$f" || { echo "strict mode: $f"; return 1; }
  done
}

@test "T32e every script has a header with its usage and its exit codes" {
  # goes red when the header comment lacks the usage (or Env, for the script sent over SSM) or the exit codes
  for f in $(all_scripts); do
    header="$(sed -n '2,/^[^#]/p' "$f" | grep '^#' || true)"
    grep -qiE '^# *(Usage|Env)' <<< "$header" || { echo "no usage in header: $f"; return 1; }
    grep -qi 'exit codes' <<< "$header" || { echo "no exit codes in header: $f"; return 1; }
  done
}
