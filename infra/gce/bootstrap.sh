#!/usr/bin/env bash
#
# Prepares the VM: packages, the project's files, and its first role (M24; the design, section 3).
# Runs on the VM, as root, from a copy of infra/gce that includes config.env.
#
#   bootstrap.sh [--apply] [--config <file>]
#
# Without --apply it only prints the plan. It can be run again, for example to update the files. It
# then keeps the role, the upstream modes and the settings in chessgame.env and host.env.
#
# It never starts, enables or unmasks the server or its release timer, so a host that was stopped
# for a failover stays stopped (D120). chessgame-deploy starts the server, and the owner enables
# the timer.
set -euo pipefail
umask 022

SCRIPT=bootstrap.sh
GCE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib/config.bash
source "$GCE/lib/config.bash"

while [ "$#" -gt 0 ]; do
  case "$1" in
    --apply) APPLY=true ;;
    --config)
      [ "$#" -gt 1 ] || fail "--config needs a file"
      CONFIG="$2"
      shift
      ;;
    *) fail "usage: bootstrap.sh [--apply] [--config <file>]" ;;
  esac
  shift
done

load_config BUCKET STAGE_HOST PRODUCTION_HOST RENDER_HOST ACME_CONTACT STAGE_SUPABASE_URL \
  PRODUCTION_SUPABASE_URL ROLE
case "$ROLE" in stage | production) ;; *) fail "ROLE must be stage or production" ;; esac

if "$APPLY"; then
  [ "$(id -u)" -eq 0 ] || fail "run it as root"
  # shellcheck source=/dev/null
  (. /etc/os-release && [ "$ID $VERSION_ID" = "debian 13" ]) || fail "this is not Debian 13"
else
  echo "This is the plan; nothing is changed. Values from ${CONFIG##*/}."
fi

# kept <file>: whether the VM already has a file whose values belong to it.
kept() {
  if "$APPLY" && [ -e "$1" ]; then
    echo "  kept: $1"
  else
    return 1
  fi
}

# write <file> <text>
write() {
  echo "  write $1"
  if "$APPLY"; then
    mkdir -p "$(dirname "$1")"
    printf '%s\n' "$2" >"$1"
  fi
}

# set_value <file> <name> <value>: replaces the value of one setting.
set_value() {
  echo "  set $2 in $1"
  if "$APPLY"; then sed -i "s|^$2=.*|$2=$3|" "$1"; fi
}

heading "Packages: Debian's, and Caddy from its own source"
run install -D -m 0644 "$GCE/host/etc/apt/apt.conf.d/52chessgame" /etc/apt/apt.conf.d/52chessgame
run install -D -m 0644 "$GCE/host/etc/apt/sources.list.d/caddy-stable.list" \
  /etc/apt/sources.list.d/caddy-stable.list
run mkdir -p /etc/apt/keyrings
run curl --fail --silent --show-error --location --output /etc/apt/keyrings/caddy-stable.asc \
  https://dl.cloudsmith.io/public/caddy/stable/gpg.key
export DEBIAN_FRONTEND=noninteractive
run apt-get -o DPkg::Lock::Timeout=300 update
# The libtss2 packages are what systemd-creds needs to use the vTPM.
run apt-get -o DPkg::Lock::Timeout=300 install --yes --no-install-recommends \
  caddy curl jq nftables openjdk-25-jre-headless systemd-zram-generator unattended-upgrades \
  libtss2-esys-3.0.2-0t64 libtss2-mu-4.0.1-0t64 libtss2-rc0t64 libtss2-tcti-device0t64

heading "The machine"
run timedatectl set-timezone America/Chicago
if ! "$APPLY" || ! getent passwd chessgame >/dev/null; then
  run useradd --system --no-create-home --shell /usr/sbin/nologin chessgame
fi
if ! "$APPLY" || systemctl cat google-osconfig-agent.service >/dev/null 2>&1; then
  run systemctl disable --now google-osconfig-agent.service
fi

heading "The project's files"
while IFS= read -r -d '' file; do
  target="${file#"$GCE/host"}"
  mode=0644
  case "$target" in
    /usr/local/lib/chessgame/* | /usr/local/sbin/*) mode=0755 ;;
    /etc/chessgame/*.env | /etc/caddy/chessgame.env) if kept "$target"; then continue; fi ;;
  esac
  run install -D -m "$mode" "$file" "$target"
done < <(find "$GCE/host" -type f -print0 | sort -z)
for file in "$GCE"/bin/*; do
  run install -D -m 0755 "$file" "/usr/local/sbin/${file##*/}"
done

heading "This VM's values"
write /etc/chessgame/supabase-url.stage "$STAGE_SUPABASE_URL"
write /etc/chessgame/supabase-url.production "$PRODUCTION_SUPABASE_URL"
set_value /etc/chessgame/host.env RELEASE_BUCKET "$BUCKET"
set_value /etc/caddy/chessgame.env ACME_CONTACT "$ACME_CONTACT"
set_value /etc/caddy/chessgame.env STAGE_HOST "$STAGE_HOST"
set_value /etc/caddy/chessgame.env PRODUCTION_HOST "$PRODUCTION_HOST"
set_value /etc/caddy/chessgame.env RENDER_HOST "$RENDER_HOST"
if kept /etc/chessgame/role; then
  echo "  its role is $(cat /etc/chessgame/role); only chessgame-set-role changes it"
else
  write /etc/chessgame/role "$ROLE"
fi

heading "Services, but not the server or its release timer"
run systemctl daemon-reload
run systemctl enable chessgame-secrets.service
run systemctl enable --now nftables.service chessgame-memory.timer chessgame-jre-check.timer
run systemctl reload nftables.service
run systemctl restart systemd-journald.service apt-daily.timer apt-daily-upgrade.timer
if ! "$APPLY" || systemctl cat dev-zram0.swap >/dev/null 2>&1; then
  run systemctl start dev-zram0.swap
else
  echo "  zram is not available yet; it starts at the next boot"
fi
run systemctl enable caddy.service
run systemctl reload-or-restart caddy.service

heading "Next, by the owner: chessgame-set-eab, then the runbook's first release"
