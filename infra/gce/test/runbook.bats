#!/usr/bin/env bats
# RUNBOOK.md: what it tells people to run exists, and it never has two servers at once (D117).

load helper

RUNBOOK="$GCE/RUNBOOK.md"

# section <number>: its text.
section() {
  awk -v start="## $1. " 'index($0, start) == 1 { on = 1; next } /^## |^---$/ { on = 0 } on' "$RUNBOOK"
}

section_before_anything() {
  awk '/^## Before anything/ { on = 1; next } /^---$/ { on = 0 } on' "$RUNBOOK"
}

# served <number>: who serves production, in the order that the section's steps say it.
served() {
  section "$1" | tr '\n' ' ' | grep -oE 'Production served by: +(the VM|Render|nobody)' | sed -E 's/.*: +//'
}

@test "every project command and unit that it names exists" {
  local name
  while IFS= read -r name; do
    [ -e "$GCE/bin/$name" ] || [ -e "$HOST/usr/local/sbin/$name" ] ||
      [ -e "$HOST/usr/local/lib/systemd/system/$name" ] || {
      echo "no such command or unit: $name" >&2
      return 1
    }
  done < <(grep -oE 'chessgame-[a-z-]+(\.(service|timer))?' "$RUNBOOK" | sort -u |
    grep -vE '^chessgame-(vm|(stage|production)-database-url|)$')
}

@test "every provision.sh command in it is one that the script accepts" {
  local line arguments count=0
  while IFS= read -r line; do
    arguments="$(sed -e 's/--apply//' -e 's/--config [^ ]*//' -e 's/<role>/stage/' <<<"$line")"
    # shellcheck disable=SC2086 # the words are the arguments
    bash "$GCE/provision.sh" $arguments >/dev/null
    count=$((count + 1))
  done < <(grep -oE 'infra/gce/provision\.sh[^`]*' "$RUNBOOK" | sed 's/^[^ ]* *//')
  [ "$count" -ge 8 ]
}

@test "access is checked with may-read.sh, never with a command that takes any error for a refusal" {
  local answer role count=0
  run ! grep -n 'may_read' "$RUNBOOK"
  for answer in "may read" refused "no such secret" "could not check"; do
    grep -qF "echo \"\$role: $answer\"" "$GCE/may-read.sh"
    section_before_anything | grep -qF "\`$answer\`"
  done
  while IFS= read -r role; do
    [[ "$role" =~ ^(stage|production|\<role\>)$ ]]
    count=$((count + 1))
  done < <(grep -oE 'infra/gce/may-read\.sh +[^ `;]+' "$RUNBOOK" | sed 's/.* //')
  [ "$count" -ge 7 ]
}

@test "a check that could not be made means stop" {
  # shellcheck disable=SC2016 # the backticks are the runbook's
  section_before_anything | tr '\n' ' ' | grep -qE '`could not check`[^|]*\| *\*\*Stop'
}

@test "between two different servers there is always a moment with none" {
  local number server before
  for number in 6 7 8 10; do
    before=""
    [ -n "$(served "$number")" ]
    while IFS= read -r server; do
      if [ -n "$before" ] && [ "$before" != nobody ] && [ "$server" != nobody ] && [ "$server" != "$before" ]; then
        echo "section $number goes straight from $before to $server" >&2
        return 1
      fi
      before="$server"
    done < <(served "$number")
  done
}

@test "each move ends on the right server" {
  [ "$(served 6 | tail -1)" = "the VM" ]
  [ "$(served 7 | tail -1)" = Render ]
  [ "$(served 10 | tail -1)" = "the VM" ]
}

# first <number> <text>: the line of a section where a text first appears.
first() {
  section "$1" | grep -nF -m1 -- "$2" | cut -d: -f1
}

@test "a hostname has its A record, confirmed, before Caddy asks for its certificate" {
  # Section, the lookup, and what makes Caddy ask.
  local lookup relay
  lookup="$(first 5 'dns.google/resolve?name=api.<domain>&type=A"')"
  relay="$(first 5 'chessgame-upstream production render')"
  [ -n "$lookup" ]
  [ "$(first 5 'add the A record')" -lt "$lookup" ]
  [ "$lookup" -lt "$relay" ]
  # Stage's record is added in section 1, and its site is served in section 2.
  [ -n "$(first 1 'dns.google/resolve?name=api-stage.<domain>&type=A"')" ]
}

@test "bootstrap.sh is run through bash: a copy from Windows is not executable" {
  [ "$(grep -oF 'bash bootstrap.sh' "$RUNBOOK" | wc -l)" -eq 2 ]
  run ! grep -nF './bootstrap.sh' "$RUNBOOK"
}

@test "the stage uptime checks are removed at the cutover, after the hostname is switched" {
  local list delete
  list="$(first 6 'gcloud monitoring uptime list-configs')"
  delete="$(first 6 'gcloud monitoring uptime delete')"
  [ -n "$list" ]
  [ "$(first 6 'chessgame-upstream production local')" -lt "$list" ]
  [ "$list" -lt "$delete" ]
  # How to get them back, and the alert that is expected while there is no server yet.
  [ -n "$(first 6 'infra/gce/provision.sh --apply uptime stage')" ]
  section 1 | tr -s ' \n' ' ' | grep -qF 'until the first release runs'
}

@test "failback offers the chosen release to production before the timer follows the channel" {
  local publish timer
  publish="$(first 10 '*Release to Compute Engine*')"
  timer="$(first 10 'systemctl enable --now chessgame-release.timer')"
  [ -n "$publish" ]
  [ "$(first 10 'chessgame-deploy <chosen commit>')" -lt "$publish" ]
  [ "$publish" -lt "$timer" ]
  [ "$(section 10 | grep -cF 'enable --now chessgame-release.timer')" -eq 1 ]
}

@test "stopping, then the schema check, come before the start in every move" {
  # Section, the stop, the check that follows it, and the start.
  local number stop check start
  while IFS='|' read -r number stop check start; do
    [ "$(first "$number" "$stop")" -lt "$(section "$number" | awk -v from="$(first "$number" "$stop")" -v text="$check" 'NR > from && index($0, text) { print NR; exit }')" ]
    [ "$(section "$number" | awk -v from="$(first "$number" "$stop")" -v text="$check" 'NR > from && index($0, text) { print NR; exit }')" -lt "$(first "$number" "$start")" ]
  done <<'MOVES'
6|**Stop Render.**|schema check again|**Start the promoted release.**
7|**Stop the VM's application.**|**Check the schema.|**Start Render.**
8|**Stop the VM and cut it off.|**Check the schema.|Start Render as in
10|**Stop Render.|schema check again|**Start the VM's application.**
MOVES
}
