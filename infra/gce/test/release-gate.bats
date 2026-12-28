#!/usr/bin/env bats
# release-gate.sh: which commit may be published, and to which channel.

load helper

GATE="$GCE/ci/release-gate.sh"

setup() {
  reset_host
  export REPOSITORY=owner/repo EVENT=workflow_dispatch CHANNEL=stage
  export COMMIT=1111111111111111111111111111111111111111
  export GITHUB_OUTPUT="$BATS_TEST_TMPDIR/output"
  export POSITION=behind PASSED=1 REVIEWERS=1
  # shellcheck disable=SC2016 # expanded by the stub
  stub gh '
    case "$2" in
      repos/owner/repo/compare/main...*) echo "$POSITION" ;;
      repos/owner/repo/actions/workflows/ci.yml/runs*) echo "$PASSED" ;;
      repos/owner/repo/environments/production) [ -n "$REVIEWERS" ] && echo "$REVIEWERS" ;;
      *) exit 99 ;;
    esac'
}

refused() {
  run "$GATE"
  [ "$status" -ne 0 ]
  contains "$output" "$1"
  [ ! -e "$GITHUB_OUTPUT" ]
}

@test "a commit on main whose CI passed goes to the channel asked for" {
  "$GATE"
  [ "$(cat "$GITHUB_OUTPUT")" = "channel=stage
commit=$COMMIT" ]
}

@test "an automatic run publishes main's newest commit to stage" {
  EVENT=workflow_run CHANNEL="" POSITION=identical "$GATE"
  grep -qx channel=stage "$GITHUB_OUTPUT"
}

@test "an automatic run for a commit that main has passed publishes nothing, without failing" {
  # Such as an old CI run that somebody runs again: stage must not go backwards by itself.
  EVENT=workflow_run CHANNEL="" POSITION=behind run "$GATE"
  [ "$status" -eq 0 ]
  contains "$output" "moved on"
  [ ! -e "$GITHUB_OUTPUT" ]
}

@test "an automatic run can never name production" {
  EVENT=workflow_run CHANNEL=production POSITION=identical refused "channel"
}

@test "a commit that is not on main is refused" {
  POSITION=ahead refused "not on main"
  POSITION=diverged refused "not on main"
  POSITION="" refused "not on main"
}

@test "a commit whose CI has not passed on main is refused" {
  PASSED=0 refused "CI has not passed"
  PASSED="" refused "CI has not passed"
}

@test "only CI runs for a push to main count" {
  "$GATE"
  contains "$(cat "$CALLS")" "ci.yml/runs?head_sha=$COMMIT&branch=main&event=push&status=success"
}

@test "production is refused unless its environment has a required reviewer" {
  CHANNEL=production REVIEWERS=0 refused "required reviewer"
  CHANNEL=production REVIEWERS="" refused "required reviewer"
  # What gh prints when the environment does not exist.
  CHANNEL=production REVIEWERS='{"message":"Not Found","status":"404"}' refused "required reviewer"
  lacks "$output" "integer"
  CHANNEL=production "$GATE"
  grep -qx channel=production "$GITHUB_OUTPUT"
}

@test "a short commit, a branch name or an unknown channel is refused" {
  COMMIT=1111111 refused "40 characters"
  COMMIT=main refused "40 characters"
  CHANNEL=testing refused "channel"
  [ ! -s "$CALLS" ]
}
