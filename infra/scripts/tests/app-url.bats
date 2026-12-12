#!/usr/bin/env bats
# app-url.sh: T22

load helpers

setup() {
  common_setup
}

@test "T22a a domain gives https and no AWS call" {
  # goes red when http:// is printed with a domain, or the load balancer is looked up anyway
  DOMAIN_NAME=example.org run --separate-stderr "$SCRIPTS/app-url.sh" neurorobot-demo
  [ "$status" -eq 0 ]
  [ "$output" = "https://example.org" ]
  [ "$(calls '^aws')" -eq 0 ]
}

@test "T22b an empty domain gives http and the DNS name of the load balancer" {
  # goes red when the DNS name is not read from describe-load-balancers
  reply_fixture elbv2.describe-load-balancers.1 lb-describe.json
  DOMAIN_NAME="" run --separate-stderr "$SCRIPTS/app-url.sh" neurorobot-demo
  [ "$status" -eq 0 ]
  [ "$output" = "http://neurorobot-demo-1234567890.eu-central-1.elb.amazonaws.com" ]
  [ "$(calls '^aws elbv2 describe-load-balancers --names neurorobot-demo')" -eq 1 ]
}

@test "T22c a load balancer that is not found exits 1" {
  # goes red when a failed lookup prints an empty URL
  reply_exit elbv2.describe-load-balancers.1 254
  run --separate-stderr "$SCRIPTS/app-url.sh" neurorobot-demo
  [ "$status" -eq 1 ]
  [ -z "$output" ]
}

@test "T22d an answer without a load balancer exits 1" {
  # goes red when a missing DNS name is printed as http://
  reply elbv2.describe-load-balancers.1 '{"LoadBalancers": []}'
  run --separate-stderr "$SCRIPTS/app-url.sh" neurorobot-demo
  [ "$status" -eq 1 ]
  [ -z "$output" ]
}
