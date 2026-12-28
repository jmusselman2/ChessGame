#!/usr/bin/env bash
#
# Creates the Google Cloud resources for the VM (M24; the design, sections 3 and 5).
#
#   provision.sh [--apply] [--config <file>] [<command>]
#
#   setup                          everything, in the stage role (the default command). Once
#                                  production has a secret, it leaves roles and uptime checks alone
#   production-secret              an empty production secret, which nobody can read yet
#   role <stage|production|none>   which secret the VM's identity may read: revokes, then grants
#   uptime <stage|production>      uptime checks for that hostname
#
# Without --apply it only prints the plan, and needs neither gcloud nor an account. With --apply it
# needs infra/gce/config.env, and costs money (D119). Every step can be run again: what exists is
# left as it is. If gcloud cannot say whether something exists, or who may read a secret, it stops.
#
# It never handles a secret value. The owner adds those:
#   gcloud secrets versions add chessgame-stage-database-url --data-file=- --project=<project>
set -euo pipefail

SCRIPT=provision.sh
GCE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/config.bash
source "$GCE/lib/config.bash"
# shellcheck source=lib/gcloud.bash
source "$GCE/lib/gcloud.bash"
export CLOUDSDK_CORE_DISABLE_PROMPTS=1
# Git Bash would turn an option such as --path=/health into a Windows path.
export MSYS2_ARG_CONV_EXCL='--'

usage() {
  fail "usage: provision.sh [--apply] [--config <file>] [setup | production-secret | role \
<stage|production|none> | uptime <stage|production>]"
}

arguments=()
while [ "$#" -gt 0 ]; do
  case "$1" in
    --apply) APPLY=true ;;
    --config)
      [ "$#" -gt 1 ] || usage
      CONFIG="$(realpath "$2")"
      shift
      ;;
    -*) usage ;;
    *) arguments+=("$1") ;;
  esac
  shift
done
command="${arguments[0]:-setup}"
argument="${arguments[1]:-}"
case "$command $argument" in
  "setup " | "production-secret ") ;;
  "role stage" | "role production" | "role none") ;;
  "uptime stage" | "uptime production") ;;
  *) usage ;;
esac

# The plan's file names are relative to the repository.
cd "$GCE/../.."
load_config PROJECT_ID PROJECT_NUMBER BILLING_ACCOUNT BUCKET ALERT_EMAIL ZONE VM_NAME \
  VM_SERVICE_ACCOUNT GITHUB_REPOSITORY_ID STAGE_HOST PRODUCTION_HOST
# D117 and the free tier fix the region.
REGION=us-central1
[[ "$ZONE" == "$REGION"-* ]] || fail "ZONE must be in $REGION"

project="--project=$PROJECT_ID"
identity="$VM_SERVICE_ACCOUNT@$PROJECT_ID.iam.gserviceaccount.com"
member="serviceAccount:$identity"

if "$APPLY"; then
  require_gcloud
  errors="$(mktemp)"
  trap 'rm -f "$errors"' EXIT
fi

# show_error: what gcloud just said, and what to do if a Google service was only just enabled.
show_error() {
  cat "$errors" >&2
  if grep -Eq 'has not been used in project|SERVICE_DISABLED|API \[.*\] not enabled' "$errors"; then
    echo "$SCRIPT: a Google service that was only just enabled can take a few minutes to be ready. \
Wait, then run the same command: running this again is safe" >&2
  fi
}

# gcloud <arguments>: the real one, with its errors kept for show_error. On Windows its lines end
# with a carriage return, which would hide a name from a comparison.
gcloud() {
  local status=0
  command gcloud "$@" 2>"$errors" | tr -d '\r' || status=$?
  if [ "$status" -ne 0 ]; then show_error; else cat "$errors" >&2; fi
  return "$status"
}

# exists <gcloud command...>: whether a describe finds the resource, or a list finds anything. A
# plan asks nothing and shows every step. Only a clear "not found" means that it does not exist.
exists() {
  local found
  "$APPLY" || return 1
  if found="$(command gcloud "$@" 2>"$errors")"; then
    if [[ " $* " == *" list"* ]]; then [ -n "$found" ]; fi
    return
  fi
  if says_missing "$(cat "$errors")" "$@"; then return 1; fi
  show_error
  fail "stopped: cannot tell whether this exists: gcloud $*"
}

# create <what> <gcloud arguments that find it...> -- <gcloud arguments that create it...>
create() {
  local what="$1" find=()
  shift
  while [ "$1" != -- ]; do
    find+=("$1")
    shift
  done
  shift
  if exists "${find[@]}"; then
    echo "  exists: $what"
  else
    run gcloud "$@"
  fi
}

# readers <secret>: who may read a secret.
readers() {
  gcloud secrets get-iam-policy "$1" "$project" --flatten='bindings[].members' \
    --filter=bindings.role=roles/secretmanager.secretAccessor --format='value(bindings.members)'
}

create_secret() {
  create "secret $(secret_of "$1")" secrets describe "$(secret_of "$1")" "$project" -- \
    secrets create "$(secret_of "$1")" --replication-policy=automatic "$project"
}

# has_access <role>: whether the VM's identity is on that secret's access list. A list that cannot
# be read is an error, never a "no".
has_access() {
  local listed
  listed="$(readers "$(secret_of "$1")")" ||
    fail "stopped: cannot read who has access to $(secret_of "$1"), so nothing was granted"
  grep -qxF "$member" <<<"$listed"
}

revoke() {
  local secret
  secret="$(secret_of "$1")"
  if "$APPLY" && ! exists secrets describe "$secret" "$project"; then return; fi
  if "$APPLY" && ! has_access "$1"; then
    echo "  has no access: $secret"
    return
  fi
  run gcloud secrets remove-iam-policy-binding "$secret" "--member=$member" \
    --role=roles/secretmanager.secretAccessor "$project"
  if "$APPLY" && has_access "$1"; then
    fail "$identity can still read $secret, so nothing else was granted"
  fi
}

grant() {
  run gcloud secrets add-iam-policy-binding "$(secret_of "$1")" "--member=$member" \
    --role=roles/secretmanager.secretAccessor "$project"
}

set_role() {
  heading "Role $1: the VM's identity may read only this role's secret"
  if [ "$1" != none ] && "$APPLY" &&
    ! exists secrets describe "$(secret_of "$1")" "$project"; then
    fail "$(secret_of "$1") does not exist yet, so nothing was changed"
  fi
  # Revoked first, so that the identity never has both.
  if [ "$1" != stage ]; then revoke stage; fi
  if [ "$1" != production ]; then revoke production; fi
  if [ "$1" != none ]; then grant "$1"; fi
  echo "  A change usually takes about 2 minutes to apply, and can take 7 or more."
}

create_uptime() {
  local host="$STAGE_HOST"
  if [ "$1" = production ]; then host="$PRODUCTION_HOST"; fi
  heading "Uptime checks for the $1 hostname"
  # The text fails a health-only server, which also answers 200.
  create "uptime check chessgame $1 health" monitoring uptime list-configs \
    "--filter=displayName=\"chessgame $1 health\"" '--format=value(name)' "$project" -- \
    monitoring uptime create "chessgame $1 health" --resource-type=uptime-url \
    "--resource-labels=host=$host,project_id=$PROJECT_ID" --protocol=https --path=/health \
    --validate-ssl=true --status-codes=200 '--matcher-content=server is healthy (build ' \
    --period=5 --timeout=10 --regions=usa-iowa,usa-oregon,usa-virginia "$project"
  # 15 minutes is the longest period there is.
  create "uptime check chessgame $1 database" monitoring uptime list-configs \
    "--filter=displayName=\"chessgame $1 database\"" '--format=value(name)' "$project" -- \
    monitoring uptime create "chessgame $1 database" --resource-type=uptime-url \
    "--resource-labels=host=$host,project_id=$PROJECT_ID" --protocol=https \
    --path=/health/database --validate-ssl=true --status-codes=200 \
    '--matcher-content={"status":"ok"}' \
    --period=15 --timeout=10 --regions=usa-iowa,usa-oregon,usa-virginia "$project"
}

create_network() {
  heading "Network: only 80 and 443 are public, and SSH only through IAP"
  create "network chessgame" compute networks describe chessgame "$project" -- \
    compute networks create chessgame --subnet-mode=custom "$project"
  create "subnet chessgame" compute networks subnets describe chessgame "--region=$REGION" "$project" -- \
    compute networks subnets create chessgame --network=chessgame "--region=$REGION" \
    --range=10.10.0.0/28 "$project"
  create "firewall rule chessgame-web" compute firewall-rules describe chessgame-web "$project" -- \
    compute firewall-rules create chessgame-web --network=chessgame --direction=INGRESS \
    --allow=tcp:80,tcp:443 --source-ranges=0.0.0.0/0 "$project"
  create "firewall rule chessgame-iap-ssh" compute firewall-rules describe chessgame-iap-ssh "$project" -- \
    compute firewall-rules create chessgame-iap-ssh --network=chessgame --direction=INGRESS \
    --allow=tcp:22 --source-ranges=35.235.240.0/20 "$project"
  create "address chessgame" compute addresses describe chessgame "--region=$REGION" "$project" -- \
    compute addresses create chessgame "--region=$REGION" "$project"
}

create_vm() {
  heading "The VM and its identity, which has no access of its own"
  create "service account $VM_SERVICE_ACCOUNT" iam service-accounts describe "$identity" "$project" -- \
    iam service-accounts create "$VM_SERVICE_ACCOUNT" '--display-name=ChessGame VM' "$project"
  create "VM $VM_NAME" compute instances describe "$VM_NAME" "--zone=$ZONE" "$project" -- \
    compute instances create "$VM_NAME" "--zone=$ZONE" --machine-type=e2-micro \
    --image-family=debian-13 --image-project=debian-cloud \
    --boot-disk-size=20GB --boot-disk-type=pd-standard \
    --shielded-secure-boot --shielded-vtpm --shielded-integrity-monitoring \
    --subnet=chessgame --address=chessgame \
    "--service-account=$identity" --scopes=cloud-platform \
    --metadata=enable-oslogin=TRUE,block-project-ssh-keys=TRUE "$project"
}

# bucket_grant <member> <role> <object condition> <title>
bucket_grant() {
  run gcloud storage buckets add-iam-policy-binding "gs://$BUCKET" "--member=$1" "--role=$2" \
    "--condition=expression=$3,title=$4" "$project"
}

create_bucket() {
  heading "The release bucket"
  # No soft delete: it would bill deleted releases, and a release can be built again.
  create "bucket $BUCKET" storage buckets describe "gs://$BUCKET" "$project" -- \
    storage buckets create "gs://$BUCKET" "--location=$REGION" --uniform-bucket-level-access \
    --public-access-prevention --soft-delete-duration=0 "$project"
  run gcloud storage buckets update "gs://$BUCKET" --lifecycle-file=infra/gce/cloud/bucket-lifecycle.json \
    "$project"
  run gcloud storage buckets add-iam-policy-binding "gs://$BUCKET" "--member=$member" \
    --role=roles/storage.objectViewer --condition=None "$project"
}

create_channels() {
  local role
  # The condition makes Cloud Storage refuse to replace a channel, whatever the lookup said.
  heading "Two empty channels. A writer may not see that a file is missing, so they exist first"
  for role in stage production; do
    create "channel $role" storage objects describe "gs://$BUCKET/channels/$role.json" "$project" -- \
      storage cp --if-generation-match=0 infra/gce/cloud/empty-channel.json \
      "gs://$BUCKET/channels/$role.json" "$project"
  done
}

create_federation() {
  local pool="principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/github"
  local stage="$pool/attribute.environment/stage"
  local production="$pool/attribute.environment/production"
  local objects="projects/_/buckets/$BUCKET/objects"
  heading "GitHub: only the release workflow on main, with no stored key"
  create "identity pool github" iam workload-identity-pools describe github --location=global "$project" -- \
    iam workload-identity-pools create github --location=global '--display-name=GitHub Actions' "$project"
  # A job without a GitHub environment has no such claim, so it is refused.
  create "identity provider github" iam workload-identity-pools providers describe github \
    --location=global --workload-identity-pool=github "$project" -- \
    iam workload-identity-pools providers create-oidc github --location=global \
    --workload-identity-pool=github --issuer-uri=https://token.actions.githubusercontent.com \
    --attribute-mapping=google.subject=assertion.sub,attribute.environment=assertion.environment \
    "--attribute-condition=assertion.repository_id == '$GITHUB_REPOSITORY_ID' && assertion.ref == 'refs/heads/main' && assertion.workflow_ref.endsWith('/.github/workflows/release-gce.yml@refs/heads/main')" \
    "$project"

  heading "Each channel has its own writer. Releases can be added, never replaced"
  bucket_grant "$stage" roles/storage.objectCreator \
    "resource.name.startsWith('$objects/releases/')" add-releases
  bucket_grant "$stage" roles/storage.objectViewer \
    "resource.name.startsWith('$objects/releases/')" read-releases
  bucket_grant "$stage" roles/storage.objectUser \
    "resource.name == '$objects/channels/stage.json'" write-stage-channel
  bucket_grant "$production" roles/storage.objectViewer \
    "resource.name.startsWith('$objects/releases/')" read-releases
  bucket_grant "$production" roles/storage.objectUser \
    "resource.name == '$objects/channels/production.json'" write-production-channel
}

create_alerts() {
  local channel="<channel>" policy
  heading "Alerts by email"
  create "notification channel" beta monitoring channels list \
    '--filter=displayName="chessgame owner"' '--format=value(name)' "$project" -- \
    beta monitoring channels create '--display-name=chessgame owner' --type=email \
    "--channel-labels=email_address=$ALERT_EMAIL" "$project"
  if "$APPLY"; then
    channel="$(gcloud beta monitoring channels list '--filter=displayName="chessgame owner"' \
      '--format=value(name)' "$project" | head -1)"
    [ -n "$channel" ] || fail "there is no notification channel, so no alert policy was created"
  fi
  for policy in uptime certificate cpu; do
    create "alert policy $policy" monitoring policies list \
      "--filter=displayName=\"$(alert_name "$policy")\"" '--format=value(name)' "$project" -- \
      monitoring policies create "--policy-from-file=infra/gce/cloud/alert-$policy.json" \
      "--notification-channels=$channel" "$project"
  done

  heading "The budget: a notification, not a limit. It counts spending before credits"
  create "budget chessgame" billing budgets list "--billing-account=$BILLING_ACCOUNT" \
    '--filter=displayName="chessgame"' '--format=value(name)' -- \
    billing budgets create "--billing-account=$BILLING_ACCOUNT" --display-name=chessgame \
    --budget-amount=5 "--filter-projects=projects/$PROJECT_ID" \
    --threshold-rule=percent=0.9 --threshold-rule=percent=1.0 \
    --credit-types-treatment=exclude-all-credits
}

alert_name() {
  sed -n '0,/displayName/s/.*"displayName": "\(.*\)",/\1/p' "$GCE/cloud/alert-$1.json"
}

setup() {
  local production=false
  heading "Services"
  run gcloud services enable compute.googleapis.com iap.googleapis.com oslogin.googleapis.com \
    iam.googleapis.com sts.googleapis.com secretmanager.googleapis.com storage.googleapis.com \
    monitoring.googleapis.com billingbudgets.googleapis.com publicca.googleapis.com "$project"
  create_network
  create_vm
  create_bucket
  create_channels
  heading "The stage secret. The owner adds its value"
  create_secret stage
  if exists secrets describe "$(secret_of production)" "$project"; then
    production=true
    heading "Role: unchanged, because production already has a secret. Use the role command"
  else
    set_role stage
  fi
  create_federation
  # From then on the VM may be production's, and checks of a stage that nobody serves would only
  # raise alerts.
  if "$production"; then
    heading "Uptime checks: none, because production already has a secret. Use the uptime command"
  else
    create_uptime stage
  fi
  create_alerts
}

billable() {
  cat <<'ITEMS'

Billable items, per month, at the rates of December 2026 (D119)
  VM, one e2-micro in us-central1              $0      free tier: one per billing account
  20 GB standard disk                          $0      free tier: 30 GB
  Static external IPv4 in use                  $3.65   $0.005 an hour, no free allowance
  Cloud Storage, about 31 MB a release         $0      free tier: 5 GB, 5,000 writes, 50,000 reads
  Secret Manager, one version for each role    $0      free tier: 6 versions, 10,000 reads
  Uptime checks, about 35,000 runs a hostname  $0      free tier: 1,000,000 runs
  Alert policies                               $0      not charged before September 1, 2027. After
                                                       that the CPU policy costs $0.35 a month;
                                                       those on uptime checks stay free
  Data transfer out beyond 1 GB                $0 to $0.20
  Total before credits                         about $3.65 to $3.90
ITEMS
}

if "$APPLY"; then
  echo "Applying to $PROJECT_ID"
else
  echo "Plan only: nothing is called or changed. Values from ${CONFIG##*/}."
fi
case "$command" in
  setup) setup ;;
  production-secret)
    heading "The production secret. Nobody but the project's owner can read it"
    create_secret production
    ;;
  role) set_role "$argument" ;;
  uptime) create_uptime "$argument" ;;
esac
if [ "$command" = setup ]; then billable; fi
