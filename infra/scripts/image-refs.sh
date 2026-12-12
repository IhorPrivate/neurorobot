#!/usr/bin/env bash
# Prints the image references of one commit. Class V.
#
# Usage: image-refs.sh REGISTRY SHA
# Output: tag=<sha>, backend_image=<REGISTRY>/neurorobot-demo-backend:<sha>,
#         frontend_image=<REGISTRY>/neurorobot-demo-frontend:<sha>
# Exit codes:
#   0  printed
#   2  wrong argument count, SHA not 40 lowercase hex, REGISTRY not an ECR registry host
set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "usage: image-refs.sh REGISTRY SHA" >&2
  exit 2
fi
registry="$1"
sha="$2"
if ! [[ "$registry" =~ ^[0-9]{12}\.dkr\.ecr\.[a-z0-9-]+\.amazonaws\.com$ ]]; then
  echo "bad registry: $registry" >&2
  exit 2
fi
if ! [[ "$sha" =~ ^[0-9a-f]{40}$ ]]; then
  echo "sha must be 40 lowercase hex characters" >&2
  exit 2
fi
echo "tag=${sha}"
echo "backend_image=${registry}/neurorobot-demo-backend:${sha}"
echo "frontend_image=${registry}/neurorobot-demo-frontend:${sha}"
