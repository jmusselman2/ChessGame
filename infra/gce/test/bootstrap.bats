#!/usr/bin/env bats
# bootstrap.sh, and the two commands the owner uses on the VM after it.

load helper

BOOTSTRAP="$GCE/bootstrap.sh"
SBIN=/usr/local/sbin

setup() {
  reset_host
  # A machine with nothing of the project's on it yet.
  rm -rf /etc/chessgame /etc/caddy /etc/nftables.conf /etc/apt/apt.conf.d/52chessgame \
    /etc/apt/sources.list.d/caddy-stable.list /usr/local/lib/chessgame /usr/local/sbin/* \
    /usr/local/lib/systemd /etc/systemd/zram-generator.conf
  if ! getent passwd chessgame >/dev/null; then useradd --system --no-create-home chessgame; fi
  CONFIG="$BATS_TEST_TMPDIR/config.env"
  sed -e 's/<bucket>/my-bucket/; s/<domain>/example.invalid/; s/<service>/render/' \
    -e 's/<acme-contact>/acme@example.invalid/; s/<stage-project>/stage/' \
    -e 's/<production-project>/production/; s/<[a-z-]*>/unused/' \
    "$GCE/config.example.env" >"$CONFIG"
  STATE="$BATS_TEST_TMPDIR/state"
  export STATE
  mkdir -p "$STATE"
  echo disabled >"$STATE/chessgame.service"
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl '
    case "$1" in
      is-enabled) cat "$STATE/$2" 2>/dev/null || echo enabled ;;
      is-active)
        state="$(cat "$STATE/active-${@: -1}" 2>/dev/null || echo inactive)"
        [[ " $* " == *" --quiet "* ]] || echo "$state"
        [ "$state" = active ] ;;
    esac'
  stub apt-get ''
  stub timedatectl ''
  stub useradd ''
  # shellcheck disable=SC2016 # expanded by the stub
  stub curl 'while [ "$1" != --output ]; do shift; done; echo key >"$2"'
}

bootstrap() {
  "$BOOTSTRAP" --apply --config "$CONFIG"
}

@test "by default it prints its plan and changes nothing" {
  run "$BOOTSTRAP"
  [ "$status" -eq 0 ]
  contains "$output" "plan"
  [ ! -s "$CALLS" ]
  [ ! -e /etc/chessgame ]
}

@test "applying needs a config.env with every value it uses filled in" {
  run "$BOOTSTRAP" --apply --config "$GCE/config.example.env"
  [ "$status" -ne 0 ]
  [ ! -s "$CALLS" ]
  [ ! -e /etc/chessgame ]
}

@test "it installs the packages, the vTPM libraries included, and the project's files" {
  bootstrap
  local package
  for package in caddy jq curl nftables openjdk-25-jre-headless systemd-zram-generator \
    unattended-upgrades libtss2-esys-3.0.2-0t64 libtss2-mu-4.0.1-0t64 libtss2-rc0t64 \
    libtss2-tcti-device0t64; do
    contains "$(grep '^apt-get .*install' "$CALLS")" " $package"
  done
  [ -f /usr/local/lib/systemd/system/chessgame.service ]
  [ "$(stat -c %a /usr/local/lib/systemd/system/chessgame.service)" = 644 ]
  [ -x "$SBIN/chessgame-deploy" ]
  [ -x /usr/local/lib/chessgame/chessgame-start ]
  [ -f /etc/apt/apt.conf.d/52chessgame ]
}

@test "it fills in the role, both Supabase addresses, the bucket and Caddy's values" {
  bootstrap
  [ "$(cat /etc/chessgame/role)" = stage ]
  [ "$(cat /etc/chessgame/supabase-url.stage)" = https://stage.supabase.co ]
  [ "$(cat /etc/chessgame/supabase-url.production)" = https://production.supabase.co ]
  grep -qx RELEASE_BUCKET=my-bucket /etc/chessgame/host.env
  grep -qx STAGE_HOST=api-stage.example.invalid /etc/caddy/chessgame.env
  grep -qx PRODUCTION_HOST=api.example.invalid /etc/caddy/chessgame.env
  grep -qx RENDER_HOST=render.onrender.com /etc/caddy/chessgame.env
  grep -qx ACME_CONTACT=acme@example.invalid /etc/caddy/chessgame.env
  grep -qx PRODUCTION_UPSTREAM=off /etc/caddy/chessgame.env
  run ! grep -r '<' /etc/chessgame/host.env /etc/caddy/chessgame.env
}

@test "it sets the time zone and disables Google's configuration agent" {
  bootstrap
  contains "$(cat "$CALLS")" "timedatectl set-timezone America/Chicago"
  contains "$(cat "$CALLS")" "systemctl disable --now google-osconfig-agent.service"
}

# neither_started: nothing unmasked, started or enabled the server or its release timer.
neither_started() {
  run ! grep -E '^systemctl .*unmask' "$CALLS"
  run ! grep -E '^systemctl .*(start|enable|restart).*chessgame(-release)?\.(service|timer)' "$CALLS"
}

@test "it never starts or enables the server or the release timer: that is chessgame-deploy's and the owner's" {
  bootstrap
  neither_started
}

@test "running it again on a host stopped for a failover leaves it stopped" {
  bootstrap
  echo masked >"$STATE/chessgame.service"
  mkdir -p /etc/systemd/system
  ln -sf /dev/null /etc/systemd/system/chessgame.service
  : >"$CALLS"
  bootstrap
  neither_started
  [ "$(readlink /etc/systemd/system/chessgame.service)" = /dev/null ]
}

@test "running it again keeps the role, the upstream modes and the settings changed on the VM" {
  bootstrap
  echo production >/etc/chessgame/role
  sed -i 's/^PRODUCTION_UPSTREAM=.*/PRODUCTION_UPSTREAM=render/' /etc/caddy/chessgame.env
  sed -i 's/^CREDENTIAL_KEY=.*/CREDENTIAL_KEY=host/' /etc/chessgame/host.env
  sed -i 's/-Xmx256m/-Xmx320m/' /etc/chessgame/chessgame.env
  run bootstrap
  [ "$status" -eq 0 ]
  contains "$output" chessgame-set-role
  [ "$(cat /etc/chessgame/role)" = production ]
  grep -qx PRODUCTION_UPSTREAM=render /etc/caddy/chessgame.env
  grep -qx CREDENTIAL_KEY=host /etc/chessgame/host.env
  grep -q -- -Xmx320m /etc/chessgame/chessgame.env
}

@test "a machine that is not Debian 13 is refused" {
  sed 's/^VERSION_ID=.*/VERSION_ID="12"/' /etc/os-release >"$BATS_TEST_TMPDIR/os"
  cp /etc/os-release "$BATS_TEST_TMPDIR/real"
  cp "$BATS_TEST_TMPDIR/os" /etc/os-release
  run bootstrap
  cp "$BATS_TEST_TMPDIR/real" /etc/os-release
  [ "$status" -ne 0 ]
  [ ! -s "$CALLS" ]
}

# --- chessgame-set-role ---

@test "set-role: drops the old secret, stops serving the old hostname, and fetches the new one" {
  bootstrap
  mkdir -p /etc/credstore.encrypted
  echo old >/etc/credstore.encrypted/database-url
  sed -i 's/^STAGE_UPSTREAM=.*/STAGE_UPSTREAM=local/' /etc/caddy/chessgame.env
  "$SBIN/chessgame-set-role" production
  [ "$(cat /etc/chessgame/role)" = production ]
  [ ! -e /etc/credstore.encrypted/database-url ]
  grep -qx STAGE_UPSTREAM=off /etc/caddy/chessgame.env
  contains "$(cat "$CALLS")" "systemctl restart chessgame-secrets.service"
  neither_started
}

@test "set-role: the new role follows its channel again, and the other role's state is kept" {
  local role
  bootstrap
  for role in stage production; do
    mkdir -p "/var/lib/chessgame/$role"
    echo 16 >"/var/lib/chessgame/$role/highest-migration"
    echo "$role-release" >"/var/lib/chessgame/$role/deployed"
    echo "$role-release" >"/var/lib/chessgame/$role/handled"
  done
  "$SBIN/chessgame-set-role" production
  [ ! -e /var/lib/chessgame/production/handled ]
  [ "$(cat /var/lib/chessgame/production/highest-migration)" = 16 ]
  [ "$(cat /var/lib/chessgame/production/deployed)" = production-release ]
  [ "$(cat /var/lib/chessgame/stage/handled)" = stage-release ]
  [ "$(cat /var/lib/chessgame/stage/deployed)" = stage-release ]
}

@test "set-role: a refused change clears nothing" {
  bootstrap
  mkdir -p /var/lib/chessgame/production
  echo release >/var/lib/chessgame/production/handled
  echo active >"$STATE/active-chessgame.service"
  run "$SBIN/chessgame-set-role" production
  [ "$status" -ne 0 ]
  [ -e /var/lib/chessgame/production/handled ]
}

@test "set-role: refused unless the server and the release timer have both stopped" {
  local unit state
  bootstrap
  mkdir -p /etc/credstore.encrypted
  echo old >/etc/credstore.encrypted/database-url
  # A server that systemd is about to start again is "activating", not "active".
  for unit in chessgame.service chessgame-release.timer; do
    for state in active activating deactivating reloading ""; do
      echo "$state" >"$STATE/active-$unit"
      run "$SBIN/chessgame-set-role" production
      [ "$status" -ne 0 ]
      contains "$output" "$unit"
      [ "$(cat /etc/chessgame/role)" = stage ]
      [ "$(cat /etc/credstore.encrypted/database-url)" = old ]
    done
    rm "$STATE/active-$unit"
  done
}

@test "set-role: a server that has stopped or failed does not prevent it" {
  bootstrap
  echo inactive >"$STATE/active-chessgame.service"
  echo inactive >"$STATE/active-chessgame-release.timer"
  "$SBIN/chessgame-set-role" production
  echo failed >"$STATE/active-chessgame.service"
  "$SBIN/chessgame-set-role" stage
  [ "$(cat /etc/chessgame/role)" = stage ]
}

@test "set-role: refused for an unknown role" {
  bootstrap
  run "$SBIN/chessgame-set-role" testing
  [ "$status" -ne 0 ]
  [ "$(cat /etc/chessgame/role)" = stage ]
}

@test "set-role: a failed fetch is reported, and the old value is already gone" {
  bootstrap
  mkdir -p /etc/credstore.encrypted
  echo old >/etc/credstore.encrypted/database-url
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl 'case "$1" in is-active) echo inactive; exit 3 ;; restart) exit 1 ;; esac'
  run "$SBIN/chessgame-set-role" production
  [ "$status" -ne 0 ]
  contains "$output" "not start"
  [ ! -e /etc/credstore.encrypted/database-url ]
}

# --- chessgame-set-eab ---

@test "set-eab: stores the certificate account's key encrypted, and shows none of it" {
  bootstrap
  sed -i 's/^CREDENTIAL_KEY=.*/CREDENTIAL_KEY=host/' /etc/chessgame/host.env
  run "$SBIN/chessgame-set-eab" <<<$'the-KEYID\nthe-HMAC'
  [ "$status" -eq 0 ]
  lacks "$output" the-KEYID
  lacks "$output" the-HMAC
  lacks "$(cat "$CALLS")" the-HMAC
  local store=/etc/credstore.encrypted
  [ "$(systemd-creds decrypt --name=gts-eab-kid "$store/gts-eab-kid" -)" = the-KEYID ]
  [ "$(systemd-creds decrypt --name=gts-eab-hmac "$store/gts-eab-hmac" -)" = the-HMAC ]
  contains "$(cat "$CALLS")" "systemctl restart caddy.service"
}

@test "set-eab: a blank value is refused and stores nothing" {
  bootstrap
  run "$SBIN/chessgame-set-eab" <<<$'the-KEYID\n'
  [ "$status" -ne 0 ]
  [ ! -e /etc/credstore.encrypted/gts-eab-kid ]
}

@test "zram that cannot start yet does not stop the bootstrap" {
  # shellcheck disable=SC2016 # expanded by the stub
  stub systemctl 'case "$*" in "cat dev-zram0.swap" | "start dev-zram0.swap") exit 1 ;; esac'
  run bootstrap
  [ "$status" -eq 0 ]
  contains "$output" "next boot"
  contains "$(cat "$CALLS")" "reload-or-restart caddy.service"
}
