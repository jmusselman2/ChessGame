#!/usr/bin/env bash
#
# Checks everything under infra/, and the GitHub workflows, in containers (M24.1).
#
#   - shellcheck: shell scripts and .bats files, found by extension or by their first line
#   - tests:      infra/**/*.bats, on Debian 13
#   - systemd:    systemd-analyze verify on every unit file, on Debian 13
#   - caddy:      caddy adapt on every Caddyfile, Caddyfile.* and *.caddyfile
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
CADDY_IMAGE=caddy:2.11.9-alpine@sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0
ACTIONLINT_IMAGE=rhysd/actionlint:1.7.12@sha256:b1934ee5f1c509618f2508e6eb47ee0d3520686341fec936f3b79331f9315667
# Built from check.Dockerfile, which pins its base.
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
  local files=() file
  while IFS= read -r -d '' file; do
    if is_shell_script "$file"; then files+=("$file"); fi
  done < <(find infra -type f -print0 | sort -z)
  examine "shell scripts" "${files[@]}" || return 0
  in_container "$SHELLCHECK_IMAGE" --external-sources --source-path=SCRIPTDIR "${files[@]}"
}

check_tests() {
  local files=()
  mapfile -d '' files < <(find infra -type f -name '*.bats' -print0 | sort -z)
  examine "script tests (.bats)" "${files[@]}" || return 0
  in_container "$DEBIAN_IMAGE" bats "${files[@]}"
}

check_systemd() {
  local files=()
  mapfile -d '' files < <(
    find infra -type f \( -name '*.service' -o -name '*.timer' -o -name '*.socket' \
      -o -name '*.path' -o -name '*.mount' -o -name '*.target' -o -name '*.slice' \) \
      -print0 | sort -z
  )
  examine "systemd units" "${files[@]}" || return 0
  # Verified where the VM will have them, so that units can refer to each other. An unknown
  # setting is only a warning to systemd-analyze, so any message at all is a failure here.
  # shellcheck disable=SC2016 # expanded in the container
  in_container "$DEBIAN_IMAGE" bash -euc '
    units=/usr/local/lib/systemd/system
    mkdir -p "$units"
    install -m 0644 "$@" "$units"
    status=0
    messages="$(cd "$units" && systemd-analyze verify --man=no ./* 2>&1)" || status=$?
    if [ "$status" -ne 0 ] || [ -n "$messages" ]; then
      printf "%s\n" "$messages"
      exit 1
    fi
  ' verify "${files[@]}"
}

check_caddy() {
  local files=()
  mapfile -d '' files < <(
    find infra -type f \( -name Caddyfile -o -name 'Caddyfile.*' -o -name '*.caddyfile' \) \
      -print0 | sort -z
  )
  examine "Caddyfiles" "${files[@]}" || return 0
  # shellcheck disable=SC2016 # expanded in the container
  in_container "$CADDY_IMAGE" sh -euc '
    status=0
    for file in "$@"; do
      caddy adapt --adapter caddyfile --config "$file" >/dev/null || status=1
    done
    exit "$status"
  ' adapt "${files[@]}"
}

check_actionlint() {
  local files=()
  mapfile -d '' files < <(
    find .github/workflows -type f \( -name '*.yml' -o -name '*.yaml' \) -print0 | sort -z
  )
  examine "workflows" "${files[@]}" || return 0
  in_container "$ACTIONLINT_IMAGE" -color=false "${files[@]}"
}

# Two checks share this image, so it is built once, before they start.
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
