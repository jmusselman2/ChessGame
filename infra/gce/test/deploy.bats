#!/usr/bin/env bats
# chessgame-deploy: installs a release safely, or leaves the machine safe (D120).
#
# The machine is simulated by three stubs. systemctl keeps the service's state in files. curl
# serves a bucket from a directory, and answers for the server with what the running release's own
# archive says. Releases are built with the real package-release.sh.

load helper

DEPLOY=/usr/local/sbin/chessgame-deploy
SET_MARK=/usr/local/sbin/chessgame-set-mark
OPT=/opt/chessgame
VAR=/var/lib/chessgame

setup() {
  reset_host
  cp "$GCE"/bin/* /usr/local/sbin/
  BUCKET="$BATS_TEST_TMPDIR/bucket"
  STATE="$BATS_TEST_TMPDIR/state"
  export BUCKET STATE
  mkdir -p "$BUCKET/channels" "$STATE"
  echo enabled >"$STATE/enabled"
  echo inactive >"$STATE/active"
  echo stage >/etc/chessgame/role
  sed -i "s|^RELEASE_BUCKET=.*|RELEASE_BUCKET=my-bucket|" /etc/chessgame/host.env
  # One look at the health is enough here: the answers do not change while a test waits.
  export HEALTH_SECONDS=0

  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl '
    masked() { [ "$(cat "$STATE/enabled")" = masked ]; }
    case "$1" in
      is-enabled) cat "$STATE/enabled"; [ "$(cat "$STATE/enabled")" = enabled ] ;;
      is-active) cat "$STATE/active"; [ "$(cat "$STATE/active")" = active ] ;;
      restart | start)
        if masked; then echo "Unit is masked." >&2; exit 1; fi
        readlink /opt/chessgame/current >>"$STATE/started"
        cat /var/lib/chessgame/*/highest-migration >>"$STATE/marks-at-start" 2>/dev/null
        echo active >"$STATE/active" ;;
      stop) echo inactive >"$STATE/active" ;;
      enable) masked || echo enabled >"$STATE/enabled" ;;
      disable) echo disabled >"$STATE/enabled"
        [ "$2" != --now ] || echo inactive >"$STATE/active" ;;
    esac'
  # shellcheck disable=SC2016 # expanded by the stub
  stub curl '
    url="" out=/dev/stdout
    while [ "$#" -gt 0 ]; do
      case "$1" in
        --output) out="$2"; shift ;;
        http*) url="$1" ;;
      esac
      shift
    done
    serve() { [ -f "$1" ] || { echo "curl: (22) 404" >&2; exit 22; }; cat "$1" >"$out"; }
    case "$url" in
      */service-accounts/default/token) echo "{\"access_token\":\"T0KEN\"}" ;;
      https://storage.googleapis.com/my-bucket/*) serve "$BUCKET/${url#*/my-bucket/}" ;;
      http://127.0.0.1:8080/*)
        [ "$(cat "$STATE/active")" = active ] || exit 7
        serve "/opt/chessgame/current/answers/$(basename "$url")" ;;
      *) exit 99 ;;
    esac'
}

# sha <digit>: a readable stand-in for a commit.
sha() {
  printf "%040d" 0 | tr 0 "$1"
}

# release <digit> <highest migration> [good|health-only|wrong-build|no-database|silent]
release() {
  local commit work="$BATS_TEST_TMPDIR/build-$1"
  commit="$(sha "$1")"
  mkdir -p "$work/server/bin" "$work/server/answers" "$work/migrations"
  touch "$work/migrations/V1__first.sql" "$work/migrations/V$2__latest.sql"
  printf '#!/bin/sh\n' >"$work/server/bin/server"
  echo "ChessGame server is healthy (build ${commit:0:7})" >"$work/server/answers/health"
  echo '{"status":"ok"}' >"$work/server/answers/database"
  case "${3:-good}" in
    health-only)
      echo "ChessGame server is healthy (health-only: DATABASE_URL and SUPABASE_URL are not set) (build ${commit:0:7})" \
        >"$work/server/answers/health"
      rm "$work/server/answers/database" ;;
    wrong-build) echo "ChessGame server is healthy (build 9999999)" >"$work/server/answers/health" ;;
    no-database) echo '{"status":"unavailable"}' >"$work/server/answers/database" ;;
    silent) rm "$work/server/answers/"* ;;
  esac
  tar -C "$work" -cf "$work/server.tar" server
  mkdir -p "$BUCKET/releases/$commit"
  "$GCE/ci/package-release.sh" "$work/server.tar" "$work/migrations" "$commit" \
    "$BUCKET/releases/$commit" >/dev/null
}

# channel <role> <digit> [accepted schema]: publishes a release to a role.
channel() {
  local accepted=""
  if [ -n "${3:-}" ]; then accepted=",\"acceptSchema\":$3"; fi
  echo "{\"commit\":\"$(sha "$2")\"$accepted}" >"$BUCKET/channels/$1.json"
}

current() {
  basename "$(readlink "$OPT/current")"
}

mark() {
  cat "$VAR/${1:-stage}/highest-migration"
}

running() {
  [ "$(cat "$STATE/active")" = active ] && [ "$(current)" = "$(sha "$1")" ]
}

stopped() {
  [ "$(cat "$STATE/active")" = inactive ]
}

starts() {
  if [ -e "$STATE/started" ]; then wc -l <"$STATE/started"; else echo 0; fi
}

fails() {
  run "$DEPLOY" "$@"
  [ "$status" -ne 0 ]
}

# --- 1. A good deploy ---

@test "a published release is installed, started and checked" {
  release 1 5
  channel stage 1
  run "$DEPLOY"
  [ "$status" -eq 0 ]
  running 1
  [ "$(mark)" = 5 ]
  [ "$(cat "$OPT/current/COMMIT")" = "$(sha 1)" ]
}

@test "the symlink is switched by a rename, so it always exists" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  # shellcheck disable=SC2016 # expanded by the stub
  stub mv 'exec /usr/bin/mv "$@"'
  # shellcheck disable=SC2016 # expanded by the stub
  stub ln 'exec /usr/bin/ln "$@"'
  release 2 5
  "$DEPLOY" "$(sha 2)"
  running 2
  grep -Eq "^mv .*-T .*$OPT/current$" "$CALLS"
  run ! grep -Eq "^(ln|rm) .*$OPT/current$" "$CALLS"
}

@test "installed files belong to root, whoever packed them" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  [ -z "$(find "$OPT/releases/" ! -user root)" ]
  [ -z "$(find "$OPT/releases/" ! -type l -perm /022)" ]
}

@test "nothing happens while the published release is already running" {
  release 1 5
  channel stage 1
  "$DEPLOY"
  "$DEPLOY"
  [ "$(starts)" -eq 1 ]
}

@test "a release named by hand is started again even if it is the current one" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  "$DEPLOY" "$(sha 1)"
  [ "$(starts)" -eq 2 ]
}

@test "after a successful deploy the service starts at boot" {
  echo disabled >"$STATE/enabled"
  release 1 5
  "$DEPLOY" "$(sha 1)"
  [ "$(cat "$STATE/enabled")" = enabled ]
}

# --- 2. What was downloaded ---

@test "a checksum mismatch unpacks and starts nothing" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  release 2 5
  echo tampered >>"$BUCKET/releases/$(sha 2)/server-$(sha 2).tar"
  fails "$(sha 2)"
  contains "$output" checksum
  [ ! -e "$OPT/releases/$(sha 2)" ]
  [ "$(ls -A "$OPT/releases")" = "$(sha 1)" ]
  running 1
  [ "$(starts)" -eq 1 ]
}

@test "a manifest for another commit is refused" {
  release 1 5
  release 2 5
  cp "$BUCKET/releases/$(sha 2)/manifest.json" "$BUCKET/releases/$(sha 1)/manifest.json"
  fails "$(sha 1)"
  [ ! -e "$OPT/releases/$(sha 1)" ]
}

@test "an archive whose COMMIT is another commit is refused" {
  release 1 5
  release 2 5
  local target
  target="$BUCKET/releases/$(sha 1)"
  cp "$BUCKET/releases/$(sha 2)/server-$(sha 2).tar" "$target/server-$(sha 1).tar"
  jq -c --arg sum "$(sha256sum "$target/server-$(sha 1).tar" | cut -d' ' -f1)" '.sha256 = $sum' \
    "$target/manifest.json" >"$BATS_TEST_TMPDIR/m"
  cp "$BATS_TEST_TMPDIR/m" "$target/manifest.json"
  fails "$(sha 1)"
  contains "$output" COMMIT
  [ ! -e "$OPT/releases/$(sha 1)" ]
}

@test "a half-unpacked release from a run that lost power is cleared, not used" {
  mkdir -p "$OPT/releases/.new.abc123/bin"
  release 1 5
  "$DEPLOY" "$(sha 1)"
  [ "$(ls -A "$OPT/releases")" = "$(sha 1)" ]
  running 1
}

@test "a missing release, or a malformed commit, changes nothing" {
  fails "$(sha 3)"
  fails main
  fails "../$(sha 3)"
  [ "$(starts)" -eq 0 ]
}

# --- 3. Rollback when migrations match ---

@test "a health-only release is rolled back" {
  release 1 5
  release 2 5 health-only
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  contains "$output" "failed (/health says health-only) and was rolled back"
  running 1
}

@test "a release that names the wrong build is rolled back" {
  release 1 5
  release 2 5 wrong-build
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  contains "$output" "failed (/health names another build) and was rolled back"
  running 1
}

@test "a release whose database check fails is rolled back" {
  release 1 5
  release 2 5 no-database
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  contains "$output" "failed (/health/database is not ok) and was rolled back"
  running 1
}

@test "a release that never answers is rolled back" {
  release 1 5
  release 2 5 silent
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  running 1
}

@test "the timer does not install a failed release again, and takes the next one" {
  release 1 5
  release 2 5 health-only
  release 3 5
  "$DEPLOY" "$(sha 1)"
  channel stage 2
  fails
  local before
  before="$(starts)"
  run "$DEPLOY"
  [ "$status" -eq 0 ]
  contains "$output" "failed before"
  [ "$(starts)" -eq "$before" ]
  channel stage 3
  "$DEPLOY"
  running 3
}

@test "a rolled-back release that is unhealthy too is left running, and reported" {
  # The database is down: stopping the last good release would only make the outage longer.
  release 1 5
  release 2 5 no-database
  "$DEPLOY" "$(sha 1)"
  echo '{"status":"unavailable"}' >"$OPT/releases/$(sha 1)/answers/database"
  fails "$(sha 2)"
  contains "$output" "not healthy either"
  running 1
}

# --- A choice made by hand lasts until the channel names another release ---

# timer: a run as the timer makes it, which must change nothing.
timer_changes_nothing() {
  local before
  before="$(starts)"
  run "$DEPLOY"
  [ "$status" -eq 0 ]
  [ "$(starts)" -eq "$before" ]
}

@test "after a rollback by hand from a good release, the timer leaves it alone" {
  release 1 5
  release 2 5
  channel stage 2
  "$DEPLOY"
  "$DEPLOY" "$(sha 1)"
  timer_changes_nothing
  contains "$output" "waiting for another release"
  running 1
  timer_changes_nothing
  running 1
}

@test "after a rollback by hand from a failed release, the timer leaves it alone" {
  release 1 5
  release 2 5
  release 3 5 health-only
  "$DEPLOY" "$(sha 1)"
  "$DEPLOY" "$(sha 2)"
  channel stage 3
  fails
  running 2
  "$DEPLOY" "$(sha 1)"
  timer_changes_nothing
  running 1
}

@test "the next release in the channel is installed over a choice made by hand" {
  release 1 5
  release 2 5
  release 3 5
  channel stage 2
  "$DEPLOY"
  "$DEPLOY" "$(sha 1)"
  channel stage 3
  "$DEPLOY"
  running 3
  # And so is the one that was skipped, once the channel has named another.
  channel stage 2
  "$DEPLOY"
  running 2
}

@test "a skipped release comes back with a deploy by hand" {
  release 1 5
  release 2 5
  channel stage 2
  "$DEPLOY"
  "$DEPLOY" "$(sha 1)"
  "$DEPLOY" "$(sha 2)"
  running 2
  timer_changes_nothing
}

@test "a good deploy forgets a failure only if it is of that same release" {
  release 1 5
  release 2 5 health-only
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  "$DEPLOY" "$(sha 1)"
  contains "$(cat "$VAR/stage/failed")" "$(sha 2)"
  # The same release, once its cause is gone.
  echo "ChessGame server is healthy (build 2222222)" >"$OPT/releases/$(sha 2)/answers/health"
  echo '{"status":"ok"}' >"$OPT/releases/$(sha 2)/answers/database"
  "$DEPLOY" "$(sha 2)"
  [ ! -e "$VAR/stage/failed" ]
}

@test "an offer that the schema mark refused can be accepted later" {
  release 1 5
  release 2 6
  channel stage 2
  "$DEPLOY"
  channel stage 1
  fails
  [ "$(cat "$VAR/stage/handled")" = "$(sha 2)" ]
  running 2
  channel stage 1 6
  "$DEPLOY"
  running 1
}

@test "a release that could not be downloaded is tried again" {
  release 1 5
  channel stage 1
  mv "$BUCKET/releases" "$BUCKET/away"
  fails
  mv "$BUCKET/away" "$BUCKET/releases"
  "$DEPLOY"
  running 1
}

@test "stage and production remember the channel separately" {
  release 1 5
  channel stage 1
  channel production 1
  "$DEPLOY"
  echo production >/etc/chessgame/role
  "$SET_MARK" 5
  "$DEPLOY"
  [ "$(starts)" -eq 2 ]
  [ "$(cat "$VAR/production/handled")" = "$(sha 1)" ]
}

# --- A server that is not running is never reported as fine ---

@test "a stopped server is not reported as already installed" {
  release 1 5
  channel stage 1
  "$DEPLOY"
  local state
  for state in inactive failed activating; do
    echo "$state" >"$STATE/active"
    fails
    contains "$output" "not running"
    contains "$output" "$state"
    lacks "$output" "already installed"
  done
  # Nor started: someone may have stopped it on purpose.
  [ "$(starts)" -eq 1 ]
}

@test "nor is a stopped server that was chosen by hand" {
  release 1 5
  release 2 5
  channel stage 2
  "$DEPLOY"
  "$DEPLOY" "$(sha 1)"
  echo inactive >"$STATE/active"
  fails
  contains "$output" "not running"
}

@test "a server stopped after a failed migration is reported by every timer run" {
  release 1 5
  release 2 6 no-database
  "$DEPLOY" "$(sha 1)"
  channel stage 2
  fails
  contains "$output" "THE SERVER IS STOPPED"
  local before
  before="$(starts)"
  for _ in 1 2; do
    fails
    contains "$output" "THE SERVER IS STOPPED"
    lacks "$output" "systemctl start"
  done
  [ "$(starts)" -eq "$before" ]
  stopped
}

@test "and after a release that was deployed by hand fails that way" {
  release 1 5
  release 2 6 no-database
  channel stage 1
  "$DEPLOY"
  fails "$(sha 2)"
  local before
  before="$(starts)"
  fails
  contains "$output" "THE SERVER IS STOPPED"
  lacks "$output" "systemctl start"
  [ "$(starts)" -eq "$before" ]
  stopped
}

@test "a new offer of the installed release starts it if it is stopped" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  echo inactive >"$STATE/active"
  channel stage 1
  "$DEPLOY"
  running 1
}

# --- The last good release, deployed again ---

@test "the last good release, deployed again and unhealthy, is left running and reported" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  echo '{"status":"unavailable"}' >"$OPT/releases/$(sha 1)/answers/database"
  fails "$(sha 1)"
  contains "$output" "not stopped"
  lacks "$output" "is running"
  running 1
  [ "$(cat "$STATE/enabled")" = enabled ]
}

@test "but it is stopped if the database has a newer schema than it knows" {
  release 1 5
  release 2 6
  "$DEPLOY" "$(sha 2)"
  "$DEPLOY" "$(sha 1)" --accept-older-schema
  echo '{"status":"unavailable"}' >"$OPT/releases/$(sha 1)/answers/database"
  fails "$(sha 1)" --accept-older-schema
  contains "$output" "THE SERVER IS STOPPED"
  stopped
  [ "$(cat "$STATE/enabled")" = disabled ]
}

# --- 4 and 5. No rollback ---

@test "a failed release with a newer migration is stopped, recorded and not rolled back" {
  release 1 5
  release 2 6 no-database
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  contains "$output" "not rolled back"
  stopped
  [ "$(current)" = "$(sha 2)" ]
  contains "$(cat "$VAR/stage/failed")" "$(sha 2)"
  run ! grep -q "$(sha 1)" <(tail -n +2 "$STATE/started")
}

@test "a release stopped that way does not come back with a reboot" {
  release 1 5
  release 2 6 no-database
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  [ "$(cat "$STATE/enabled")" = disabled ]
}

@test "a first release that fails is stopped: there is nothing to roll back to" {
  release 1 5 health-only
  fails "$(sha 1)"
  contains "$output" "not rolled back"
  stopped
}

# --- 6, 7, 8 and 9. The schema high-water mark ---

@test "a release below the mark is refused, then accepted with the override" {
  release 1 5
  release 2 6
  "$DEPLOY" "$(sha 2)"
  fails "$(sha 1)"
  contains "$output" "--accept-older-schema"
  running 2
  [ "$(starts)" -eq 1 ]
  "$DEPLOY" "$(sha 1)" --accept-older-schema
  running 1
  [ "$(mark)" = 6 ]
}

@test "marks are compared as numbers" {
  release 1 9
  release 2 10
  "$DEPLOY" "$(sha 1)"
  "$DEPLOY" "$(sha 2)"
  [ "$(mark)" = 10 ]
  fails "$(sha 1)"
  running 2
}

@test "the mark is raised before the start, and stays raised when the release fails" {
  release 1 5
  release 2 6 silent
  "$DEPLOY" "$(sha 1)"
  fails "$(sha 2)"
  [ "$(mark)" = 6 ]
  [ "$(tail -1 "$STATE/marks-at-start")" = 6 ]
  fails "$(sha 1)"
  contains "$output" "--accept-older-schema"
}

@test "a channel can carry the owner's override, for exactly that schema" {
  release 1 5
  release 2 6
  "$DEPLOY" "$(sha 2)"
  channel stage 1
  fails
  running 2
  channel stage 1 7
  fails
  running 2
  channel stage 1 6
  "$DEPLOY"
  running 1
}

@test "a production deploy with no mark is refused, even with the override" {
  echo production >/etc/chessgame/role
  release 1 5
  fails "$(sha 1)"
  contains "$output" chessgame-set-mark
  fails "$(sha 1)" --accept-older-schema
  [ "$(starts)" -eq 0 ]
}

@test "the owner's command sets the mark, and production can then deploy" {
  echo production >/etc/chessgame/role
  release 1 5
  run "$SET_MARK" 5
  [ "$status" -eq 0 ]
  [ "$(mark production)" = 5 ]
  "$DEPLOY" "$(sha 1)"
  running 1
}

@test "the mark command refuses anything but a number" {
  local value
  for value in "" V5 -1 5.1 "5 6"; do
    run "$SET_MARK" "$value"
    [ "$status" -ne 0 ]
  done
  [ ! -e "$VAR/stage/highest-migration" ]
}

@test "a mark that cannot be read is refused, not taken as zero" {
  release 1 5
  "$DEPLOY" "$(sha 1)"
  echo garbage >"$VAR/stage/highest-migration"
  fails "$(sha 1)"
  contains "$output" chessgame-set-mark
}

@test "stage and production have separate marks" {
  release 1 5
  release 2 8
  "$DEPLOY" "$(sha 2)"
  echo production >/etc/chessgame/role
  "$SET_MARK" 5
  "$DEPLOY" "$(sha 1)"
  running 1
  [ "$(mark production)" = 5 ]
  [ "$(mark stage)" = 8 ]
}

# --- 10. Roles ---

@test "another role's channel is ignored" {
  release 1 5
  release 2 5
  channel stage 1
  channel production 2
  "$DEPLOY"
  running 1
  lacks "$(cat "$CALLS")" production
}

@test "the release that stage already runs is still started when the role becomes production" {
  release 1 5
  channel stage 1
  channel production 1
  "$DEPLOY"
  echo production >/etc/chessgame/role
  echo inactive >"$STATE/active"
  "$SET_MARK" 5
  "$DEPLOY"
  running 1
  [ "$(starts)" -eq 2 ]
}

@test "production never rolls back to a release that only stage has run" {
  release 1 5
  release 2 5 health-only
  "$DEPLOY" "$(sha 1)"
  echo production >/etc/chessgame/role
  "$SET_MARK" 5
  fails "$(sha 2)"
  contains "$output" "not rolled back"
  stopped
}

# --- 11 and 12. Refusals before anything changes ---

@test "a masked service is refused before anything changes" {
  release 1 5
  channel stage 1
  echo masked >"$STATE/enabled"
  fails
  contains "$output" masked
  lacks "$(cat "$CALLS")" curl
  [ ! -e "$OPT" ]
  [ ! -e "$VAR" ]
}

@test "a service masked during a deploy stays stopped" {
  release 1 5
  release 2 5
  "$DEPLOY" "$(sha 1)"
  # The owner masks it between the check and the start.
  # shellcheck disable=SC2016 # expanded by the stub
  stub tar 'echo masked >"$STATE/enabled"; echo inactive >"$STATE/active"; exec /usr/bin/tar "$@"'
  fails "$(sha 2)"
  stopped
  [ "$(cat "$STATE/enabled")" = masked ]
}

@test "a second run while one is in progress is refused" {
  release 1 5
  (
    flock 9
    touch "$BATS_TEST_TMPDIR/locked"
    exec sleep 5
  ) 9>/run/lock/chessgame-deploy.lock 3>&- &
  local holder=$!
  while [ ! -e "$BATS_TEST_TMPDIR/locked" ]; do sleep 0.05; done
  fails "$(sha 1)"
  contains "$output" "in progress"
  [ "$(starts)" -eq 0 ]
  kill "$holder"
}

@test "an unknown role or option is refused" {
  release 1 5
  fails "$(sha 1)" --force
  echo testing >/etc/chessgame/role
  fails "$(sha 1)"
  [ "$(starts)" -eq 0 ]
}

# --- 13. Old releases ---

@test "only the last 5 releases are kept" {
  local n
  for n in 1 2 3 4 5 6 7; do
    release "$n" 5
    "$DEPLOY" "$(sha "$n")"
    touch -d "2026-01-0$n" "$OPT/releases/$(sha "$n")"
  done
  release 8 5
  "$DEPLOY" "$(sha 8)"
  [ "$(find "$OPT/releases" -mindepth 1 -maxdepth 1 | wc -l)" -eq 5 ]
  [ -d "$OPT/releases/$(sha 8)" ]
  [ -d "$OPT/releases/$(sha 7)" ]
  [ ! -e "$OPT/releases/$(sha 1)" ]
}

@test "the current and the previous release are never removed, however old" {
  local n
  for n in 1 2 3 4 5 6; do
    release "$n" 5
    "$DEPLOY" "$(sha "$n")"
  done
  # Back to the oldest one kept: it is now current, and 6 is the one before it.
  "$DEPLOY" "$(sha 2)"
  touch -d 2020-01-01 "$OPT/releases/$(sha 2)" "$OPT/releases/$(sha 6)"
  release 7 5 health-only
  fails "$(sha 7)"
  release 8 5
  "$DEPLOY" "$(sha 8)"
  running 8
  [ -d "$OPT/releases/$(sha 2)" ]
}

# --- What is shown ---

@test "the access token is never printed or put on a command line" {
  release 1 5
  run "$DEPLOY" "$(sha 1)"
  lacks "$output" T0KEN
  lacks "$(cat "$CALLS")" T0KEN
}
