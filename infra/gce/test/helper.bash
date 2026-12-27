# Shared by the script tests. They run as root in a throwaway container (check.sh), so they use
# the VM's real paths. Outside commands are replaced by stubs found first in PATH.

bats_require_minimum_version 1.5.0

if [ ! -e /etc/chessgame-check-container ]; then
  echo "These tests write to /etc and /opt. Run them with infra/gce/check.sh." >&2
  exit 1
fi

GCE=/repo/infra/gce
HOST="$GCE/host"
SECRET='postgresql://user:S3CRET-value@db.invalid:5432/postgres?sslmode=require'

# A clean machine with the host files installed, and an empty stub directory first in PATH.
reset_host() {
  rm -rf /etc/chessgame /etc/caddy /etc/credstore.encrypted /opt/chessgame /var/lib/chessgame \
    /run/credentials /run/chessgame
  cp -r "$HOST/etc" "$HOST/usr" /
  # A mount from Windows shows every file as executable, which systemd warns about.
  chmod 0644 /usr/local/lib/systemd/system/*.service /usr/local/lib/systemd/system/*.timer \
    /usr/local/lib/systemd/system/*.d/*
  STUBS="$BATS_TEST_TMPDIR/stubs"
  CALLS="$BATS_TEST_TMPDIR/calls"
  export STUBS CALLS
  mkdir -p "$STUBS"
  : >"$CALLS"
  PATH="$STUBS:$PATH"
}

# stub <command> <bash body>: replaces a command. Every call is recorded in $CALLS.
stub() {
  printf '#!/usr/bin/env bash\necho "%s $*" >>"$CALLS"\n%s\n' "$1" "$2" >"$STUBS/$1"
  chmod +x "$STUBS/$1"
}

contains() {
  [[ "$1" == *"$2"* ]] || {
    printf 'expected to find: %s\nin: %s\n' "$2" "$1" >&2
    return 1
  }
}

lacks() {
  [[ "$1" != *"$2"* ]] || {
    printf 'expected not to find: %s\nin: %s\n' "$2" "$1" >&2
    return 1
  }
}
