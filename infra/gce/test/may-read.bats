#!/usr/bin/env bats
# may-read.sh: whether the VM's identity can read a role's secret, or that it could not be checked.
#
# gcloud is a stand-in. $SECRET_EXISTS, $MAY_READ and the other switches say what it answers.

load helper

MAY_READ_SCRIPT="$GCE/may-read.sh"

setup() {
  reset_host
  CONFIG="$BATS_TEST_TMPDIR/config.env"
  sed -e 's/<project>/my-project/; s/<[a-z-]*>/unused/' "$GCE/config.example.env" >"$CONFIG"
  export SECRET_EXISTS=1 MAY_READ="" LOGIN_EXPIRED="" NO_IMPERSONATION="" NO_VALUE="" DISABLED=""
  # shellcheck disable=SC2016 # expanded by the stub
  stub gcloud '
    all="$*"
    error() { echo "ERROR: (gcloud.$1) $2" >&2; exit 1; }
    if [ -n "$LOGIN_EXPIRED" ]; then
      error auth "There was a problem refreshing your current auth tokens: Reauthentication failed. cannot prompt during non-interactive execution."
    fi
    if [[ -n "$NO_IMPERSONATION" && "$all" == *--impersonate-service-account=* ]]; then
      error auth "PERMISSION_DENIED: Failed to impersonate [chessgame-vm@my-project.iam.gserviceaccount.com]. Permission '"'iam.serviceAccounts.getAccessToken'"' denied on resource (or it may not exist)."
    fi
    case "$all" in
      "auth print-access-token "*) echo T0KEN ;;
      "secrets describe "*)
        [ -z "$DISABLED" ] || error secrets.describe "PERMISSION_DENIED: Secret Manager API has not been used in project 123456 before or it is disabled."
        [ -n "$SECRET_EXISTS" ] || error secrets.describe "NOT_FOUND: Secret [projects/123456/secrets/$3] not found." ;;
      "secrets versions access latest "*)
        if [ -z "$MAY_READ" ]; then error secrets.versions.access "PERMISSION_DENIED: Permission '"'secretmanager.versions.access'"' denied for resource '"'projects/my-project/secrets/x/versions/latest'"' (or it may not exist)."; fi
        if [ -n "$NO_VALUE" ]; then error secrets.versions.access "NOT_FOUND: Secret [projects/123456/secrets/x] not found or has no versions."; fi
        echo "$SECRET" ;;
      *) exit 99 ;;
    esac'
  export SECRET
}

# answers <exit code> <text> [role]: and shows neither the secret nor a token.
answers() {
  run "$MAY_READ_SCRIPT" --config "$CONFIG" "${3:-stage}"
  contains "$output" "$2"
  [ "$status" -eq "$1" ]
  lacks "$output" S3CRET
  lacks "$output" T0KEN
  lacks "$(cat "$CALLS")" T0KEN
}

@test "may read" {
  MAY_READ=1 answers 0 "stage: may read"
  contains "$(cat "$CALLS")" "--secret=chessgame-stage-database-url"
  contains "$(cat "$CALLS")" "--impersonate-service-account=chessgame-vm@my-project.iam.gserviceaccount.com"
}

@test "refused" {
  answers 10 "production: refused" production
  contains "$(cat "$CALLS")" "--secret=chessgame-production-database-url"
}

@test "no such secret" {
  SECRET_EXISTS="" answers 11 "production: no such secret" production
}

@test "could not check: an expired login, which is shown" {
  LOGIN_EXPIRED=1 answers 1 "stage: could not check"
  contains "$output" "Reauthentication failed"
}

@test "could not check: no permission to act as the VM's identity is not the VM being refused" {
  NO_IMPERSONATION=1 answers 1 "production: could not check" production
  lacks "$output" "production: refused"
}

@test "could not check: that comes before saying that a secret does not exist" {
  NO_IMPERSONATION=1 SECRET_EXISTS="" answers 1 "production: could not check" production
}

@test "could not check: a Google service that is not ready, or a secret without a value" {
  DISABLED=1 answers 1 "stage: could not check"
  MAY_READ=1 NO_VALUE=1 answers 1 "stage: could not check"
}

@test "could not check: gcloud is not installed" {
  rm "$STUBS/gcloud"
  answers 1 "gcloud is not installed"
}

@test "could not check: config.env is not filled in, or the role is unknown" {
  run "$MAY_READ_SCRIPT" --config "$GCE/config.example.env" stage
  [ "$status" -eq 1 ]
  run "$MAY_READ_SCRIPT" --config "$CONFIG" testing
  [ "$status" -eq 1 ]
  run "$MAY_READ_SCRIPT" --config "$CONFIG"
  [ "$status" -eq 1 ]
  [ ! -s "$CALLS" ]
}

@test "it only reads: no call creates, grants or changes anything" {
  MAY_READ=1 answers 0 "may read"
  run ! grep -Ev '^gcloud (auth print-access-token|secrets describe|secrets versions access) ' "$CALLS"
}
