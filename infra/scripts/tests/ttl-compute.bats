#!/usr/bin/env bats
# ttl-compute.sh: T11, T12

load helpers

setup() {
  common_setup
}

@test "T11a 48h is added to NOW" {
  # goes red when minutes are added instead of hours
  run --separate-stderr "$SCRIPTS/ttl-compute.sh" 48h "$NOW_FIXED"
  [ "$status" -eq 0 ]
  [ "$output" = "2026-12-12T10:00:00Z" ]
}

@test "T11b 2d gives the same time as 48h" {
  # goes red when days are not 86400 seconds
  run --separate-stderr "$SCRIPTS/ttl-compute.sh" 2d "$NOW_FIXED"
  [ "$status" -eq 0 ]
  [ "$output" = "2026-12-12T10:00:00Z" ]
}

@test "T11c an RFC 3339 time three days ahead passes unchanged" {
  # goes red when the time is shifted or rewritten
  run --separate-stderr "$SCRIPTS/ttl-compute.sh" 2026-12-13T10:00:00Z "$NOW_FIXED"
  [ "$status" -eq 0 ]
  [ "$output" = "2026-12-13T10:00:00Z" ]
}

@test "T12a malformed, past, zero or over-long inputs exit 2 with nothing on stdout" {
  # goes red when the MAX_TTL_HOURS check is removed (169h, 8d) or an input is accepted
  for bad in 0h 169h 8d 2026-12-09T10:00:00Z 48 "48 h" 2026-12-11T10:00:00+01:00 "48h; touch x" ""; do
    run --separate-stderr "$SCRIPTS/ttl-compute.sh" "$bad" "$NOW_FIXED"
    [ "$status" -eq 2 ]
    [ -z "$output" ]
  done
}

@test "T12b exactly 168h is still accepted" {
  # goes red when the cap is applied one hour too early
  run --separate-stderr "$SCRIPTS/ttl-compute.sh" 168h "$NOW_FIXED"
  [ "$status" -eq 0 ]
  [ "$output" = "2026-12-17T10:00:00Z" ]
}
