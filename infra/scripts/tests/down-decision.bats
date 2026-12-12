#!/usr/bin/env bats
# down-decision.sh: T23

load helpers

setup() {
  common_setup
}

decide() { # event status confirm
  run "$SCRIPTS/down-decision.sh" "$1" "$2" "$3"
}

@test "T23a a scheduled run with an expired environment proceeds" {
  # goes red when the schedule does not act on expired
  decide schedule expired ""
  [ "$status" -eq 0 ]
  [ "$(output_value proceed)" = "true" ]
  [ "$(output_value status)" = "expired" ]
}

@test "T23b a scheduled run with active, none or absent does not proceed and says why" {
  # goes red when STATUS is ignored on the schedule
  for st in active none absent; do
    : > "$GITHUB_OUTPUT"
    decide schedule "$st" "demo"
    [ "$status" -eq 0 ]
    [ "$(output_value proceed)" = "false" ]
    [ "$(output_value status)" = "$st" ]
    [[ "$output" == *"::notice"* ]]
  done
}

@test "T23c a dispatch confirmed with demo proceeds for every status" {
  # goes red when a dispatch depends on STATUS (absent must still run the leftover check)
  for st in expired active none absent; do
    : > "$GITHUB_OUTPUT"
    decide workflow_dispatch "$st" demo
    [ "$status" -eq 0 ]
    [ "$(output_value proceed)" = "true" ]
  done
}

@test "T23d a dispatch with another or empty confirmation does not proceed" {
  # goes red when the confirmation is not compared
  for confirm in prod "" Demo "demo "; do
    : > "$GITHUB_OUTPUT"
    decide workflow_dispatch expired "$confirm"
    [ "$status" -eq 0 ]
    [ "$(output_value proceed)" = "false" ]
    [[ "$output" == *"::notice"* ]]
  done
}

@test "T23e an unknown event exits 2 and writes nothing" {
  # goes red when an unknown event falls through to a decision
  decide push expired demo
  [ "$status" -eq 2 ]
  [ ! -s "$GITHUB_OUTPUT" ]
}

@test "T23f GITHUB_OUTPUT unset exits 2" {
  # goes red when the decision is written nowhere and the script still exits 0
  run env -u GITHUB_OUTPUT "$SCRIPTS/down-decision.sh" schedule expired ""
  [ "$status" -eq 2 ]
}
