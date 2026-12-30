# Compute Engine Deployment Design

**Status:** nonbinding analysis and design (`D062`). The owner approved the architecture
("Option B") on 2026-12-16. What binds is recorded in
[`D117`](DECISIONS.md#d117--the-beta-moves-to-one-compute-engine-vm-with-render-as-a-suspended-fallback)
(hosting),
[`D118`](DECISIONS.md#d118--the-apis-certificates-come-only-from-google-trust-services)
(certificates),
[`D119`](DECISIONS.md#d119--the-beta-may-pay-for-one-public-address)
(cost) and
[`D120`](DECISIONS.md#d120--a-release-never-crosses-a-migration-by-itself-and-stage-cannot-reach-production)
(release safety). Where this document and a decision differ, the decision governs.

**The VM was provisioned in the stage role on 2026-12-28 (`M24.8`), and got its first release that day (`M24.9`).**
Render still serves the beta (`D032`) until the cutover task
is done. The work is [`M24`](BACKLOG.md#m24--compute-engine-hosting), and its files are in
`infra/gce/`. Each further step needs
the owner's approval first.

**Method.** The design was made on 2026-12-15 and 2026-12-16 from the repository, a local
health-only run of the server on OpenJDK 25, and vendor documentation. Its facts were checked
again on 2026-12-25 against the code, Render's current documentation, RFC 1034 and RFC 8659,
the Caddy documentation and source, Debian's package list, and the certificate chains that
Render and Supabase serve. *Corrections* at the end lists what that check changed.

**Evidence labels.**

| Label | Meaning |
|---|---|
| **[M]** | Measured, here or as recorded in the repository |
| **[D]** | Published by the vendor or project |
| **[E]** | An estimate: a range, not a measurement |
| **[V]** | Must be proved on the real VM or service before anything relies on it |

**Assumptions.** A small trusted beta, about 20 active players at peak. One serving process
(`RealtimeHub` is in memory, `docs/ARCHITECTURE.md` section 12). `minSdk 22` stays. The owner
already has a domain and controls its DNS.

**Placeholders.** `<domain>` is the owner's domain, `api.<domain>` the production API hostname
and `api-stage.<domain>` the test one. `<project>`, `<bucket>`, `<static-ip>` and
`<acme-contact>` are likewise never written out in this repository.

---

## 1. The design in brief

One `e2-micro` VM in `us-central1` runs Debian 13. Caddy terminates TLS and proxies to the
existing Ktor server, which runs as a hardened systemd service on Debian's OpenJDK 25.
GitHub Actions builds the Gradle distribution and uploads it to Cloud Storage. The VM pulls
approved releases into versioned directories and switches between them with a symlink.
Supabase stays as it is. Render stays as a **suspended** fallback.

```mermaid
flowchart LR
    Phone["Android app"]
    DNS["api.&lt;domain&gt;<br/>A record, CAA pki.goog"]
    subgraph VM["e2-micro, Debian 13"]
        Caddy["Caddy :443 and :80<br/>Google Trust Services only"]
        App["chessgame.service<br/>OpenJDK 25, port 8080"]
        Timers["systemd timers"]
    end
    Supa[("Supabase Free<br/>Auth and PostgreSQL")]
    GCS["Cloud Storage<br/>releases, stage and production channels"]
    SM["Secret Manager<br/>stage and production secrets"]
    GH["GitHub Actions"]
    Render["Render Free<br/>suspended fallback"]
    Phone --> DNS --> Caddy -->|"loopback"| App
    Phone -->|"sign-in"| Supa
    App --> Supa
    GH -->|"upload"| GCS
    Timers -->|"pull, verify"| GCS
    SM --> App
    Caddy -. "failover relay" .-> Render
```

Two rules shape everything else:

- **Stop first.** Only one process may ever serve the production database. In cutover,
  failover and failback alike, the host being retired stops, and is confirmed stopped, before
  the other starts.
- **Google-only certificates.** Android before 7.1.1 does not trust Let's Encrypt's root, and
  the app supports Android 5.1.

### Why this option

| | A: Docker and a proxy | **B: systemd and Caddy** | C: systemd and TLS in Ktor |
|---|---|---|---|
| Source changes | None | None | TLS connector, keystore handling |
| Extra memory beyond the JVM and OS [E] | 95–170 MiB | 25–50 MiB | 5–15 MiB |
| Runtime patches | Rebuild the image | `apt`, automatic | `apt`, automatic |
| Certificate renewal | No restart | No restart | JVM restart or reload code; drops sockets |
| TLS key | Outside the application | Outside the application | Inside the application process |
| Weighted score | 79 | **84** | 75 |

The comparison is closed (`D117`). If B fails validation on memory or CPU, tune it (section
9), then move to `e2-small`. Containers are reconsidered only if B fails because of runtime
drift, and then as Podman, tested on the same VM with B stopped.

---

## 2. What the server needs from a host

Checked against the code on 2026-12-25, and again on 2026-12-26 (`M24.1`).

| Area | Fact |
|---|---|
| Build | `./gradlew -PserverOnly=true :server:distTar` writes `server/build/distributions/server.tar` without the Android SDK: 80 jars, 32,170,496 bytes (30.7 MiB), unpacking to `server/bin` and `server/lib` [M]. Migrations are inside `server/lib/server.jar`, under `db/migration`. |
| Runtime | Built by a JDK 24 toolchain. Starts on OpenJDK 25 in health-only mode [M]. `bin/server` honours `JAVA_HOME` and `JAVA_OPTS` and `exec`s the JVM. |
| Listening | Plain HTTP on `0.0.0.0`, port from `PORT`, default 8080. The bind address is fixed in code, so the firewall must close 8080. |
| Configuration | `DATABASE_URL` (secret), `SUPABASE_URL` (public), `PORT`, and `RENDER_GIT_COMMIT` (optional: names the build in `/health`). Render sets the last one itself; the VM must set it for each release, or section 5.3's health gate cannot pass. |
| Health-only trap | With either of the first two missing or blank, the server starts, serves only `/health`, and answers `200`. The body then says `health-only`. A gate must read the body. |
| `/health` | `ChessGame server is healthy (build <first 7 characters of the commit>)`. Health-only: `ChessGame server is healthy (health-only: DATABASE_URL and SUPABASE_URL are not set) (build <…>)`, whichever of the two is missing. Without a commit, neither has the build part. |
| `/health/database` | `{"status":"ok"}` with `200`, or `{"status":"unavailable"}` with `503`. Not registered in health-only mode. |
| Database | A Hikari pool of 6 with time limits (`D077`), and as many database threads, after Flyway migrates on a pool of its own. Migrations are forward-only and run at every start. The highest is `V16`. The pool had 5 connections until 2026-12-30 (`M24.9`); Supabase's session pooler allows 15 in all on this plan. |
| Supabase route | The session pooler on port 5432 with `sslmode=require` (`D032`, `docs/DEVELOPMENT.md`). |
| Realtime | `/ws`, one process only. A message is a hint, with the opponent's own view of a chess game when it can have one (`D123`); clients read state over HTTPS (`D022`). |
| Logs and disk | Logs to stdout. Writes no files. |
| Client | The APK embeds `CHESS_SERVER_URL` at build time, forbids cleartext in release builds and uses the system trust store with no pinning. |

No application source change is needed. A host-neutral name for the commit variable and a
configurable bind address would be tidier, and are deliberately left out.

---

## 3. The VM

| Item | Choice |
|---|---|
| Machine | `e2-micro`, `us-central1`, 20 GB `pd-standard`, Shielded VM with Secure Boot and vTPM |
| Image | Google's `debian-13` |
| Address | One **regional** static external IPv4, so it survives a rebuild in another zone |
| Network | A dedicated VPC. Ingress: tcp 80 and 443 from anywhere, and tcp 22 only from [IAP's TCP-forwarding range](https://docs.cloud.google.com/iap/docs/using-tcp-forwarding). The host's nftables also drops 8080 on every interface but loopback. |
| Admin access | OS Login through IAP. No project-wide SSH keys and no passwords. |
| Identity | Its own service account, not the default one |
| Java | `openjdk-25-jre-headless` from Debian, with security updates [D] |
| Not installed | Docker, a JDK, Gradle, the Ops Agent. `google-osconfig-agent` is disabled. |

**Updates.** `unattended-upgrades` covers Debian, the JRE and Caddy, whose package origin is
`cloudsmith/caddy/stable` [M, a dry run on 2026-12-27]. The apt timers run in a 03:30–04:30
America/Chicago window, never as a catch-up at boot, with an automatic reboot at 04:15 when one
is needed. The `unattended-upgrades` package installs the kernel hook that creates
`/run/reboot-required` [M]; a real kernel update is still to be seen [V]. dpkg keeps the
project's own Caddyfile (`--force-confold`), because an update that ships a new one would
otherwise be held back. A weekly timer restarts the service with `systemctl try-restart` when an
update has replaced the JRE it is running on. The VM's time zone is America/Chicago, because the
reboot time is local time.

**Memory.** Use zram, which Debian's cloud kernel includes [M], not a swap file: a small standard disk is too slow to swap on. The
service gets `MemoryHigh=550M` and `MemoryMax=650M`, so a runaway JVM is ended before it
starves SSH.

**Logs.** journald only: persistent, 200 MB and 30 days at most. `rsyslog` is off, and Caddy logs one short line for
each request (the runbook, section 2).

### 3.1 The service unit

- `User=chessgame`, `Restart=on-failure`, `RestartSec=5`, `TimeoutStopSec=30`.
- Sandboxing: `NoNewPrivileges`, `ProtectSystem=strict`, `ProtectHome`, `PrivateTmp`,
  `PrivateDevices`, `ProtectKernelTunables`, `ProtectKernelModules`, `ProtectControlGroups`,
  `RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX`, `RestrictNamespaces`,
  `LockPersonality`, `SystemCallArchitectures=native`, an empty `CapabilityBoundingSet=`, and
  `ReadWritePaths=/var/cache/chessgame`. Not `MemoryDenyWriteExecute`: the JIT needs
  executable memory.
- `SuccessExitStatus=143`, because a JVM ends with that code on a normal stop.
  `RestartPreventExitStatus=78`, the start wrapper's refusal (section 5.4), so that it does not
  loop.
- **Install the project's units in `/usr/local/lib/systemd/system`, not
  `/etc/systemd/system`.** `systemctl mask` puts a link in `/etc/systemd/system` and refuses
  when a unit file of that name is already there. The stop-first rule depends on `mask`
  working.

### 3.2 JVM settings

Starting values, kept in `/etc/chessgame/chessgame.env` so they can change without a release:

```bash
JAVA_OPTS="-Xms64m -Xmx256m -XX:+UseSerialGC -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=64m -XX:MaxDirectMemorySize=64m -XX:+ExitOnOutOfMemoryError"
MALLOC_ARENA_MAX=2
PORT=8080
```

- **An explicit heap, never `MaxRAMPercentage`.** On a VM the percentage is of the whole
  machine, and Render's 75% would starve the OS.
- Raise `-Xmx` to 320m only if old-generation use after a full GC passes 60% at peak.
- Raise the metaspace cap if steady use passes 120 MiB. Watch the log for a full code cache.
- Optional experiments during validation, one at a time: `-XX:+UseCompactObjectHeaders`, and a
  per-release class-data archive if it shortens a cold start by 20% or more.

### 3.3 Expected use [E][V]

Of about 970 MiB visible:

| | Idle | 20 players |
|---|---:|---:|
| OS, agents and Caddy | 135–230 MiB | 140–250 MiB |
| ChessGame JVM | 180–240 MiB | 260–380 MiB |
| Free | 500–655 MiB | 340–570 MiB |
| CPU, share of one vCPU | 0.5–2% | 3–10% |

A cold start should take 15–40 s. The sustained CPU allowance is 0.25 vCPU. The only
measurement so far is the health-only server: 90 MiB committed and a 107 MiB working set, on
Windows [M].

### 3.4 Java 25 is three separate changes

| Change | Position |
|---|---|
| VM runtime | OpenJDK 25 |
| Render's Docker runtime stage | To `eclipse-temurin:25-jre-alpine`, as its own tested commit. Temurin 24 no longer gets fixes [D]. It must reach Render before the cutover, so that a failover never lands on an unpatched runtime. In the `Dockerfile` since 2026-12-27 (`M24.7`), and on Render since the owner updated `main` that day. |
| Gradle toolchain and CI | Stay on 24. Deferred. |

---

## 4. TLS and Caddy

### 4.1 Why only Google Trust Services

Let's Encrypt chains to ISRG Root X1, which Android trusts only from 7.1.1. Its cross-sign for
older devices expired on 2024-09-30 [D]. Google Trust Services (GTS) certificates chain to GTS
Root R4, cross-signed by GlobalSign Root CA, which old devices trust. Render's and Supabase's
addresses both serve that chain today, which is why the app works on Android 5.1 [M,
2026-12-25].

Three guards, because Caddy and most tutorials default to Let's Encrypt:

1. **Caddy names GTS as the site's only `issuer`.** An explicit issuer replaces the defaults.
   Caddy's global `acme_ca` option is not documented as removing the Let's Encrypt and ZeroSSL
   fallback, so it is not used as the guard.
2. **CAA records** on `api.<domain>` and `api-stage.<domain>` allow only `pki.goog`. Every CA
   must check them. The owner has already created both.
3. **The real certificate is tested on API 22.** ACME staging certificates chain to test
   roots and prove nothing about old devices, so `api-stage.<domain>` gets a production GTS
   certificate. The staging directory is used only to rehearse renewal.

**Horizon.** The GlobalSign cross-sign expires on 2028-01-28 [M]. After that, devices without
GTS roots will fail against Supabase as well as this server. Raising `minSdk` is a separate
product decision, not part of this work.

### 4.2 Caddy configuration

The file is [`infra/gce/host/etc/caddy/Caddyfile`](../infra/gce/host/etc/caddy/Caddyfile). Its
hostnames and contact come from `/etc/caddy/chessgame.env` on the VM. In outline, for one site:

```caddyfile
{
    email <acme-contact>
    servers {
        timeouts {
            read_header 10s
            idle 2m
        }
        max_header_size 16KB
    }
}

api.<domain> {
    tls {
        issuer acme https://dv.acme-v02.api.pki.goog/directory {
            eab {file./run/credentials/caddy.service/gts-eab-kid} {file./run/credentials/caddy.service/gts-eab-hmac}
            preferred_chains {
                root_common_name "GlobalSign Root CA"
            }
        }
    }
    request_body {
        max_size 1MB
    }
    header {
        Strict-Transport-Security "max-age=31536000"
        -Server
    }
    reverse_proxy 127.0.0.1:8080 {
        stream_close_delay 10m
    }
    log {
        output stderr
    }
}
```

- The external account binding (EAB) key comes from `gcloud publicca
  external-account-keys create`. It works once and expires after 7 days unused [D]. It is
  needed only to register the ACME account, so a rebuilt VM needs a new one. Caddy expands
  `{file...}` placeholders in `eab` when it loads the configuration, and refuses to load without
  the files [M]. So the values come from systemd credentials, never appear in the Caddyfile, and
  must stay on the VM after registration.
- **Each hostname has a mode:** `local` (this VM's server), `render` (the relay, with Render's own
  `Host`) or `off` (not served, no certificate requested). `chessgame-upstream
  <stage|production> <mode>` sets it and reloads Caddy, puts the old mode back if Caddy refuses,
  and refuses `local` for a site that is not the VM's role.
- **`infra/gce/check.sh` inspects the configuration Caddy generates** in every combination of
  modes. It fails unless each site is named by a policy whose only issuer is the GTS directory. A
  site with no explicit issuer fails, and so does one covered only by `acme_ca`.
- `stream_close_delay` keeps game sockets open across a configuration reload [V].
- Port 80 stays open for the HTTP-01 challenge and redirects.
- Nginx with certbot is the documented substitute if Caddy's memory use becomes a problem.

---

## 5. Releases and secrets

### 5.1 Two roles, kept apart

Stage and production have separate secrets, Supabase projects and release channels. The VM
holds one role at a time, recorded in root-owned `/etc/chessgame/role`. **IAM enforces the
role, not the file:** in the stage role the VM's service account cannot read a production
secret. Changing role is an owner-approved step of the cutover: grant the production secret,
revoke the stage one, rewrite the role, fetch credentials again. The commands (`M24.4`):

- **`provision.sh role <stage|production|none>`** changes the access. It revokes first and confirms
  it, so the identity never has both. `none` is for a lost VM (section 7.3). If an access list
  cannot be read, before or after the revoke, it stops and grants nothing.
- **`may-read.sh <role>`** asks Secret Manager as the VM's identity, and answers `may read`,
  `refused`, `no such secret` or `could not check`. The last one proves nothing: an expired login, for
  example, is not a refusal. It never shows the secret.
- **`chessgame-set-role <role>`**, on the VM, refuses unless the server and the release timer are each
  `inactive` or `failed`. A server that systemd is about to start again is neither. It
  deletes the stored `DATABASE_URL`, stops serving the old role's hostname, and fetches the new
  secret. It also clears the new role's `handled` file (section 5.3), so that the next deploy follows
  the channel again. The other role's state stays. It starts nothing.

### 5.2 From commit to VM

1. The owner updates `main` (`D094`) and CI passes. A push that changes Markdown files only has
   no CI run, so its commit cannot be released, to stage or production.
2. `release-gce.yml` builds `distTar` and writes a manifest with the commit, the archive's
   SHA-256 and `highestMigration`: the highest `V<n>` in `database/migrations`, compared **as
   a number**, because `V9` sorts after `V10` as text. The archive itself carries the full
   commit in a file, `COMMIT`, which names the build to the server (section 5.4).
3. It uploads both to `gs://<bucket>/releases/<sha>/` through Workload Identity Federation,
   with no stored key, then writes `channels/stage.json`.
4. `channels/production.json` is written only by a job in the protected `production` GitHub
   environment, which needs the owner's approval on every run. The two channels have separate
   write permissions: Google Cloud accepts only tokens from the release workflow on this
   repository's `main`, and gives each GitHub environment, `stage` and `production`, write access to
   its own channel file. Releases can be added but not replaced. No service account or key is
   involved.
5. On the VM, `chessgame-release.timer` reads its own role's channel every 2 minutes and runs
   `chessgame-deploy`.

The workflow must act only on a push to `main` in this repository. `workflow_run` also fires
for a pull request whose source branch is named `main`, forks included, so the job checks the
event, the repository and that the commit is on `main`. It does nothing unless the repository
variable `GCE_RELEASES_ENABLED` is `true`. The owner set it on 2026-12-28 (`M24.9`), so releases
are on.

How the workflow is built (`M24.5`):

- **Four jobs.** `gate` decides, `build` runs the repository's build without cloud credentials, and
  `stage` or `production` publishes. An automatic run publishes only `main`'s newest commit, and
  only to stage, so running an old CI run again cannot move stage backwards. If a Markdown-only
  commit reaches `main` while a code commit's CI is still running, neither is released
  automatically. The owner accepted that (`D094`): run the workflow by hand for the code commit
  once its CI is green.
- **Production is refused unless its GitHub environment has a required reviewer.** GitHub creates a
  missing environment by itself, with no protection.
- **It calls the storage API, not `gcloud storage cp`,** which needs to list the whole bucket. A
  condition cannot narrow that permission [D].
- **Setup creates the two channels empty, and never replaces one.** The upload carries the condition
  that no such object exists, so Cloud Storage refuses it whatever the lookup said.
- **A channel refuses a lower `highestMigration`** than it has already had, unless the run gives the
  database's highest migration. That number goes into the channel, for the VM (section 5.3). It also
  refuses when the channel's own release can no longer be read, because the bucket deletes one after
  180 days. Publishing that commit to stage adds it again.
- **GitHub settings.** Variables, which everyone can read: `GCE_RELEASES_ENABLED` and
  `GCE_SERVING_ROLE`, the VM's current role. Secrets, masked in the public logs:
  `GCE_WORKLOAD_IDENTITY_PROVIDER`, `GCE_BUCKET`, `GCE_STAGE_HOST` and `GCE_PRODUCTION_HOST`.
- **It waits for the public `/health` only when the VM has the channel's role.** Otherwise no VM will
  serve that release, as in section 6.2 step 1, or for stage after the cutover.

### 5.3 What `chessgame-deploy` does

1. Refuses if the service is masked: a host stopped for failover stays stopped.
2. Downloads the release, verifies its SHA-256, and only then unpacks it into the root-owned
   `/opt/chessgame/releases/<sha>`.
3. Compares `highestMigration` with the role's **schema high-water mark**, the highest
   migration of any release ever started against that role's database. A lower release is
   refused unless `--accept-older-schema` is given after a manual check.
4. Raises the mark **before** starting, so a release that migrates and then fails still counts.
5. Switches `/opt/chessgame/current` atomically and restarts.
6. Within 180 s requires `/health` to name the build without `health-only`, and
   `/health/database` to answer `{"status":"ok"}`.
7. On failure, returns to the previous release **only if its `highestMigration` equals the
   failed release's**. Otherwise it stops the service, records why and exits non-zero. The
   failed release may already have migrated the database, and older code is not tested against
   the new schema. The owner then deploys a fix, or rolls back by hand after confirming that
   the migration was additive.
8. Keeps the last 5 releases, and always the role's current and previous ones.

Details settled when it was written (`M24.3`):

- **"The previous release" is the last one that passed step 6 in this role.** Production never
  rolls back to a release that only stage has run.
- **The timer deals with each release that its channel names once,** whether it proves good or fails.
  Then it leaves the VM alone until the channel names another. Otherwise a rolled-back release would
  restart the server every 2 minutes, and a release chosen by hand would be replaced within 2
  minutes. A release that was skipped this way comes back with a deploy by hand.
- **An offer that the schema mark refuses is not dealt with yet,** nor is one that could not be
  downloaded. The owner can still accept the first, and the timer tries the second again.
- **A server that is not running is an error, never "already installed".** The timer reports it and
  does not start it, because someone may have stopped it on purpose. This includes a server that was
  stopped because its release failed: every timer run reports it until a fix is deployed.
- **A stopped release stays stopped over a reboot.** Step 7 also disables the service, and the next
  good deploy enables it again.
- **If the release it returns to is unhealthy too, that one is left running** and reported. Its
  migrations match, and the likely cause, such as the database being down, lies outside both. The
  same holds when the last good release is deployed again and is unhealthy, but only if its highest
  migration equals the mark. Otherwise it is stopped as in step 7.
- **A channel can carry the owner's override:** `{"commit": "<sha>", "acceptSchema": <n>}`. It
  counts only while the mark is exactly `<n>`, the schema that the owner checked.
- **State** is in `/var/lib/chessgame/<role>/`: `highest-migration`, `deployed`, `previous`, `failed`
  (the last release to fail, forgotten when that same release proves good) and `handled` (the last
  one from the channel that was dealt with).

The mark lives on the VM, one file per role, and a rebuilt VM has none. So the first start
against a production database, and the first start after another host has served it, needs the
mark set from `flyway_schema_history` (a read-only query):

```sql
select max(version::int) from flyway_schema_history where success;
```

`chessgame-set-mark <number>` then sets it for the VM's current role. The script refuses a
production release while the mark is missing, even with the override.

### 5.4 Secrets

Secret Manager holds each role's `DATABASE_URL`. A service fetches the current role's secret at
boot and on demand, and stores it with `systemd-creds encrypt`, bound to the VM's vTPM [V] (the
host key is the fallback). The unit loads it with `LoadCredentialEncrypted=`, and a small
wrapper exports `DATABASE_URL` and `exec`s `bin/server`. No secret is written in plain text or
placed in metadata, logs, GitHub or git, and a restart does not need the Secret Manager API.
The owner enters secret values.

- **The secrets are named `chessgame-stage-database-url` and `chessgame-production-database-url`.**
- **The vTPM binding uses no PCR.** The default is PCR 7, the Secure Boot state, and an update to
  that would make every stored credential unreadable, Caddy's account key included. The fallback
  is `CREDENTIAL_KEY=host` in `/etc/chessgame/host.env`.
- **What the server is given follows the role and the release.** The wrapper, `chessgame-start`,
  sets three variables, and nothing else on the VM holds them:

  | Variable | Source | What stops an old value |
  |---|---|---|
  | `DATABASE_URL` | The stored credential, whose first line names the role it was fetched for | Refused if that is not the VM's role |
  | `SUPABASE_URL` (public) | `/etc/chessgame/supabase-url.<role>`, one file for each role, written by bootstrap | The role chooses the file |
  | `RENDER_GIT_COMMIT` | The `COMMIT` file of the release being started | It is part of the release, so a rollback changes it too |

  With any of them missing or blank, or the role unknown, it refuses to start, with exit code 78.
  It also refuses a release whose highest migration is above the role's mark. `chessgame-deploy`
  raises the mark before every start, so this catches the other starts, such as a reboot between a
  role change and the first deploy.
  So a role change that is only half done leaves the server stopped, not connected to the wrong
  database.

### 5.5 Monitoring

- Uptime checks from three places: `/health` every 5 minutes and `/health/database` every 15, the
  longest period Google offers [D]. An alert 21 days before the certificate expires, a CPU alert,
  all to the owner by email. Production's checks are created at the cutover: before it they would
  keep Render awake. Setup creates the stage checks, but not once a production secret exists, when a
  stage that nobody serves would only raise alerts. `provision.sh uptime stage` creates them on request.
- A project budget with alerts. **A budget is a notification, not a limit:** nothing stops
  spending automatically. Cost is held down by the design (one VM, no load balancer, agents or
  snapshots, a bucket lifecycle rule) and a monthly look at billing by SKU.
- A timer logs available memory, JVM size and zram use every 5 minutes.

### 5.6 Recovery

The steps for this and for sections 6 and 7 are in
[`infra/gce/RUNBOOK.md`](../infra/gce/RUNBOOK.md). The VM holds no canonical data. Recovery is to recreate it from git and Secret Manager,
reattach the static address and deploy the current release: 60 minutes or less, drilled. No
paid snapshots.

---

## 6. Cutover

Two steps, each needing the owner's approval (`M24.10`, `M24.11`).

### 6.1 Hostname first, days earlier

Render is still the only server.

1. Point `api.<domain>`'s A record at the VM, and confirm it before Caddy asks for the certificate.
   Then, in Caddy, relay that hostname to the Render service's `onrender.com` address over HTTPS, sending that address as the `Host`. The VM's
   own JVM still serves only `api-stage.<domain>`, against the stage project.
2. Confirm on API 22 and on the Pixel 7 that `api.<domain>` presents the GTS chain.
3. Build the beta APK with `-PchessServerUrl=https://api.<domain>`.
4. Point the scheduled database probe at `api.<domain>`, read from a GitHub repository
   variable so the hostname is not committed.

Installed apps move to the permanent hostname while nothing about the server changes. This
also proves the relay that failover uses (section 7.2).

### 6.2 The cutover window

1. Freeze `main`. Confirm that Render's deployed commit and the release ready for the VM are
   the same commit, with the same highest migration as the database. Promote that commit to the
   production channel with an approved run; the VM, still in the stage role, ignores it.
2. **Stop Render.** Turn auto-deploy off. Remove `DATABASE_URL` from the service with *Save
   and deploy*, and confirm `/health` says `health-only`. Then suspend the service and confirm
   that its address no longer reaches the application.
3. On the VM, stop the release timer and the stage service, and switch the role to production
   (section 5.1). Set the high-water mark from the database.
4. **Start the promoted release** with `chessgame-deploy`, against the production database.
   Require section 5.3's health gate. Then start the release timer again.
5. Switch `api.<domain>`'s upstream in Caddy from Render to `127.0.0.1:8080`.
6. Delete the stage uptime checks: nothing serves the stage hostname any more.
7. Smoke-test sign-in, a full game and a socket on API 22 and the Pixel 7.
8. Watch for 72 hours.

The beta is unavailable from step 2 to step 5, for some minutes [V]. Apps that still call the
`onrender.com` address stop working at step 2. If the VM will not serve, stop and mask it and
follow section 7.2.

**Why `DATABASE_URL` comes off Render.** Render does not document what a resumed service runs.
With no `DATABASE_URL` in its last deploy, a resume, deliberate or accidental, can only start
a health-only server. It cannot become a second server for the production database, or run
older code against a newer schema.

---

## 7. Failover and failback

### 7.1 Why the hostname cannot simply move to Render

The first design pointed `api.<domain>` at Render with a CNAME. That does not work:

- **A CNAME cannot share its name with a CAA record,** or any other record (RFC 1034, section
  3.6.2).
- **Removing the CAA record removes the protection.** A CA looks for CAA at the name, following
  the alias, and then at the name's parents (RFC 8659, section 3). `<domain>` has no
  restriction there, so Let's Encrypt could issue.
- **Render uses both Let's Encrypt and GTS** for custom domains, offers no choice, and asks for
  CAA records that allow both [D]. A Let's Encrypt certificate locks out Android before 7.1.1.

| Option | Works when the VM is gone | Old Android | Drawback |
|---|---|---|---|
| **1. Relay:** Caddy on the VM proxies to Render | No | **Kept**: same certificate | Needs the VM and Caddy healthy |
| **2. Rebuild the VM,** in another zone if needed | **Yes**, within the region | **Kept**: GTS as before | Up to 60 minutes when it is the first choice, up to 90 when option 3 was tried first |
| **3. A record to Render,** CAA kept | Yes | **Kept if** Render issues through GTS, otherwise no HTTPS at all | Render documents its A address for root domains and tells subdomains to use a CNAME. Must be rehearsed [V]. If it fails on the day, its 30-minute certificate wait comes before the rebuild |
| 4. CNAME to Render, CAA removed | Yes | **Broken whenever** Render picks Let's Encrypt | Gives up `D118` |
| 5. CAA one level up: `api.<label>.<domain>` with the CAA on `<label>.<domain>` | Yes | Kept if Render issues through GTS [V] | A CNAME, as Render documents, is then legal and still Google-only. Changes the hostnames, so it is only cheap before an APK uses them |
| 6. A separate APK for the `onrender.com` address | Yes | Kept: GTS today [M] | Every player must install it, and Android refuses it if its `versionCode` is lower than the installed one's |

**Accepted (`D117`, rule 6): 1 when the VM is up. When it is lost, 3 if its rehearsal passed,
otherwise 2.** Never 4. The relay covers what is most likely to go wrong (a bad release, a JVM
or memory problem) with no DNS change at all. The rebuild is the guaranteed path when the VM is
lost. Option 3 is faster than a rebuild when it works, but only if Render proves it can get a GTS
certificate under the CAA record. When it does not work, it makes the outage longer: **up to 90
minutes, the 30-minute certificate wait and then a rebuild of up to 60**. The rehearsal uses
`api-stage.<domain>` before any APK depends on a hostname, and the owner settles the route from
its result (`M24.9`). If Render rejects the A record but would accept a CNAME, that is the moment
to choose option 5.

### 7.2 Failover A: the VM is up, the application on it is not

1. **Stop the VM's application.** `systemctl disable --now chessgame-release.timer`, then
   `systemctl mask --now chessgame.service`, and stop `chessgame-release.service` in case a deploy
   is running. Confirm the process is gone and nothing answers on 8080. Masked, it stays down through reboots, deploys and JRE restarts.
2. **Check the schema.** Read the highest migration from `flyway_schema_history`. Choose a
   commit whose highest migration equals it: the VM's current one, or an earlier one if that
   release is what failed.
3. **Start Render.** Resume the service, which comes up health-only. Restore `DATABASE_URL`
   with *Save only*, always from the current value in Secret Manager: a failover B may have
   changed the password since. Then deploy the chosen commit by hand from the dashboard, with
   auto-deploy still off.
4. Require Render's own address to pass the health gate for that commit.
5. Switch Caddy's upstream for `api.<domain>` to Render's address and reload.
6. Smoke-test, including an API 22 device.

DNS, the CAA record and the certificate do not change. Render's free instance sleeps when idle
again, and the app already waits for it (`D037`).

### 7.3 Failover B: the VM itself is unusable

1. **Stop the VM and cut it off from the database. Always do both,** because a stopped VM that is
   restarted by accident starts its application and can still connect with its stored password.
   **No other server starts until all of this is done,** in this order:
   - Run `gcloud compute instances stop`, and check whether its status becomes `TERMINATED`.
   - Revoke its identity's access to the production secret (`provision.sh role none`), and wait until
     that identity is refused. An access change usually takes about 2 minutes, but can take 7 or longer [D].
   - Change the database password. If the VM could not be confirmed `TERMINATED`, also restart
     the database, to end open sessions [V].
   - Confirm that the old password is refused and the new one connects, through the same pooler
     address the server uses [V].
   - Put the new value in Secret Manager.
2. Check the schema, as in 7.2 step 2.
3. **If the A-record rehearsal passed:** start Render as in 7.2 steps 3 and 4, **with the new
   password in `DATABASE_URL`,** the value now in Secret Manager. Change `api.<domain>`'s A
   record to the address Render documents. Leave the CAA record alone. Add and verify the custom
   domain in Render. Confirm that the served chain is GTS to GlobalSign before calling it done,
   and test API 22. Remove nothing from the CAA record to make it work.
4. **If it did not pass, or no GTS certificate arrives within 30 minutes** of changing the A
   record: rebuild the VM. If Render was started, stop it first (7.4 step 2), and point the A
   record back at the static address. Then free that address, which only one VM can hold:
   - **Delete the old VM.** That also releases its hold on the address [D].
   - **If it cannot be deleted yet,** detach the address: `gcloud compute instances
     delete-access-config` on the old VM, with the access config name that `instances describe`
     shows. The address stays reserved. Go on only when `gcloud compute addresses list` shows it
     as `RESERVED`, not `IN_USE` [D]. This is a request to Google Cloud, not to the VM, so it
     needs no login there. Google does not document whether it succeeds on a VM that does not
     respond or is being repaired [V].
   - **If it cannot be detached either,** reserve a new static address in the same region and
     point the A record at that instead. The second address costs extra while both exist, so the
     owner approves it first (`D119`). Release the old one once the old VM is gone.

   **Before the rebuilt VM starts, always grant its identity access to the production secret,**
   and wait until it can read it. Render, if it was started, is confirmed stopped by now. If the
   old VM still exists, the new VM uses a different identity and the old one stays revoked.

   Recreate the VM in the production role with the freed or new address, set the high-water mark
   from the database, and deploy.

**Worst-case downtime.** A rebuild chosen at once takes up to 60 minutes. If the Render route is
tried first and fails, allow **up to 90**: the 30-minute certificate wait, then the rebuild of up
to 60. Steps 1 and 2, starting and stopping Render, and the wait for a changed A record to reach
players come on top and are not measured yet [V].

### 7.4 Failback

1. Choose the release the VM will run. Its highest migration must equal the database's.
2. **Stop Render.** Auto-deploy off, `DATABASE_URL` removed with *Save and deploy*, `/health`
   says `health-only`, then suspend and confirm it is down.
3. Read the database's highest migration again, now that nothing can change it. If it no longer
   equals the chosen release's, stop and choose again.
4. **Start the VM's application,** and require the health gate.
   - After failover A: set the high-water mark, then unmask and start the service.
   - After failover B: **starting the VM starts its application,** so never start it while Render
     is running. If the release on its disk is older than the database's schema, rebuild it
     instead (7.3 step 4). Otherwise:
     1. Restore its identity's access to the production secret, which 7.3 step 1 revoked, and
        wait until it can read it. Never sooner: only once Render is confirmed stopped (step 2)
        and the schema check has passed (step 3).
     2. Start the VM, or restart it if it came back by itself, so that it fetches the new
        password at boot. Its stored one no longer connects. If the health gate fails for that
        reason, fetch the secret again (section 5.4) and restart the service. If a failover A
        came first, the service is still masked: unmask and start it.
     3. Set the high-water mark.
5. Switch Caddy's upstream back to `127.0.0.1:8080`, or after failover B point the A record
   back at the VM and confirm that Caddy holds a valid GTS certificate.
6. Smoke-test.
7. Offer the chosen release in the production channel, with an approved run, and only then re-enable
   `chessgame-release.timer`. The channel may still name an older offer.

**Never:** both hosts running, DNS round-robin, or automatic DNS failover. Each splits
`RealtimeHub`, and players stop seeing each other's moves. Any future scheduled job must be
idempotent and take a PostgreSQL lock, so that a mistake here cannot run it twice.

---

## 8. Cost

Rates as published in December 2026 [D].

| Item | Per month |
|---|---:|
| `e2-micro`, 20 GB standard disk, Cloud Storage, Secret Manager, uptime checks | $0, inside the free tier |
| Alert policies | $0. Not charged before September 1, 2027. After that, about $0.35 for the CPU policy; those on uptime checks stay free |
| Static external IPv4 in use | about $3.65 |
| Egress beyond 1 GB | $0 to $0.20 |
| **Total before credits** | **about $3.65 to $3.90** |

Account credits may bring the cash cost to $0 while they last. No domain purchase is needed.
Only one `e2-micro` per billing account is free, so check that no other runs there [V]. A
rebuild that overlaps for a day costs about $0.20. Moving to `e2-small` adds about $12.25 a
month and needs its own approval. So does keeping the CPU alert once Google charges for it, because
the total would pass `D119`'s $3.90; the alternative is to delete that one policy.

A release is deleted from the bucket after 180 days, which keeps it inside the free 5 GB. The VM
keeps its own copy. For a rebuild from an older one, run the release workflow again for that commit.

---

## 9. Validation

One production-intended VM in the **stage** role, against a separate Supabase Free stage project
with synthetic accounts and an APK built for `api-stage.<domain>`. Load comes from outside the
VM.

| Step | What runs | What is recorded |
|---|---|---|
| V0 Baseline, planned for 24 h, ended early by the owner after 11 h 30 min | The bare hardened VM | Memory, CPU and steal, disk |
| V1 Idle, 20 min, extended once to 40 if only the memory trend fails | The server with native memory tracking | JVM and Caddy memory, cold start |
| V2 Load | 20 sockets and 10 games at a move every 5 s for 30 minutes, then twice that for 15, then five times for 2 | Latency per route, move-to-opponent time, GC, swap, steal |
| V3 Recovery | `kill -9`; restart; reboot; a health-only release; a failing release with a newer migration; a manual rollback below the mark; a renewal against the GTS staging directory; a Caddy reload during a game; a real unattended upgrade; the failover stop, then a reboot and a channel change | Time to serve, sockets dropped, no duplicate or lost move |
| V4 Android | API 22 and the Pixel 7 on the **production** GTS certificate: sign-in, a full game, a 4-hour socket, a network change | Served chain, reconnect time |
| V5 Security | External port scan, `systemd-analyze security`, a search for secrets in the journal and metadata, the stage identity refused the production secret, a CAA lookup | Exposure |
| V6 Cost | Billing by SKU after 3–7 days | Anything not predicted |
| V7 Rebuild | Delete and recreate the VM from the runbook | Time to serve |
| V8 Failover routes | The relay to Render, and Render's custom domain by A record with the CAA kept, both on `api-stage.<domain>` and with nothing but handshakes and `/health` | Whether Render verifies the name, which CA issues, and the result on API 22 |

| Area | Gate |
|---|---|
| Memory | Available: at least 440 MiB idle, 300 MiB at 20 players, 200 MiB at twice that. JVM at most 400 MiB at 20 players. No OOM kill, almost no swap-in. |
| CPU | At 20 players, at most half the sustained allowance over 10 minutes. No sustained steal above 10%. Ready within 60 s of start and 3 minutes of boot. |
| Latency, p95 | Warm read 500 ms. Opponent's update 1 s. Reconnect and refresh 10 s. |
| Recovery | Crash to serving in 30 s. Automatic rollback in 5 minutes when migrations match (up to 180 s of waiting for the failed release, then a restart of the good one), never across one. Manual rollback in 5 minutes. A masked service stays down through a reboot and a channel change. Rebuild in 60 minutes. |
| Security | Only 80 and 443 public. SSH only through IAP. No secret outside Secret Manager and the encrypted credential. Exposure score "OK". CAA admits only `pki.goog`. API 22 succeeds. |
| Cost | At most $4.50 a month before credits. No unpredicted item above $0.25. A test alert arrives. |

**How the CPU gate is judged** (the owner, 2026-12-29). By Google's meter, `instance/cpu/usage_time`, because that is what
Google throttles by, with the VM's own count shown beside it. Google's reads 5 to 8 ms a request more. Steal does not show
throttling. The baseline of 2026-12-29 is 23 ms per request by Google's meter and 14.8 ms as the VM counts it. The limit at
20 players, half of 0.25 vCPU, needs about 19 ms by Google's meter. A laptop measures neither, so figures from one are
estimates (`M24.9`).

V8 is a finding, not a gate: either answer decides section 7.3. If memory fails, re-measure
after each of: disabling optional agents, tuning the heap, replacing Caddy with Nginx. Then
move to `e2-small`. If CPU fails, move to `e2-small`.

**Upgrade.** Stop the VM, set the machine type to `e2-small`, start it, then raise `-Xmx` to
about 768m and `MemoryMax` to match. The address does not change. Likely triggers: server-side
analysis or other sustained CPU, or less than 200 MiB available at peak.

---

## 10. Risks

| Risk | Handling |
|---|---|
| Every `e2-micro` figure is an estimate | V0–V2 replace them; JVM values live in the env file |
| Render cannot get a GTS certificate for the A record | V8 finds out early; the rebuild does not depend on it |
| What a resumed Render service runs is undocumented | Its last deploy has no `DATABASE_URL` |
| Whether a suspended service accepts settings or deploys | Unknown [V]; the runbook resumes first |
| `preferred_chains`, and sockets over a Caddy reload | `check.sh` proves they are accepted; V3 and V4 prove the effect |
| vTPM credentials on a Shielded VM | V3; host-key fallback |
| Supabase Free pauses a quiet project after a week | The scheduled probe stays; the stage project may need resuming |
| One VM in one zone | Accepted: rebuild, or Render |
| Username claiming is unverified (`D082`) | Unchanged: trusted players only |

---

## Corrections

What the 2026-12-25 check changed from the design as approved:

- **Failover by CNAME** is replaced by section 7.1's options.
- **The unit files' location.** `mask` would have failed on units in `/etc/systemd/system`.
- **Render loses `DATABASE_URL` before it is suspended,** so an unexpected resume is harmless.
- **The high-water mark** is per role, and is set from the database after a rebuild or a
  failover, because a file on the VM does not know what another host did.
- **A lost VM** is always stopped and cut off from the database before another server starts.
  The approved order assumed a shell on the VM. Cutting it off means revoking its access to the
  secret as well as changing the password, or it would fetch the new one when it came back.
- **A kept `onrender.com` APK** would not install over a newer build: Android refuses a lower
  `versionCode`. It is now a last resort that must be built when needed, not a planned step.
- **EAB values** come from file placeholders. The first sketch used environment variables,
  which contradicted its own rule to use systemd credentials.
- **The release workflow** checks the event and repository, and migration numbers are compared
  as numbers.
- **The domain exists,** so there is no purchase step.
- **The GlobalSign expiry** is confirmed as 2028-01-28.

The 2026-12-26 check (`M24.1`) found nothing in section 2 that changes the design. It made these
facts exact: the archive's size, both `/health` texts, a blank variable counting as missing, the
highest migration, and that the VM must set `RENDER_GIT_COMMIT` itself.

**2026-12-27 (`M24.2`).** The host files settled three points that the design had left open: where
`SUPABASE_URL` and the build name come from (section 5.4), the vTPM binding without PCR 7
(section 5.4), and a mode for each hostname (section 4.2). Caddy's package origin, the
reboot-required hook and zram in the cloud kernel were confirmed. The deploy script (`M24.3`) added
the details at the end of section 5.3's list. The provisioning scripts (`M24.4`) corrected the
database check's period, added the alert prices, and gave the role change its two commands. Their
rehearsal showed that a start outside `chessgame-deploy` could run a release against a database
whose mark was not set; `chessgame-start` now refuses that (section 5.4).

## References

- Repository: `Dockerfile`, `render.yaml`, `server/build.gradle.kts`, `Application.kt`,
  `DatabaseConfig.kt`, `Migrations.kt`, `RealtimeHub.kt`, `.github/workflows/`,
  `docs/DEVELOPMENT.md`.
- Render: [custom domains and CAA](https://render.com/docs/custom-domains),
  [DNS records](https://render.com/docs/configure-other-dns),
  [TLS](https://render.com/docs/tls), [deploys](https://render.com/docs/deploys),
  [environment variables](https://render.com/docs/configure-environment-variables),
  [free instances](https://render.com/docs/free).
- DNS: [RFC 1034](https://www.rfc-editor.org/rfc/rfc1034),
  [RFC 8659](https://www.rfc-editor.org/rfc/rfc8659).
- Certificates: [Google's public CA](https://docs.cloud.google.com/certificate-manager/docs/public-ca-tutorial),
  [Let's Encrypt compatibility](https://letsencrypt.org/docs/certificate-compatibility/),
  [Caddy `tls`](https://caddyserver.com/docs/caddyfile/directives/tls),
  [Caddy `reverse_proxy`](https://caddyserver.com/docs/caddyfile/directives/reverse_proxy).
- Google Cloud: [free tier](https://docs.cloud.google.com/free/docs/free-cloud-features#free-tier-usage-limits),
  [network pricing](https://cloud.google.com/vpc/network-pricing),
  [budgets](https://docs.cloud.google.com/billing/docs/how-to/budgets),
  [OS details](https://docs.cloud.google.com/compute/docs/images/os-details),
  [how long access changes take](https://docs.cloud.google.com/iam/docs/access-change-propagation),
  [static addresses, including unassigning one](https://docs.cloud.google.com/compute/docs/ip-addresses/configure-static-external-ip-address),
  [Workload Identity Federation from GitHub](https://github.com/google-github-actions/auth).
- Host: [Debian `openjdk-25`](https://tracker.debian.org/pkg/openjdk-25),
  [Temurin support](https://adoptium.net/support),
  [systemctl](https://www.freedesktop.org/software/systemd/man/latest/systemctl.html),
  [systemd-creds](https://www.freedesktop.org/software/systemd/man/latest/systemd-creds.html).
