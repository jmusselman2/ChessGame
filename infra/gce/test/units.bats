#!/usr/bin/env bats
# What the unit files and the host settings must and must not say.

load helper

UNITS=/usr/local/lib/systemd/system
export SYSTEMD_OFFLINE=1

setup() {
  reset_host
  rm -f /etc/systemd/system/chessgame.service
}

@test "chessgame.service can be masked where the project installs it" {
  [ -f "$UNITS/chessgame.service" ]
  systemctl mask chessgame.service
  [ "$(readlink /etc/systemd/system/chessgame.service)" = /dev/null ]
  [ "$(systemctl is-enabled chessgame.service)" = masked ]
}

@test "the same unit in /etc/systemd/system could not be masked" {
  mv "$UNITS/chessgame.service" /etc/systemd/system/
  run systemctl mask chessgame.service
  [ "$status" -ne 0 ]
  contains "$output" "already exists"
}

@test "every project unit is in /usr/local/lib/systemd/system" {
  [ -n "$(find "$HOST$UNITS" -name '*.service')" ]
  [ -z "$(find "$HOST/etc" "$HOST/usr/lib" \( -name '*.service' -o -name '*.timer' \) 2>/dev/null)" ]
}

@test "chessgame.service has the design's settings" {
  local setting
  while IFS= read -r setting; do
    grep -qxF -- "$setting" "$UNITS/chessgame.service" || {
      echo "missing: $setting" >&2
      return 1
    }
  done <<'SETTINGS'
User=chessgame
Restart=on-failure
RestartSec=5
TimeoutStopSec=30
MemoryHigh=550M
MemoryMax=650M
LoadCredentialEncrypted=database-url
NoNewPrivileges=yes
ProtectSystem=strict
ProtectHome=yes
PrivateTmp=yes
PrivateDevices=yes
ProtectKernelTunables=yes
ProtectKernelModules=yes
ProtectControlGroups=yes
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX
RestrictNamespaces=yes
LockPersonality=yes
SystemCallArchitectures=native
CapabilityBoundingSet=
ReadWritePaths=/var/cache/chessgame
SETTINGS
  run ! grep -q '^MemoryDenyWriteExecute' "$UNITS/chessgame.service"
}

@test "a missing secret does not stop a restart from using the stored one" {
  run ! grep -E '^(Requires|BindsTo|Requisite)=.*chessgame-secrets' "$UNITS/chessgame.service"
  grep -q '^Wants=.*chessgame-secrets.service' "$UNITS/chessgame.service"
  grep -q '^After=.*chessgame-secrets.service' "$UNITS/chessgame.service"
}

@test "the JVM settings use an explicit heap" {
  grep -q '^JAVA_OPTS=.*-Xmx256m' /etc/chessgame/chessgame.env
  grep -qx 'MALLOC_ARENA_MAX=2' /etc/chessgame/chessgame.env
  grep -qx 'PORT=8080' /etc/chessgame/chessgame.env
  run ! grep -v '^#' /etc/chessgame/chessgame.env <(grep -rh '^Environment' "$UNITS") -h -e MaxRAMPercentage
}

@test "neither address is in the shared environment file" {
  run ! grep -E 'DATABASE_URL|SUPABASE_URL|RENDER_GIT_COMMIT' <(grep -v '^#' /etc/chessgame/chessgame.env)
}

@test "timers keep to their times" {
  grep -qx 'OnCalendar=\*:0/2' "$UNITS/chessgame-release.timer"
  grep -qx 'OnCalendar=\*:0/5' "$UNITS/chessgame-memory.timer"
  systemd-analyze calendar 'Sun *-*-* 04:25:00 America/Chicago' >/dev/null
  grep -qx 'OnCalendar=Sun \*-\*-\* 04:25:00 America/Chicago' "$UNITS/chessgame-jre-check.timer"
}

@test "apt updates run between 03:30 and 04:15, and never as a catch-up at boot" {
  local timer
  for timer in apt-daily apt-daily-upgrade; do
    local file="$UNITS/$timer.timer.d/chessgame.conf"
    grep -qx 'OnCalendar=' "$file"
    grep -Eqx 'OnCalendar=\*-\*-\* 03:[3-5][0-9]:00 America/Chicago' "$file"
    grep -qx 'RandomizedDelaySec=5m' "$file"
    grep -qx 'Persistent=false' "$file"
  done
}

@test "automatic updates cover Debian and Caddy, and restart the VM at 04:15" {
  apt-config dump >"$BATS_TEST_TMPDIR/apt"
  grep -q 'Origins-Pattern.*origin=Debian,codename=.*label=Debian-Security' "$BATS_TEST_TMPDIR/apt"
  grep -q 'Origins-Pattern.*origin=cloudsmith/caddy/stable' "$BATS_TEST_TMPDIR/apt"
  grep -q '^Unattended-Upgrade::Automatic-Reboot "true";' "$BATS_TEST_TMPDIR/apt"
  grep -q '^Unattended-Upgrade::Automatic-Reboot-Time "04:15";' "$BATS_TEST_TMPDIR/apt"
  grep -q '^APT::Periodic::Unattended-Upgrade "1";' "$BATS_TEST_TMPDIR/apt"
  # Without this, an update that ships a new Caddyfile would be held back, silently.
  grep -qi '^Dpkg::Options:: "--force-confold";' "$BATS_TEST_TMPDIR/apt"
}

@test "8080 is closed except on loopback" {
  nft --check --file /etc/nftables.conf
  grep -q 'iifname != "lo" tcp dport 8080 drop' /etc/nftables.conf
}

@test "the journal is persistent and bounded" {
  local file=/etc/systemd/journald.conf.d/chessgame.conf
  grep -qx 'Storage=persistent' "$file"
  grep -qx 'SystemMaxUse=200M' "$file"
  grep -qx 'MaxRetentionSec=30day' "$file"
}

@test "swap is zram" {
  grep -qx '\[zram0\]' /etc/systemd/zram-generator.conf
  grep -qx 'zram-size = ram / 2' /etc/systemd/zram-generator.conf
}
