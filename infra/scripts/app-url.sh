#!/usr/bin/env bash
# Prints the public base URL of the environment. Class V.
#
# Usage: app-url.sh ALB_NAME     (env DOMAIN_NAME, may be empty)
# Output: https://<DOMAIN_NAME> without any AWS call, else http://<DNSName> of the load balancer.
# Exit codes:
#   0  printed
#   1  load balancer not found
#   2  bad arguments
set -euo pipefail

if [ "$#" -ne 1 ] || [ -z "$1" ]; then
  echo "usage: app-url.sh ALB_NAME (env DOMAIN_NAME)" >&2
  exit 2
fi
if [ -n "${DOMAIN_NAME:-}" ]; then
  echo "https://${DOMAIN_NAME}"
  exit 0
fi
if ! response="$(aws elbv2 describe-load-balancers --names "$1" --output json)"; then
  echo "load balancer $1 not found" >&2
  exit 1
fi
dns="$(jq -r '.LoadBalancers[0].DNSName // empty' <<<"$response")"
if [ -z "$dns" ]; then
  echo "load balancer $1 has no DNS name" >&2
  exit 1
fi
echo "http://${dns}"
