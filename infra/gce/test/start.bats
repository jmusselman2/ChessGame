#!/usr/bin/env bats
# chessgame-start: what the server is started with, and when it is refused.

load helper

START=/usr/local/lib/chessgame/chessgame-start
COMMIT=0123456789abcdef0123456789abcdef01234567

setup() {
  reset_host
  export CREDENTIALS_DIRECTORY="$BATS_TEST_TMPDIR/credentials"
  mkdir -p "$CREDENTIALS_DIRECTORY" "/opt/chessgame/releases/$COMMIT/bin"
  echo stage >/etc/chessgame/role
  echo https://stage.invalid >/etc/chessgame/supabase-url.stage
  echo https://production.invalid >/etc/chessgame/supabase-url.production
  credential stage "$SECRET"
  echo "$COMMIT" >"/opt/chessgame/releases/$COMMIT/COMMIT"
  echo '{"highestMigration":10}' >"/opt/chessgame/releases/$COMMIT/manifest.json"
  mark stage 10
  # The server is replaced by one that shows what it was given.
  cat >"/opt/chessgame/releases/$COMMIT/bin/server" <<'SERVER'
#!/bin/sh
echo "pid=$$"
echo "DATABASE_URL=$DATABASE_URL"
echo "SUPABASE_URL=$SUPABASE_URL"
echo "RENDER_GIT_COMMIT=$RENDER_GIT_COMMIT"
SERVER
  chmod +x "/opt/chessgame/releases/$COMMIT/bin/server"
  ln -s "releases/$COMMIT" /opt/chessgame/current
}

mark() {
  mkdir -p "/var/lib/chessgame/$1"
  echo "$2" >"/var/lib/chessgame/$1/highest-migration"
}

credential() {
  printf 'role=%s\n%s\n' "$1" "$2" >"$CREDENTIALS_DIRECTORY/database-url"
}

refused() {
  run "$START"
  [ "$status" -eq 78 ]
  contains "$output" "refusing to start"
  lacks "$output" S3CRET
  lacks "$output" pid=
}

@test "the server gets the role's two addresses and the release's commit" {
  run "$START"
  [ "$status" -eq 0 ]
  contains "$output" "DATABASE_URL=$SECRET"
  contains "$output" "SUPABASE_URL=https://stage.invalid"
  contains "$output" "RENDER_GIT_COMMIT=$COMMIT"
}

@test "the server replaces the wrapper, so systemd signals the JVM itself" {
  "$START" >"$BATS_TEST_TMPDIR/out" &
  local pid=$!
  wait "$pid"
  contains "$(cat "$BATS_TEST_TMPDIR/out")" "pid=$pid"
}

@test "SUPABASE_URL follows the role" {
  echo production >/etc/chessgame/role
  credential production "$SECRET"
  mark production 10
  run "$START"
  [ "$status" -eq 0 ]
  contains "$output" "SUPABASE_URL=https://production.invalid"
}

@test "an inherited SUPABASE_URL or commit never wins" {
  SUPABASE_URL=https://old.invalid RENDER_GIT_COMMIT=old run "$START"
  [ "$status" -eq 0 ]
  lacks "$output" old
}

@test "a DATABASE_URL stored for the other role is refused" {
  echo production >/etc/chessgame/role
  refused
  contains "$output" "another role"
}

@test "a missing DATABASE_URL is refused" {
  rm "$CREDENTIALS_DIRECTORY/database-url"
  refused
}

@test "a blank DATABASE_URL is refused" {
  credential stage "   "
  refused
}

@test "no credentials directory is refused" {
  unset CREDENTIALS_DIRECTORY
  refused
}

@test "a missing SUPABASE_URL is refused" {
  rm /etc/chessgame/supabase-url.stage
  refused
}

@test "a blank SUPABASE_URL is refused" {
  echo "  " >/etc/chessgame/supabase-url.stage
  refused
}

@test "a missing or unknown role is refused" {
  rm /etc/chessgame/role
  refused
  echo testing >/etc/chessgame/role
  refused
}

@test "a release that does not name its commit is refused" {
  echo unknown >"/opt/chessgame/releases/$COMMIT/COMMIT"
  refused
  rm "/opt/chessgame/releases/$COMMIT/COMMIT"
  refused
}

@test "no installed release is refused" {
  rm /opt/chessgame/current
  refused
}

# A start that does not go through chessgame-deploy, such as a reboot after a role change, could
# otherwise migrate a database that nobody has checked (D120).
@test "a release that the role's schema mark does not cover is refused" {
  mark stage 9
  refused
  contains "$output" "chessgame-deploy"
  rm /var/lib/chessgame/stage/highest-migration
  refused
  mark stage garbage
  refused
}

@test "another role's schema mark does not count" {
  echo production >/etc/chessgame/role
  credential production "$SECRET"
  refused
  contains "$output" "chessgame-deploy"
}

@test "a mark above the release is accepted: the owner has allowed that release" {
  mark stage 11
  run "$START"
  [ "$status" -eq 0 ]
}

@test "a release without its migration number is refused" {
  echo '{}' >"/opt/chessgame/releases/$COMMIT/manifest.json"
  refused
}
