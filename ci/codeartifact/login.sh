#!/usr/bin/env bash
# Export CodeArtifact env vars for local Maven (Ident/Accounts developers).
# Usage: source ci/codeartifact/login.sh
# Optional env: CODEARTIFACT_DOMAIN (totem), CODEARTIFACT_REPOSITORY (java),
#               CODEARTIFACT_DOMAIN_OWNER, AWS_REGION (us-east-1)

set -euo pipefail

DOMAIN="${CODEARTIFACT_DOMAIN:-totem}"
REPO="${CODEARTIFACT_REPOSITORY:-java}"
REGION="${AWS_REGION:-us-east-1}"
OWNER="${CODEARTIFACT_DOMAIN_OWNER:-$(aws sts get-caller-identity --query Account --output text)}"

export AWS_REGION="${REGION}"
export AWS_DEFAULT_REGION="${REGION}"
export CODEARTIFACT_DOMAIN="${DOMAIN}"
export CODEARTIFACT_REPOSITORY="${REPO}"
export CODEARTIFACT_DOMAIN_OWNER="${OWNER}"

export CODEARTIFACT_AUTH_TOKEN
CODEARTIFACT_AUTH_TOKEN="$(aws codeartifact get-authorization-token \
  --domain "${DOMAIN}" \
  --domain-owner "${OWNER}" \
  --region "${REGION}" \
  --query authorizationToken \
  --output text)"

export CODEARTIFACT_REPO_URL
CODEARTIFACT_REPO_URL="$(aws codeartifact get-repository-endpoint \
  --domain "${DOMAIN}" \
  --domain-owner "${OWNER}" \
  --repository "${REPO}" \
  --format maven \
  --region "${REGION}" \
  --query repositoryEndpoint \
  --output text)"

echo "CodeArtifact ready:"
echo "  domain=${DOMAIN} owner=${OWNER} repo=${REPO}"
echo "  CODEARTIFACT_REPO_URL=${CODEARTIFACT_REPO_URL}"
echo "  CODEARTIFACT_AUTH_TOKEN=(set, ~12h)"
echo "Use: mvn -s ci/codeartifact/settings-consumer.xml.example ..."
echo "  (ensure env vars are exported in this shell)"
