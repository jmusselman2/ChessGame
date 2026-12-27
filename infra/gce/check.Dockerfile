# Debian 13, the VM's distribution, with what check.sh needs to verify units, read Caddyfiles and
# run the script tests. The bases are pinned; the packages are Debian 13's current ones, as on
# the VM.
FROM caddy:2.11.9-alpine@sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0 AS caddy

FROM debian:13.8-slim@sha256:faa19aad47c2bab02ff384beff2e98af8a452d6a089015a639b502e123d48979
RUN apt-get update \
    && apt-get install --yes --no-install-recommends \
        bats curl jq nftables systemd unattended-upgrades \
    && rm -rf /var/lib/apt/lists/*
COPY --from=caddy /usr/bin/caddy /usr/bin/caddy
# The script tests write to the VM's real paths. They refuse to run where this file is missing.
RUN touch /etc/chessgame-check-container
