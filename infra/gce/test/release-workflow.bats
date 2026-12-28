#!/usr/bin/env bats
# release-gce.yml: which jobs start for which event, and what each may do.

load helper

WORKFLOW=/repo/.github/workflows/release-gce.yml

# jobs <enabled> <event name> <triggering event> <its branch> <its repository> <conclusion> [ref]
jobs() {
  jq -n --arg enabled "$1" --arg name "$2" --arg event "$3" --arg branch "$4" --arg from "$5" \
    --arg conclusion "$6" --arg ref "${7:-refs/heads/main}" --arg channel "${8:-stage}" '{
      vars: {GCE_RELEASES_ENABLED: $enabled, GCE_SERVING_ROLE: "stage"},
      inputs: {channel: $channel},
      needs: {gate: {outputs: {channel: $channel}}},
      github: {event_name: $name, ref: $ref, repository: "owner/repo",
        event: {workflow_run: {event: $event, head_branch: $branch, conclusion: $conclusion,
          head_repository: {full_name: $from}}}}}' |
    python3 "$GCE/test/workflow_conditions.py" "$WORKFLOW"
}

@test "nothing starts until the variable enables it" {
  [ "$(jobs "" workflow_run push main owner/repo success)" = none ]
  [ "$(jobs false workflow_run push main owner/repo success)" = none ]
  [ "$(jobs "" workflow_dispatch "" "" "" "")" = none ]
}

@test "a push to main whose CI passed goes to stage, and never to production" {
  [ "$(jobs true workflow_run push main owner/repo success)" = "gate build stage" ]
}

@test "a push to main whose CI failed or was cancelled starts nothing" {
  [ "$(jobs true workflow_run push main owner/repo failure)" = none ]
  [ "$(jobs true workflow_run push main owner/repo cancelled)" = none ]
}

@test "a pull request from a branch named main starts nothing, from a fork or from here" {
  [ "$(jobs true workflow_run pull_request main someone/repo success)" = none ]
  [ "$(jobs true workflow_run pull_request main owner/repo success)" = none ]
}

@test "a push in another repository starts nothing" {
  [ "$(jobs true workflow_run push main someone/repo success)" = none ]
}

@test "a push to claude-autopilot starts nothing" {
  [ "$(jobs true workflow_run push claude-autopilot owner/repo success)" = none ]
}

@test "a run by hand works from main only, and starts the channel it names" {
  [ "$(jobs true workflow_dispatch "" "" "" "" refs/heads/main stage)" = "gate build stage" ]
  [ "$(jobs true workflow_dispatch "" "" "" "" refs/heads/main production)" = "gate production" ]
  [ "$(jobs true workflow_dispatch "" "" "" "" refs/heads/claude-autopilot production)" = none ]
}

# job <name>: its text.
job() {
  sed -n "/^  $1:\$/,/^  [a-z]*:\$/p" "$WORKFLOW" | sed '1p;/^  [a-z]*:$/d'
}

@test "the workflow has no permissions, and each job names its own" {
  grep -qx 'permissions: {}' "$WORKFLOW"
  local name
  for name in gate build stage production; do
    contains "$(job "$name")" "    permissions:"
    lacks "$(job "$name")" ": write-all"
  done
}

@test "only the two publishing jobs can get cloud credentials, each in its own environment" {
  lacks "$(job gate)" id-token
  lacks "$(job build)" id-token
  contains "$(job stage)" "id-token: write"
  contains "$(job stage)" "    environment: stage"
  contains "$(job production)" "id-token: write"
  contains "$(job production)" "    environment: production"
  [ "$(grep -c 'environment: production' "$WORKFLOW")" -eq 1 ]
}

@test "the build uses the same Java as CI" {
  local java
  java="$(grep 'java-version:' /repo/.github/workflows/ci.yml | tr -d ' ')"
  [ -n "$java" ]
  [ "$(job build | grep 'java-version:' | tr -d ' ')" = "$java" ]
}

@test "no hostname, project, bucket or key is in the file" {
  run ! grep -Eiq 'onrender|\.run\.app|gs://[a-z]|projects/[0-9]|credentials_json|service_account:' "$WORKFLOW"
}

@test "nothing from outside is pasted into a script" {
  # Expressions belong in "env:" and "with:", where they are data.
  run ! grep -E '^ {8,}[^#]*\$\{\{' <(awk '/run: \|/{r=1;next} /^      - /{r=0} r' "$WORKFLOW")
}

@test "credentialed actions are pinned to a full commit" {
  run ! grep -E 'uses: google-github-actions/' <(grep -vE '@[0-9a-f]{40} # v' "$WORKFLOW")
}
