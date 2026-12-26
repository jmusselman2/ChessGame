# Debian 13, the VM's distribution, with what check.sh needs to verify units and run the
# script tests. The base is pinned; the packages are Debian 13's current ones, as on the VM.
FROM debian:13.8-slim@sha256:faa19aad47c2bab02ff384beff2e98af8a452d6a089015a639b502e123d48979
RUN apt-get update \
    && apt-get install --yes --no-install-recommends bats systemd \
    && rm -rf /var/lib/apt/lists/*
