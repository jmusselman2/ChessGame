#!/usr/bin/env bash
#
# Whether the VM's identity can read a role's secret now (M24; D120). It asks Secret Manager as that
# identity, so it sees what the VM would, and it changes nothing.
#
#   may-read.sh [--config <file>] <stage|production>
#
#   Answer            Exit code
#   may read          0
#   refused           10
#   no such secret    11
#   could not check   1    also for any other error. It says nothing about the access
#
# It needs config.env, and permission to act as the VM's identity
# (roles/iam.serviceAccountTokenCreator). A change of access can take 7 minutes or more to show. The
# secret and the token are never printed.
set -euo pipefail

SCRIPT=may-read.sh
GCE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/config.bash
source "$GCE/lib/config.bash"
# shellcheck source=lib/gcloud.bash
source "$GCE/lib/gcloud.bash"
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

if [ "${1:-}" = --config ] && [ "$#" -gt 1 ]; then
  CONFIG="$2"
  shift 2
fi
role="${1:-}"
case "$#$role" in
  1stage | 1production) ;;
  *) fail "usage: may-read.sh [--config <file>] <stage|production>" ;;
esac
# Every value it uses must be a real one, as for an apply.
# shellcheck disable=SC2034 # load_config reads it
APPLY=true
load_config PROJECT_ID VM_SERVICE_ACCOUNT

could_not_check() {
  echo "$1" >&2
  echo "$role: could not check"
  exit 1
}

type -P gcloud >/dev/null || could_not_check "gcloud is not installed, or not in PATH"

project="--project=$PROJECT_ID"
as_the_vm="--impersonate-service-account=$VM_SERVICE_ACCOUNT@$PROJECT_ID.iam.gserviceaccount.com"
secret="$(secret_of "$role")"

# Only the errors are kept: the output would be a token or the secret.

# First, that this login works and may act as the VM. Otherwise a refusal could be this login's.
error="$(gcloud auth print-access-token "$as_the_vm" "$project" 2>&1 >/dev/null)" ||
  could_not_check "$error"

# Asked as the owner: Google tells the VM's identity "refused" for a secret that does not exist too.
if ! error="$(gcloud secrets describe "$secret" "$project" 2>&1 >/dev/null)"; then
  if says_missing "$error" secrets describe "$secret"; then
    echo "$role: no such secret"
    exit 11
  fi
  could_not_check "$error"
fi

if error="$(gcloud secrets versions access latest "--secret=$secret" "$as_the_vm" "$project" 2>&1 >/dev/null)"; then
  echo "$role: may read"
elif [[ "$error" == *"PERMISSION_DENIED: Permission 'secretmanager.versions.access' denied"* ]]; then
  echo "$role: refused"
  exit 10
else
  could_not_check "$error"
fi
