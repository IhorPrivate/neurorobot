#!/usr/bin/env bats
# image-refs.sh: T06, T07

load helpers

setup() {
  common_setup
}

REGISTRY=123456789012.dkr.ecr.eu-central-1.amazonaws.com
SHA=0123456789abcdef0123456789abcdef01234567

@test "T06 prints tag and both image references with the full sha" {
  # goes red when the tag is cut to the first 12 characters of the sha
  run --separate-stderr "$SCRIPTS/image-refs.sh" "$REGISTRY" "$SHA"
  [ "$status" -eq 0 ]
  [ "$output" = "tag=$SHA
backend_image=$REGISTRY/neurorobot-demo-backend:$SHA
frontend_image=$REGISTRY/neurorobot-demo-frontend:$SHA" ]
}

@test "T07a a short, upper-case or empty sha exits 2 with nothing on stdout" {
  # goes red when the sha pattern check is removed
  for bad in 0123456789ab 0123456789ABCDEF0123456789ABCDEF01234567 "" "${SHA}0"; do
    run --separate-stderr "$SCRIPTS/image-refs.sh" "$REGISTRY" "$bad"
    [ "$status" -eq 2 ]
    [ -z "$output" ]
  done
}

@test "T07b a registry that is not an ECR host exits 2 with nothing on stdout" {
  # goes red when the registry pattern check is removed
  for bad in docker.io ghcr.io/owner 123456789012.dkr.ecr.eu-central-1.example.com ""; do
    run --separate-stderr "$SCRIPTS/image-refs.sh" "$bad" "$SHA"
    [ "$status" -eq 2 ]
    [ -z "$output" ]
  done
}
