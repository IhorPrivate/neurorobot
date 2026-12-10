#!/usr/bin/env bats
# ttl-state.sh: T08, T09

load helpers

setup() {
  common_setup
}

@test "T08a one second before the TTL is active" {
  # goes red when the comparison makes the boundary the wrong way round
  run --separate-stderr "$SCRIPTS/ttl-state.sh" 2026-12-10T10:00:00Z 2026-12-10T09:59:59Z
  [ "$status" -eq 0 ]
  [ "$output" = "active" ]
}

@test "T08b NOW equal to the TTL is expired" {
  # goes red when the comparison uses > instead of >=
  run --separate-stderr "$SCRIPTS/ttl-state.sh" 2026-12-10T10:00:00Z 2026-12-10T10:00:00Z
  [ "$status" -eq 0 ]
  [ "$output" = "expired" ]
}

@test "T08c NOW after the TTL is expired" {
  # goes red when a past TTL is reported active
  run --separate-stderr "$SCRIPTS/ttl-state.sh" 2026-12-10T10:00:00Z 2026-12-10T10:00:01Z
  [ "$status" -eq 0 ]
  [ "$output" = "expired" ]
}

@test "T08d none stays none" {
  # goes red when none is compared as a time
  run --separate-stderr "$SCRIPTS/ttl-state.sh" none 2026-12-10T10:00:00Z
  [ "$status" -eq 0 ]
  [ "$output" = "none" ]
}

@test "T09 anything but RFC 3339 UTC exits 2" {
  # goes red when any string that date -d parses is accepted
  for bad in "2026-12-10T10:00:00+02:00" "2026-12-10T10:00:00" "2026-12-10" "" "tomorrow"; do
    run --separate-stderr "$SCRIPTS/ttl-state.sh" "$bad" 2026-12-10T10:00:00Z
    [ "$status" -eq 2 ]
    [ -z "$output" ]
  done
  run --separate-stderr "$SCRIPTS/ttl-state.sh" 2026-12-10T10:00:00Z "2026-12-10T10:00:00+02:00"
  [ "$status" -eq 2 ]
}
