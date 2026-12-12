#!/usr/bin/env bats
# leftovers.sh: T31

load helpers

setup() {
  common_setup
  export AWS_REGION=eu-central-1
  export LEFTOVER_ATTEMPTS=3
  reply_fixture sts.get-caller-identity.1 sts-identity.json
  reply_fixture ec2.describe-instances.1 ec2-no-instances.json
  reply_fixture ecs.describe-clusters.1 clusters-missing.json
}

@test "T31a the tagging API is asked for app=neurorobot and env=demo only" {
  # goes red when the env tag filter is dropped (bootstrap resources would count) or changed
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-empty.json
  run "$SCRIPTS/leftovers.sh"
  [ "$status" -eq 0 ]
  [ "$(calls '^aws resourcegroupstaggingapi get-resources --tag-filters Key=app,Values=neurorobot Key=env,Values=demo( |$)')" -eq 1 ]
  [[ "$output" == *"nothing is left"* ]]
}

@test "T31b leftovers on attempt 1 and none on attempt 2 exit 0" {
  # goes red when the first sighting ends the check (eventual consistency)
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-alb.json
  reply_fixture resourcegroupstaggingapi.get-resources.2 tagging-empty.json
  run "$SCRIPTS/leftovers.sh"
  [ "$status" -eq 0 ]
  [ "$(calls '^aws resourcegroupstaggingapi get-resources')" -eq 2 ]
}

@test "T31c persistent leftovers exit 1 after LEFTOVER_ATTEMPTS and list the ARN" {
  # goes red when the check gives up early, retries forever, or exits 0
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-alb.json
  run "$SCRIPTS/leftovers.sh"
  [ "$status" -eq 1 ]
  [ "$(calls '^aws resourcegroupstaggingapi get-resources')" -eq 3 ]
  [[ "$output" == *"left arn:aws:elasticloadbalancing:eu-central-1:123456789012:loadbalancer/app/neurorobot-demo/"* ]]
}

@test "T31d a terminated instance is ignored" {
  # goes red when terminated instances count as left
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-instance.json
  reply_fixture ec2.describe-instances.1 ec2-terminated.json
  run "$SCRIPTS/leftovers.sh"
  [ "$status" -eq 0 ]
  [ "$(calls '^aws ec2 describe-instances .*instance-state-name,Values=terminated')" -ge 1 ]
}

@test "T31e an INACTIVE cluster is ignored" {
  # goes red when a deleted cluster that the tagging API still lists counts as left
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-cluster.json
  reply_fixture ecs.describe-clusters.1 clusters-inactive.json
  run "$SCRIPTS/leftovers.sh"
  [ "$status" -eq 0 ]
}

@test "T31f with a domain, an A record still in the hosted zone exits 1" {
  # goes red when the DNS record check is missing
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-empty.json
  reply_fixture route53.list-hosted-zones-by-name.1 route53-zones.json
  reply_fixture route53.list-resource-record-sets.1 route53-records-with-a.json
  run "$SCRIPTS/leftovers.sh" example.org
  [ "$status" -eq 1 ]
  [[ "$output" == *"A record example.org. is still in the hosted zone"* ]]
}

@test "T31g with a domain and no A record the check passes" {
  # goes red when any record of the zone counts
  reply_fixture resourcegroupstaggingapi.get-resources.1 tagging-empty.json
  reply_fixture route53.list-hosted-zones-by-name.1 route53-zones.json
  reply_fixture route53.list-resource-record-sets.1 route53-records-no-a.json
  run "$SCRIPTS/leftovers.sh" example.org
  [ "$status" -eq 0 ]
}

@test "T31h a bad domain exits 2 before any AWS call" {
  # goes red when the domain is not validated
  run "$SCRIPTS/leftovers.sh" 'example.org; id'
  [ "$status" -eq 2 ]
  [ "$(calls '^aws')" -eq 0 ]
}
