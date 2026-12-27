#!/usr/bin/env bats
# The Caddyfile in every mode, and the check that only Google Trust Services may issue (D118).

load helper

CHECK=/repo/infra/gce/test/check-caddyfile
GTS=https://dv.acme-v02.api.pki.goog/directory

setup() {
  reset_host
  BAD="$BATS_TEST_TMPDIR/Caddyfile"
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
