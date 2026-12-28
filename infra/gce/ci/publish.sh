#!/usr/bin/env bash
#
# Publishes a release for release-gce.yml (M24.5; the design, section 5.2; D120).
#
#   publish.sh release <directory>                    adds what package-release.sh made
#   publish.sh channel <role> <commit> [<schema>]     offers a release to the VM in that role
#   publish.sh wait <commit>                          waits until the VM serves it
#
# "channel" refuses a release whose highest migration is lower than the channel has already had,
# unless <schema> is given: the highest migration in that role's database, as the owner has just
# read it, after checking that every later migration only added things. The number goes into the
# channel, because the VM accepts the older release for exactly that schema.
#
# BUCKET, TOKEN (a Google Cloud access token) and HOST come from the environment. It uses the
# storage API itself: "gcloud storage cp" needs to list the whole bucket, which the writers may not.
set -euo pipefail

fail() {
  echo "publish: $1" >&2
  exit 1
}

usage() {
  fail "usage: publish.sh release <directory> | channel <stage|production> <commit> [<schema>] | \
wait <commit>"
}

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

api() {
  curl --fail --silent --show-error --max-time 300 --retry 3 \
    --header @<(printf 'Authorization: Bearer %s' "$TOKEN") "$@"
}

# get <object> <file>
get() {
  api --output "$2" "https://storage.googleapis.com/storage/v1/b/$BUCKET/o/${1//\//%2F}?alt=media"
}

# put <file> <object> [new]: with "new", an object that exists is never replaced.
put() {
  api --request POST --upload-file "$1" --output /dev/null \
    "https://storage.googleapis.com/upload/storage/v1/b/$BUCKET/o?uploadType=media&name=${2//\//%2F}${3:+&ifGenerationMatch=0}"
}

# field <file> <jq filter>: a value, or nothing.
field() {
  jq --raw-output "$2 // empty" "$1"
}

release() {
  local directory="$1" commit base
  commit="$(field "$directory/manifest.json" .commit)"
  [[ "$commit" =~ ^[0-9a-f]{40}$ ]] || fail "the manifest names no commit"
  base="releases/$commit"
  if get "$base/manifest.json" "$work/existing" 2>/dev/null; then
    echo "release $commit is already there"
    return
  fi
  cp "$directory/manifest.json" "$work/manifest.json"
  if get "$base/server-$commit.tar" "$work/server.tar" 2>/dev/null; then
    # An earlier run stopped before the manifest. That archive cannot be replaced, and two builds
    # of one commit are not identical, so the manifest has to describe the one that is there.
    jq --compact-output --arg sum "$(sha256sum "$work/server.tar" | cut -d' ' -f1)" \
      '.sha256 = $sum' "$directory/manifest.json" >"$work/manifest.json"
  else
    put "$directory/server-$commit.tar" "$base/server-$commit.tar" new
  fi
  # Last, because a release without its manifest does not exist for anyone.
  put "$work/manifest.json" "$base/manifest.json" new
  echo "release $commit was added"
}

channel() {
  local role="$1" commit="$2" schema="$3" migration current had=0 number
  get "releases/$commit/manifest.json" "$work/target" ||
    fail "release $commit cannot be read, so it cannot be offered"
  migration="$(field "$work/target" .highestMigration)"
  get "channels/$role.json" "$work/channel" || fail "the $role channel cannot be read"

  # The highest migration that this channel's database is known to have had.
  current="$(field "$work/channel" .commit)"
  if [ -n "$current" ]; then
    get "releases/$current/manifest.json" "$work/current" ||
      fail "refused: release $current, which $role has now, cannot be read, so its highest migration \
is not known. The bucket deletes a release after 180 days. If that is why, publish $current to stage \
first, which adds it again. Then run this again"
    had="$(field "$work/current" .highestMigration)"
    number="$(field "$work/channel" .acceptSchema)"
    if [ -n "$number" ] && [ "$number" -gt "$had" ]; then had="$number"; fi
  fi

  jq --null-input --compact-output --arg commit "$commit" '{commit: $commit}' >"$work/new"
  if [ "$migration" -lt "$had" ]; then
    if [ -z "$schema" ]; then
      fail "refused: the highest migration of $commit is $migration, but $role has had $had. Check \
that every later migration only added things, then run this again with the database's own number"
    fi
    if [ "$schema" -lt "$had" ]; then
      fail "refused: the accepted schema is $schema, but $role has already had $had"
    fi
    jq --compact-output --argjson schema "$schema" '.acceptSchema = $schema' "$work/new" >"$work/accepted"
    mv "$work/accepted" "$work/new"
  fi
  put "$work/new" "channels/$role.json"
  echo "$role is offered $commit (highest migration $migration)"
}

wait_for() {
  local deadline=$((SECONDS + ${WAIT_SECONDS:-600})) health database
  while true; do
    health="$(curl --silent --fail --max-time 20 "https://$HOST/health" || true)"
    if [[ "$health" == *"(build ${1:0:7})"* && "$health" != *health-only* ]]; then
      database="$(curl --silent --fail --max-time 20 "https://$HOST/health/database" || true)"
      if jq --exit-status '. == {"status": "ok"}' <<<"$database" >/dev/null 2>&1; then
        echo "$1 is serving, with its database"
        return
      fi
    fi
    if [ "$SECONDS" -ge "$deadline" ]; then
      fail "$1 is not serving. On the VM: journalctl -u chessgame-release.service"
    fi
    sleep 10
  done
}

is_commit() {
  [[ "$1" =~ ^[0-9a-f]{40}$ ]] || fail "not a full commit: $1"
}

case "${1:-} $#" in
  "release 2") release "$2" ;;
  "channel 3" | "channel 4")
    case "$2" in stage | production) ;; *) usage ;; esac
    is_commit "$3"
    [[ "${4:-}" =~ ^([1-9][0-9]*)?$ ]] || fail "the schema must be a number: the highest migration"
    channel "$2" "$3" "${4:-}"
    ;;
  "wait 2")
    is_commit "$2"
    wait_for "$2"
    ;;
  *) usage ;;
esac
