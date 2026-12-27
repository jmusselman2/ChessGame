#!/usr/bin/env bash
#
# Turns the server's Gradle archive into a release for the VM (M24, D120).
#
#   package-release.sh <server.tar> <migrations directory> <commit> <output directory>
#
# Writes server-<commit>.tar, which is the archive with the full commit added as server/COMMIT,
# and manifest.json with the commit, the archive's SHA-256 and its highest migration.
set -euo pipefail

fail() {
  echo "package-release: $1" >&2
  exit 1
}

if [ "$#" -ne 4 ]; then
  fail "usage: package-release.sh <server.tar> <migrations directory> <commit> <output directory>"
fi
archive="$1"
migrations="$2"
commit="$3"
output="$4"

[ -f "$archive" ] || fail "no such archive: $archive"
[[ "$commit" =~ ^[0-9a-f]{40}$ ]] || fail "not a full commit: $commit"

# Compared as numbers: as text, V9 would sort after V10.
highest=0
for file in "$migrations"/*; do
  name="$(basename "$file")"
  if [[ ! "$name" =~ ^V([1-9][0-9]*)__.+\.sql$ ]]; then
    fail "cannot read a migration number from $name"
  fi
  if [ "${BASH_REMATCH[1]}" -gt "$highest" ]; then highest="${BASH_REMATCH[1]}"; fi
done

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/server" "$output"
echo "$commit" >"$work/server/COMMIT"
cp "$archive" "$work/release.tar"
chmod u+w "$work/release.tar"
tar --append --file "$work/release.tar" --directory "$work" server/COMMIT

sha256="$(sha256sum "$work/release.tar" | cut -d' ' -f1)"
mv "$work/release.tar" "$output/server-$commit.tar"
printf '{"commit":"%s","sha256":"%s","highestMigration":%d}\n' "$commit" "$sha256" "$highest" \
  >"$output/manifest.json"
cat "$output/manifest.json"
