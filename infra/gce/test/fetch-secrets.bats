#!/usr/bin/env bats
# chessgame-fetch-secrets: only the role's own secret, stored encrypted, never shown.

load helper

FETCH=/usr/local/lib/chessgame/chessgame-fetch-secrets
STORED=/etc/credstore.encrypted/database-url

setup() {
  reset_host
  echo stage >/etc/chessgame/role
  # No TPM here, so these tests use the real systemd-creds with the documented fallback key.
  export CREDENTIAL_KEY=host
  export SECRET_VALUE="$SECRET"
  # shellcheck disable=SC2016 # expanded by the stub
  stub curl '
    for arg in "$@"; do
      # What curl reads from a file must not be on its command line either.
      case "$arg" in @*) echo "header $(cat "${arg#@}")" >>"$BATS_TEST_TMPDIR/headers" ;; esac
    done
    case "$*" in
      */project/project-id) printf my-project ;;
      */service-accounts/default/token) echo "{\"access_token\":\"T0KEN\"}" ;;
      *secretmanager.googleapis.com*)
        if [ -n "${SECRET_REFUSED:-}" ]; then echo "curl: (22) error: 403" >&2; exit 22; fi
        printf "{\"payload\":{\"data\":\"%s\"}}" "$(printf %s "$SECRET_VALUE" | base64 -w0)" ;;
      *) exit 99 ;;
    esac'
  export BATS_TEST_TMPDIR
}

decrypted() {
  systemd-creds decrypt --name=database-url "$STORED" -
}

@test "the role's secret is stored encrypted, with the role it belongs to" {
  run "$FETCH"
  [ "$status" -eq 0 ]
  [ "$(decrypted)" = "role=stage
$SECRET" ]
  lacks "$(cat "$STORED")" S3CRET
  [ "$(stat -c %a "$STORED")" = 600 ]
}

@test "only the current role's secret is asked for" {
  "$FETCH"
  contains "$(cat "$CALLS")" "projects/my-project/secrets/chessgame-stage-database-url/versions/latest:access"
  lacks "$(cat "$CALLS")" production
  echo production >/etc/chessgame/role
  "$FETCH"
  contains "$(cat "$CALLS")" "secrets/chessgame-production-database-url/versions/latest:access"
  contains "$(decrypted)" "role=production"
}

@test "neither the secret nor the access token is printed or put on a command line" {
  run "$FETCH"
  lacks "$output" S3CRET
  lacks "$output" T0KEN
  lacks "$(cat "$CALLS")" S3CRET
  lacks "$(cat "$CALLS")" T0KEN
  contains "$(cat "$BATS_TEST_TMPDIR/headers")" "Authorization: Bearer T0KEN"
}

@test "a refused read fails and leaves the stored secret as it was" {
  "$FETCH"
  local before
  before="$(cat "$STORED")"
  SECRET_REFUSED=1 run "$FETCH"
  [ "$status" -ne 0 ]
  [ "$(cat "$STORED")" = "$before" ]
}

@test "a blank or multi-line secret is refused and leaves the stored one as it was" {
  "$FETCH"
  local before
  before="$(cat "$STORED")"
  SECRET_VALUE="  " run "$FETCH"
  [ "$status" -ne 0 ]
  SECRET_VALUE="one
two" run "$FETCH"
  [ "$status" -ne 0 ]
  [ "$(cat "$STORED")" = "$before" ]
}

@test "one line break at the end of the secret is dropped" {
  SECRET_VALUE="$SECRET
" run "$FETCH"
  [ "$status" -eq 0 ]
  contains "$(decrypted)" "sslmode=require"
}

@test "a missing or unknown role is refused before anything is read" {
  echo testing >/etc/chessgame/role
  run "$FETCH"
  [ "$status" -ne 0 ]
  [ ! -s "$CALLS" ]
}

@test "the vTPM is the default key, bound to no PCR" {
  unset CREDENTIAL_KEY
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemd-creds 'cat >/dev/null; echo encrypted >"${@: -1}"'
  "$FETCH"
  contains "$(cat "$CALLS")" "--with-key=tpm2 --tpm2-pcrs= "
}

@test "an unknown key type is refused" {
  CREDENTIAL_KEY=null run "$FETCH"
  [ "$status" -ne 0 ]
  [ ! -e "$STORED" ]
}
