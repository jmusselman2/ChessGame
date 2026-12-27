#!/usr/bin/env bats
# chessgame-upstream: which server Caddy sends each hostname to.

load helper

UPSTREAM=/usr/local/sbin/chessgame-upstream

setup() {
  reset_host
  echo stage >/etc/chessgame/role
  cat >/etc/caddy/chessgame.env <<'ENV'
# kept
STAGE_HOST=api-stage.example.invalid
PRODUCTION_HOST=api.example.invalid
RENDER_HOST=render.example.invalid
STAGE_UPSTREAM=local
PRODUCTION_UPSTREAM=off
ENV
  stub systemctl ''
}

@test "one command switches a site and reloads Caddy" {
  run "$UPSTREAM" production render
  [ "$status" -eq 0 ]
  [ "$(cat /etc/caddy/chessgame.env)" = "# kept
STAGE_HOST=api-stage.example.invalid
PRODUCTION_HOST=api.example.invalid
RENDER_HOST=render.example.invalid
STAGE_UPSTREAM=local
PRODUCTION_UPSTREAM=render" ]
  contains "$(cat "$CALLS")" "systemctl reload caddy.service"
  lacks "$(cat "$CALLS")" restart
}

@test "without arguments it shows the current modes and changes nothing" {
  run "$UPSTREAM"
  [ "$status" -eq 0 ]
  contains "$output" "stage: local"
  contains "$output" "production: off"
  [ ! -s "$CALLS" ]
}

@test "a site can use the local server only when the VM has that role" {
  run "$UPSTREAM" production local
  [ "$status" -ne 0 ]
  contains "$output" "role"
  grep -qx PRODUCTION_UPSTREAM=off /etc/caddy/chessgame.env
  [ ! -s "$CALLS" ]
  echo production >/etc/chessgame/role
  "$UPSTREAM" production local
  grep -qx PRODUCTION_UPSTREAM=local /etc/caddy/chessgame.env
  run "$UPSTREAM" stage local
  [ "$status" -ne 0 ]
}

@test "when Caddy refuses the new configuration, the old one is put back" {
  stub systemctl 'exit 1'
  run "$UPSTREAM" production render
  [ "$status" -ne 0 ]
  contains "$output" "still off"
  grep -qx PRODUCTION_UPSTREAM=off /etc/caddy/chessgame.env
}

@test "unknown sites and modes are refused" {
  run "$UPSTREAM" testing local
  [ "$status" -ne 0 ]
  run "$UPSTREAM" stage cloud
  [ "$status" -ne 0 ]
  run "$UPSTREAM" stage
  [ "$status" -ne 0 ]
  [ ! -s "$CALLS" ]
}

@test "an environment file without the setting is refused, not silently ignored" {
  sed -i /PRODUCTION_UPSTREAM/d /etc/caddy/chessgame.env
  run "$UPSTREAM" production render
  [ "$status" -ne 0 ]
  [ ! -s "$CALLS" ]
}

# Caddy does not reject a blank name: it would serve the wrong thing.
@test "a site without its real hostname, or Render's, is refused" {
  sed -i 's/^PRODUCTION_HOST=.*/PRODUCTION_HOST=/' /etc/caddy/chessgame.env
  run "$UPSTREAM" production render
  [ "$status" -ne 0 ]
  contains "$output" PRODUCTION_HOST
  sed -i 's/^PRODUCTION_HOST=.*/PRODUCTION_HOST=api.example.invalid/' /etc/caddy/chessgame.env
  sed -i 's/^RENDER_HOST=.*/RENDER_HOST=<service>.onrender.com/' /etc/caddy/chessgame.env
  run "$UPSTREAM" production render
  [ "$status" -ne 0 ]
  contains "$output" RENDER_HOST
  [ ! -s "$CALLS" ]
}
