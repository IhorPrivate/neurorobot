#!/usr/bin/env bats
# health-check.sh: T20, T21

load helpers

setup() {
  common_setup
  BASE=http://neurorobot-demo-1234567890.eu-central-1.elb.amazonaws.com
}

@test "T20a both endpoints ok exits 0" {
  # goes red when a healthy site is reported as failing
  reply curl.healthz.1 "ok"
  reply curl.csrf.1 '{"token":"x"}'
  run "$SCRIPTS/health-check.sh" "$BASE" 5 0
  [ "$status" -eq 0 ]
  [ "$(calls "^curl .*$BASE/healthz")" -eq 1 ]
  [ "$(calls "^curl .*$BASE/api/v1/csrf")" -eq 1 ]
}

@test "T20b csrf answering 502 for three attempts and then ok exits 0 within five attempts" {
  # goes red when a failing attempt ends the loop, or retries are not made
  reply curl.healthz.1 "ok"
  reply_exit curl.csrf.1 22
  reply_exit curl.csrf.2 22
  reply_exit curl.csrf.3 22
  reply curl.csrf.4 '{"token":"x"}'
  run "$SCRIPTS/health-check.sh" "$BASE" 5 0
  [ "$status" -eq 0 ]
  [ "$(calls "^curl .*$BASE/api/v1/csrf")" -eq 4 ]
}

@test "T20c healthz ok and csrf always failing exits 1 after the given attempts" {
  # goes red when only /healthz is checked
  reply curl.healthz.1 "ok"
  reply_exit curl.csrf.1 22
  run "$SCRIPTS/health-check.sh" "$BASE" 3 0
  [ "$status" -eq 1 ]
  [ "$(calls "^curl .*$BASE/api/v1/csrf")" -eq 3 ]
}

@test "T20d a healthz body without ok fails the attempt" {
  # goes red when any 2xx body is accepted
  reply curl.healthz.1 "starting"
  reply curl.csrf.1 '{"token":"x"}'
  run "$SCRIPTS/health-check.sh" "$BASE" 2 0
  [ "$status" -eq 1 ]
}

@test "T21a a base URL with a path, without scheme or with spaces exits 2 and curl is never called" {
  # goes red when the URL pattern check is removed
  for bad in "http://host/path" "host.example" "http://ho st" "ftp://host" ""; do
    run "$SCRIPTS/health-check.sh" "$bad" 2 0
    [ "$status" -eq 2 ]
  done
  [ "$(calls '^curl')" -eq 0 ]
}

@test "T21b a non-numeric ATTEMPTS or INTERVAL exits 2 and curl is never called" {
  # goes red when the numbers are not validated
  run "$SCRIPTS/health-check.sh" "$BASE" abc 0
  [ "$status" -eq 2 ]
  run "$SCRIPTS/health-check.sh" "$BASE" 3 x
  [ "$status" -eq 2 ]
  run "$SCRIPTS/health-check.sh" "$BASE" 0 0
  [ "$status" -eq 2 ]
  [ "$(calls '^curl')" -eq 0 ]
}
