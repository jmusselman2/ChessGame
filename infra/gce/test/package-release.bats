#!/usr/bin/env bats
# package-release.sh: the archive and the manifest that a VM trusts.

load helper

PACKAGE="$GCE/ci/package-release.sh"
SHA=0123456789abcdef0123456789abcdef01234567

setup() {
  WORK="$BATS_TEST_TMPDIR/work"
  mkdir -p "$WORK/server/bin" "$WORK/server/lib" "$WORK/migrations" "$WORK/out"
  echo '#!/bin/sh' >"$WORK/server/bin/server"
  chmod +x "$WORK/server/bin/server"
  tar -C "$WORK" -cf "$WORK/server.tar" server
  touch "$WORK/migrations/V1__first.sql"
}

package() {
  "$PACKAGE" "$WORK/server.tar" "$WORK/migrations" "${1:-$SHA}" "$WORK/out"
}

manifest() {
  jq --raw-output "$1" "$WORK/out/manifest.json"
}

@test "the archive is named after the commit and holds it in COMMIT" {
  package
  [ "$(tar -xOf "$WORK/out/server-$SHA.tar" server/COMMIT)" = "$SHA" ]
  [ -n "$(tar -tf "$WORK/out/server-$SHA.tar" server/bin/server)" ]
}

@test "the manifest has the commit, the archive's checksum and the highest migration" {
  package
  [ "$(manifest .commit)" = "$SHA" ]
  [ "$(manifest .sha256)" = "$(sha256sum "$WORK/out/server-$SHA.tar" | cut -d' ' -f1)" ]
  [ "$(manifest .highestMigration)" = 1 ]
  [ "$(manifest '.highestMigration | type')" = number ]
}

@test "migrations are compared as numbers: V10 is above V9" {
  touch "$WORK/migrations/V9__ninth.sql" "$WORK/migrations/V10__tenth.sql"
  package
  [ "$(manifest .highestMigration)" = 10 ]
}

@test "the repository's real migrations are understood" {
  rm "$WORK/migrations/"*
  cp /repo/database/migrations/* "$WORK/migrations/"
  package
  [ "$(manifest .highestMigration)" -ge 16 ]
}

@test "a migration whose number cannot be read is refused" {
  touch "$WORK/migrations/V11_1__dotted.sql"
  run package
  [ "$status" -ne 0 ]
  contains "$output" V11_1__dotted.sql
  [ ! -e "$WORK/out/manifest.json" ]
}

@test "no migrations at all is refused" {
  rm "$WORK/migrations/"*
  run package
  [ "$status" -ne 0 ]
}

@test "a short commit or a missing archive is refused" {
  run package 0123456
  [ "$status" -ne 0 ]
  rm "$WORK/server.tar"
  run package
  [ "$status" -ne 0 ]
}

@test "the input archive is not changed" {
  local before
  before="$(sha256sum "$WORK/server.tar")"
  package
  [ "$(sha256sum "$WORK/server.tar")" = "$before" ]
}
