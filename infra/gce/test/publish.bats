#!/usr/bin/env bats
# publish.sh: adding a release to the bucket, and offering it in a channel.
#
# curl is a stand-in that keeps the bucket in a directory. Like the real permissions, it refuses to
# replace a release, and answers for a missing object as for a forbidden one.

load helper

PUBLISH="$GCE/ci/publish.sh"

setup() {
  reset_host
  export BUCKET=my-bucket
  B="$BATS_TEST_TMPDIR/bucket"
  export B
  mkdir -p "$B/releases" "$B/channels"
  echo '{}' >"$B/channels/stage.json"
  echo '{}' >"$B/channels/production.json"
  export TOKEN=T0KEN
  storage_stub
}

storage_stub() {
  # shellcheck disable=SC2016 # expanded by the stub
  stub curl '
    refuse() { echo "curl: (22) The requested URL returned error: $1" >&2; exit 22; }
    url="" from="" out=/dev/stdout authorized=false
    while [ "$#" -gt 0 ]; do
      case "$1" in
        --output) out="$2"; shift ;;
        --upload-file) from="$2"; shift ;;
        --header) case "$2" in @*) grep -qx "Authorization: Bearer T0KEN" "${2#@}" && authorized=true ;; esac; shift ;;
        https://*) url="$1" ;;
      esac
      shift
    done
    "$authorized" || refuse 401
    case "$url" in
      "https://storage.googleapis.com/upload/storage/v1/b/my-bucket/o?uploadType=media&name="*)
        name="${url#*&name=}"; object="$B/$(printf %b "${name%%&*}" | sed "s/%2F/\\//g")"
        case "$object" in
          "$B"/releases/*) [[ "$url" == *"&ifGenerationMatch=0" ]] || refuse 400
            [ ! -e "$object" ] || refuse 412 ;;
        esac
        mkdir -p "$(dirname "$object")"; cp "$from" "$object" ;;
      "https://storage.googleapis.com/storage/v1/b/my-bucket/o/"*"?alt=media")
        name="${url#*/o/}"; object="$B/$(sed "s/%2F/\\//g" <<<"${name%%\?*}")"
        [ -e "$object" ] || refuse 403
        cat "$object" >"$out" ;;
      *) refuse 400 ;;
    esac'
}

sha() {
  printf "%040d" 0 | tr 0 "$1"
}

# built <digit> <highest migration>: what package-release.sh leaves for a commit.
built() {
  local commit out="$BATS_TEST_TMPDIR/out-$1"
  commit="$(sha "$1")"
  mkdir -p "$out"
  echo "archive of $1 built $(date +%N)" >"$out/server-$commit.tar"
  printf '{"commit":"%s","sha256":"%s","highestMigration":%d}\n' "$commit" \
    "$(sha256sum "$out/server-$commit.tar" | cut -d' ' -f1)" "$2" >"$out/manifest.json"
  echo "$out"
}

released() {
  "$PUBLISH" release "$(built "$1" "$2")" >/dev/null
}

channel() {
  cat "$B/channels/$1.json"
}

fails() {
  run "$PUBLISH" "$@"
  [ "$status" -ne 0 ]
}

# --- Releases ---

@test "a release is added: the archive first, and the manifest last" {
  released 1 16
  [ -f "$B/releases/$(sha 1)/server-$(sha 1).tar" ]
  contains "$(tail -1 "$CALLS")" manifest.json
}

@test "the access token and the bucket's name are not printed" {
  run "$PUBLISH" release "$(built 1 16)"
  lacks "$output" T0KEN
  lacks "$output" my-bucket
  run "$PUBLISH" channel stage "$(sha 1)"
  lacks "$output" my-bucket
  lacks "$(cat "$CALLS")" T0KEN
}

@test "a release that is already there is left as it is" {
  released 1 16
  local before
  before="$(cat "$B/releases/$(sha 1)"/*)"
  run "$PUBLISH" release "$(built 1 16)"
  [ "$status" -eq 0 ]
  contains "$output" already
  [ "$(cat "$B/releases/$(sha 1)"/*)" = "$before" ]
}

@test "an upload that stopped before the manifest is finished, with the archive that is there" {
  released 1 16
  rm "$B/releases/$(sha 1)/manifest.json"
  "$PUBLISH" release "$(built 1 16)"
  [ "$(jq -r .sha256 "$B/releases/$(sha 1)/manifest.json")" = \
    "$(sha256sum "$B/releases/$(sha 1)/server-$(sha 1).tar" | cut -d' ' -f1)" ]
}

# --- Channels ---

@test "a release is offered in the channel asked for, and no other" {
  released 1 16
  "$PUBLISH" channel stage "$(sha 1)"
  [ "$(channel stage | jq -c .)" = "{\"commit\":\"$(sha 1)\"}" ]
  [ "$(channel production)" = '{}' ]
}

@test "a release that is not in the bucket cannot be offered" {
  fails channel production "$(sha 1)"
  [ "$(channel production)" = '{}' ]
}

@test "a channel that cannot be read is an error, not an empty one" {
  released 1 16
  rm "$B/channels/production.json"
  fails channel production "$(sha 1)"
  [ ! -e "$B/channels/production.json" ]
}

@test "a channel whose own release has expired is refused, with how to get it back" {
  local before
  released 1 16
  released 2 16
  "$PUBLISH" channel production "$(sha 1)"
  before="$(channel production)"
  mv "$B/releases/$(sha 1)" "$BATS_TEST_TMPDIR/expired"
  fails channel production "$(sha 2)"
  contains "$output" "180 days"
  contains "$output" "publish $(sha 1) to stage first"
  [ "$(channel production)" = "$before" ]
  # That run adds the release again, and then this one works.
  released 1 16
  "$PUBLISH" channel production "$(sha 2)"
  [ "$(channel production | jq -r .commit)" = "$(sha 2)" ]
}

@test "an expired release is added again even when stage refuses to go back to it" {
  released 1 16
  released 2 17
  "$PUBLISH" channel production "$(sha 1)"
  "$PUBLISH" channel stage "$(sha 2)"
  rm -r "$B/releases/$(sha 1)"
  released 1 16
  fails channel stage "$(sha 1)"
  [ "$(channel stage | jq -r .commit)" = "$(sha 2)" ]
  "$PUBLISH" channel production "$(sha 2)"
}

@test "a release with a lower migration is refused, until the owner accepts the schema" {
  released 1 16
  released 2 17
  "$PUBLISH" channel production "$(sha 2)"
  fails channel production "$(sha 1)"
  contains "$output" "highest migration"
  [ "$(channel production | jq -r .commit)" = "$(sha 2)" ]
  "$PUBLISH" channel production "$(sha 1)" 17
  [ "$(channel production | jq -c .)" = "{\"commit\":\"$(sha 1)\",\"acceptSchema\":17}" ]
}

@test "migrations are compared as numbers" {
  released 1 9
  released 2 10
  "$PUBLISH" channel stage "$(sha 2)"
  fails channel stage "$(sha 1)"
  "$PUBLISH" channel stage "$(sha 1)" 10
  "$PUBLISH" channel stage "$(sha 2)"
}

@test "an accepted schema below what the channel has already had is refused" {
  released 1 15
  released 2 17
  "$PUBLISH" channel production "$(sha 2)"
  fails channel production "$(sha 1)" 16
  [ "$(channel production | jq -r .commit)" = "$(sha 2)" ]
}

@test "after an accepted rollback, the next release with an older schema is refused too" {
  released 1 16
  released 2 17
  released 3 16
  "$PUBLISH" channel production "$(sha 2)"
  "$PUBLISH" channel production "$(sha 1)" 17
  fails channel production "$(sha 3)"
}

@test "an acceptance that is not needed is not written" {
  released 1 16
  "$PUBLISH" channel stage "$(sha 1)" 16
  [ "$(channel stage | jq -c .)" = "{\"commit\":\"$(sha 1)\"}" ]
}

@test "malformed arguments are refused before anything is read" {
  fails channel testing "$(sha 1)"
  fails channel stage main
  fails channel stage "$(sha 1)" V17
  fails channel stage "$(sha 1)" "17 "
  fails
  [ ! -s "$CALLS" ]
}

# --- Waiting for the VM ---

# answers <health> <database>: what the public hostname says.
answers() {
  export HEALTH="$1" DATABASE="$2"
  # shellcheck disable=SC2016 # expanded by the stub
  stub curl 'case "$*" in */health/database) echo "$DATABASE" ;; */health) echo "$HEALTH" ;; esac'
  stub sleep ''
  export WAIT_SECONDS=0 HOST=api.example.invalid
}

@test "wait: passes when the commit answers with a database" {
  answers "ChessGame server is healthy (build 1111111)" '{"status":"ok"}'
  run "$PUBLISH" wait "$(sha 1)"
  [ "$status" -eq 0 ]
  lacks "$output" example.invalid
}

@test "wait: fails for another build, a health-only server and a missing database" {
  answers "ChessGame server is healthy (build 2222222)" '{"status":"ok"}'
  fails wait "$(sha 1)"
  answers "ChessGame server is healthy (health-only: DATABASE_URL and SUPABASE_URL are not set) (build 1111111)" '{"status":"ok"}'
  fails wait "$(sha 1)"
  answers "ChessGame server is healthy (build 1111111)" '{"status":"unavailable"}'
  fails wait "$(sha 1)"
  lacks "$output" example.invalid
}
