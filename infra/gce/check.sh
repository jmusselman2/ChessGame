#!/usr/bin/env bash
#
# Checks everything under infra/, and the GitHub workflows, in containers (M24.1).
#
#   - shellcheck: shell scripts and .bats files, found by extension or by their first line
#   - tests:      infra/**/*.bats, on Debian 13, each file in a container of its own
#   - systemd:    systemd-analyze verify on the host files as installed, on Debian 13
#   - caddy:      every Caddyfile, Caddyfile.* and *.caddyfile parses and loads in every mode,
#                 and names Google Trust Services as each site's only issuer (D118)
#   - actionlint: every workflow in .github/workflows
#
# The checks run at the same time and are reported in that order. One with nothing to examine
# says so and passes. If any fails, so does this command.
#
# Needs only Docker and Bash: Git Bash on Windows, or Linux. The containers get the files
# read-only and have no network.
#
# Usage:  bash infra/gce/check.sh
set -euo pipefail

SHELLCHECK_IMAGE=koalaman/shellcheck:v0.12.0@sha256:58f379f5dc85dd049c9795f66706745f7cf9c8638f5149f4a5b87c0d42de4149
ACTIONLINT_IMAGE=rhysd/actionlint:1.7.12@sha256:b1934ee5f1c509618f2508e6eb47ee0d3520686341fec936f3b79331f9315667
# Built from check.Dockerfile, which pins its bases. It also has the pinned Caddy.
DEBIAN_IMAGE=chessgame-infra-check:debian13

# Git Bash rewrites arguments that look like Unix paths, which breaks the paths inside the
# containers. Switch that off, and give Docker the Windows form of the repository's path.
export MSYS_NO_PATHCONV=1
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
ROOT="$(pwd -W 2>/dev/null || pwd)"

if ! docker info >/dev/null 2>&1; then
  echo "FAILED: Docker is not running." >&2
  exit 1
fi

results="$(mktemp -d)"
trap 'rm -rf "$results"' EXIT

# in_container <image> <command...>: runs with the repository's checked folders at /repo.
in_container() {
  docker run --rm --quiet --network none --workdir /repo \
    --mount "type=bind,src=$ROOT/infra,dst=/repo/infra,readonly" \
    --mount "type=bind,src=$ROOT/.github,dst=/repo/.github,readonly" \
    --mount "type=bind,src=$ROOT/database,dst=/repo/database,readonly" \
    "$@"
}

is_shell_script() {
  local first_line=""
  case "$1" in *.sh | *.bats) return 0 ;; esac
  IFS= read -r first_line <"$1" 2>/dev/null || true
  [[ "$first_line" =~ ^#!.*[/\ ](ba|da)?sh([[:space:]]|$) ]]
}

# examine <what> <file...>: says what is being checked, and fails when there is nothing.
examine() {
  local what="$1"
  shift
  if [ "$#" -eq 0 ]; then
    echo "nothing to examine yet: no $what"
    return 1
  fi
  echo "examining $what ($#):"
  printf '  %s\n' "$@"
}

check_shellcheck() {
  local files=() file mode first_line status=0
  while IFS= read -r -d '' file; do
    if is_shell_script "$file"; then files+=("$file"); fi
  done < <(find infra -type f -print0 | sort -z)
  examine "shell scripts" "${files[@]}" || return 0
  # Windows does not set the executable bit, so a script can be committed without it.
  for file in "${files[@]}"; do
    IFS= read -r first_line <"$file"
    mode="$(git ls-files --stage -- "$file" | cut -d' ' -f1)"
    if [[ "$first_line" == '#!'* && "$mode" == 100644 ]]; then
      echo "not executable in git: run git update-index --chmod=+x $file"
      status=1
    fi
  done
  if [ "$status" -ne 0 ]; then return 1; fi
  in_container "$SHELLCHECK_IMAGE" --external-sources --source-path=SCRIPTDIR "${files[@]}"
}

check_tests() {
  local files=() file name status=0
  local -A runs
  mapfile -d '' files < <(find infra -type f -name '*.bats' -print0 | sort -z)
  examine "script tests (.bats)" "${files[@]}" || return 0
  # Separate containers, because the tests write to the VM's real paths. NET_ADMIN lets nft
  # check a ruleset; the containers still have no network.
  for file in "${files[@]}"; do
    name="${file//\//-}"
    in_container --cap-add NET_ADMIN "$DEBIAN_IMAGE" bats "$file" >"$results/$name" 2>&1 &
    runs[$file]=$!
  done
  for file in "${files[@]}"; do
    wait "${runs[$file]}" || status=1
    printf '%s: ' "$file"
    cat "$results/${file//\//-}"
  done
  return "$status"
}

# What the units refer to that exists only on the VM: "<path>|<why it is not in infra/gce>".
# Each gets a harmless stub, so that no message has to be ignored. An entry whose path does exist
# is out of date and fails the check.
VM_ONLY=(
  "/usr/lib/systemd/system/caddy.service|the caddy package installs it; the project adds a drop-in"
)

check_systemd() {
  local files=()
  mapfile -d '' files < <(
    find infra -type f \( -name '*.service' -o -name '*.timer' -o -name '*.socket' \
      -o -name '*.path' -o -name '*.mount' -o -name '*.target' -o -name '*.slice' \) \
      -print0 | sort -z
  )
  examine "systemd units" "${files[@]}" || return 0
  # Verified where the VM will have them, with the scripts they start. An unknown setting is only
  # a warning to systemd-analyze, so any message at all is a failure here.
  # shellcheck disable=SC2016 # expanded in the container
  in_container "$DEBIAN_IMAGE" bash -euc '
    units=/usr/local/lib/systemd/system
    cp -r infra/gce/host/etc infra/gce/host/usr /
    cp infra/gce/bin/* /usr/local/sbin/
    # A mount from Windows shows every file as executable, which systemd warns about.
    find "$units" -type f -exec chmod 0644 {} +
    while [ "$1" != -- ]; do
      path="${1%%|*}"
      if [ -e "$path" ]; then
        echo "$path now exists: remove it from VM_ONLY in check.sh"
        exit 1
      fi
      echo "stub for $path: ${1#*|}"
      case "$path" in
        *.service) printf "[Service]\nType=notify\nExecStart=/usr/bin/caddy run\n" >"$path" ;;
        *) install -m 0755 /dev/stdin "$path" <<<"#!/bin/sh" ;;
      esac
      shift
    done
    shift
    names=()
    for file in "$@"; do
      if [ ! -e "$units/${file##*/}" ]; then
        echo "$file is not installed in $units, where it can be masked"
        exit 1
      fi
      names+=("${file##*/}")
    done
    # The units of other packages that a drop-in here changes.
    for directory in "$units"/*.d; do
      if [ -d "$directory" ]; then names+=("$(basename "$directory" .d)"); fi
    done
    status=0
    messages="$(systemd-analyze verify --man=no "${names[@]}" 2>&1)" || status=$?
    if [ "$status" -ne 0 ] || [ -n "$messages" ]; then
      printf "%s\n" "$messages"
      exit 1
    fi
  ' verify "${VM_ONLY[@]}" -- "${files[@]}"
}

check_caddy() {
  local files=()
  mapfile -d '' files < <(
    find infra -type f \( -name Caddyfile -o -name 'Caddyfile.*' -o -name '*.caddyfile' \) \
      -print0 | sort -z
  )
  examine "Caddyfiles" "${files[@]}" || return 0
  in_container "$DEBIAN_IMAGE" infra/gce/test/check-caddyfile "${files[@]}"
}

check_actionlint() {
  local files=()
  mapfile -d '' files < <(
    find .github/workflows -type f \( -name '*.yml' -o -name '*.yaml' \) -print0 | sort -z
  )
  examine "workflows" "${files[@]}" || return 0
  in_container "$ACTIONLINT_IMAGE" -color=false "${files[@]}"
}

# Three checks share this image, so it is built once, before they start.
if ! docker build --quiet --tag "$DEBIAN_IMAGE" - <infra/gce/check.Dockerfile >"$results/build" 2>&1; then
  cat "$results/build"
  echo "FAILED: could not build the Debian 13 image." >&2
  exit 1
fi

checks=(shellcheck tests systemd caddy actionlint)
declare -A pids
for check in "${checks[@]}"; do
  "check_$check" >"$results/$check" 2>&1 &
  pids[$check]=$!
done

failed=()
for check in "${checks[@]}"; do
  verdict=passed
  if ! wait "${pids[$check]}"; then
    verdict=FAILED
    failed+=("$check")
  fi
  printf '\n== %s: %s\n' "$check" "$verdict"
  cat "$results/$check"
done

if [ "${#failed[@]}" -gt 0 ]; then
  printf '\nFAILED: %s\n' "${failed[*]}" >&2
  exit 1
fi
printf '\nAll infrastructure checks passed.\n'
