# Shared by provision.sh and bootstrap.sh: options, config.env, and the plan (M24). Sourced.

APPLY=false
CONFIG=""

# fail <message>: SCRIPT is the name of the script that sourced this.
fail() {
  echo "${SCRIPT:?}: $1" >&2
  exit 1
}

# load_config <name...>: sets each name from the file. An apply needs a real value for each.
load_config() {
  local name line value
  if [ -z "$CONFIG" ]; then
    CONFIG="$GCE/config.example.env"
    if "$APPLY"; then CONFIG="$GCE/config.env"; fi
  fi
  [ -f "$CONFIG" ] || fail "no $CONFIG; copy config.example.env to it and fill it in"
  for name in "$@"; do
    line="$(grep -E "^$name=" "$CONFIG" | tail -1 | tr -d '\r')"
    value="${line#*=}"
    value="${value%\"}"
    value="${value#\"}"
    if "$APPLY" && [[ -z "$value" || "$value" == *[\<\>[:space:]]* ]]; then
      fail "$name in $CONFIG is missing or still a placeholder"
    fi
    printf -v "$name" '%s' "$value"
  done
}

# show <command...>: a command as it could be typed.
show() {
  local word line=""
  for word in "$@"; do
    if [[ "$word" =~ ^[A-Za-z0-9_./:=,@%+\<\>-]+$ ]]; then
      line+=" $word"
    elif [[ "$word" == *"'"* ]]; then
      line+=" \"$word\""
    else
      line+=" '$word'"
    fi
  done
  echo "  ${line# }"
}

# run <command...>: shows it, and with --apply also does it.
run() {
  show "$@"
  if "$APPLY"; then "$@"; fi
}

heading() {
  printf '\n%s\n' "$1"
}
