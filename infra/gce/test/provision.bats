#!/usr/bin/env bats
# provision.sh: the plan, what an apply would run, and who may read or write what.
#
# gcloud is a stand-in that records its calls. A resource exists if $EXISTS names it, and an
# identity can read a secret if $READERS says so. For what is missing it answers as gcloud's own
# source does; the wording of the real services is confirmed in M24.8.

load helper

PROVISION="$GCE/provision.sh"
VM=serviceAccount:chessgame-vm@my-project.iam.gserviceaccount.com

setup() {
  reset_host
  CONFIG="$BATS_TEST_TMPDIR/config.env"
  EXISTS="$BATS_TEST_TMPDIR/exists"
  READERS="$BATS_TEST_TMPDIR/readers"
  export EXISTS READERS
  touch "$EXISTS" "$READERS"
  sed -e 's/<project>/my-project/; s/<project-number>/123456/; s/<billing-account>/AAAAAA-BBBBBB-CCCCCC/' \
    -e 's/<bucket>/my-bucket/; s/<alert-email>/alerts@example.invalid/; s/<github-repository-id>/4242/' \
    -e 's/<domain>/example.invalid/; s/<service>/render/; s/<acme-contact>/acme@example.invalid/' \
    -e 's/<stage-project>/stage/; s/<production-project>/production/' \
    "$GCE/config.example.env" >"$CONFIG"
  # shellcheck disable=SC2016 # expanded by the stub
  stub gcloud '
    all="$*"
    words="${all%% --*}"
    error() { echo "ERROR: (gcloud.$(tr " " . <<<"${words% *}")) $1" >&2; exit 1; }
    if [ -n "${LOGIN_EXPIRED:-}" ]; then
      error "There was a problem refreshing your current auth tokens: Reauthentication failed. cannot prompt during non-interactive execution."
    fi
    if [[ -n "${NOT_READY:-}" && "$all" == "$NOT_READY"* ]]; then
      error "PERMISSION_DENIED: Compute Engine API has not been used in project 123456 before or it is disabled. If you enabled this API recently, wait a few minutes for the action to propagate to our systems and retry."
    fi
    case "$all" in
      "secrets create "*) echo "secrets $3" >>"$EXISTS" ;;
      "secrets get-iam-policy "*)
        if [ -e "$READERS.unreadable" ]; then error "PERMISSION_DENIED: Permission denied on resource (or it may not exist)."; fi
        grep "^$3 " "$READERS" | cut -d" " -f2 ;;
      "secrets add-iam-policy-binding "*)
        member="${all##*--member=}"; echo "$3 ${member%% *}" >>"$READERS" ;;
      "secrets remove-iam-policy-binding "*)
        if [ -n "${UNREADABLE_AFTER_REVOKE:-}" ]; then touch "$READERS.unreadable"; fi
        [ -z "${REVOKE_IGNORED:-}" ] || exit 0
        sed -i "/^$3 /d" "$READERS" ;;
      "beta monitoring channels create"*) echo "channel" >>"$EXISTS" ;;
      "beta monitoring channels list"*) if grep -qx channel "$EXISTS"; then echo projects/my-project/notificationChannels/1; fi ;;
      *" describe "*)
        name="${all#* describe }"; name="${name%% *}"
        grep -qxF "${all%% describe *} $name" "$EXISTS" || case "$all" in
          "compute "*) error "Could not fetch resource:
 - The resource '"'projects/my-project/somewhere/\$name'"' was not found" ;;
          "secrets "*) error "NOT_FOUND: Secret [projects/123456/secrets/$name] not found." ;;
          "storage objects "*)
            object="${name#gs://*/}"
            error "${name%"$object"}$(sed "s,/,%2F,g" <<<"$object") not found: 404." ;;
          "storage "*) error "$name not found: 404." ;;
          "iam service-accounts "*) error "NOT_FOUND: Unknown service account" ;;
          *) error "NOT_FOUND: Requested entity was not found." ;;
        esac ;;
      *" list "* | *" list-configs "*) [ -z "${LISTED:-}" ] || echo existing ;;
    esac'
}

apply() {
  "$PROVISION" --apply --config "$CONFIG" "$@"
}

# changes: the recorded calls that would change something.
changes() {
  grep -E ' (create|enable|update|add-iam-policy-binding|remove-iam-policy-binding) ' "$CALLS" || true
}

line_of() {
  grep -nF -- "$1" "$CALLS" | head -1 | cut -d: -f1
}

# --- The plan ---

@test "the plan is the expected one, and calls nothing" {
  run "$PROVISION"
  [ "$status" -eq 0 ]
  diff -u "$GCE/test/provision-plan.expected" <(printf '%s\n' "$output")
  [ ! -s "$CALLS" ]
}

@test "the plan has every billable item and nothing outside D119" {
  run "$PROVISION"
  local item
  for item in "e2-micro" "20 GB standard disk" "Static external IPv4" "Cloud Storage" \
    "Secret Manager" "Uptime checks" "Alert policies" "Data transfer out" "about \$3.65 to \$3.90"; do
    contains "$output" "$item"
  done
  run ! grep -Eiq 'e2-small|forwarding-rules|routers|snapshot|dns |resource-policies|gke|cloudsql' \
    "$GCE/test/provision-plan.expected"
}

@test "a plan never shows a real value from config.env unless asked to use it" {
  run "$PROVISION"
  contains "$output" "<project>"
}

# --- Applying ---

@test "applying needs a config.env with every value filled in" {
  run "$PROVISION" --apply --config "$BATS_TEST_TMPDIR/absent.env"
  [ "$status" -ne 0 ]
  run "$PROVISION" --apply --config "$GCE/config.example.env"
  [ "$status" -ne 0 ]
  contains "$output" PROJECT_ID
  sed -i 's/^BUCKET=.*/BUCKET=/' "$CONFIG"
  run apply
  [ "$status" -ne 0 ]
  contains "$output" BUCKET
  [ ! -s "$CALLS" ]
}

@test "every change an apply makes is in the plan" {
  "$PROVISION" --config "$CONFIG" >"$BATS_TEST_TMPDIR/plan"
  apply
  local line
  [ "$(changes | wc -l)" -gt 20 ]
  while IFS= read -r line; do
    # The plan quotes some arguments and cannot know the channel's id.
    line="$(sed -E 's#projects/my-project/notificationChannels/1#<channel>#' <<<"$line")"
    grep -qF -- "$(tr -d "'\"" <<<"$line")" <(tr -d "'\"" <"$BATS_TEST_TMPDIR/plan") || {
      echo "not in the plan: $line" >&2
      return 1
    }
  done < <(changes)
}

# --- What cannot be checked ---

@test "without gcloud nothing is taken as missing, and nothing is done" {
  rm "$STUBS/gcloud"
  run apply role none
  [ "$status" -ne 0 ]
  contains "$output" "gcloud is not installed"
  run apply
  [ "$status" -ne 0 ]
  contains "$output" "gcloud is not installed"
}

@test "an error that does not say a resource is missing stops the run, and is shown" {
  export NOT_READY="compute networks subnets describe"
  run apply
  [ "$status" -ne 0 ]
  contains "$output" "has not been used in project"
  contains "$output" "cannot tell"
  lacks "$(changes)" "compute networks subnets create"
  lacks "$(changes)" "compute instances create"
}

@test "a Google service that is not ready yet is explained: running again is safe" {
  export NOT_READY="compute networks describe"
  run apply
  [ "$status" -ne 0 ]
  contains "$output" "running this again is safe"
  # The same for a call that would have changed something.
  export NOT_READY="compute networks create"
  run apply
  [ "$status" -ne 0 ]
  contains "$output" "running this again is safe"
  unset NOT_READY
  LOGIN_EXPIRED=1 run apply
  lacks "$output" "running this again is safe"
}

@test "every call names the project, so another default project is never used" {
  apply
  run ! grep -Ev -- '--project=my-project|--billing-account=|projects/my-project' "$CALLS"
}

@test "running it again creates nothing that exists" {
  cat >"$EXISTS" <<'NAMES'
compute networks chessgame
compute networks subnets chessgame
compute firewall-rules chessgame-web
compute firewall-rules chessgame-iap-ssh
compute addresses chessgame
compute instances chessgame
iam service-accounts chessgame-vm@my-project.iam.gserviceaccount.com
storage buckets gs://my-bucket
storage objects gs://my-bucket/channels/stage.json
storage objects gs://my-bucket/channels/production.json
secrets chessgame-stage-database-url
iam workload-identity-pools github
iam workload-identity-pools providers github
channel
NAMES
  LISTED=1 apply
  run ! grep -E ' create |storage cp ' "$CALLS"
}

@test "the VM is the design's: machine, disk, image, Shielded VM, identity and access" {
  apply
  local call setting
  call="$(grep '^gcloud compute instances create ' "$CALLS")"
  for setting in --machine-type=e2-micro --boot-disk-size=20GB --boot-disk-type=pd-standard \
    --image-family=debian-13 --image-project=debian-cloud --shielded-secure-boot --shielded-vtpm \
    --address=chessgame --subnet=chessgame \
    --service-account=chessgame-vm@my-project.iam.gserviceaccount.com \
    enable-oslogin=TRUE block-project-ssh-keys=TRUE; do
    contains "$call" "$setting"
  done
}

@test "only 80 and 443 are open to all, and SSH only to IAP" {
  apply
  local rules
  rules="$(grep '^gcloud compute firewall-rules create ' "$CALLS")"
  [ "$(wc -l <<<"$rules")" -eq 2 ]
  contains "$(grep -F 0.0.0.0/0 <<<"$rules")" --allow=tcp:80,tcp:443
  contains "$(grep -F tcp:22 <<<"$rules")" --source-ranges=35.235.240.0/20
}

# --- Secrets and roles ---

@test "the first run creates and grants the stage secret only" {
  apply
  lacks "$(changes)" chessgame-production-database-url
  [ "$(cat "$READERS")" = "chessgame-stage-database-url $VM" ]
}

@test "once production has a secret, running it again changes no access" {
  echo "secrets chessgame-production-database-url" >>"$EXISTS"
  echo "chessgame-production-database-url $VM" >"$READERS"
  apply
  [ "$(cat "$READERS")" = "chessgame-production-database-url $VM" ]
}

@test "the production secret is created on its own, readable by no one" {
  apply production-secret
  contains "$(changes)" "secrets create chessgame-production-database-url"
  [ ! -s "$READERS" ]
}

@test "changing role revokes the old secret before it grants the new one" {
  printf 'secrets chessgame-%s-database-url\n' stage production >>"$EXISTS"
  echo "chessgame-stage-database-url $VM" >"$READERS"
  apply role production
  [ "$(cat "$READERS")" = "chessgame-production-database-url $VM" ]
  [ "$(line_of 'remove-iam-policy-binding chessgame-stage')" -lt \
    "$(line_of 'add-iam-policy-binding chessgame-production')" ]
  apply role stage
  [ "$(cat "$READERS")" = "chessgame-stage-database-url $VM" ]
}

@test "if the old access is still there after the revoke, the new one is not granted" {
  printf 'secrets chessgame-%s-database-url\n' stage production >>"$EXISTS"
  echo "chessgame-stage-database-url $VM" >"$READERS"
  REVOKE_IGNORED=1 run apply role production
  [ "$status" -ne 0 ]
  lacks "$(cat "$READERS")" production
}

@test "on Windows, where gcloud ends lines with a carriage return, a reader is still found" {
  both_secrets stage
  sed -i 's/ | cut -d" " -f2 ;;/ | cut -d" " -f2 | sed "s,$,\r," ;;/' "$STUBS/gcloud"
  apply role production
  [ "$(cat "$READERS")" = "chessgame-production-database-url $VM" ]
}

# both_secrets <role that the VM may read>
both_secrets() {
  printf 'secrets chessgame-%s-database-url\n' stage production >>"$EXISTS"
  echo "chessgame-$1-database-url $VM" >"$READERS"
}

@test "with an expired login no role changes, and none is reported as revoked" {
  local role
  both_secrets production
  for role in none production; do
    LOGIN_EXPIRED=1 run apply role "$role"
    [ "$status" -ne 0 ]
    contains "$output" "Reauthentication failed"
  done
  [ -z "$(changes)" ]
}

@test "an access list that cannot be read stops the role change, and nothing is granted" {
  local role
  both_secrets stage
  touch "$READERS.unreadable"
  for role in none production; do
    run apply role "$role"
    [ "$status" -ne 0 ]
    contains "$output" PERMISSION_DENIED
    contains "$output" "nothing was granted"
    lacks "$output" "has no access"
  done
  [ -z "$(changes)" ]
}

@test "an access list that cannot be read after the revoke stops it too" {
  local role
  for role in none production; do
    both_secrets stage
    rm -f "$READERS.unreadable"
    UNREADABLE_AFTER_REVOKE=1 run apply role "$role"
    [ "$status" -ne 0 ]
    contains "$output" "nothing was granted"
  done
  lacks "$(changes)" add-iam-policy-binding
}

@test "a role whose secret does not exist is refused before anything is revoked" {
  echo "secrets chessgame-stage-database-url" >>"$EXISTS"
  echo "chessgame-stage-database-url $VM" >"$READERS"
  run apply role production
  [ "$status" -ne 0 ]
  [ "$(cat "$READERS")" = "chessgame-stage-database-url $VM" ]
}

@test "access can be revoked from both, for a VM that is lost" {
  printf 'secrets chessgame-%s-database-url\n' stage production >>"$EXISTS"
  echo "chessgame-production-database-url $VM" >"$READERS"
  apply role none
  [ ! -s "$READERS" ]
  lacks "$(changes)" add-iam-policy-binding
}

@test "no command can hold a secret value" {
  apply
  apply production-secret
  run ! grep -E 'versions add|--data-file' "$CALLS"
}

# --- GitHub ---

@test "only the release workflow on this repository's main branch is accepted" {
  apply
  local call
  call="$(grep 'providers create-oidc' "$CALLS")"
  contains "$call" "--issuer-uri=https://token.actions.githubusercontent.com"
  contains "$call" "assertion.repository_id == '4242'"
  contains "$call" "assertion.ref == 'refs/heads/main'"
  contains "$call" "assertion.workflow_ref.endsWith('/.github/workflows/release-gce.yml@refs/heads/main')"
}

@test "each channel has its own writer, and only production's environment writes production" {
  apply
  local pool=principalSet://iam.googleapis.com/projects/123456/locations/global/workloadIdentityPools/github
  local object="resource.name == 'projects/_/buckets/my-bucket/objects/channels"
  contains "$(grep -F "$object/production.json" "$CALLS")" "--member=$pool/attribute.environment/production "
  contains "$(grep -F "$object/stage.json" "$CALLS")" "--member=$pool/attribute.environment/stage "
  [ "$(grep -cF "$object/production.json" "$CALLS")" -eq 1 ]
  [ "$(grep -cF "$object/stage.json" "$CALLS")" -eq 1 ]
}

@test "both channels exist, empty, before GitHub writes them" {
  apply
  contains "$(cat "$CALLS")" "infra/gce/cloud/empty-channel.json gs://my-bucket/channels/stage.json"
  contains "$(cat "$CALLS")" "infra/gce/cloud/empty-channel.json gs://my-bucket/channels/production.json"
}

@test "an empty channel is only ever uploaded where there is none" {
  apply
  [ "$(grep -c 'storage cp ' "$CALLS")" -eq 2 ]
  run ! grep 'storage cp ' <(grep -v -- ' --if-generation-match=0 ' "$CALLS")
}

@test "a channel that cannot be looked up is not uploaded" {
  NOT_READY="storage objects describe" run apply
  [ "$status" -ne 0 ]
  contains "$output" "cannot tell"
  lacks "$(cat "$CALLS")" "storage cp "
}

@test "GitHub gets access to the bucket only, and cannot replace a release" {
  apply
  local grants
  grants="$(grep -F workloadIdentityPools/github/attribute "$CALLS")"
  run ! grep -v '^gcloud storage buckets add-iam-policy-binding gs://my-bucket ' <<<"$grants"
  run ! grep -F 'objects/releases/' <(grep -v -e objectCreator -e objectViewer <<<"$grants")
}

@test "the VM can read the bucket and nothing else" {
  apply
  local grants
  grants="$(grep -F "$VM" "$CALLS" | grep -F add-iam-policy-binding)"
  [ "$(wc -l <<<"$grants")" -eq 2 ]
  contains "$grants" "gs://my-bucket --member=$VM --role=roles/storage.objectViewer"
  contains "$grants" "secrets add-iam-policy-binding chessgame-stage-database-url"
  run ! grep -E 'roles/(owner|editor|viewer|storage.admin)' "$CALLS"
}

# --- Monitoring ---

@test "the stage host is watched first, and production by its own command" {
  apply
  contains "$(changes)" "host=api-stage.example.invalid"
  lacks "$(changes)" "host=api.example.invalid"
  apply uptime production
  contains "$(changes)" "host=api.example.invalid"
}

@test "once production has a secret, setup leaves the stage checks out, and they can be asked for" {
  apply
  [ "$(grep -c 'uptime create chessgame stage ' "$CALLS")" -eq 2 ]
  apply production-secret
  : >"$CALLS"
  run apply
  [ "$status" -eq 0 ]
  contains "$output" "Uptime checks: none"
  lacks "$(cat "$CALLS")" "uptime create"
  # The rest of the setup still runs.
  contains "$(cat "$CALLS")" "monitoring policies create"
  apply uptime stage
  [ "$(grep -c 'uptime create chessgame stage ' "$CALLS")" -eq 2 ]
}

@test "the health check fails for a health-only server" {
  apply
  local call
  call="$(grep 'uptime create' "$CALLS" | grep -- '--path=/health ')"
  contains "$call" "--matcher-content=server is healthy (build "
  contains "$call" "--period=5"
}

@test "the budget counts spending before credits, and emails" {
  apply
  contains "$(changes)" "--credit-types-treatment=exclude-all-credits"
  contains "$(changes)" "--budget-amount=5"
}

@test "the policy and lifecycle files are valid JSON" {
  local file
  for file in "$GCE"/cloud/*.json; do jq empty "$file"; done
}

@test "an unknown command or option is refused" {
  run "$PROVISION" destroy
  [ "$status" -ne 0 ]
  run "$PROVISION" role testing
  [ "$status" -ne 0 ]
  run "$PROVISION" --yes
  [ "$status" -ne 0 ]
}

@test "alerts are never created without someone to notify" {
  # shellcheck disable=SC2016 # expanded by the stub
  sed -i 's/then echo projects.*notificationChannels.1; fi/then true; fi/' "$STUBS/gcloud"
  run apply
  [ "$status" -ne 0 ]
  lacks "$(changes)" "monitoring policies create"
}
