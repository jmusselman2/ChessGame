#!/usr/bin/env bats
# The weekly JRE check and the memory log.

load helper

CHECK_JRE=/usr/local/lib/chessgame/chessgame-check-jre
LOG_MEMORY=/usr/local/lib/chessgame/chessgame-log-memory

setup() {
  reset_host
}

teardown() {
  if [ -n "${RUNNING:-}" ]; then kill "$RUNNING" 2>/dev/null || true; fi
}

# A process whose program can be replaced, as a package upgrade replaces the JRE.
start_program() {
  cp /usr/bin/sleep "$BATS_TEST_TMPDIR/java"
  "$BATS_TEST_TMPDIR/java" 60 3>&- &
  RUNNING=$!
  # Until the new program is running, /proc shows Bash.
  while [ "$(readlink "/proc/$RUNNING/exe")" != "$BATS_TEST_TMPDIR/java" ]; do sleep 0.05; done
  stub systemctl "case \"\$1\" in show) echo $RUNNING ;; esac"
}

@test "a running JRE that is still installed is left alone" {
  start_program
  run "$CHECK_JRE"
  [ "$status" -eq 0 ]
  lacks "$(cat "$CALLS")" restart
}

@test "a running JRE that an upgrade replaced is restarted with try-restart" {
  start_program
  cp /usr/bin/sleep "$BATS_TEST_TMPDIR/new"
  mv "$BATS_TEST_TMPDIR/new" "$BATS_TEST_TMPDIR/java"
  run "$CHECK_JRE"
  [ "$status" -eq 0 ]
  contains "$(cat "$CALLS")" "systemctl try-restart chessgame.service"
}

@test "a stopped service is never started" {
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl 'case "$1" in show) echo 0 ;; esac'
  run "$CHECK_JRE"
  [ "$status" -eq 0 ]
  lacks "$(cat "$CALLS")" start
}

@test "the memory log is one line with every figure" {
  start_program
  run "$LOG_MEMORY"
  [ "$status" -eq 0 ]
  [ "${#lines[@]}" -eq 1 ]
  [[ "$output" =~ available_mib=[1-9][0-9]*\ jvm_rss_mib=[0-9]+\ caddy_rss_mib=[0-9]+\ zram_data_mib=[0-9]+\ zram_used_mib=[0-9]+$ ]]
}

@test "the memory log works with the service stopped" {
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl 'case "$1" in show) echo 0 ;; esac'
  run "$LOG_MEMORY"
  [ "$status" -eq 0 ]
  contains "$output" "jvm_rss_mib=0"
}
