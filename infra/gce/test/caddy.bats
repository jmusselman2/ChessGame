#!/usr/bin/env bats
# The Caddyfile in every mode, and the check that only Google Trust Services may issue (D118).

load helper

CHECK=/repo/infra/gce/test/check-caddyfile
GTS=https://dv.acme-v02.api.pki.goog/directory

setup() {
  reset_host
  BAD="$BATS_TEST_TMPDIR/Caddyfile"
}

teardown() {
  # shellcheck disable=SC2046 # one word for each process
  if [ -n "$(jobs -p)" ]; then kill $(jobs -p) 2>/dev/null || true; fi
}

# adapted <stage mode> <production mode>: the JSON Caddy would run.
adapted() {
  STAGE_HOST=api-stage.example.invalid PRODUCTION_HOST=api.example.invalid \
    RENDER_HOST=render.example.invalid ACME_CONTACT=contact@example.invalid \
    STAGE_UPSTREAM="$1" PRODUCTION_UPSTREAM="$2" \
    caddy adapt --adapter caddyfile --config /etc/caddy/Caddyfile 2>/dev/null
}

# proxy_of <host>: the reverse_proxy handler of one site in the JSON on standard input.
proxy_of() {
  jq -c --arg host "$1" '.apps.http.servers[].routes[]
    | select(.match[0].host | index($host))
    | .. | objects | select(.handler? == "reverse_proxy")'
}

rejected() {
  run "$CHECK" "$BAD"
  [ "$status" -ne 0 ]
  contains "$output" "$1"
}

@test "the project's Caddyfile passes in every mode" {
  run "$CHECK" /etc/caddy/Caddyfile
  [ "$status" -eq 0 ]
  contains "$output" "stage=local production=render"
  contains "$output" "stage=off production=local"
}

@test "local mode proxies to the server on loopback and keeps sockets over a reload" {
  local proxy
  proxy="$(adapted off local | proxy_of api.example.invalid)"
  [ "$(jq -r '.upstreams[0].dial' <<<"$proxy")" = 127.0.0.1:8080 ]
  [ "$(jq -r '.stream_close_delay' <<<"$proxy")" = 600000000000 ]
}

@test "render mode relays over HTTPS with Render's own host name" {
  local proxy
  proxy="$(adapted local render | proxy_of api.example.invalid)"
  [ "$(jq -r '.upstreams[0].dial' <<<"$proxy")" = render.example.invalid:443 ]
  [ "$(jq -r '.transport.tls | type' <<<"$proxy")" = object ]
  [ "$(jq -r '.headers.request.set.Host[0]' <<<"$proxy")" = render.example.invalid ]
}

# serve: runs the project's Caddyfile, with a stand-in for the game server. Only what this container
# cannot have is changed: a certificate, and so the port. Everything Caddy logs goes to $LOG.
serve() {
  LOG="$BATS_TEST_TMPDIR/caddy.log"
  adapted local off | jq 'del(.apps.tls) | .apps.http.servers
    |= map_values(.listen = ["127.0.0.1:18080"] | .automatic_https = {disable: true})' >"$BATS_TEST_TMPDIR/run.json"
  caddy respond --listen 127.0.0.1:8080 hello >/dev/null 2>&1 3>&- &
  caddy run --config "$BATS_TEST_TMPDIR/run.json" >"$LOG" 2>&1 3>&- &
  curl --silent --output /dev/null --retry 50 --retry-delay 0 --retry-all-errors --retry-max-time 10 \
    http://127.0.0.1:8080/
  curl --silent --output /dev/null --retry 50 --retry-delay 0 --retry-all-errors --retry-max-time 10 \
    http://127.0.0.1:18080/ready
}

# logged <text>: the one line Caddy logged that has it, once it is there.
logged() {
  for _ in {1..50}; do
    if grep -F -- "$1" "$LOG"; then return 0; fi
    sleep 0.1
  done
  echo "never logged: $1" >&2
  return 1
}

# fields: the name of every value in the JSON on standard input.
fields() {
  jq -r 'paths(scalars) | join(">")' | sort | tr '\n' ' '
}

@test "request log: exactly these fields, the path without its query, and no other header" {
  local line
  serve
  curl --silent --header 'Host: api-stage.example.invalid' --user-agent 'ChessGame (Android)' \
    --header 'Authorization: Bearer SECRET-1' --header 'Cookie: session=SECRET-2' --header 'X-Any: SECRET-3' \
    'http://127.0.0.1:18080/games/7?token=SECRET-4&x=1'
  line="$(logged /games/7)"
  [ "$(fields <<<"$line")" = \
    "duration level request>client_ip request>host request>method request>uri size status ts user_agent " ]
  [ "$(jq -c '[.level, .request, .size, .status, .user_agent]' <<<"$line")" = \
    '["info",{"client_ip":"127.0.0.1","method":"GET","host":"api-stage.example.invalid","uri":"/games/7"},5,200,"ChessGame (Android)"]' ]
  [ "$(jq '.ts > 1700000000 and .duration > 0' <<<"$line")" = true ]
  lacks "$(cat "$LOG")" SECRET
}

@test "request log: a request for no site of ours leaves no more than that either" {
  local line
  serve
  curl --silent --header 'Host: other.example.invalid' --header 'Cookie: SECRET-1' 'http://127.0.0.1:18080/scan?q=SECRET-2'
  line="$(logged /scan)"
  [ "$(fields <<<"$line")" = \
    "duration level request>client_ip request>host request>method request>uri size status ts " ]
  lacks "$(cat "$LOG")" SECRET
}

@test "request log: Caddy's own warnings and errors stay whole, once each" {
  serve
  kill %1
  curl --silent --output /dev/null --header 'Host: api-stage.example.invalid' http://127.0.0.1:18080/broken
  logged '"logger":"http.log.error"' >"$BATS_TEST_TMPDIR/error"
  [ "$(wc -l <"$BATS_TEST_TMPDIR/error")" -eq 1 ]
  jq -e '.level == "error" and (.msg | contains("connection refused")) and .status == 502
    and .request.headers and .err_trace' "$BATS_TEST_TMPDIR/error"
  jq -e 'select(.level == "warn") | .logger and .msg' "$LOG" | grep -q true
  # And the request itself is one short line, at the level Caddy gives a failed one.
  [ "$(grep -c '"uri":"/broken"' "$LOG")" -eq 2 ]
  [ "$(grep '"uri":"/broken"' "$LOG" | grep -c '"user_agent"')" -eq 1 ]
}

@test "a site that is off is not served, so no certificate is asked for" {
  lacks "$(adapted local off)" '"api.example.invalid"'
  lacks "$(adapted off local)" api-stage.example.invalid
}

@test "the two sites switch separately" {
  local json
  json="$(adapted local render)"
  [ "$(proxy_of api-stage.example.invalid <<<"$json" | jq -r '.upstreams[0].dial')" = 127.0.0.1:8080 ]
  [ "$(proxy_of api.example.invalid <<<"$json" | jq -r '.upstreams[0].dial')" = render.example.invalid:443 ]
}

@test "the GlobalSign chain is preferred, for old Android" {
  contains "$(adapted local render)" '"preferred_chains":{"root_common_name":["GlobalSign Root CA"]}'
}

@test "the EAB values are placeholders, not values" {
  contains "$(adapted local off)" '"key_id":"{file./run/credentials/caddy.service/gts-eab-kid}"'
  contains "$(adapted local off)" '"mac_key":"{file./run/credentials/caddy.service/gts-eab-hmac}"'
}

@test "Caddy reads the EAB files when it loads, and refuses to load without them" {
  export STAGE_HOST=api-stage.example.invalid PRODUCTION_HOST=api.example.invalid
  export RENDER_HOST=render.example.invalid ACME_CONTACT=contact@example.invalid
  export STAGE_UPSTREAM=local PRODUCTION_UPSTREAM=off
  run caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile
  [ "$status" -ne 0 ]
  contains "$output" "expanding EAB key ID"
  mkdir -p /run/credentials/caddy.service
  echo dummy-kid >/run/credentials/caddy.service/gts-eab-kid
  echo ZHVtbXk >/run/credentials/caddy.service/gts-eab-hmac
  run caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile
  [ "$status" -eq 0 ]
}

@test "the environment file has a value for everything the Caddyfile reads" {
  local name
  while IFS= read -r name; do
    grep -q "^$name=" /etc/caddy/chessgame.env || {
      echo "missing: $name" >&2
      return 1
    }
  done < <(grep -o '{\$[A-Z_]*' /etc/caddy/Caddyfile | tr -d '{$' | sort -u)
}

@test "check: a site with no explicit issuer fails" {
  printf 'a.example.invalid {\n respond ok\n}\n' >"$BAD"
  rejected "a.example.invalid: no explicit issuer"
}

@test "check: a second site without an issuer fails beside a good one" {
  printf 'a.example.invalid {\n tls {\n issuer acme %s\n }\n}\nb.example.invalid {\n respond ok\n}\n' "$GTS" >"$BAD"
  rejected "b.example.invalid: no explicit issuer"
}

@test "check: Let's Encrypt fails" {
  printf 'a.example.invalid {\n tls {\n issuer acme https://acme-v02.api.letsencrypt.org/directory\n }\n}\n' >"$BAD"
  rejected "a.example.invalid: not Google Trust Services"
}

@test "check: the acme issuer without a directory fails, because its default is Let's Encrypt" {
  printf 'a.example.invalid {\n tls {\n issuer acme\n }\n}\n' >"$BAD"
  rejected "a.example.invalid: not Google Trust Services"
}

@test "check: the GTS staging directory fails" {
  printf 'a.example.invalid {\n tls {\n issuer acme https://dv.acme-v02.test-api.pki.goog/directory\n }\n}\n' >"$BAD"
  rejected "a.example.invalid: not Google Trust Services"
}

@test "check: a second issuer beside Google fails" {
  printf 'a.example.invalid {\n tls {\n issuer acme %s\n issuer internal\n }\n}\n' "$GTS" >"$BAD"
  rejected "a.example.invalid: 2 issuers"
}

@test "check: only the global acme_ca option fails, because it is not an explicit issuer" {
  printf '{\n acme_ca %s\n}\na.example.invalid {\n respond ok\n}\n' "$GTS" >"$BAD"
  rejected "a.example.invalid: no explicit issuer"
}

@test "check: a site for any host, or no site at all, fails" {
  printf ':443 {\n respond ok\n}\n' >"$BAD"
  rejected "any host"
  printf '{\n admin off\n}\n' >"$BAD"
  rejected "no site"
}

@test "check: a Caddyfile that does not parse fails" {
  printf 'a.example.invalid {\n nonsense\n}\n' >"$BAD"
  rejected "unrecognized directive"
}
