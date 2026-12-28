#!/usr/bin/env bash
#
# Decides what release-gce.yml may publish (M24.5, D120), before anything has cloud credentials.
#
# The commit must be on main, and CI must have passed for its push to main. An automatic run
# publishes only main's newest commit, and only to stage. Production is refused unless its GitHub
# environment has a required reviewer, because GitHub creates a missing environment without one.
#
# Reads REPOSITORY, EVENT, CHANNEL and COMMIT, and GH_TOKEN for gh. Writes channel and commit to
# $GITHUB_OUTPUT, or nothing when there is nothing to publish.
set -euo pipefail

stop() {
  echo "::error::$1"
  exit 1
}

if [ "$EVENT" = workflow_run ]; then
  CHANNEL="${CHANNEL:-stage}"
  [ "$CHANNEL" = stage ] || stop "An automatic run may use only the stage channel."
fi
case "$CHANNEL" in stage | production) ;; *) stop "Unknown channel." ;; esac
[[ "$COMMIT" =~ ^[0-9a-f]{40}$ ]] || stop "The commit must be its full 40 characters."

position="$(gh api "repos/$REPOSITORY/compare/main...$COMMIT" --jq .status || true)"
case "$position" in
  identical) ;;
  behind)
    if [ "$EVENT" = workflow_run ]; then
      echo "main has moved on from $COMMIT, so its newest commit is published instead."
      exit 0
    fi
    ;;
  *) stop "The commit is not on main." ;;
esac

passed="$(gh api \
  "repos/$REPOSITORY/actions/workflows/ci.yml/runs?head_sha=$COMMIT&branch=main&event=push&status=success" \
  --jq .total_count || true)"
[[ "$passed" =~ ^[1-9][0-9]*$ ]] || stop "CI has not passed for this commit on main."

if [ "$CHANNEL" = production ]; then
  reviewers="$(gh api "repos/$REPOSITORY/environments/production" \
    --jq '[.protection_rules[]? | select(.type == "required_reviewers")] | length' || true)"
  [[ "$reviewers" =~ ^[1-9][0-9]*$ ]] || stop "The production environment has no required reviewer."
fi

{
  echo "channel=$CHANNEL"
  echo "commit=$COMMIT"
} >>"$GITHUB_OUTPUT"
