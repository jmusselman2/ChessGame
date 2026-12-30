# Compute Engine Runbook

**Status:** sections 1 and 2 were followed on 2026-12-28 (`M24.8`), and so was section 3 (`M24.9`),
except that CI's run on `main` started the release, not a run by hand. Section 4 is in progress. The
later ones have not been tried yet. Render still serves the beta. Every section
needs the owner's approval first (`D117`, rule 8), except checking what is running, and on stage what
*Diagnose the running server* lists. The design and its reasons are in
[`docs/COMPUTE-ENGINE-DEPLOYMENT.md`](../../docs/COMPUTE-ENGINE-DEPLOYMENT.md).

## Before anything

**Two rules, always.**

1. **Stop first.** The old server is stopped, and confirmed stopped, before another one starts
   against the same database. If a step cannot confirm it, do not go on.
2. **Never change the CAA records, and never use Let's Encrypt** (`D118`).

If a step does not show what it should, stop there and leave things as they are. A stopped beta is
safe. Two servers are not.

**How to read a step.** Each one starts with who does it and where.

| Mark | Meaning |
|---|---|
| **Owner** | Only the owner: secret values, approvals, DNS, Render, GitHub settings, APK signing |
| **Either** | The owner, or Claude with approval for this section |
| `laptop` | Git Bash in the repository's root, signed in with `gcloud auth login` as the project's owner |
| `VM` | A shell on the VM (below) |

**Placeholders.** `<project>`, `<bucket>`, `<domain>`, `<static-ip>` and the others are the design's.
Real values are in the git-ignored `infra/gce/config.env`. Never paste one into a commit, an issue or
a chat.

**A shell on the VM** (`laptop`). Everything on the VM below runs as root:

```bash
gcloud compute ssh chessgame --zone=us-central1-a --tunnel-through-iap --project=<project>
sudo -i
```

On Windows this opens a PuTTY window, where a right-click pastes.

**What is running now** (`VM`):

```bash
cat /etc/chessgame/role                                 # stage or production
systemctl is-enabled chessgame.service                  # masked = stopped for a failover
pgrep -u chessgame java || echo "no server process"
curl -s -m 5 http://127.0.0.1:8080/health; echo         # names the build
chessgame-upstream                                      # where Caddy sends each hostname
systemctl list-timers 'chessgame-*' --no-pager
```

**The schema check.** In the SQL editor of the *right* Supabase project. It changes nothing:

```sql
select max(version::int) from flyway_schema_history where success;
```

A commit's own highest migration (`laptop`):

```bash
git ls-tree --name-only <commit> database/migrations/ | sed -E 's/.*V([0-9]+)__.*/\1/' | sort -n | tail -1
```

**The health gate.** Used after every start. It passes only when all three hold:

- `/health` answers `ChessGame server is healthy (build <first 7 characters of the commit>)`;
- that text does not say `health-only`;
- `/health/database` answers `{"status":"ok"}`.

**Entering a secret** (Owner, `laptop`). Run the command, paste the value, press Enter, then Ctrl+D:

```bash
gcloud secrets versions add <secret-name> --data-file=- --project=<project>
```

The two names are `chessgame-stage-database-url` and `chessgame-production-database-url`. The value is
the **session pooler** address on port 5432, with the password and `?sslmode=require`. A symbol in the
password must be percent-encoded.

**The access check** (`laptop`). It asks Secret Manager as the VM's identity, and never shows the
secret:

```bash
infra/gce/may-read.sh <role>
```

| Answer | Meaning |
|---|---|
| `may read` | The VM can fetch that role's secret |
| `refused` | It cannot. After a change of access, this can take 7 minutes or more to appear |
| `no such secret` | The secret has not been created. Expected for production until section 6 |
| `could not check` | **Stop.** It says nothing about the access. The message above it says why, such as an expired login. Fix that and check again |

---

## Diagnose the running server

**Either,** `VM`. Debian's small `jattach` package, which `bootstrap.sh` installs, sends the server the
commands that `jcmd` would: the JRE has no `jcmd`. Nothing here restarts the server.

**On stage,** the owner approved these on 2026-12-30, without asking each time and until they say otherwise:
`VM.version`, `VM.flags`, `Thread.print`, `GC.heap_info`, `GC.class_histogram`, `Compiler.queue`,
`Compiler.codecache`, and JFR recordings of up to 5 minutes and 50 MB. **Ask the owner first** for a heap
dump, any restart, any JVM setting change (native memory tracking included), and any use on production.

There must be exactly one PID, and the same one afterwards:

```bash
PID="$(pgrep -u chessgame java)"; echo "$PID"
sudo jattach "$PID" jcmd VM.version
```

**A thread dump,** what every thread is doing now. For something stuck, take two or three a few seconds apart:

```bash
sudo jattach "$PID" jcmd Thread.print
```

**A class histogram,** which objects fill the heap. It pauses the server briefly for a full garbage
collection, so don't take one during a measurement:

```bash
sudo jattach "$PID" jcmd GC.class_histogram | head -40
```

**A JFR recording,** what the server spent its time on. Three rules first:

- **Always turn off `InitialEnvironmentVariable`,** as below. A recording can otherwise contain
  `DATABASE_URL` and its password.
- **Treat every recording as sensitive** all the same. Never commit, attach or share one, and delete every
  copy when you are done.
- **Never record during a run that judges the CPU gate** (V2). Recording uses CPU itself.

1. `VM`. Check memory first. Go on only if at least 250 MiB is `available`:

   ```bash
   free -m
   ```

2. `VM`. Record. `duration` is at most `5m`, and `maxsize` at most `50m`:

   ```bash
   sudo jattach "$PID" jcmd "JFR.start name=diagnosis settings=profile duration=60s maxsize=50m filename=/var/cache/chessgame/diagnosis.jfr jdk.InitialEnvironmentVariable#enabled=false"
   sudo jattach "$PID" jcmd JFR.check
   ```

   It is finished when `JFR.check` no longer lists it.
3. `laptop`. Download it outside the repository, and open it with a JDK's `jfr` or JDK Mission Control:

   ```bash
   D="$(mktemp -d)"; cd "$D"
   gcloud compute scp --tunnel-through-iap --zone=us-central1-a --project=<project> chessgame:/var/cache/chessgame/diagnosis.jfr .
   jfr summary diagnosis.jfr | grep InitialEnvironmentVariable
   ```

   *Expect:* a count of 0. If it is not, delete every copy and tell the owner.
4. Delete every copy: `sudo rm /var/cache/chessgame/diagnosis.jfr` on the `VM`, and the folder `$D` on the
   `laptop`.

---

## 1. Provisioning (`M24.8`)

1. **Owner,** Google Cloud console. Create a project, link a billing account, and check that no other
   `e2-micro` runs on that account: only one is free.
2. **Owner,** Supabase dashboard. Create a second Free project for stage. Turn anonymous sign-ins on:
   Authentication, Sign In / Providers. It must never hold beta data.
3. **Owner,** `laptop`. Create the settings file and fill in every placeholder:

   ```bash
   cp infra/gce/config.example.env infra/gce/config.env
   git status --short infra/gce
   ```

   *Expect:* the second command prints nothing, because git ignores the file.
4. **Either,** `laptop`. Print the plan with the real values. The owner reads it before going on:

   ```bash
   infra/gce/provision.sh --config infra/gce/config.env
   ```

   *Expect:* the resources and billable items in the design, and a total of about $3.65 to $3.90.
5. **Owner approves,** then **Either,** `laptop`. `gcloud` needs its beta commands for the email
   channel:

   ```bash
   gcloud components install beta
   infra/gce/provision.sh --apply
   ```

   *Expect:* no error. Running it again prints `exists:` for each resource. **An alert is expected:**
   nothing answers at the stage hostname yet, so `chessgame uptime` sends an email and stays open
   until the first release runs (section 3).
6. **Owner.** Enter the stage database address as `chessgame-stage-database-url`.
7. **Owner,** `laptop`. Allow yourself to act as the VM's identity. Section 7 needs it to prove that
   the VM has lost its access:

   ```bash
   gcloud iam service-accounts add-iam-policy-binding \
     chessgame-vm@<project>.iam.gserviceaccount.com --member=user:<your-account> \
     --role=roles/iam.serviceAccountTokenCreator --project=<project>
   ```

   Then make the access check, after a few minutes:

   ```bash
   infra/gce/may-read.sh stage
   infra/gce/may-read.sh production
   ```

   *Expect:* `stage: may read`, and `production: no such secret`.

8. **Owner,** DNS. Read `<static-ip>` (`gcloud compute addresses list --project=<project>`) and add an
   **A record for `api-stage.<domain>`**. Do not add one for `api.<domain>` yet. Confirm that both CAA
   records exist and name only Google:

   ```bash
   curl -s "https://dns.google/resolve?name=api-stage.<domain>&type=CAA"
   curl -s "https://dns.google/resolve?name=api.<domain>&type=CAA"
   curl -s "https://dns.google/resolve?name=api-stage.<domain>&type=A"
   ```

   *Expect:* `0 issue "pki.goog"` twice and nothing else, then `<static-ip>`.
9. **Owner,** email. The console has no test button for an email channel. The alert that step 5 expects
   is the test: it comes within about 20 minutes. *Expect:* an email about `chessgame uptime` arrives.

## 2. Bootstrap (`M24.8`)

1. **Either,** `laptop`. Copy the files, with `config.env`, and start a shell:

   ```bash
   gcloud compute scp --recurse --tunnel-through-iap --zone=us-central1-a --project=<project> \
     infra/gce chessgame:.
   ```

   The target is the home folder itself, and the files land in `gce` there. On Windows `gcloud` copies
   with PuTTY's `pscp`, which knows neither `~` nor a new folder name.

2. **Either,** `VM`. Read the plan, then apply it. It runs through `bash`, because a copy from Windows
   is not marked as executable:

   ```bash
   cd /home/*/gce && bash bootstrap.sh --config config.env
   bash bootstrap.sh --apply
   ```

   *Expect:* it ends with "Next, by the owner". The server and `chessgame-release.timer` are not
   started. `swapon --show` lists `/dev/zram0`, or does after a restart.
3. **Either,** `VM`. Fetch the stage secret:

   ```bash
   systemctl restart chessgame-secrets.service && journalctl -u chessgame-secrets.service -n 3 -o cat
   ```

   *Expect:* `stored chessgame-stage-database-url`. If it says the vTPM cannot be used, follow the
   comment on `CREDENTIAL_KEY` in `/etc/chessgame/host.env`, and record it.
4. **Owner,** `laptop`, then `VM`. Create the certificate account's key and store it within 7 days. The
   second command asks for `keyId` first and then `b64MacKey`, and shows neither:

   ```bash
   gcloud publicca external-account-keys create --project=<project>   # laptop
   chessgame-set-eab                                                  # VM
   ```

5. **Either,** `VM`. Serve the stage hostname, which requests its certificate:

   ```bash
   chessgame-upstream stage local
   journalctl -u caddy.service -f        # until "certificate obtained successfully"
   ```

6. **Either,** `laptop`. Check the chain, and what answers from outside:

   ```bash
   openssl s_client -connect api-stage.<domain>:443 -servername api-stage.<domain> -showcerts </dev/null 2>/dev/null | grep -E ' s:| i:'
   for port in 22 80 443 8080; do timeout 5 bash -c "</dev/tcp/<static-ip>/$port" 2>/dev/null && echo "$port open" || echo "$port closed"; done
   ```

   *Expect:* every issuer is `Google Trust Services`, and the last one is `GlobalSign Root CA`. Only 80
   and 443 are open.
7. **Owner,** GitHub, Settings. **In this order,** so that nothing can publish without protection:
   1. Environments: create `production`, with yourself as required reviewer and deployment branch
      `main`. Create `stage`, with deployment branch `main`.
   2. Secrets and variables, Actions, Secrets: `GCE_BUCKET`, `GCE_STAGE_HOST`, `GCE_PRODUCTION_HOST`,
      and `GCE_WORKLOAD_IDENTITY_PROVIDER`, which is
      `projects/<project-number>/locations/global/workloadIdentityPools/github/providers/github`.
   3. Variables: `GCE_SERVING_ROLE` = `stage`. Leave `GCE_RELEASES_ENABLED` unset until section 3.

**The guest agent's add-ons are off.** Google's guest agent stays, with its automatic updates, but its two
add-ons, `guest_telemetry` and `mwlid_extension`, are unused and only take memory. `bootstrap.sh` sets
`enable_local_plugins = false` under `[Core]` in `/etc/default/instance_configs.cfg`. The agent starts its
own `core_plugin` all the same. To check (`VM`):

```bash
grep -A1 -F '[Core]' /etc/default/instance_configs.cfg
ps -eo args | grep -E '^/usr/(bin|lib)/google' | cut -d' ' -f1
```

*Expect:* the setting, then `google_guest_agent_manager`, `google_guest_compat_manager` and
`core_plugin`, and neither add-on. To undo it, change the value to `true`, then
`systemctl restart google-guest-agent-manager`. The next `bootstrap.sh --apply` turns them off again, so
take the step out of that script too if they are to stay on.

**The mail server is off.** Debian's `exim4` is installed but unused: nothing on the VM sends or receives
mail, and it only takes memory. `bootstrap.sh` disables and stops it. To check (`VM`):

```bash
systemctl is-active exim4; systemctl is-enabled exim4
ss -ltn | grep ':25 ' || echo "nothing on port 25"
```

*Expect:* `inactive`, `disabled` and `nothing on port 25`. To undo it: `systemctl enable --now exim4`. The
next `bootstrap.sh --apply` turns it off again, so take the step out of that script too if it is to stay on.

**Each log line is kept once, in the journal.** Two things make it so (`M24.9`):

- **Caddy logs one short line for each request:** time, level, client address, method, host, path, User-Agent,
  status, duration and size. The path has no query. A request that only gets the redirect to HTTPS, or is for no
  host of ours, has no User-Agent. Caddy's own warnings and errors are unchanged. The server's own request line ends
  with ` user=<internal user ID>` when it knows the caller.
- **`rsyslog` is off,** which kept a second copy in `/var/log`. `bootstrap.sh` disables and masks it with its socket,
  and sets its log rotation aside, which would otherwise fail every week. The mask is needed: Google's startup-script
  units want `rsyslog` and would start it at every boot. Never remove the package, because `google-compute-engine`
  depends on it. Google's daemons and the kernel no longer write to the serial console once the VM has started.

To check (`VM`):

```bash
journalctl -u caddy -n 20 -o cat | grep '"uri"' | tail -1 | jq .     # the fields above, and no others
journalctl -u chessgame -n 20 -o cat | grep ' -> ' | tail -1         # ends with user=... for a signed-in request
systemctl is-enabled rsyslog.service; systemctl is-active rsyslog.service syslog.socket
logger -t check "still kept" && journalctl -t check -n 1 -o cat
```

*Expect:* `masked`, `inactive` twice, and `still kept`.

**The files that `rsyslog` wrote before are gone:** `syslog`, `auth.log`, `cron.log`, `kern.log` and `user.log` in `/var/log`
were deleted on 2026-12-30 with the owner's approval, and there were no others. A VM rebuilt with `bootstrap.sh` may have small
ones from before `rsyslog` was turned off. Nothing rotates or deletes those, and deleting them needs the owner's approval.

To follow one player, take the ID from the server's line, or the address from Caddy's:

```bash
journalctl -u chessgame -o short-iso | grep 'user=<internal user ID>'
journalctl -u caddy -o cat | grep '"client_ip":"<address>"' | jq -r '[(.ts | todate), .request.method, .request.uri, .status] | @tsv'
```

To undo it:

```bash
systemctl unmask rsyslog.service syslog.socket
mv /etc/logrotate.d/rsyslog.disabled /etc/logrotate.d/rsyslog
systemctl enable --now rsyslog.service
```

For Caddy, put back `infra/gce/host/etc/caddy/Caddyfile` from before `M24.9`'s logging change as
`/etc/caddy/Caddyfile`, and reload only if it is valid. A reload keeps open sockets:

```bash
(set -a; . /etc/caddy/chessgame.env; caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile) && systemctl reload caddy
```

The next `bootstrap.sh --apply` does both again, so take them out of the repository too if they are to stay undone.

## 3. First release (`M24.9`)

1. **Owner,** GitHub, Variables. Set `GCE_RELEASES_ENABLED` to `true`.
2. **Either,** GitHub, Actions, *Release to Compute Engine*, Run workflow from `main`: channel `stage`,
   and the full commit of `main`. *Expect:* `gate`, `build` and the release steps pass. The last step
   waits up to 10 minutes for the VM.
3. **Either,** `VM`. Start looking for releases:

   ```bash
   systemctl enable --now chessgame-release.timer
   journalctl -u chessgame-release.service -f
   ```

   *Expect:* `<commit> is running` within a few minutes, and the workflow run turns green.
4. **Either.** Require the health gate at `https://api-stage.<domain>`.

**A release by hand** (`VM`): `chessgame-deploy <full commit>`. **A rollback to an older schema:** first
check that every later migration only added things, then add `--accept-older-schema`. Through GitHub,
give the database's highest migration as `accept_schema`.

**After a deploy or rollback by hand,** the timer leaves the VM alone until the channel names another
release. The release that it skipped, for example after its cause is fixed, comes back only by hand:
`chessgame-deploy <that commit>`.

**A release that the bucket deleted.** Releases are kept for 180 days. A channel refuses every new
offer while the release it names is missing, and says so. To get one back:

1. **Owner,** GitHub: run the workflow again for that commit, channel `stage`. *Expect*
   `release <commit> was added` in the step *Add the release*. The run may still end red after that, for
   example because stage has had a newer schema. The release is back all the same.
2. **Before the cutover only,** because the VM still serves stage and may now be offered the old
   release: run it again for `main`'s newest commit with a passed CI run (a Markdown-only one has none,
   `D094`), channel `stage`, and require the health gate. After the cutover no VM serves stage, so
   nothing else changes.
3. Run again what was refused.

**A failed deploy.** `journalctl -u chessgame-release.service -n 20 -o cat` says what is running and
why. If it says `THE SERVER IS STOPPED`, publish a fix. The timer never retries a failed release.

## 4. Validation, V0 to V8 (`M24.9`)

Stage only: synthetic accounts, the stage database, and an APK built with
`-PchessServerUrl=https://api-stage.<domain>`. The gates are in the design's section 9. Record every
value in the task's note, with the commit that `/health` names. The owner's decisions of 2026-12-28 on
V0 and V1, and V1's pass rules, are in `M24.9`'s entry in `docs/BACKLOG.md`.

- **V0, before section 3: done.** It was planned for 24 hours, and the owner ended it early, after 11 hours
  30 minutes. `VM`: `journalctl -u chessgame-memory.service --since -12h -o cat`, and `vmstat 60 5` for CPU
  and steal.
- **V1, after section 3, 20 minutes,** in the stage role, with the memory log's figures and
  `systemd-analyze blame | head`. The memory log's own timer writes only every 5 minutes, and V1 reads memory
  every minute. Don't leave an SSH session open meanwhile: it uses memory too. Don't update `main` either: that
  installs a release and restarts the server. The JVM's native memory is read with `jattach` (*Diagnose the
  running server*, above). `VM`:
  1. Turn on tracking and restart:

     ```bash
     sudo sed -i '/NativeMemoryTracking/! s/^JAVA_OPTS="/&-XX:NativeMemoryTracking=summary /' /etc/chessgame/chessgame.env
     sudo systemctl restart chessgame.service
     ```

  2. Require `/health` to name the release and `/health/database` to answer `ok`. The 20 minutes start here.
     `pgrep -u chessgame java` must print exactly one PID.
  3. Ten minutes after the restart: `sudo jattach "$(pgrep -u chessgame java)" jcmd "VM.native_memory baseline"`.
  4. At the end: `sudo jattach "$(pgrep -u chessgame java)" jcmd "VM.native_memory summary.diff"`. If the server
     restarted after step 3, the baseline is gone and there is no comparison.
  5. Put the VM back, and check health again:

     ```bash
     sudo sed -i 's/-XX:NativeMemoryTracking=summary //' /etc/chessgame/chessgame.env
     sudo systemctl restart chessgame.service
     ```

  If only the memory trend fails, extend V1 once, to 40 minutes in total. If it still fails, or anything
  else does, stop before V2 and give the owner the output.
- **V2, load.** From the laptop, never the VM: `node scripts/load/load.mjs run --out <file>`
  (`docs/DEVELOPMENT.md`, *Load tool*). Its 100 synthetic accounts take about 4 hours to create, so start
  that earlier. While it runs: `vmstat 5`, and the memory log.
- **V3, recovery.** On the `VM`, one at a time, requiring the health gate after each:
  1. `systemctl kill -s KILL chessgame.service`. *Expect* serving again in 30 s.
  2. `systemctl restart chessgame.service`, then `reboot`. *Expect* 3 minutes from boot at most.
  3. A broken release with the same schema, one with a newer schema that does not exist, and one that
     starts without its database and still answers `/health` with `200`.
     **Owner,** `laptop`, in the repository's root:

     ```bash
     T="$(mktemp -d)"; mkdir -p "$T/server/bin" "$T/same" "$T/newer"
     printf '#!/bin/sh\nexit 1\n' >"$T/server/bin/server"; chmod +x "$T/server/bin/server"
     tar -C "$T" -cf "$T/bad.tar" server
     cp database/migrations/* "$T/same/"; cp database/migrations/* "$T/newer/"; touch "$T/newer/V999__none.sql"
     B="$(printf 'b%.0s' {1..40})"; C="$(printf 'c%.0s' {1..40})"
     infra/gce/ci/package-release.sh "$T/bad.tar" "$T/same" "$B" "$T/$B"
     infra/gce/ci/package-release.sh "$T/bad.tar" "$T/newer" "$C" "$T/$C"
     # The real server, without its two addresses: health-only.
     ./gradlew :server:distTar
     mkdir "$T/health"; tar -C "$T/health" -xf server/build/distributions/server.tar
     mv "$T/health/server/bin/server" "$T/health/server/bin/server-real"
     printf '#!/bin/sh\nunset DATABASE_URL SUPABASE_URL\nexec "$(dirname "$0")/server-real"\n' >"$T/health/server/bin/server"
     chmod +x "$T/health/server/bin/server"; tar -C "$T/health" -cf "$T/health.tar" server
     A="$(printf 'a%.0s' {1..40})"
     infra/gce/ci/package-release.sh "$T/health.tar" "$T/same" "$A" "$T/$A"
     gcloud storage cp --recursive "$T/$A" "$T/$B" "$T/$C" gs://<bucket>/releases/ --project=<project>
     ```

     **Either,** `VM`: `chessgame-deploy` with the 40 letters `a`. *Expect* `/health says health-only`, and
     a rollback. Then with the 40 letters `b`. *Expect* a rollback in 5 minutes: it
     waits up to 180 seconds for the broken release, and then restarts the good one. Then
     with the 40 letters `c`. *Expect* `THE SERVER IS STOPPED`, and that it is still stopped after a
     `reboot`.
  4. A manual rollback below the mark: `chessgame-deploy <good commit>` is refused, and works with
     `--accept-older-schema`. The new schema never existed, so set the mark back:
     `chessgame-set-mark <the database's number>`. The owner deletes the three broken releases from
     the bucket.
  5. The failover stop: section 7, step 1. Then `reboot`, and publish a release to stage. *Expect* no
     server process after both. Undo it with `systemctl unmask chessgame.service`, `chessgame-deploy
     <commit>`, and `systemctl enable --now chessgame-release.timer`.
  6. Play a game and run `systemctl reload caddy.service`. *Expect* the game's socket stays open.
  7. A renewal rehearsal against the GTS staging directory, as the task's plan describes. Never
     leave that directory in the Caddyfile.
  8. After the next Debian kernel update: `cat /run/reboot-required`, then a reboot at 04:15.
- **V4, Android.** On API 22 and on the Pixel 7: sign in, play a full game, hold a socket for 4 hours,
  and change networks. Record the chain from section 2, step 6.
- **V5, security.** Section 2, step 6 for ports. `VM`: `systemd-analyze security chessgame.service`
  (*expect* `OK`), and `journalctl | grep -cE 'postgres(ql)?://[^ ]*:[^ ]*@'` (*expect* 0). `laptop`:
  `infra/gce/may-read.sh production` says `no such secret`. Once the secret exists, just before the
  cutover, it must say `refused` (section 6). The CAA lookup from section 1.
- **V6, cost,** after 3 to 7 days: section 13.
- **V7, rebuild:** section 9, in the stage role. Time it.
- **V8, failover routes,** with nothing but handshakes and `/health`, because Render is the live beta:
  1. `VM`: `chessgame-upstream stage render`. *Expect* `https://api-stage.<domain>/health` to name
     Render's build. Then `chessgame-upstream stage local`.
  2. **Owner,** Render, the service's Settings, Custom Domains: add `api-stage.<domain>`.
  3. **Owner,** DNS: point `api-stage.<domain>`'s **A record** at the address Render documents for root
     domains. **Keep the CAA record.**
  4. **Owner,** Render: Verify. Record whether it verifies, and within 30 minutes which CA issued
     (section 2, step 6). Test a handshake on API 22.
  5. **Owner.** Remove `api-stage.<domain>` from Render, and point its A record back at `<static-ip>`.
  6. Settle the failover route with the owner. This runbook, the design's section 7 and `D117`'s rule 6
     then change together.

---

## 5. Hostname first (`M24.10`; the design, 6.1)

Render stays the only production server throughout.

1. **Owner,** DNS: add the A record for `api.<domain>`, `<static-ip>`. Nothing uses that name yet.
   Confirm it before step 2, because Google checks the name through DNS and a request that comes too
   early fails:

   ```bash
   curl -s "https://dns.google/resolve?name=api.<domain>&type=A"
   ```

   *Expect:* `<static-ip>`.
2. **Either,** `VM`: `chessgame-upstream production render`, which requests the certificate. *Expect*
   the certificate in Caddy's log, and `https://api.<domain>/health` to name Render's build.
   *Production served by: Render.*
3. **Either.** Check the chain of `api.<domain>` (section 2, step 6), then open that address on API 22
   and on the Pixel 7. Both must succeed **before** the APK is built.
4. **Owner,** `laptop`. Build and sign the beta APK with `-PchessServerUrl=https://api.<domain>`
   (`docs/DEVELOPMENT.md`). Play a full game on both devices.
5. **Owner,** GitHub. Put the probe's address in the secret or variable that `M24.10` makes
   `database-availability.yml` read. Run it by hand. *Expect* green.

## 6. Cutover (`M24.11`; the design, 6.2)

**Before the window.** Render runs the Java 25 image (`M24.7`). `chessgame-production-database-url`
does not exist yet: `infra/gce/provision.sh --apply production-secret` (**Either**), and the **Owner**
enters its value. Nothing can read it yet: `infra/gce/may-read.sh production` (**Either**) must say
`refused`. Announce the window. Record the time of every step.

1. **Freeze, and promote the commit.** *Production served by: Render.*
   1. **Owner.** Do not update `main` until the 72 hours are over.
   2. **Either.** Read Render's commit from its `/health`. **Owner:** run the schema check in the
      production project. The commit's own highest migration must be the same number. Write it down.
   3. **Owner approves,** GitHub: run *Release to Compute Engine* for that commit, channel `production`.
      *Expect:* green. The VM is in the stage role and ignores it.
2. **Stop Render.** *Production served by: nobody, from here to step 4.*
   1. **Owner,** Render, Settings: Auto-Deploy off.
   2. **Owner,** Render, Environment: delete `DATABASE_URL`, then **Save and deploy**.
   3. **Either.** Wait until Render's own address says `health-only` at `/health`. Do not go on before.
   4. **Owner,** Render, Settings: Suspend Web Service.
   5. **Either.** Confirm it is down: `curl -s -m 20 https://<service>.onrender.com/health` no longer
      answers `ChessGame server is healthy`.
3. **Prepare the VM.** *Production served by: nobody.*
   1. **Either,** `VM`:
      `systemctl disable --now chessgame-release.timer`, then
      `systemctl stop chessgame-release.service chessgame.service`. *Expect* that
      `pgrep -u chessgame java` prints nothing.
   2. **Either,** `laptop`: `infra/gce/provision.sh --apply role production`. Repeat
      `infra/gce/may-read.sh stage` until it says `refused`, and `infra/gce/may-read.sh production`
      until it says `may read`. This can take 7 minutes or more. `could not check` is neither: stop.
   3. **Either,** `VM`: `chessgame-set-role production`. *Expect* `the role is now production`.
   4. **Owner.** Run the schema check again. It must still be the number from step 1.
   5. **Either,** `VM`: `chessgame-set-mark <that number>`.
4. **Start the promoted release.** *Production served by: the VM.*
   1. **Either,** `VM`: `chessgame-deploy`. It reads the production channel and requires the health
      gate. *Expect* `<commit> is running`, with the commit from step 1.
   2. **Either,** `VM`: `systemctl enable --now chessgame-release.timer`.
   3. **Owner,** GitHub: `GCE_SERVING_ROLE` = `production`.
5. **Switch the hostname. Either,** `VM`: `chessgame-upstream production local`. Require the health
   gate at `https://api.<domain>`.
6. **Remove the stage uptime checks. Either,** `laptop`. Nothing serves `api-stage.<domain>` any more,
   so they would only raise alerts. List every check, then delete the two whose names start with
   `chessgame stage`, and no other:

   ```bash
   gcloud monitoring uptime list-configs --format='value(displayName,name)' --project=<project>
   gcloud monitoring uptime delete <name> --project=<project>
   ```

   *Expect:* the list no longer has them. If a VM serves stage again one day, this creates them again:
   `infra/gce/provision.sh --apply uptime stage`.
7. **Smoke-test. Either,** on API 22 and the Pixel 7: sign in, a full game, and the opponent's moves
   arriving by themselves.
8. **Watch for 72 hours. Either:** `infra/gce/provision.sh --apply uptime production`. No unexplained
   restart (`systemctl show chessgame.service -p NRestarts`), failed check or lost update. Then the
   owner may update `main` again.

**If the VM will not serve,** go to section 7 at step 1. The VM is stopped before Render returns.

## 7. Failover: the VM is up, its application is not (the design, 7.2)

1. **Stop the VM's application.** *Production served by: nobody.* **Either,** `VM`:

   ```bash
   systemctl disable --now chessgame-release.timer
   systemctl mask --now chessgame.service
   systemctl stop chessgame-release.service
   pgrep -u chessgame java || echo "no server process"
   curl -s -m 5 http://127.0.0.1:8080/health || echo "nothing on 8080"
   ```

   *Expect:* `no server process` and `nothing on 8080`. Go by those two: systemd may call a masked
   service `failed`, which only describes how it ended. Masked, it stays down through a reboot.
2. **Check the schema. Owner:** run the schema check in the production project. Choose a commit whose
   own highest migration **equals** it: the VM's current one, or an earlier one if that release is what
   failed.
3. **Start Render.** *Production served by: Render, from the last part of this step.*
   1. **Owner,** Render: Resume. It starts without `DATABASE_URL`. *Expect* `health-only`.
   2. **Owner,** Render, Environment: add `DATABASE_URL` with the **current** value from Secret
      Manager, then **Save only**.
   3. **Owner,** Render: Manual Deploy, Deploy a specific commit, the commit from step 2. Auto-Deploy
      stays off.
4. **Either.** Require the health gate at `https://<service>.onrender.com`, for that commit.
5. **Either,** `VM`: `chessgame-upstream production render`. Require the gate at `https://api.<domain>`.
6. **Either.** Smoke-test, API 22 included.

DNS, the CAA record and the certificate have not changed. Go back with section 10.

## 8. Failover: the VM is lost (the design, 7.3)

1. **Stop the VM and cut it off. Always do both.** *Production served by: nobody.* **No other server
   starts until all five are done,** in this order:
   1. **Either,** `laptop`: `gcloud compute instances stop chessgame --zone=us-central1-a
      --project=<project>`, then `gcloud compute instances describe chessgame --zone=us-central1-a
      --project=<project> --format='value(status)'`. Note whether it says `TERMINATED`.
   2. **Either,** `laptop`: `infra/gce/provision.sh --apply role none`. Repeat
      `infra/gce/may-read.sh production` until it says `refused`. `could not check` does not prove
      that the VM is cut off, so do not go on.
   3. **Owner,** Supabase, the production project, Database Settings: reset the database password. If
      part 1 did not say `TERMINATED`, also restart the project, to end open sessions.
   4. **Owner,** `laptop`. Try the old password, then the new one, at the pooler address the server
      uses. It asks for the password:

      ```bash
      psql "host=<pooler-host> port=5432 user=postgres.<project-ref> dbname=postgres sslmode=require" -c 'select 1'
      ```

      *Expect:* the old one is refused and the new one connects. The pooler can take a few minutes.
   5. **Owner.** Enter the new address as `chessgame-production-database-url`.
2. **Check the schema. Owner,** as in section 7, step 2.
3. **Only if V8 proved the A-record route:**
   1. **Owner.** Start Render as in section 7, steps 3 and 4, **with the new password.**
      *Production served by: Render.*
   2. **Owner,** DNS: change `api.<domain>`'s A record to the address Render documents. **Leave the CAA
      record alone.**
   3. **Owner,** Render: add the custom domain `api.<domain>` and verify it.
   4. **Either.** Check the chain (section 2, step 6): Google, then GlobalSign. Test API 22.
      If this works, the failover is complete. Go back with section 10.
4. **Otherwise, or if no Google certificate arrives within 30 minutes of the DNS change, rebuild:**
   1. **Owner.** If Render was started, stop it as in section 6, step 2, and confirm it. Point the A
      record back at `<static-ip>`. *Production served by: nobody.*
   2. **Either.** Follow section 9 in the production role.

Allow 60 minutes for a rebuild chosen at once, and 90 when Render was tried first. Steps 1 and 2 come
on top.

## 9. Rebuild

The VM holds nothing that cannot be made again. For stage, or for production from section 8.
**No server may be running for that role's database.** In production, that means sections 8.1 and 8.2 are
done and Render, if it was started, is confirmed stopped.

1. **Free the address. Either,** `laptop`. Take the first of these that works:
   1. Delete the old VM: `gcloud compute instances delete chessgame --zone=us-central1-a
      --project=<project>`.
   2. Detach the address, with the name that `instances describe` shows under `accessConfigs`:
      `gcloud compute instances delete-access-config chessgame --zone=us-central1-a
      --access-config-name=<name> --project=<project>`.
   3. **Owner approves the extra cost** (`D119`): reserve another address in `us-central1` and point the
      A record at it. Release the old one once the old VM is gone.

   *Expect:* `gcloud compute addresses list --project=<project>` says `RESERVED`.
2. **If the old VM still exists,** set new names for `VM_NAME` and `VM_SERVICE_ACCOUNT` in `config.env`.
   The old identity stays revoked. If the zone is the problem, change `ZONE` to another in
   `us-central1`. Set `ROLE` to the role being rebuilt.
3. **Either,** `laptop`: `infra/gce/provision.sh --apply`. It creates what is missing. Once a production
   secret exists it changes nobody's access to a secret.
4. **Either,** `laptop`: `infra/gce/provision.sh --apply role <role>`, before the VM's server starts.
   Repeat `infra/gce/may-read.sh <role>` until it says `may read`. A new identity needs section 1,
   step 7 first.
5. Section 2, steps 1 to 4. The certificate account's key works once, so make a **new** one.
6. **Owner.** Run the schema check for that role's database. **Either,** `VM`:
   `chessgame-set-mark <number>`.
7. **Either,** `VM`: `chessgame-deploy`, which requires the health gate. *Expect* the channel's commit.
   If the bucket no longer has it, see section 3.
8. **Either,** `VM`: `chessgame-upstream <role> local`. Require the gate at the public hostname, and
   check the chain. Then `systemctl enable --now chessgame-release.timer`.

## 10. Failback (the design, 7.4)

1. **Owner.** Choose the release the VM will run. Its own highest migration must equal the database's:
   the schema check. *Production served by: Render.*
2. **Stop Render. Owner,** exactly as in section 6, step 2: Auto-Deploy off; delete `DATABASE_URL` with
   **Save and deploy**; wait for `health-only`; suspend; confirm it is down. *Production served by:
   nobody.*
3. **Owner.** Run the schema check again, now that nothing can change it. If it is no longer the chosen
   release's number, stop and choose again.
4. **Start the VM's application.** *Production served by: the VM.*
   - **After section 7. Either,** `VM`:

     ```bash
     chessgame-set-mark <number>
     systemctl unmask chessgame.service
     chessgame-deploy <chosen commit>
     ```

   - **After section 8, with the old VM still there.** *Starting it starts its server,* so never before
     step 2 is confirmed. If the release on its disk is older than the schema, rebuild it instead
     (section 9). Otherwise:
     1. **Either,** `laptop`: `infra/gce/provision.sh --apply role production`. Repeat
        `infra/gce/may-read.sh production` until it says `may read`.
     2. **Either,** `laptop`: `gcloud compute instances start chessgame --zone=us-central1-a
        --project=<project>`, or `reset` if it came back by itself. It fetches the new password at boot.
     3. **Either,** `VM`: `chessgame-set-mark <number>`, then `systemctl unmask chessgame.service` if
        section 7 came first, then `chessgame-deploy <chosen commit>`. If the gate fails because of the
        password: `systemctl restart chessgame-secrets.service`, and deploy again.

   *Expect:* `<commit> is running`.
5. **Switch the hostname back.** After section 7, **Either,** `VM`: `chessgame-upstream production
   local`. After section 8, **Owner,** DNS: point the A record at `<static-ip>`, and remove the custom
   domain from Render. Then require the gate at `https://api.<domain>` and check the chain.
6. **Either.** Smoke-test.
7. **Offer the chosen release, then follow the channel again.** In this order. The channel may still
   name an older offer, which the timer would install over the chosen release.
   1. **Owner approves,** GitHub: run *Release to Compute Engine* for the chosen commit, channel
      `production`. If it is refused because production has had a newer schema, give the number from
      step 3 as `accept_schema`. If it says that a release cannot be read, see section 3. *Expect:*
      green. The VM already runs that commit, so nothing restarts.
   2. **Either,** `VM`: `systemctl enable --now chessgame-release.timer`. *Expect* `<chosen commit> is
      already installed` in `journalctl -u chessgame-release.service -n 3 -o cat` within 3 minutes.

**Never:** both hosts running, two A records, or automatic DNS failover.

---

## 11. Role change and secrets

**Role change.** Only as part of the cutover or a rebuild. Section 6, steps 3 and 4: stop the timer and
the server; change the access; `chessgame-set-role`; schema check; `chessgame-set-mark`;
`chessgame-deploy`; then `GCE_SERVING_ROLE` in GitHub.

**A new database password,** with the VM serving:

1. **Owner,** Supabase: reset the password. The running server keeps its open connections, but new ones
   fail, so go on at once.
2. **Owner.** Enter the new address in Secret Manager.
3. **Either,** `VM`: `systemctl restart chessgame-secrets.service && systemctl restart
   chessgame.service`. Require the health gate.
4. **Render holds no copy** while it is suspended, and must not get one. If Render is serving instead,
   the owner changes `DATABASE_URL` there with **Save and deploy** in place of step 3.
5. **Owner,** `laptop`. Destroy the old version, because only 6 are free:
   `gcloud secrets versions list <secret-name> --project=<project>`, then
   `gcloud secrets versions destroy <number> --secret=<secret-name> --project=<project>`.
6. **Owner,** `laptop`: update `BETA_DATABASE_URL` in the git-ignored `.env`, if it is there
   (`docs/DEVELOPMENT.md`).

**The certificate account's key** is needed again only on a rebuilt VM (section 2, step 4).

## 12. Upgrade to `e2-small`

Costs about $12.25 more a month: **the owner approves it first** (`D119`).

1. **Either,** `laptop`: `gcloud compute instances stop chessgame ...`, then
   `gcloud compute instances set-machine-type chessgame --machine-type=e2-small ...`, then
   `gcloud compute instances start chessgame ...`, each with `--zone=us-central1-a --project=<project>`.
   The beta is down for a few minutes. The address stays.
2. **Either,** `VM`: in `/etc/chessgame/chessgame.env` change `-Xmx256m` to `-Xmx768m`. Then
   `systemctl edit chessgame.service` with `[Service]`, `MemoryHigh=1100M` and `MemoryMax=1200M`, and
   restart the service. Require the health gate.
3. Change `provision.sh`, the unit and the design to match, so that a rebuild keeps it.

## 13. Monthly review

1. **Owner,** Google Cloud console, Billing, Reports, grouped by SKU. *Expect* only the external IP
   address, about $3.65, and at most $0.25 for anything else. Explain or remove any other line.
2. **Either,** `VM`. The lowest available memory, restarts, and what the updates did:

   ```bash
   journalctl -u chessgame-memory.service --since -30d -o cat | grep -o 'available_mib=[0-9]*' | sort -t= -k2 -n | head -1
   systemctl show chessgame.service -p NRestarts,MemoryPeak
   tail -20 /var/log/unattended-upgrades/unattended-upgrades.log
   df -h / && ls /opt/chessgame/releases
   ```

   *Expect:* at least 200 MiB available, and less than half the disk used.
3. **Either.** The certificates' expiry: more than 21 days (section 2, step 6, with `-dates`).
4. **Owner,** Supabase: neither project is paused. The stage one may be, when nothing uses it.

**Every quarter, with the owner's approval:** a failover and failback drill (sections 7 and 10), and a
rebuild drill (section 9). Record which host was serving at each step.

**Dates to remember.** Google may charge for the CPU alert from September 1, 2027. The GlobalSign
cross-sign, which Android before 7.1.1 needs, expires on January 28, 2028.
