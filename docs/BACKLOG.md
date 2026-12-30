# Chess MVP — Implementation Backlog

## Status Values

Use exactly one:

```text
TODO
IN PROGRESS
BLOCKED
DONE
```

Do not use Markdown checkboxes as a second status system.

Work in milestone order unless a dependency explicitly permits otherwise.

Each task must satisfy its acceptance criteria and verification requirements before being marked `DONE`.

## How the Backlog Is Organised

This file holds the backlog's rules, its index, and every active milestone in full.
A milestone stays active even when all of its currently scheduled tasks are `DONE`,
until the owner explicitly closes it. Owner-closed milestones are archived under
`docs/backlog/`, grouped by phase, one file per group, named by its range with
two-digit milestone numbers so the files sort in order (`M01-M05.md`, `M21.md`). Task `M19.9` is in
`docs/backlog/M18-M20.md` (`D093`). Archived milestones keep their own
`# M<n> — Title` headings. This file and the archives share `BACKLOG`'s rank in
`CLAUDE.md`'s precedence list (`D103`).

- **Completing a task:** mark it `DONE` and add its completion note here.
- **Adding a milestone:** add it to this file, after the last active one, and its
  row to the index as `Active`.
- **Closing and archiving a milestone:** completing its current tasks does not close
  it. Leave its full text here and its index row `Active` until the owner explicitly
  authorizes closing that named milestone. Every task must then be `DONE`; in that
  owner-authorized change, move it unchanged into a new archive file in
  `docs/backlog/`, named by its range (`M23.md`, or `M23-M24.md` when several closed
  milestones go together), and point its index row there as `Done`. Archive files
  are never added to or renamed, so links into them keep working. Fix relative links
  in the moved text: the archive sits one directory deeper (`D103`).
- The backlog holds only scheduled work. Work that is not scheduled lives in
  `docs/FUTURE.md` (`D072`).

## Milestone Index

| Milestone | Title                                                       | Where                                       | State  |
| --------- | ----------------------------------------------------------- | ------------------------------------------- | ------ |
| `M1`      | Repository and Build Bootstrap                              | [`backlog/M01-M05.md`](backlog/M01-M05.md)  | Done   |
| `M2`      | Chess Domain Model                                          | [`backlog/M01-M05.md`](backlog/M01-M05.md)  | Done   |
| `M3`      | Chess Legal Move Engine                                     | [`backlog/M01-M05.md`](backlog/M01-M05.md)  | Done   |
| `M4`      | Undo Semantics                                              | [`backlog/M01-M05.md`](backlog/M01-M05.md)  | Done   |
| `M5`      | Local Android Chess                                         | [`backlog/M01-M05.md`](backlog/M01-M05.md)  | Done   |
| `M6`      | Server + PostgreSQL Foundation                              | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M7`      | Identity and Username                                       | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M8`      | Friends                                                     | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M9`      | Game Series                                                 | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M10`     | Authoritative Game Command API                              | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M11`     | Authoritative Undo                                          | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M12`     | Realtime                                                    | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M13`     | Game End and Automatic Rematch                              | [`backlog/M06-M13.md`](backlog/M06-M13.md)  | Done   |
| `M14`     | Android Multiplayer Client, Dashboard, and History          | [`backlog/M14-M17.md`](backlog/M14-M17.md)  | Done   |
| `M15`     | Beta Deployment Environment                                 | [`backlog/M14-M17.md`](backlog/M14-M17.md)  | Done   |
| `M16`     | Hardening                                                   | [`backlog/M14-M17.md`](backlog/M14-M17.md)  | Done   |
| `M17`     | Friend Beta                                                 | [`backlog/M14-M17.md`](backlog/M14-M17.md)  | Done   |
| `M18`     | Post-Chess Architecture Review                              | [`backlog/M18-M20.md`](backlog/M18-M20.md)  | Done   |
| `M19`     | Deck-Builder Platform Generalization                        | [`backlog/M18-M20.md`](backlog/M18-M20.md)  | Done   |
| `M20`     | Multi-Game Rules Architecture                               | [`backlog/M18-M20.md`](backlog/M18-M20.md)  | Done   |
| `M21`     | AI Opponent, Local Game Persistence, and Game-Screen Polish | [`backlog/M21.md`](backlog/M21.md)          | Done   |
| `M22`     | Play and Social Improvements                                | [`backlog/M22.md`](backlog/M22.md)          | Done   |
| `M23`     | Chess Experience and Personalization                        | [`backlog/M23.md`](backlog/M23.md)          | Done   |
| `M24`     | Compute Engine Hosting                                      | [below]                                     | Active |

The archives, by phase: `M01-M05.md` local chess; `M06-M13.md` the server and online
play; `M14-M17.md` the multiplayer client through the friend beta; `M18-M20.md` the
platform review and generalization; `M21.md` the AI opponent and local games;
`M22.md` play and social improvements; `M23.md` the chess experience and
personalization.

## Task Selection Order (Autonomous Mode)

When running the continuous autonomous workflow (`docs/AUTONOMOUS-DEVELOPMENT.md`),
select the next task deterministically.

**Resume first.** Before selecting a `TODO`, resume an `IN PROGRESS` task when either:

- its entry records, after its latest stop, an answer that clears that stop: the
  owner's approval, the arrival of the files it was waiting for, or the owner's word
  that the blocker is fixed (for example a device attached or a credential supplied).
  A rejection does not clear a stop. Each stop for the owner, and each answer to it, is
  added to the entry in order, one line each with its date, and only a clearing answer
  added after the latest stop allows the task to resume; without one it stays stopped,
  and no `TODO` is selected meanwhile; or
- it was interrupted partway and no owner approval or owner files are pending.

A task whose entry says it finishes together with a later task is not resumed on its
own: `M23.5` after checkpoint 1 finishes with `M23.7` (`D109`, amended 2026-12-17).

Otherwise, select a `TODO`:

1. Consider only the milestones in this file (the index marks them `Active`),
   and in them only tasks with `Status: TODO`. Archived milestones have been
   explicitly closed by the owner. An active milestone with no `TODO` contributes
   no candidate but does not block tasks in later active milestones (`D103`).
2. Exclude any task whose `Depends on` tasks are not all `DONE`. A dependency on a
   named checkpoint is met when that checkpoint is pushed and its required CI is
   green, even if its task is still `IN PROGRESS` (`D109`, amended 2026-12-17).
3. Exclude any task marked `BLOCKED`, and any task that would hit a documented stop
   condition before any useful work on it can be done. A planned owner-approval stop
   inside a task does not exclude it.
4. Of the remainder, pick the one with the lowest milestone number, then the
   lowest task number.
5. Mark it `IN PROGRESS` before editing code.
6. Mark it `DONE` only after its required **local** verification passes
   (implementation + acceptance criteria + `./gradlew build`).

### `DONE` is not the same as being allowed to start the next task

- `DONE` = the task's implementation and local acceptance criteria passed.
- The autonomous workflow may **not** select or begin the next task until the
  pushed `claude-autopilot` commit has passed its **required GitHub Actions
  run**. A green remote CI run is the branch-level progression gate; `DONE` is
  the task-level implementation gate. A task can legitimately be `DONE` while
  the branch is still waiting on CI. A push that changes Markdown files only
  starts no `CI` run, so it waits for nothing, but an earlier code commit still
  needs its own green run (`D094`).
- For a task whose acceptance criteria require GitHub Actions itself to run
  successfully (for example `M1.7`), do **not** mark it `DONE` until that CI run
  has actually succeeded — the successful run is part of that task's acceptance
  criteria, not only the progression gate.
- If remote CI cannot be verified (GitHub CLI unavailable, unauthenticated, or
  no repo access), stop per the Stop Conditions in
  `docs/AUTONOMOUS-DEVELOPMENT.md`. Do not silently skip remote CI.
- Claude pushes `claude-autopilot` only. The owner brings `main` and
  `codex-autopilot` up to date by hand (`D094`).

Milestone boundaries are **not** stopping points. After a task is `DONE` and its
pushed commit's required CI is green, immediately select the next eligible `TODO`,
including one in a later active milestone. Do not archive the completed milestone
unless the owner explicitly closes it (`D103`).

A single milestone-level task with no sub-tasks (for example `M18.1`, `M18`'s only
task) is selected the same way.

# M24 — Compute Engine Hosting

Move the beta server from Render Free to one Compute Engine VM, without changing the
application. The owner approved the architecture on 2026-12-16. The binding rules are `D117`
(hosting and stop-first), `D118` (Google-only certificates), `D119` (cost) and `D120` (release
safety). The design, with every setting, procedure and threshold, is
[`docs/COMPUTE-ENGINE-DEPLOYMENT.md`](COMPUTE-ENGINE-DEPLOYMENT.md), called "the design" below.
Read all five before starting any task here. The architecture choice is closed.

`M24.1`–`M24.7` build and test files in this repository. They are normal autonomous work.
`M24.8`–`M24.12` touch real accounts, DNS or the live beta. They are `BLOCKED` until the owner
approves each one.

**Limits for every `M24` task**

- No call to a real Google Cloud, Supabase, Render, DNS or registrar account before the task
  that has approval for it. `M24.1`–`M24.7` never need one.
- No secret, real project ID, domain, IP address or email address in any committed file, test
  output or note. Use the design's placeholders. Real values go in a git-ignored `config.env`.
- No change to application source (`server/src`, `chess-core`, `chess-ai`, `chess-app`), the
  Gradle toolchain, `ci.yml`'s Java version, `render.yaml` or `database-availability.yml`,
  unless the task says so.
- Render keeps serving the beta until `M24.11`. Nothing earlier may break it.
- Never two servers on the production database, never an automatic rollback across a migration, never a
  Let's Encrypt certificate, never a widened CAA record.
- Shell scripts use LF endings and have their executable bit set in git
  (`git update-index --chmod=+x`), which Windows does not do.
- The commit, push and CI rules are `CLAUDE.md`'s. `infra-check.yml` (`M24.1`) is part of the
  required CI for any commit that triggers it.

**Approval.** When the owner approves a blocked task, add the approval with its date to the
task's entry and change its status to `TODO`. An approval covers that task only. The owner
enters every secret value.

| Task     | Title                                          | Depends on           | Status    |
| -------- | ---------------------------------------------- | -------------------- | --------- |
| `M24.1`  | Baseline and infrastructure checks             | None                 | `DONE`    |
| `M24.2`  | Host configuration                             | `M24.1`              | `DONE`    |
| `M24.3`  | Release packaging and deploy tooling           | `M24.2`              | `DONE`    |
| `M24.4`  | Provisioning and bootstrap scripts             | `M24.3`              | `DONE`    |
| `M24.5`  | Release workflow, inert until enabled          | `M24.4`              | `DONE`    |
| `M24.6`  | Runbooks and developer documents               | `M24.5`              | `DONE`    |
| `M24.7`  | Render's image runs Java 25                    | `M24.1`              | `DONE`    |
| `M24.8`  | Provision and bootstrap the VM in stage        | `M24.6`              | `DONE`    |
| `M24.9`  | First release and isolated validation          | `M24.7`, `M24.8`     | `IN PROGRESS` |
| `M24.10` | Permanent hostname, still served by Render     | `M24.9`              | `BLOCKED` |
| `M24.11` | Production cutover                             | `M24.10`             | `BLOCKED` |
| `M24.12` | Operational acceptance                         | `M24.11`             | `BLOCKED` |

---

## M24.1 — Baseline and infrastructure checks

**Status:** DONE

**Depends on:** None

### Objective

Confirm the facts the design rests on, and set up one command that checks everything the later
tasks add.

### Acceptance Criteria

- The design's section 2 is checked against the current code: the archive's path and layout,
  the environment variables, both health answers, the bind address, and the highest migration.
  Any difference is corrected in the design in the same change.
- `./gradlew -PserverOnly=true :server:distTar` succeeds. The note records the archive's name
  and size.
- `infra/gce/check.sh` runs every infrastructure check in containers, so it works on Windows and
  in CI: `shellcheck`, the script tests, `systemd-analyze verify` on Debian 13, `caddy adapt`,
  and `actionlint`. Image versions are pinned. A check with nothing to examine yet says so and
  passes; a failing check fails the command.
- `.github/workflows/infra-check.yml` runs it on pushes to `main` and `claude-autopilot` and on
  pull requests to `main`, only when `infra/**`, `database/migrations/**` or a workflow file
  changes. It has read-only permissions and no secrets.
- `config.env` under `infra/gce/` is git-ignored.

### Limits

- Needs Docker Desktop running. If it cannot be started, that is a missing prerequisite: stop
  and say so.
- Do not install tools on the laptop for this. The containers carry them.

### Verification

`check.sh` passes locally, and fails when given a deliberately broken script. `infra-check.yml`
is green on the pushed commit. `./gradlew build` and `git diff --check`.

### Completion note — 2026-12-26

**Stop.** 2026-12-26: Docker Desktop was not running. The owner said to go on the same day, and
it was then started from the session.

**Built.**

- `infra/gce/check.sh` runs the five checks at the same time in containers that have no network
  and see only `infra/` and `.github/`, read-only. It finds files by name: `*.sh`, `*.bats` and
  anything with a shell first line; `*.bats` as the script tests; systemd unit files; `Caddyfile`,
  `Caddyfile.*` and `*.caddyfile`; and every workflow.
- `infra/gce/check.Dockerfile` is the Debian 13 image for the script tests and
  `systemd-analyze`. All four images are pinned by version and digest. The `bats` and `systemd`
  packages inside the Debian one are Debian 13's current ones, not pinned.
- Units are verified in `/usr/local/lib/systemd/system`, and any message fails the check, because
  `systemd-analyze` only warns about an unknown setting. `M24.2`'s list of paths that exist only
  on the VM has to be added there.
- `.github/workflows/infra-check.yml`, and the `config.env` ignore rule.

**Design corrections** (section 2; nothing that changes the design). The archive's exact size,
the health-only `/health` text, a blank variable counting as missing, the highest migration
(`V16`), and that the VM must set `RENDER_GIT_COMMIT` for each release, or the health gate in
section 5.3 cannot pass.

**Archive.** `server.tar`, 32,170,496 bytes (30.7 MiB), 80 jars.

**Verification.**

- `check.sh` passes from Git Bash on Windows and on GitHub's Linux runner.
- It exits 1 for each of these: a broken `.sh`, a fault in a script with no extension, a failing
  test, an unknown unit setting, a missing `ExecStart` program, an unknown Caddy directive, a
  broken workflow, a Debian image that does not build, and no Docker. A valid file of each kind
  passes.
- `./gradlew build` and `git diff --check`: clean.
- Commit `8520dbc`, tested as `b7fb293` before the history was rewritten (only this note differs): [CI](https://github.com/jmusselman2/ChessGame/actions/runs/51942356810) and
  [Infrastructure Check](https://github.com/jmusselman2/ChessGame/actions/runs/51942356966) are
  green. The second ran with a token that can only read.

**Not proven.** The workflow's pull request trigger has not fired yet. The health answers were
checked in the code and its tests, not by running the archive; its start on OpenJDK 25 is still
the design's earlier measurement.

---

## M24.2 — Host configuration

**Status:** DONE

**Depends on:** M24.1

### Objective

Write every file the VM needs, in `infra/gce/host/`, as the design's sections 3, 4.2, 5.4 and
5.5 describe.

### Acceptance Criteria

- **`chessgame.service`** has the design's sandboxing (without `MemoryDenyWriteExecute`), memory
  limits, restart policy and `LoadCredentialEncrypted=`. A wrapper exports `DATABASE_URL` from
  the credentials directory and `exec`s `bin/server`. It prints nothing secret.
- **All project units install to `/usr/local/lib/systemd/system`,** and a test in a Debian 13
  container proves that `systemctl mask` works on `chessgame.service` there.
- **Other units:** the secret fetch (role-aware, `systemd-creds encrypt` with the vTPM and a
  documented host-key fallback), the 2-minute release timer, the weekly JRE check (using
  `try-restart`, so it never starts a stopped service), and the memory log.
- **The environment template** holds the design's JVM settings, `MALLOC_ARENA_MAX=2` and `PORT`.
  It uses no `MaxRAMPercentage`.
- **The Caddyfile template** covers the stage and production hostnames, and has two upstream
  modes for production: the local server, and a relay to Render's address with the right `Host`.
  Switching between them is one documented command and a reload.
- `caddy adapt` shows **exactly one issuer, the Google Trust Services directory, for each
  site** in both modes, and a test fails if any other issuer appears. EAB values come from
  systemd credentials, and the test proves the placeholders are accepted.
- Settings for journald, `unattended-upgrades` (window, reboot time, Caddy's origin), zram, and
  nftables (8080 closed except on loopback).

### Limits

- Anything provable only on the real VM is listed in the note as open for `M24.9`, not claimed.

### Verification

`check.sh`, with `systemd-analyze verify` clean apart from listed paths that exist only on the
VM. `./gradlew build` and `git diff --check`.

### Completion note — 2026-12-27

**Built.** `infra/gce/host/` mirrors the VM's file system: eight units and three drop-ins, five
scripts, and the settings for Caddy, the JVM, apt, nftables, journald and zram. `check.sh` now also
runs 65 script tests, verifies the units as installed, and inspects the configuration Caddy
generates in every combination of modes.

**Known gaps closed** (the design, sections 4.2 and 5.4).

- **Build name and `SUPABASE_URL`:** `chessgame-start` reads the commit from the release and the
  address from a file for the VM's role. The stored `DATABASE_URL` names its role. Anything
  missing, blank or for another role is refused.
- **Issuer check:** it fails on another issuer, a second one, or none, including a site covered
  only by `acme_ca`. Dummy account key files prove the placeholders: Caddy will not load without
  them.
- **systemd check:** two listed paths exist only on the VM, `caddy.service` and, until `M24.3`,
  `chessgame-deploy`. Both get a stub. No message is ignored.

**Additions to the design.** An `off` mode for each hostname, so that no certificate is requested
before a name points at the VM. The vTPM binding uses no PCR. Lines were added to `M24.3`'s and
`M24.4`'s criteria.

**Verification.**

- `check.sh`, `./gradlew build` and `git diff --check`: clean. `check.sh` fails on copies with a
  Let's Encrypt issuer, a site without an issuer, an unknown unit setting, and a missing program.
- A throwaway Debian 13 container running systemd, with the packaged Caddy and OpenJDK
  25.0.5.1, the real server archive and a disposable PostgreSQL: the sandboxed service started and
  `/health` named the build, `/health/database` was `ok`, and the exposure score was 3.7, "OK".
  `kill -9` restarted it, a masked service stayed down, and a reinstalled JRE caused one restart.
  `chessgame-upstream` switched by reload in the same Caddy process, and the relay sent Render's
  `Host`. 8080 was closed from another container. A dry run of `unattended-upgrades` chose a
  newer Caddy.

**Open for `M24.9`, provable only on the VM.** The vTPM key; a certificate from Google and its
chain; sockets staying open over a Caddy reload; a real kernel update and its 04:15 reboot; zram in
use; every memory and CPU figure. The rehearsal used the host-key fallback and a local
certificate, and is not part of `check.sh`.

---

## M24.3 — Release packaging and deploy tooling

**Status:** DONE

**Depends on:** M24.2

### Objective

Build a release archive with its manifest, and the script that installs it safely (the design,
sections 5.2 and 5.3; `D120`). Write the tests first: this is the riskiest code in the
milestone.

### Acceptance Criteria

- **Packaging** (`infra/gce/ci/package-release.sh`) produces `server-<sha>.tar` and a manifest
  with the full commit, the SHA-256 and `highestMigration`. The migration is compared as a
  number, with a test where both `V9` and `V10` exist.
- The archive holds the full commit in `COMMIT`, at its root, and the deploy script refuses a
  release whose `COMMIT` is not the one asked for (added by `M24.2`: `chessgame-start` reads it).
- The timer does not install a release again that has already failed. Otherwise a rolled-back
  release would restart the server every 2 minutes (added by `M24.2`).
- `chessgame-deploy` leaves `check.sh`'s list of VM-only paths (added by `M24.2`).
- **`infra/gce/bin/chessgame-deploy [<sha>] [--accept-older-schema]`** follows the design's
  section 5.3 in that order.
- Its outside commands can be replaced, so the tests need no systemd, network or cloud account.
- **Tests** cover at least:
  1. a good deploy, with the symlink switched atomically;
  2. a checksum mismatch, where nothing is unpacked;
  3. a health-only release, a release naming the wrong build, and one whose database check
     fails: each rolls back when migrations match;
  4. a failed release with a newer migration: stopped, recorded, non-zero exit, no rollback;
  5. a first release with nothing to roll back to: stopped;
  6. a release below the high-water mark: refused, then accepted with the override;
  7. the mark raised even when the release fails after starting;
  8. a production deploy with no mark: refused;
  9. separate marks for stage and production;
  10. another role's channel ignored;
  11. a masked service: refused before anything changes;
  12. a second run while one is in progress: refused;
  13. only the last 5 releases kept, and never the current or previous one removed.
- A documented command sets the mark from a number the owner read in the database.
- Error messages and logs contain no secret.

### Limits

- The script never edits the database and needs no database client.

### Verification

`check.sh`. For cases 4, 6, 8 and 11, the note records that the test fails when the guard is
removed. `./gradlew build` and `git diff --check`.

### Completion note — 2026-12-27

**Built,** tests first. `infra/gce/ci/package-release.sh`; `infra/gce/bin/chessgame-deploy`;
`infra/gce/bin/chessgame-set-mark <number>`, the documented command for the mark, whose help text
holds the read-only query; and `chessgame-google-get`, which both the deploy and the secret fetch
use to reach Google Cloud without showing the token. 47 new tests cover the 13 cases and more.

**Guards.** With each one removed from a copy, the tests fail: case 4 (2 tests), case 6 (4), case 8
(1) and case 11 (1), and also the checksum, the raised mark, the lock and the `health-only` check.

**Settled while writing it** (the design, end of section 5.3's list). A rollback goes only to a
release that was good in the same role; the timer never retries a failed release; a stopped
release stays stopped over a reboot; a channel can carry the owner's override for one exact schema.
`M24.5` and `M24.6` got a line each.

**Verification.**

- `check.sh`, `./gradlew build` and `git diff --check`: clean. `chessgame-deploy` left the list of
  VM-only paths, which now has one entry, `caddy.service`.
- In a throwaway Debian 13 container with real systemd, the real server archive and a disposable
  PostgreSQL, with stand-ins for the metadata server, the bucket and Secret Manager: a first release
  through the timer's unit in 5 s, a rollback, a stop across a newer migration, a refusal then an
  override, and a refusal while masked. No token or password reached the journal.

**Deviation.** None from the acceptance criteria.

**Review fixes, 2026-12-27,** tests first (15 new; the design, end of section 5.3's list).

- A release chosen by hand was replaced by the channel's within 2 minutes. The timer now deals with each
  release its channel names once, and remembers it in `handled`.
- The last good release, deployed again and unhealthy, was stopped. It is now left running if its
  highest migration equals the mark, and stopped otherwise.
- "Already installed" was reported for a server that was not running. That is now an error.
- A server stopped because its release failed was reported by the timer only once. After that, its runs
  exited successfully. It is now an error on every run. This fix has script tests only, and was not
  rehearsed on real systemd.
- The real-systemd rehearsal above was repeated in full with the changed script, and extended: a rollback
  by hand survived two timer runs, a refused offer was accepted later, a stopped server was reported, and
  with the database cut off the last good release stayed up and recovered by itself, while one below the
  mark was stopped. No token or password reached the journal. With each of four new guards removed, a
  test fails.

**Open for `M24.9`:** the real bucket, metadata server and permissions, and the times on an
`e2-micro`.

---

## M24.4 — Provisioning and bootstrap scripts

**Status:** DONE

**Depends on:** M24.3

### Objective

Write the scripts that create the cloud resources and prepare the VM, without running them
against anything real.

### Acceptance Criteria

- **`provision.sh`** covers the design's sections 3 and 5: network and firewall, the regional
  static address, the VM, its service account, the release bucket with a lifecycle rule, the
  secrets, Workload Identity Federation, uptime checks, alerts and the budget alert. Each step
  is safe to run again.
- **Both scripts print their plan by default.** Making changes needs an explicit flag and a
  `config.env`. The plan names every resource and every billable item.
- **Roles are enforced by IAM.** The first run creates stage secrets only, and the VM's identity
  can read only those. Switching role is its own command, and it revokes as well as grants.
- **The two release channels have separate writers.** The production one is usable only from the
  `production` GitHub environment. The note says which mechanism was chosen and why.
- Federated access is limited to this repository and `main`. CI's identities cannot reach the
  VM or read a secret.
- **`bootstrap.sh`** installs the packages and the files from `M24.2` and `M24.3`, disables
  `google-osconfig-agent`, and sets the role. Running it again never unmasks or starts a masked
  service, and a test proves it.
- `config.example.env` lists every value with a placeholder.
- Added by `M24.2`. `bootstrap.sh` writes `/etc/chessgame/supabase-url.stage` and
  `/etc/chessgame/supabase-url.production`, fills in `/etc/caddy/chessgame.env`, sets the time
  zone to America/Chicago, and installs the libraries `systemd-creds` needs for the vTPM
  (`libtss2-esys-3.0.2-0t64`, `libtss2-mu-4.0.1-0t64`, `libtss2-rc0t64`,
  `libtss2-tcti-device0t64`). The owner has a command that stores the certificate account's key
  (`gts-eab-kid`, `gts-eab-hmac`) encrypted, without showing it.

### Limits

- No `gcloud` call to a real project. Tests use a stand-in that records the commands.
- Nothing outside `D119`'s allowance: no load balancer, NAT, snapshot schedule, Cloud DNS or
  larger machine.

### Verification

`check.sh`, including the plan output compared with the expected commands. `./gradlew build` and
`git diff --check`.

### Completion note — 2026-12-27

**Built,** tests first. `infra/gce/provision.sh`, `infra/gce/bootstrap.sh`, `config.example.env`, the
alert and lifecycle files in `infra/gce/cloud/`, and two owner commands for the VM,
`chessgame-set-role` and `chessgame-set-eab`. The full plan is
`infra/gce/test/provision-plan.expected`.

**How the channels are kept apart.** Direct Workload Identity Federation, with no service account.
The provider accepts only tokens from `release-gce.yml` on `main` of this repository, by its numeric
ID. Each GitHub environment, `stage` and `production`, may write only its own channel file, and a job
without an environment is refused. Chosen because there is no account to impersonate and no key, and
because it does not read the token's `sub`, whose format GitHub changed in 2026.

**Deviations and findings.**

- The database uptime check runs every 15 minutes, not hourly: 15 is the longest period there is.
- Alerting is free until at least September 1, 2027. After that the CPU alert would cost about $0.35 a
  month, which is above `D119`, so the owner decides then (`M24.12`).
- The rehearsal found that a start outside `chessgame-deploy`, such as a reboot just after a role
  change, could run a release against a database whose mark was not set. `chessgame-start` now
  refuses it (the design, section 5.4).

**Verification.**

- `check.sh`, `./gradlew build` and `git diff --check`: clean. 47 new tests; `gcloud` is a stand-in.
- On a bare Debian 13 container with real systemd and packages: the bootstrap, a first release, a
  role change to production, and the refusals before the mark was set. Run again on a masked host,
  the bootstrap left it masked with no server process. With `tpm2` set and no TPM, the secret fetch
  failed instead of falling back.

**Review fixes, 2026-12-27,** tests first.

- `provision.sh` took any `gcloud` error, such as an expired login, for "it does not exist" or "it has
  no access". So `role none` could report success without revoking anything. Now only a recognised
  "not found" means missing, a missing `gcloud` or any other error stops the script and is shown, and a
  role change needs a readable access list before and after the revoke.
- `may-read.sh <role>` proves what the VM's identity can read, and tells a refusal from a failed check.
- Not rehearsed on a VM, because neither script runs there. Both were run with the real `gcloud`
  596.0.2 in a container with no network and no login: each stopped and showed the error.
- `chessgame-set-role` clears the new role's `handled` file, so that the next deploy follows the channel
  again. The real-systemd rehearsal above was repeated in full: after a change to stage and back, the
  channel's release was installed, and the other role's state was kept.
- `chessgame-set-role` accepted a server that systemd was about to start again. It now needs the server
  and the timer to be `inactive` or `failed`. Rehearsed on the same machine with a server that kept
  crashing: refused as `activating`, with the role and the stored secret unchanged, and accepted once
  stopped.
- Setup creates the stage uptime checks only while production has no secret, so running it again later
  cannot bring back alerts for a stage that nobody serves. `uptime stage` creates them on request.
- The wording of a real "not found" or refusal is **still to be confirmed in `M24.8`**. Storage's was
  read in `gcloud`'s source. If another differs, the scripts stop; they do not guess.

**Not proven, for `M24.8`:** every real `gcloud` call, the federation conditions, the alert filters
and what the CPU figure means on a shared-core machine, the vTPM key, zram, IAP access with the
project owner's role, and `google-osconfig-agent`, which the container does not have.

---

## M24.5 — Release workflow, inert until enabled

**Status:** DONE

**Depends on:** M24.4

### Objective

Add `.github/workflows/release-gce.yml`, which publishes releases once the owner enables it, and
does nothing before that.

### Acceptance Criteria

- It runs after `CI` succeeds on `main`, and by hand for promotion and rollback.
- **It does nothing, without a red run, until a repository variable enables it.** It will reach
  `main` before anything is provisioned.
- **It acts only on a push to `main` in this repository.** It checks the triggering event, the
  source repository and that the commit is on `main`, so a pull request from a branch named
  `main`, forks included, cannot publish.
- It builds that exact commit with the same Java as `ci.yml`, packages it with `M24.3`'s script,
  uploads the release, then writes the stage channel.
- Writing the production channel is a separate job in the `production` environment. A manual
  rollback to a release with a lower `highestMigration` is refused unless the run's input
  accepts it.
- A channel file is `{"commit": "<sha>"}`. When the owner accepts an older schema, it also has
  `"acceptSchema": <n>`, where `<n>` is the database's highest migration as the owner read it
  (added by `M24.3`: the VM accepts the override only for exactly that number).
- The job that writes the stage channel runs in a GitHub environment named `stage`, because Google
  Cloud refuses a job that has none. It can add a release but not replace one, so it must accept that
  a release is already there (added by `M24.4`).
- It uses Workload Identity Federation, no stored key, and the least permissions per job.
- It polls the public `/health` for the commit and fails if it does not appear. Hostnames and
  project values come from GitHub variables or secrets, never the file. The note says which of
  them would appear in public logs.

### Limits

- Do not set repository variables, secrets or environments: that is `M24.8`.
- `ci.yml` is unchanged.

### Verification

`actionlint` through `check.sh`. The note goes through each condition for: the variable unset, a
fork's pull request, a push to `claude-autopilot`, and a push to `main`. GitHub runs such a
workflow only from the default branch, so the first real skip is seen after the owner next
updates `main`; the note lists it as pending. `./gradlew build` and `git diff --check`.

### Completion note — 2026-12-27

**Built,** tests first. `.github/workflows/release-gce.yml`, and its two scripts in `infra/gce/ci/`:
`release-gate.sh`, which decides what may be published, and `publish.sh`. `provision.sh` now also
creates the two empty channels. 38 new tests.

**What starts, for each event.** `release-workflow.bats` evaluates the conditions in the file itself.

| Event | Jobs |
|---|---|
| Anything, with `GCE_RELEASES_ENABLED` unset or not `true` | None: the run is skipped, not red |
| A pull request from a branch named `main`, in a fork or here | None: the event is not `push` |
| A push to `main` of another repository | None: the repository differs |
| A push to `claude-autopilot` | None: the branch filter, and the condition as well |
| A push to `main` whose CI failed or was cancelled | None |
| A push to `main` whose CI passed | `gate`, `build`, `stage`. Never `production` |
| By hand from `main` | `gate`, then `build` and `stage`, or `production` after the owner approves |
| By hand from another branch | None |

`gate` then requires the commit to be on `main` with a passed CI run, and for production an
environment with a required reviewer. With any one of the five conditions removed, a test fails.

**Public logs.** The repository is public, so its logs are. Only `GCE_RELEASES_ENABLED`,
`GCE_SERVING_ROLE`, commits and migration numbers appear there. The hostnames, the bucket and the
identity provider, which holds the project's number, are secrets, and the scripts print none of them.

**Deviations.** The health check is skipped when `GCE_SERVING_ROLE` is not the channel's role,
because no VM would serve the release. An automatic run whose commit is no longer `main`'s newest
publishes nothing and stays green.

**Verification.**

- `check.sh`, with `actionlint`; `./gradlew build` and `git diff --check`: clean.
- `release-gate.sh` against GitHub's real API, reading only: `main`'s tip was accepted, an older
  commit was passed over, and `claude-autopilot` and production were refused.
- `publish.sh` against a storage emulator, with the real server archive: a release added once, a
  lower migration refused and then accepted, and the archive's checksum unchanged.

**Review fixes, 2026-12-27,** tests first.

- `provision.sh` uploads an empty channel only with `--if-generation-match=0`, so running it again
  cannot empty a live one. A lookup that fails uploads nothing.
- Rehearsed with the real `gcloud` 596.0.2 against a storage emulator: both channels were created once,
  a second run left them alone, and with a lookup that wrongly said "not found" the upload was refused
  (412) and the live channel kept. `gcloud` writes a missing object as `channels%2Fstage.json`, which
  the "not found" check now expects. The real service's answers are still for `M24.8`.
- When the release that a channel names has expired, `publish.sh` still refuses, and now says why and how
  to get it back. The emulator rehearsal of `publish.sh` above was repeated in full, with this case
  added: refused with the channel unchanged, then accepted once the release was there again.

**First runs, 2026-12-28 (UTC).** The owner updated `main`, and with `GCE_RELEASES_ENABLED` unset the
workflow was skipped, not red, both times: for
[`5dc35fc`](https://github.com/jmusselman2/ChessGame/actions/runs/52227071046), a version of these
commits that was since rewritten, and for
[`937ce81`](https://github.com/jmusselman2/ChessGame/actions/runs/52231891897). All four jobs were
skipped.

**Pending, for `M24.9`.** The federation, the permissions, and that the bucket refuses to replace a
release. The emulator does not enforce the last one.

---

## M24.6 — Runbooks and developer documents

**Status:** DONE

**Depends on:** M24.5

### Objective

Turn the design's procedures into steps that can be followed under pressure.

### Acceptance Criteria

- `infra/gce/RUNBOOK.md` covers: provisioning; bootstrap; first release; validation V0–V8;
  hostname first; cutover; failover with the VM up; failover with the VM lost; failback; rebuild;
  role change; secret rotation on both hosts; the `e2-small` upgrade; and the monthly review.
- Every step is a command or a named dashboard action, with what to see before going on.
- **In cutover, failover and failback, stopping the old server and confirming it, then checking
  the migration, are numbered steps before the new server starts.** They match the design's
  sections 6 and 7 step for step.
- Each step says who does it: the owner for secrets, approvals, DNS, Render and signing.
- It covers GitHub's settings: both environments, with `production`'s required reviewer, exist before
  `GCE_RELEASES_ENABLED` is set, and `GCE_SERVING_ROLE` changes with the VM's role (added by
  `M24.5`).
- It says when to create production's uptime checks (at the cutover), and how to publish a release
  again that the bucket deleted after 180 days (added by `M24.4`).
- "Stopped" is checked by the process being gone, not by the word systemd shows: after `mask --now`
  it can say `failed` for a service that stopped normally (added by `M24.3`).
- The failover steps follow `D117`, rule 6. If the owner has changed that rule, the runbook, the
  design and the decision change together.
- `docs/DEVELOPMENT.md` explains how to check `infra/`. `docs/ARCHITECTURE.md` and `AGENTS.md`
  say that the VM is planned and Render still serves the beta.

### Limits

- Placeholders only. Do not describe the VM as live.

### Verification

Walk through cutover, both failovers and failback on paper, and record for each step which hosts
are running: never two. `git diff --check`; `./gradlew build` before `DONE`.

### Completion note — 2026-12-27

**Written.** `infra/gce/RUNBOOK.md`, 13 sections. `docs/DEVELOPMENT.md` explains `check.sh`;
`docs/ARCHITECTURE.md` and `AGENTS.md` say that the VM is planned and Render serves the beta.
`runbook.bats` keeps the runbook true: each command and unit it names exists, `provision.sh` accepts
each command shown, and in every move the stop comes first, then the schema check, then the start.

**The walk-through.** Which server runs against the production database after each numbered step:

| Step | Cutover (6) | Failover, VM up (7) | Failover, VM lost (8) | Failback (10) |
|---|---|---|---|---|
| Before | Render | VM, failing | VM, lost | Render |
| 1 | Render: commit promoted, VM ignores it | **None:** VM masked | **None:** VM stopped, access revoked, password changed | Render: release chosen |
| 2 | **None:** Render health-only, then suspended | **None:** schema checked | **None:** schema checked | **None:** Render health-only, then suspended |
| 3 | **None:** role changed, schema checked, mark set | Render | Render, if V8 proved that route | **None:** schema checked again |
| 4 | VM | Render: gate | **None** again if Render was stopped, then the rebuilt VM | VM |
| 5 | VM: hostname switched | Render: relay | — | VM: hostname switched |
| 6 | VM: stage uptime checks deleted | Render: smoke test | — | VM: smoke test |
| 7 | VM: smoke test | — | — | VM: chosen release offered in the channel, then the timer enabled |
| 8 | VM: 72 hours | — | — | — |

Never two. In "VM lost", step 1 holds even if the machine cannot be confirmed stopped: its password no
longer works, and it cannot fetch the new one.

**Verification.** `check.sh`, `./gradlew build` and `git diff --check`: clean. The runbook's local
commands were run on this laptop, with neutral hosts where they need one. With a stop, a schema check, a
command name or a subcommand changed in a copy, the tests fail.

**Found.** `V2` needs a load script, which no task had. It is now in `M24.9`'s criteria.

**Review fixes, 2026-12-27,** tests first.

- The runbook's own access check took any error for `refused`, an expired login included. That could
  have let another server start while a lost VM still had its access. Every section now uses
  `may-read.sh`, and `could not check` means stop.
- Failback enabled the timer while the channel could still name an older offer. It now offers the chosen
  release to production first. The runbook also says how a release that the timer skipped comes back.
- Restoring an expired release says that the run may end red after the release is back, and that before
  the cutover `main`'s newest commit is then offered to stage again.
- The cutover has a new step 6: delete the stage uptime checks, which would only raise alerts from then
  on. Provisioning says that the stage alert is expected until the first release runs.
- `api.<domain>` gets its A record, confirmed, before Caddy asks for its certificate. `bootstrap.sh` runs
  through `bash`, because a copy from Windows is not executable. The target for an automatic rollback is
  5 minutes, not 3: the script waits up to 180 seconds before it restarts the good release.
- `V5` finds `no such secret` for production, which does not exist until the cutover. Section 6 then
  requires `refused` before the window opens.

**Not proven.** Every step on a real account. Render's and Supabase's dashboard names come from their
documentation on 2026-12-27.

---

## M24.7 — Render's image runs Java 25

**Status:** DONE

**Depends on:** M24.1

### Objective

Move the Docker image's runtime off Java 24, which no longer gets fixes, so that a failover
never lands on it.

### Acceptance Criteria

- Only the `Dockerfile`'s runtime stage changes, to `eclipse-temurin:25-jre-alpine`. The build
  stage, the Gradle toolchain and CI stay on 24 (`D117`, rule 7).
- It is a commit of its own, with only its documentation.
- `scripts/verify-server-image.sh` passes all of its checks, and the running container reports
  Java 25.
- `docs/DEVELOPMENT.md` is updated if it names the runtime version.

### Limits

- Test only against the local disposable database.
- It reaches Render when the owner next updates `main`. The note says that, and does not claim it
  is live. `M24.11` requires it to be.

### Verification

The script's output, `./gradlew build` and `git diff --check`.

### Completion note — 2026-12-27

**Changed.** One line of the `Dockerfile`: the runtime stage is `eclipse-temurin:25-jre-alpine`. The
build stage, the Gradle toolchain and CI stay on 24. `docs/DEVELOPMENT.md` names the new runtime.

**Verification.** `scripts/verify-server-image.sh`, not changed, passes 8 of 8, and the server started
in 2.1 s in 512 MB. In the running container the JVM is Temurin 25.0.5.1, and
`/health/database` is `ok`. Java 25 logs a warning about the terminal library Logback uses (jansi);
nothing depends on it.
`./gradlew build` and `git diff --check`: clean.

**Two differences in how it was run.**

- Step 6 of the script signs in at the Supabase project, which `M24` does not allow yet. So it ran
  from a copy of the tree whose `.env` pointed at a local stand-in that signs its tokens with ES256.
  Sign-in through the real project on this runtime is therefore not proven here, and has not been
  checked since the deploy to Render.
- Docker Desktop on this laptop is limited to 2 GB, and the image's Kotlin build ran out of it. The
  copy gave Gradle less memory. The committed build stage and `gradle.properties` are as before.

**Live since 2026-12-27.** The owner updated `main`, and Render deployed it. On 2026-12-28 the beta's
`/health` named build `937ce81`, whose image is this one, and `/health/database` was `ok`. That meets
`M24.11`'s requirement for Java 25 on Render.

---

## M24.8 — Provision and bootstrap the VM in stage

**Status:** DONE

**Depends on:** M24.6

**Approved:** by the owner on 2026-12-28, with `D119`'s cost. The approval also covers running the
runbook's section 2, steps 1 and 2, before section 1, steps 6 to 9, so that the owner's steps fit in
one sitting. The owner supplies the DNS record, the GitHub settings and every secret value.

**Stopped, 2026-12-28:** for the owner's steps, which are the runbook's section 1, steps 6 to 9, and
section 2, steps 4 and 7. The resources exist and the VM is bootstrapped. The server and its release
timer have never been started. It resumes when the owner says that those steps are done.

**Resumed, 2026-12-28:** the owner finished those steps the same day.

### Objective

Create the VM in the stage role, with a real certificate for the stage hostname.

### Acceptance Criteria

- The owner has seen the plan output before it is applied.
- The VM, network, address, bucket, identities, alerts and budget alert exist as planned, and a
  test alert arrives. The production secret does not exist, or nothing can read it.
- The CAA records for both hostnames are confirmed as `pki.goog` only. They already exist. The
  owner adds the A record for `api-stage.<domain>`.
- The stage Supabase project has anonymous sign-ins on, and holds no beta data.
- Caddy serves a production Google Trust Services certificate for `api-stage.<domain>`, chaining
  to GlobalSign Root CA. The EAB key is used within 7 days of creation.
- GitHub's variables, secrets and `production` environment are set, with the owner as its
  required reviewer.
- Only ports 80 and 443 answer from outside, and SSH works only through IAP.

### Limits

- Stage only. No production secret, no A record for `api.<domain>`, no change to Render.

### Completion note — 2026-12-28

**Built.** The owner read the plan and approved it. `provision.sh --apply` created all 20 resources at
the first try, and a second run found each one. The VM was bootstrapped, and the owner entered every
secret value. The server and the release timer have never been started.

**Verified on the real services.**

- **Certificate:** `api-stage.<domain>` serves one from Google Trust Services (WR1, GTS Root R1),
  chaining to GlobalSign Root CA. The CAA records of both hostnames are `pki.goog` only, and
  `api.<domain>` has no A record.
- **Ports, from outside:** only 80 and 443 answer. SSH works through IAP with the project owner's role.
- **Access:** `may-read.sh` says `stage: may read` and `production: no such secret`.
- **Secrets:** the vTPM key works, so the host-key fallback is not needed. No secret is in the journal.
- **Alerts:** the console cannot send a test to an email channel. The expected uptime alert fired for
  both checks, and both emails arrived within a minute.
- **GitHub:** both environments allow only `main`, and `production` has the owner as its reviewer. The
  four secrets and `GCE_SERVING_ROLE` are set. `GCE_RELEASES_ENABLED` is not.

**Found, and corrected in the runbook.** On Windows `gcloud` copies with PuTTY's `pscp`, which failed on
`~/gce`. The email channel has no test button. Also, `gcloud compute ssh --command` on Windows uses its
input to answer PuTTY's host key prompt, so a script piped into it never arrives.

**Left as they are.**

- Turning on Compute Engine also created a default service account with the Editor role, which the VM
  does not use, and Google's `default` network, whose rules allowed SSH and RDP from anywhere. The
  unused network and its four rules were deleted the same day, with the owner's approval.
- `google-oslogin-cache.service` failed once, 10 seconds after the first boot and before anyone had signed
  in. It tries again every 6 hours, and signing in works.

**Open for `M24.9`.** Whether the stage password is right: nothing has connected to the database yet.
`Strict-Transport-Security` and the removed `Server` header: Caddy's own `502` page, all there is without a
server, has the opposite of both. The federation conditions, the CPU figure, and the times and memory of a
running server.

---

## M24.9 — First release and isolated validation

**Status:** IN PROGRESS

**Depends on:** M24.7, M24.8

**Approved:** by the owner on 2026-12-28. The approval covers:

- stage releases through GitHub, once the owner sets `GCE_RELEASES_ENABLED`;
- V0 to V8, with only the stage database and synthetic accounts;
- reading the stage project's publishable key for the test app and the load tool, never its
  `service_role` key;
- if a memory target is missed, turning off VM services confirmed as not needed and tuning the server's
  memory, one change at a time, each measured and recorded. Google's guest agent and automatic updates
  stay;
- deleting and rebuilding the stage VM once, for V7, after the owner says that they are ready;
- on the Pixel 7 and the Fire HD 8, replacing the beta app with a stage debug build, and changing Wi-Fi,
  mobile data and keep-awake settings for V4. The original settings are recorded and restored afterwards,
  even if a test fails.

It does not cover a larger VM, replacing Caddy or any other new cost; a production secret, a production
release or an A record for `api.<domain>`; pushing to `main`; or a change to Render or DNS by Claude: the
owner makes V8's. Supabase's sign-in limit is not changed. The first release was to wait for 24 hours of V0;
the owner's later decisions below end V0 early and shorten V1.

**Stops for the owner:** (1) turning off the administrator bypass of `production` (withdrawn by the
decision below), then `GCE_RELEASES_ENABLED`; (2) connecting the devices, and V3's upload; (3) V7's
certificate key, and V8's Render and DNS changes; (4) V6's bill, and the choice of failover route. Work
that does not depend on the owner carries on meanwhile. A target still missed after the approved fixes goes
to the owner with its measurements.

**Progress, 2026-12-28.**

- **V0** ran from 02:50 to 14:20 America/Chicago on 2026-12-28: 11 hours 30 minutes of its planned 24, ended by
  the owner's decision below. Its results are under *V0's results*.
- **The first release** is on the VM: `main`'s `60592bd`, through the stage channel, at 14:34 America/Chicago.
  Its CI run on `main` started the release by itself, so no run was started by hand. The timer was then turned on
  and installed it at once. The server answered 20 seconds after its start, and that included creating the empty
  stage database's schema, migrations 1 to 16. From outside, `/health` names `60592bd` and `/health/database` answers
  `ok`. Real responses carry `Strict-Transport-Security` and no `Server` header; `Via: 1.1 Caddy` still names Caddy.
  An unauthenticated `/me` gets `401`, and port 8080 is closed. Nothing went to the production channel.
- **Available memory after that release,** before V1: 442 MiB at 14:35, with an SSH session open, and 446 MiB at
  14:40 with nobody connected. Both are below the gate of 450. V1 measures it properly.
- **A real unattended upgrade** (V3) happened during it: a kernel update at 03:47 and the restart at 04:15,
  as designed. Boot took 20 seconds, no unit failed, the secret was fetched again, and the server and its
  timer stayed off.
- **The load tool** is `scripts/load/` (`docs/DEVELOPMENT.md`, *Load tool*). Against the local server and its
  disposable database, 100 players passed every gate. With the server killed during a run of 20 players, it
  reported the dropped sockets and failed requests, every player came back, and no move was lost or doubled.
- **The stage accounts** were created: 100, one every 150 seconds. Their git-ignored file was later lost from the
  laptop, so 100 new ones are being created the same way from 2026-12-29 02:12 America/Chicago. V2 waits for them.
- **V3's two broken releases** are in the bucket, uploaded by the owner, and their checksums match the
  originals. No channel names them, so nothing installs them yet. The owner deletes them after `M24.9`.
- **V3's health-only release** was in the design but not in the runbook, which now has it. Built that way and
  run on the laptop, it answers `200` at `/health`, says `health-only`, and has no `/health/database`. The
  owner uploaded it on 2026-12-29, and its size and checksums match the original.
- **V5, the parts that need no server,** checked at 13:46 America/Chicago:
  - From outside, of 13 TCP ports tried, only 80 and 443 are open. The firewall admits SSH only from IAP.
  - The VM's identity may read the stage secret. For production the answer is `no such secret`.
  - Both hostnames have only `0 issue "pki.goog"`. The chain is WR1, GTS Root R1, GlobalSign Root CA.
  - The journal holds no database address with a password. The VM's metadata has two keys,
    `block-project-ssh-keys` and `enable-oslogin`.
  - `systemd-analyze security` gives `chessgame.service` 3.7, `OK`. Caddy's own unit scores 8.8, `EXPOSED`; the
    runbook's gate names only `chessgame.service`.
  - The journal search and the port check are repeated once the server runs.
- **V4's app** is built for stage, and holds the stage addresses and not the beta's. It is not installed yet.
  The Fire HD 8 is connected; the Pixel 7 is connected.

**Stopped, 2026-12-28 (1):** for the administrator bypass and `GCE_RELEASES_ENABLED`. Work that does not
need them carries on.

**Answered, 2026-12-28 (1):** the owner set `GCE_RELEASES_ENABLED`, which clears this stop.

**Decided by the owner, 2026-12-28:** the administrator bypass of the `production` environment stays on for
now. The owner is the only administrator and reviewer and can approve their own releases, so turning it off
adds little protection, and there is no production secret or production release yet. This replaces the step
of the approval that turned it off. `M24.9` neither waits for it nor asks again; it is raised again before
the first production release (`M24.11`).

**Decided by the owner, 2026-12-28:** two unused add-ons of Google's guest agent, `guest_telemetry` and
`mwlid_extension`, are off. This is an exception to the approval's rule that the guest agent stays: the
main agent, its `core_plugin` and automatic updates stay on.

- **On the VM:** it took effect on 2026-12-28 at 12:53 America/Chicago. Claude made the change with the
  owner's go-ahead: `enable_local_plugins = false` under `[Core]` in `/etc/default/instance_configs.cfg`, then
  a restart of `google-guest-agent-manager`. Both add-ons stopped, and the manager and `core_plugin` run.
- **Memory:** compared together with the next decision, below.
- **V0:** its later readings include this change. Its clock was not restarted.
- **A rebuilt VM:** `bootstrap.sh` now makes the same change (runbook, section 2). Its tests pass, but only
  the V7 rebuild proves it on a real VM.

**Decided by the owner, 2026-12-28:** `exim4`, Debian's mail server, is off now, without waiting for a missed
memory target. It was unused: local mail only, an empty queue, no mailboxes, and no message in its log.

- **On the VM:** Claude ran `systemctl disable --now exim4` with the owner's approval. It stopped on 2026-12-28
  at 13:05:45 America/Chicago. It is still installed. No process is left, nothing listens on port 25, no unit
  failed, and SSH and Caddy work.
- **V0:** its later readings include this change too. Its clock was not restarted.
- **A rebuilt VM:** `bootstrap.sh` now does the same (runbook, section 2). Its tests pass, but only the V7
  rebuild proves it on a real VM.

**Decided by the owner, 2026-12-28:** V0 ends now, not at 02:50 on 2026-12-29, and the first stage release no
longer waits for it. The rest of the approval stands.

**Decided by the owner, 2026-12-28:** V1 is shortened from 24 hours to 20 minutes. Its time starts once the server
is healthy after the restart that the `jattach` setup needs. Memory is read every minute. V1 passes if:

- the server was ready within 60 seconds of starting;
- `/health` and `/health/database` are right at the start and the end;
- there were no unplanned restarts, out-of-memory kills or failed units;
- available memory never fell below 440 MiB;
- the last 5 minutes' average available memory is no more than 15 MiB below that of the 5 minutes before;
- there was almost no swap-in.

If only the memory trend fails, V1 is extended once, to 40 minutes in total. If it still fails, or anything else
does, the work stops before V2 and the output goes to the owner. A run this short shows a sound start and a level
idle, not a slow leak over a day.

**Decided by the owner, 2026-12-28:** the idle gate for available memory is now 440 MiB, not 450, in V1's rules
above and in the design's section 9. This replaces the owner's earlier decision to keep it at 450.

- **When:** it was lowered before V1 ran, after a 3-minute restart rehearsal with Java's memory tracking off and an
  SSH session open. Available memory was 469 MiB before the restart, 453 at its lowest and 460 to 462 once level.
- **Unchanged:** V2's gates, 300 MiB at 20 players and 200 MiB at 40.

**Noted, 2026-12-29: `main` was rewritten, and stage runs a newer commit.** After the first release, `main`'s
history was rewritten, so `60592bd` is no longer on `main`. Stage has had newer releases since. The last
successful one is `0d033f1`, then `main`'s newest commit. Its run started at 01:46 America/Chicago on 2026-12-29.

- **The server's code differs between the two:** `0d033f1` locks the series row with `FOR NO KEY UPDATE`, so a move
  and an undo no longer deadlock, and it checks a move's legality faster.
- **Earlier readings:** the memory readings above that were taken with the server running are of `60592bd`.
- **Later measurements must name the commit they ran on,** as `/health` gives it.

**Decided by the owner, 2026-12-28:** `networkd-dispatcher` stays on. Turning it off had been suggested to free about
23 MiB before V1.

**Approved by the owner, 2026-12-29:** for V1, installing Debian's `jattach` package on the VM, turning on Java's
native memory tracking, and the restarts this needs; then putting the VM back. If V1 passes, `M24.9` goes on.

**V1 passed, 2026-12-29,** from 02:10:39 to 02:30:39 America/Chicago, on `0d033f1`, with tracking on and no SSH
session open after the first minute. Every reading is in `infra/gce/measurements/v1-idle-memory.csv`, and the native
memory comparison is in `v1-native-memory.txt` beside it.

| Rule | Measured |
|---|---|
| Ready within 60 s of starting | 13 s, with no migration to run |
| Health right at the start and the end | `/health` named `0d033f1` and `/health/database` answered `ok`, both times |
| No unplanned restart, out-of-memory kill or failed unit | None. The same process ran throughout |
| Available memory never below 440 MiB | Lowest 454 MiB, highest 490, over 21 readings |
| Last 5 minutes at most 15 MiB below the 5 before | 486.8 MiB after 482.8: 4 MiB higher |
| Almost no swap-in | None |

- **Resident memory:** the JVM's rose from 170 to 174 MiB, and Caddy's was 28 to 29.
- **The JVM's native memory** at the end: 151 MiB committed. The heap has 64 MiB of it, metaspace and class space 44,
  the shared class archive 14, code 11, symbols 9, and tracking itself 3.
- **Its change** from the baseline, taken 10 minutes after the restart, to the end: 1.8 MiB more. 1.1 MiB of that is
  arena chunks, which the JVM reuses, and 0.5 MiB is compiled code. The heap's committed size did not change.
- **Put back afterwards:** `JAVA_OPTS` as it was, `jattach` purged, and the server ready 10 s after that restart and
  healthy. `bootstrap.sh` does not install `jattach`.

**V3, the parts that need no upload, 2026-12-29,** from 02:33 to 02:57 America/Chicago, on `0d033f1`. All passed.

| Test | Measured | Gate |
|---|---|---|
| `kill -9` | Serving again, database included, in 18.3 s | 30 s |
| Restart | 8.3 s | 60 s |
| Reboot | Ready 34 s after boot. No failed unit, and `exim4` still off | 3 min |
| Broken release, same schema | Rolled back by itself in 191 s | 5 min |
| Broken release, newer schema | Not rolled back. `THE SERVER IS STOPPED`, and still stopped after a reboot | As described |
| Manual rollback below the mark | Refused, then done in 15 s with `--accept-older-schema`. The mark was set back to the database's 16 | 5 min |
| Failover stop | No server process after a reboot and after a stage release of `69f99e5`. `chessgame-deploy` by hand was refused too. `0d033f1` was then published again and is running | No server process |
| Caddy reload during a game | Both sockets stayed open, on the same connections. 59 moves, none lost or doubled | Socket stays open |

- **Release runs:** 52485541937 published `69f99e5`, and was cancelled while it waited for the masked server. 52485901367
  published `0d033f1` and succeeded.
- **One false alarm:** the release timer failed once at 02:34:03, because it ran while the server was stopping for the
  restart test. It cleared at its next run.
- **The health-only release,** later on 2026-12-29 at 04:26, on `33cd63e`: refused with `/health says health-only` although
  it answers `200`, and rolled back by itself in 18 s (gate: 5 minutes). `33cd63e` is running and healthy, no unit
  failed, and the schema mark is still 16.
- **Left:** the renewal rehearsal.

**V5's repeats, 2026-12-29,** with the server running: no database password in the journal, `chessgame.service` at 3.7
`OK`, and only 80 and 443 open of the same 13 ports. The stage secret may be read, production's does not exist, and both
CAA records are unchanged.

**Found, 2026-12-29: moves are slow, and get slower as a game goes on.** The Caddy test's two players, on a server
restarted about two minutes before, missed two of V2's latency gates:

| 95th percentile | Measured | Gate |
|---|---|---|
| Move to the opponent's update | 2.1 s (median 1.5) | 1 s |
| Read of a game | 0.58 s (median 0.35) | 0.5 s |

- **Not the VM's size:** it was idle, and answers `/health` in 3 ms.
- **Distance:** each round trip from the VM to the stage database, in `us-east-2`, takes about 28 ms. The beta's database is
  in the same region, and Render is in Oregon.
- **Cause:** `GameRepository.save` deletes all of a game's rows in `moves` and inserts them again, one round trip each. The
  database counted 1,830 inserts for 60 moves, which is 1 + 2 + ... + 60. V2's games are 84 moves long.
- **A fix changes the server's code,** which this milestone does not cover without the owner's approval.

**Approved by the owner, 2026-12-29:** server code changes for the slow moves and slow game loads found above, in two
commits: one writes only the history that changed, the other removes repeated reads. The targets, in round trips on a
warm connection, are at most 14 for a move up to and including its commit, the same for move 1 and move 80, and at
most 6 for a game load. The locks and their order, the version check, the single transaction, the sign-in and
access answers and the connection pool stay as they are, with no migration, API change or app change. V2 waits until the
changes are on stage and the two-player test has been repeated there. The owner updates `main`.

**Done locally, 2026-12-29:** both changes, counted on the wire against a disposable PostgreSQL 18, commits included:

| Round trips, warm connection | Before | After | Target |
|---|---|---|---|
| Move 1, up to its commit (in all) | 19 (23) | 11 (13) | 14 |
| Move 10 | 28 (32) | 11 (13) | 14 |
| Move 80 | 98 (102) | 11 (13) | 14 |
| Game load, at any length | 11 | 5 | 6 |

- **History:** a move inserts one row, an undo deletes its own rows in one statement, and a redo inserts its rows in one
  batch. Rows that stay keep their ids and times.
- **A command** finds and locks its series in one statement, and answers with the game it wrote.
- **A load** reads the game, its seats, the players and the series in one statement, and the moves with the version they
  belong to in another. If the two versions differ, it reads again.
- **Kept:** the lock order, the version check, the single transaction, and current data for every answer. The two trips
  after a move's commit read the opponent and the series for the mover's own answer.
- **Tests:** the new ones hold these counts, and cover simultaneous commands, loads during moves, failed saves and every
  command's answer against a fresh load.

**On stage, 2026-12-29:** the owner put `33cd63e` on `main`, and stage and the Render beta run it. The two-player test was
repeated at 04:12 America/Chicago under the same conditions as before: new players starting at move 1, a move
every 2 seconds for 2 minutes, a server restarted about 1 minute 45 seconds before, and Caddy reloaded during play. The VM is
still about 28 ms from the database.

| Median / 95th percentile | `0d033f1` | `33cd63e` | `33cd63e`, warmed up | Gate, p95 |
|---|---|---|---|---|
| Move to the opponent's update | 1,524 / 2,108 ms | 538 / 678 ms | 495 / 644 ms | 1,000 ms |
| Read of a game | 345 / 577 ms | 191 / 336 ms | 171 / 321 ms | 500 ms |
| The move's own answer | 1,266 / 1,873 ms | 374 / 420 ms | 355 / 392 ms | none |

Both gates now pass with two players. No move was lost or doubled, no request failed and no socket dropped. V2 measures
20 players and more.

**V2 missed its gates, 2026-12-29,** from 05:18 to 06:09 America/Chicago, on `33cd63e`, with the full plan and 100 new
accounts. The work stops here for the owner. The VM's readings, every 5 seconds, are in
`infra/gce/measurements/v2-vm.csv`.

| | 20 players, 30 min | 40 players, 15 min | Gate |
|---|---|---|---|
| Warm read, p50 / p95 | 278 / **681 ms** | 2,845 / **7,007 ms** | 500 ms |
| Opponent's update, p50 / p95 | 686 / **1,097 ms** | 5,630 / **13,462 ms** | 1 s |
| Reconnect and refresh, p95 | 4.0 s | **29.5 s** | 10 s |
| Wrong games, failed requests, dropped sockets | 0 | 0 | 0 |
| Updates not heard within 15 s | 0 | **21** | 0 |
| Lowest available memory | 410 MiB | 387 MiB | 300, then 200 |
| Highest JVM memory | 240 MiB | 256 MiB | 400 at 20 |
| CPU in the worst 10 minutes, as the VM counts it | **0.16 vCPU** | | 0.125 at 20 |
| Steal, worst minute | 2.4% | 1.8% | 10% |
| Pages swapped in, OOM kills, restarts | 39, 0, 0 | 13, 0, 0 | almost none, 0, 0 |

- **100 players never started.** With about 50 joined, a sign-in timed out and the load tool stopped.
- **Corrected the same day** by the baseline below: the slow answers came first from the server's two request threads, not
  from CPU. The CPU limit is real, but at 40 players it only made them worse, from 05:57.
- **CPU also runs out, and memory does not.** Google's own meter shows about 0.20 vCPU at 20 players and 0.28 at 40, against
  0.25 allowed. After about 8 minutes at 40 players, at 05:57, it cut the VM to about 0.14 vCPU, and it stayed there to the
  end. Requests served fell from about 700 to 340 a minute, and the rest queued.
- **Steal does not show this:** the guest saw at most 2.4%. Google's `instance/cpu/usage_time` does.
- **Where the CPU goes** (the baseline below has the VM's own figures): measured locally at move 80, a
  game load costs about 6.3 ms of CPU before HTTP and sign-in, and 5.5 of it computes the notation (SAN) of all 80
  moves again. At move 4 the notation costs 0.2 ms.

**The baseline on `33cd63e`, 2026-12-29.** Before any fix, the owner approved three short tests, using only the stage
database and the synthetic accounts. That approval did not cover the notation fix, a push, a deployment or a resize.
The tests ran from 14:51 to 16:12 America/Chicago. No code and no setting of the VM, Supabase or the pool changed, and
stage was healthy on `33cd63e` afterwards.

**1. Laptop profile,** by Java Flight Recorder, with the VM's Java options and two processors, on Java 24 (the VM has 25).
Each request's CPU, and each part's share of the samples:

| | Load, move 4 | Load, 40 | Load, 78 | Move, 4 to 10 | Move, 40 to 46 | Move, 78 to 84 |
|---|---|---|---|---|---|---|
| CPU per request | 2.0 ms | 4.9 ms | 8.0 ms | 2.4 ms | 6.4 ms | 8.8 ms |
| Notation (SAN) | 18% | 58% | 73% | 19% | 63% | 71% |
| Checking the sign-in token | 62% | 25% | 15% | 54% | 19% | 12% |
| Database code | 14% | 9% | 7% | 14% | 11% | 9% |
| JSON | 2% | 5% | 4% | 2% | 1% | 6% |
| Web handling | 4% | 3% | 2% | 11% | 5% | 2% |
| Other chess rules | 1% | 1% | 1% | 0% | 1% | 0% |
| Samples | 912 | 1,374 | 1,697 | 63 | 153 | 294 |

- Garbage collection adds 1% to 7% to that CPU, and compilation at most 4%. The move columns have few samples, the first
  above all.
- **The top methods** are `Board.squaresOf` and the list copying under `ChessRules.legalMoves` for the notation, and
  the P-256 arithmetic of the token's signature. `legalMoves` is about 60% of the notation's cost.

**2. Cost ladder on stage,** 5 requests a second for a minute each, one type at a time, then again in reverse order.
CPU per request, less idle, as the average of both sets, which agree within 1 ms for game loads as the VM counts them:

| | Server | Caddy | Whole VM | Google's meter | p50 / p95 |
|---|---|---|---|---|---|
| `/health` | 1.3 ms | 1.1 ms | 3.1 ms | 8.3 ms | 28 / 34 ms |
| `/health/database` | 2.6 ms | 1.3 ms | 5.9 ms | 13.7 ms | 153 / 165 ms |
| `/me` | 3.9 ms | 1.3 ms | 7.7 ms | 15.1 ms | 158 / 170 ms |
| Game at move 4 | 4.4 ms | 1.3 ms | 7.9 ms | 15.7 ms | 135 / 150 ms |
| Game at move 40 | 9.1 ms | 1.2 ms | 13.3 ms | 20.2 ms | 143 / 155 ms |
| Game at move 80 | 14.4 ms | 1.2 ms | 18.8 ms | 23.9 ms | 146 / 156 ms |

- **A game load costs** about 15 ms by Google's meter, plus 0.11 ms for each past move. In the server alone it is 3.9 ms
  plus 0.13 ms.
- Google's meter reads 5 to 8 ms a request more than the VM does, whatever the request. It also puts 10% to 20% of a
  minute's use into the next minute, so each run was counted with the minute after it.
- No run came near 0.25 vCPU, and nothing failed or queued.

**3. 20 players for 5 minutes,** from 15:50. V2's games all stood at about the same move, in a cycle of 7 minutes, so the
CPU is compared with V2's minutes at about the same moves. V2's own recorder added a little to its figures:

| | Now | V2, 20 players | Gate |
|---|---|---|---|
| Warm read, p50 / p95 | 190 / 456 ms | 278 / **681 ms** | 500 ms |
| Opponent's update, p50 / p95 | 524 / 817 ms | 686 / **1,097 ms** | 1 s |
| Reconnect and refresh, p95 | 3.7 s | 4.0 s | 10 s |
| Wrong games, failures, missed updates, drops | 0 | 0 | 0 |
| CPU, as the VM counts it, first five minutes of a cycle | 0.094 vCPU | 0.124 (second cycle), 0.108 (fourth) | 0.125 |
| CPU by Google's meter, the same minutes | 0.149 vCPU | 0.189 (second cycle), 0.166 (fourth) | |

- **CPU per request,** 15:51 to 15:54, at move 38 on average: 14.8 ms as the VM counts it (server 10.4, Caddy 1.2), and
  23 ms by Google's meter, idle included. In the server: requests 9.5 ms, garbage collection 0.6, compilation 0.2.
- **Database connections in use,** 257 readings a second apart: none in 95, one in 131, two in 31, and never more.
- **It passed by luck of timing, so it does not replace V2.** Each pair's moves start at a random moment and keep it. In
  V2, 5 or more requests were in progress 14% of the time in the first cycle and 12% in the fourth; now 3%. With equally many in progress, a load took about
  as long in V2's last cycle as now.

**The cause of the slow answers: two request threads.** The server waits for the database on Ktor's request threads, and
Ktor makes as many of them as there are processors, so two on this VM. Only two requests are worked on at a time, however
idle the CPU and the pool are.

- Two threads did nearly all of the request work, and no more than two of the five connections were ever busy.
- At 40 players, V2's loads already took 2.0 to 2.7 s (median, at the server) from 05:49, eight minutes before Google cut
  the CPU at 05:57. Requests had levelled off at about 700 a minute, which is what two threads can carry.
- On the laptop, with CPU to spare and 14 ms added each way to the database (an extra check, not one of the three tests):
  with 2 threads, 20 players had a load p95 of 998 ms, and a run of 40 could not start. With 8 threads, it was 440 ms at
  20 players and 545 ms at 40. That setting also gives Java more compiler threads, so it is strong evidence, not proof.
- The load tool's first local run, with 100 players, could not show this: the laptop has 12 processors and its database
  is next door.
- **Java warming up made it worse** in V2's first 14 minutes: compilation took 0.22 vCPU in the first minute, and mostly
  under 0.01 after a quarter of an hour. The server's load p95 was 704 ms in the first cycle and 571 in the fourth, still over.

**What notation costs on the VM:** about 3.8 ms of the 14.8 ms per request in the 20-player run, so a quarter as the VM
counts it, and about a sixth by Google's meter. It combines the VM's cost per past move with the laptop's shares. All
the cost that grows with the moves is 5 ms, so notation cannot be more than a third.

**After a notation fix,** by estimate: 21 ms per request by Google's meter if only the rival search goes, and 20 if the
repeated legality checks go too, against a target of about 19. It would hardly change the speed: a load at move 80
took only 11 ms longer than one at move 4.

**Approved by the owner, 2026-12-29:** writing and testing two server fixes on `claude-autopilot`, as two separate
commits. The first takes the waits for the database off Ktor's request threads. The second makes the notation cheaper
with identical text. The pool of 5, the connection check, the locks and their order, the version check, the single
transactions, the status codes and `DatabaseTripsTest`'s counts stay as they are, with no cache of users, series or
games, no migration, no API or app change and no new dependency. The approval does not cover a push, a deployment, any
work on stage or the VM, V2, or a larger VM.

**Done locally, 2026-12-29: database waits off the request threads.** Every database call now runs through
`DatabaseThreads`: at most as many at once as the pool has connections, each holding one connection however its
transactions nest. A request over that number waits without holding a thread. Token checks, announcements, building
answers and `/health` stay on the request threads (`docs/ARCHITECTURE.md`, section 30).

Old against new on the laptop, both running at once, each with 2 processors, the VM's Java options and 14 ms added each
way to the database. Times are p50 / p95 over 35 seconds:

| | `33cd63e`, 20 players | New, 20 players | New, 40 players |
|---|---|---|---|
| Game load | 500 / 1,105 ms | 172 / 217 ms | 187 / 268 ms |
| The move's own answer | 687 / 1,308 ms | 436 / 471 ms | 422 / 493 ms |
| Move to the opponent's update | 1,107 / 1,827 ms | 544 / 609 ms | 560 / 654 ms |
| Java's native memory, committed | 176.9 MiB | 178.0 MiB | 183.2 MiB |
| of that, heap | 64.1 MiB | 64.4 MiB | 64.4 MiB |
| Threads | 23 | 28 | 28 |
| Working set | 180.5 MiB | 181.2 MiB | 204.2 MiB |

- **At 40 players the old build could not start them all** in the 40 seconds allowed, so it has no figures there.
- **Memory on the VM, by estimate:** five more threads and about 1 MiB. V2's lowest available memory was 410 MiB at 20
  players and 387 at 40, against limits of 300 and 200, so the change should not matter to either. The server now does
  more at once at 40 players than it did in V2, so only V2 can confirm the second.
- **Tests:** on the real Netty server, `/health` and another game's load answer while a move waits for a locked game, no
  thread ever waits for the pool, and a move is announced even if its player's connection is reset meanwhile. Every
  route Ktor lists is exercised, and none takes a connection on another thread. Each of these was seen to fail: on
  the old behaviour, or with the new code broken on purpose.

**Done locally, 2026-12-29: cheaper notation, identical text.** To tell a move from its rivals, `Notation` now asks only
the other squares holding the same piece, instead of listing every legal move. It looks for a check on the board after
the move, and applies the move to look for mate only when there is one. The legality check in `ChessRules.san` stays.

CPU per game load on the laptop, by the server's whole process, compilation and garbage collection included. Each
build ran alone, for 12 seconds a column:

| | Move 4 | Move 40 | Move 78 |
|---|---|---|---|
| `33cd63e` | 2.2 ms | 5.2 ms | 8.6 ms |
| With the thread fix | 2.7 ms | 5.1 ms | 8.3 ms |
| With both fixes | 2.0 ms | 2.2 ms | 2.6 ms |
| Notation's share, before and after | 19%, 4% | 62%, 17% | 73%, 21% |

- **Counted as the baseline above was,** by request threads alone, both fixes give 1.6 to 1.7, 2.1 and 2.4 to 2.6 ms,
  against its 2.0, 4.9 and 8.0. That method can read too low now, because a database thread that stops when idle takes
  its count with it. The table therefore uses the whole process.
- **The thread fix alone** costs too little CPU to tell from the noise: at most about 0.5 ms a request. Moves cost less
  too, but 240 of them per column are too few for a figure.
- **Speed and memory with both fixes,** by the same comparison as for the thread fix, run again: at 20 players a load took
  157 / 203 ms and a move reached the opponent in 529 / 611 ms, against 648 / 1,636 and 1,649 / 2,821 on `33cd63e` beside it. At
  40 players it was 186 / 295 and 561 / 715 ms. The old build again could not start 40. Native memory was 178.5 MiB at 20
  players and 181.1 at 40, against 177.4 for the old build at 20; the working set was 183.8 and 196.7 MiB, against 180.7.
  So the notation fix saves CPU and hardly changes the speed on the laptop, which has CPU to spare.
- **Tests:** a frozen copy of the old code is compared with the new for every legal move in `LegalityShortcutsTest`'s
  positions, 12 seeded random games and 19 hand-made positions, about 5 seconds in all. They pass on the old code by
  design, so the new code was broken in five ways, and each was caught: ignoring pins, using the file for the rank,
  missing a mate, forgetting that an en passant capture can answer a check, and leaving the captured pawn on the board.

**Decided by the owner, 2026-12-29: how the CPU limits are judged.** By Google's meter
(`instance/cpu/usage_time`), with the VM's own count shown beside it, because Google throttles by its own meter. The
design's section 9 has the rule.

- **The baseline** is 23 ms per request by Google's meter and 14.8 ms as the VM counts it. The limit at 20 players,
  0.125 vCPU, needs about 19 ms by Google's meter.
- **With both fixes, by estimate:** about 19.7 ms by Google's meter and 11.5 as the VM counts it, or up to 0.5 ms more if the
  thread fix costs what the laptop's noise could hide. The laptop cannot measure either count. This takes 88% off
  the 3.8 ms that notation costs the VM, which is what the laptop saved at move 40.
- **At 20 players, by estimate:** 0.127 vCPU by Google's meter where the baseline run showed 0.149, and 0.14 to 0.16 where
  V2 showed 0.166 to 0.189. As the VM counts it, 0.073 where the baseline showed 0.094. So the limit would still be
  missed, narrowly or by up to about 30%.

**V2's last phase is expected to miss, noted 2026-12-29.** An earlier trial of both fixes on the laptop gave these 95th
percentiles: 20 players, 281 ms for a load and 655 ms for a move to reach the opponent; 40 players, 375 and 719 ms; 100
players, 3.7 and 7.3 s. At 100 players the pool of 5 connections is the limit, and it stays at 5.

**Found, 2026-12-29: the player who just moved reloads the game for nothing.** Read from the code. Nothing was changed.

- **What happens:** the server sends every accepted command to all of both players' sockets, and only then reads the
  opponent and the series and answers. The app's `onRealtimeMessage` reloads the game on screen whatever version was
  announced, its own move included. With both players looking at the game, a move costs one POST and two GETs. A player who
  is elsewhere in the app reads the dashboard instead, and the game too if sound or haptics are on.
- **What it costs, by estimate:** a third of the requests a move causes. At 20 players that is about 2 of 6.5 requests a
  second, or 0.03 vCPU by Google's meter after both fixes. Without them the estimate above falls from 0.127 to about 0.095,
  under the limit.
- **The fix belongs in the app:** skip the reload when the game on screen is already at the announced version or later. The
  announcement always leaves the server before the answer, so it is held briefly while a command is in flight, then
  dropped if the answer brings that version. The app reloads if the answer is older, refused, lost or slow.
- **What must still reload:** a game whose last refresh or command is in doubt (`RefreshFailed` or `CommandOutcomeUnknown`;
  corrected 2026-12-29, since `Refreshing` alone is no doubt), a game not yet drawn, and everything on `connected`. So must
  a finished game, because its series can end without a new version. Today `SeriesService.leave` announces an unchanged
  version only when the series' current game is already finished, which the automatic rematch makes rare. A later Leave
  names the rematch, and that refreshes the dashboard, not the finished game.
- **Deleted games are safe:** leaving a game nobody moved in announces its version plus one, so the app reloads and finds
  it gone.
- **A second device** still gets the announcement and is on an older version, so it reloads.
- **Sound and motion lose nothing:** the answer to the player's own command already plays them, and the reload that
  follows finds the version known.
- **The alternative is the server** not telling the sending device, known by its sign-in subject, which `RealtimeHub` does
  not hold today. A player whose answer was lost would then not be told, so the owner prefers the app.
- **The load tool** has the same reload in `scripts/load/players.mjs` and must copy the change, or V2 will not show it. Older
  APKs keep reloading.

**Stopped, 2026-12-29:** both fixes are committed on `claude-autopilot` and not pushed. The push, and then repeating the
cost ladder and the 20-player run on stage, and V2 in full, each need the owner's approval. The owner updates `main`.

**Approved by the owner, 2026-12-29: stop the app reading a game again after the player's own move,** in the app first
and then in the load tool, as two commits. This approves no push, no deployment and no run on stage. The work stopped before
any edit because it conflicted with `D059` rule 1, and the owner then approved `D121`, which amends it, and four edits to
existing tests that keep every assertion.

**Done locally, 2026-12-29: the app reads a game only when a message may bring something new (`D121`).** A message about the
game on screen waits for the answer to the player's own command, for at most 1.5 seconds, and is dropped if the answer brings
its version. `HeldGameUpdate` holds it, and `ChessAppViewModel.onGameOnScreenUpdated` decides.

- **Tests:** `GameUpdateReadsTest` has 35, which count the game reads as well as checking the screen. On the old code 21
  failed, each for its own reason. The rest cover what had to stay as it was. The sounds, the animations and the link to the
  next game were first confirmed on the old code, for all eleven commands. The new code was then broken in eight ways, and each
  was caught. The app has 1,007 tests, and all pass.
- **Fixed with it:** a command's late answer could be drawn on the screen of another game the player had opened since, and a
  refused move could bring back the board of a game found deleted. A move tried in the second game while the first game's
  command still waits is not sent, as before, but no longer leaves its board locked.
- **Existing tests changed, as approved:** two move the virtual clock past the 1.5 seconds, one fake server counts the end of a
  game as a version, as the real one does, and one reads again on `connected`, because a message no longer would.

**Done locally, 2026-12-29: the load tool follows the same rules.** `scripts/load/players.mjs` has 34 tests with `lib.mjs`'s.
Fifteen results failed on the old behaviour, and nine deliberate breakages were each caught. `load.mjs` then ran on the laptop
before and after the change, each against its own local server and disposable database, with 14 ms added each way:

| Players, and a move every | Moves | Game loads, before | Moves | Game loads, after |
|---|---|---|---|---|
| 20, 5 s | 60 | 120 | 60 | 60 |
| 40, 5 s | 119 | 238 | 123 | 119 |
| 20, 1 s | 318 | 630 | 407 | 407 |

- **An ordinary move with both players watching** costs one POST and one GET, where it cost one POST and two GETs. A load or
  two on the edge of a run is counted without its move, or the other way round.
- **Nothing was missed or wrong** in any run, the ones with a socket dropped every 2 seconds and the overloaded one included.
- **The 1.5-second limit was never reached** in 1,100 moves. One of those runs was a deliberate overload, 40 players with a move
  every second, where a move's own answer took 2.0 s (p95). The gap between the message and the answer is what counts, and it
  stays short. Reaching the limit is therefore shown by the tests only.
- **CPU by Google's meter, by estimate:** a load costs about 16 ms after both server fixes, so 20 players save about 0.03 vCPU
  and 40 about 0.06.

| | Server fixes only | With this change | Limit |
|---|---|---|---|
| 20 players, from the baseline run | 0.127 vCPU | 0.095 | 0.125 |
| 20 players, from V2's higher readings | 0.14 to 0.16 | 0.11 to 0.13 | 0.125 |
| 40 players, twice the figures above | 0.25 to 0.32 | 0.19 to 0.26 | 0.25 before Google throttles |

  Doubling also doubles the idle part, so the figures for 40 are high if anything. Older APKs keep loading twice.

**Approved by the owner, 2026-12-29: measuring the server fixes on stage,** after the owner put `28c9611` on `main`: watching
CI and the release, then the cost ladder and one 20-player run, with only the stage database and the synthetic accounts. It
covers the read-only recorder on the VM and its SSH session. It covers no push, code change, manual release, V2, larger VM or
change of a setting.

**The server fixes on stage, 2026-12-29 and 30.** Both work, and 20 players pass every gate but CPU: 0.145 vCPU by Google's
meter over the worst 10 minutes, against 0.125.

- **The release:** `main`'s CI passed on `28c9611`, and its release reached stage by itself at 23:22 America/Chicago, with no
  rollback. `9d88c1f` (threads) and `def5c8c` (notation) are the only server changes since `33cd63e`. `fede782` and `28c9611`
  change the app, the load tool and documents.
- **The method** is the baseline's, with the load tool as it was at `fede782`. The release had restarted the server, so it was
  first warmed up for 12 minutes with 8,251 loads and 740 moves. Every reading is in `infra/gce/measurements/cost-ladder.csv` and
  `players-20.csv`, with the baseline's beside it.

**Cost ladder, before and after.** CPU per request, less idle, as the average of both sets:

| | Google's meter | Whole VM | Server | p50 | p95 |
|---|---|---|---|---|---|
| `/health` | 8.3 to 8.1 ms (-2%) | 3.1 to 2.6 | 1.3 to 1.0 | 28 to 28 ms | 34 to 38 ms |
| `/health/database` | 13.7 to 14.1 ms (+3%) | 5.9 to 6.2 | 2.6 to 3.4 | 153 to 153 ms | 165 to 163 ms |
| `/me` | 15.1 to 16.5 ms (+9%) | 7.7 to 9.5 | 3.9 to 5.6 | 158 to 160 ms | 170 to 172 ms |
| Game at move 4 | 15.7 to 15.2 ms (-3%) | 7.8 to 8.7 | 4.4 to 4.4 | 135 to 142 ms | 150 to 158 ms |
| Game at move 40 | 20.2 to 17.2 ms (-15%) | 13.2 to 9.9 | 9.1 to 5.7 | 143 to 144 ms | 155 to 166 ms |
| Game at move 80 | 23.9 to 18.6 ms (-22%) | 18.7 to 10.3 | 14.4 to 6.2 | 146 to 141 ms | 156 to 160 ms |

- **Each past move** now costs the server 0.02 ms, down from 0.13, and 0.045 ms by Google's meter, down from 0.11.
- **Internet scanners** sent 277 requests at 23:57 and 23:58, 143 of them in the minute counted with the first set's move 80.
  Without them, by estimate, move 80 is about 17.4 ms by Google's meter, and a past move about 0.03.
- **Too small to tell from noise:** Google's changes for `/health`, `/health/database`, `/me` and move 4, whose two sets differ by
  up to 4 ms, and p95 changes of 11 ms or less.
- **Java was still compiling,** which the baseline's server, up for ten hours and through V2, hardly was. It explains 1.3 of
  `/me`'s extra 1.7 ms in the server, and 0.6 of the extra 0.9 of `/health/database`.

**20 players for 15 minutes,** from 00:32, with 1,777 moves. The matched minutes are the ten (00:34 to 00:38 and 00:41 to
00:45) whose games stood at move 39 on average, against 34 in the baseline's five minutes and 38 in the four its CPU per request
was counted over:

| | V2, 30 min | Baseline, 5 min | Now, 15 min | Change from the baseline | Gate |
|---|---|---|---|---|---|
| Load, p50 / p95 | 278 / 681 ms | 190 / 456 ms | 163 / 207 ms | -14% / -55% | p95 500 ms |
| Move to opponent, p50 / p95 | 686 / 1,097 ms | 524 / 817 ms | 452 / 527 ms | -14% / -35% | p95 1 s |
| The move's own answer, p50 / p95 | | 328 / 587 ms | 334 / 379 ms | +2% / -35% | |
| Reconnect and refresh, p95 | 4.0 s | 3.7 s | 3.5 s | -6% | 10 s |
| Wrong games, failures, missed updates, drops | 0 | 0 | 0 | | 0 |
| CPU by Google's meter, worst 10 minutes | 0.223 vCPU | | **0.145** | | 0.125 |
| CPU by Google's meter, matched minutes | 0.166 to 0.189 | 0.149 vCPU | 0.137 | -8% | |
| CPU as the VM counts it, matched minutes | 0.108 to 0.124 | 0.094 vCPU | 0.081 | -14% | |
| CPU per request, Google / VM | | 23 / 14.8 ms | 21.4 / 12.6 ms | -8% / -15% | about 19 by Google's |
| Lowest available memory | 410 MiB | 349 MiB | 372 MiB | | 300 MiB |
| Java's resident memory, most | 240 MiB | not recorded | 238 MiB | | |
| Threads of the server | | 22 to 25 | 28 to 30 | +5 | |
| Steal | | 0.002 vCPU | 0.002 | | 10% |

- **Nothing restarted,** no unit failed and no process was killed for memory. 14 pages were swapped in, and Google did not
  throttle. Two updates took 3.4 s, each at the moment the tool had disconnected that player's phone.
- **Database connections in use:** by the database's own count, up to four, in 255 readings (none in 104, one in 91, two in 49,
  three in 10, four in 1), where the baseline never had more than two. Counted on the VM twice a second, all five at times.
- **It is not luck of timing this time.** With five requests in progress as it starts, a load took 141 / 171 ms at the server,
  where it took 243 / 466 in the baseline. It hardly depends on the others any more.
- **V2 and the baseline differ in more than the code:** V2 began on a server restarted 50 minutes before and hardly used
  since, the baseline ran for only 5 minutes, and the recorder now takes 0.002 vCPU where the baseline's took about 0.001.

**Which commit did what.** Both were released together, so only what one of them cannot do can be told apart.

- **`9d88c1f`, the threads:** the speed when requests overlap, and more than two connections in use. Its cost shows on `/me` and
  `/health/database`, which have no notation: 0.3 to 0.4 ms more in the server a request, compiling left out, and about five
  threads.
- **`def5c8c`, the notation:** all of the smaller cost per past move, since the threads do not depend on a game's length. One
  request at a time, it does not make a load clearly faster.
- **Not separable:** the CPU at 20 players, where the notation's saving includes the threads' small cost.

**Against the estimates** (0.127 vCPU, and 19.7 and 11.5 ms a request): the matched minutes came out 8% to 10% higher by both
counts. Compiling (0.7 ms) and the heavier recorder (0.2 ms) explain nearly all of the VM's difference and about half of
Google's. The last five matched minutes, with less compiling, read 0.133 vCPU, still over 0.125.

**New estimates, by Google's meter,** which replace the ones above. A request costs about 19 ms on top of an idle 0.013, and the
app's change (`D121`) saves two loads of about 17 ms a second at 20 players:

| | Server fixes only | With the app's change | Limit |
|---|---|---|---|
| 20 players, measured, then by estimate | 0.137, worst 10 minutes 0.145 | about 0.10, worst about 0.11 | 0.125 |
| 40 players, by estimate | 0.25 to 0.26 | about 0.19 | 0.25 before Google throttles |

**Stopped, 2026-12-30:** V2 in full needs the owner's approval, with the updated load tool, which counts the app's change. The
server should be warm for it: even after the warm-up, this run's first minute took 0.186 vCPU while Java compiled. Its last
phase, 100 players, is still expected to miss the speed limits, because the pool stays at 5.

**Approved by the owner, 2026-12-30: V2 in full on stage,** with the updated load tool (20 players for 30 minutes, 40 for 15,
100 for 2). The 100-player phase is information only: missing its limits does not fail V2. This clears the stop above.

**V2 passed, 2026-12-30,** from 01:03 to 01:52 America/Chicago, on `28c9611`. Every gate passed at 20 and 40 players. 100
players missed two speed limits, and that phase does not count. The readings, minute by minute, are in
`infra/gce/measurements/v2-28c9611.csv`.

| | 20 players, 30 min | 40 players, 15 min | Gate | 100 players, 2 min (information) |
|---|---|---|---|---|
| Load, p50 / p95 | 151 / 200 ms | 143 / 191 ms | p95 500 ms | 314 / 595 ms |
| Move to opponent, p50 / p95 | 453 / 528 ms | 428 / 489 ms | p95 1 s | 701 / 1,230 ms |
| Reconnect and refresh, p95 | 3.5 s | 3.5 s | 10 s | 3.9 s |
| Wrong games, failures, missed updates, drops | 0 | 0 | 0 | 0 |
| CPU by Google's meter, worst 10 minutes | 0.108 vCPU | 0.178 | 0.125 at 20 | 0.29 on average |
| CPU as the VM counts it, worst 10 minutes | 0.064 vCPU | 0.107 | shown beside it | 0.21 on average |
| Lowest available memory | 359 MiB | 357 MiB | 300, then 200 | 337 MiB |
| Java's resident memory, most | 244 MiB | 246 MiB | 400 at 20 | 250 MiB |
| Steal, worst minute | 0.3% | 0.9% | 10% | 0.3% |
| Pages swapped in, OOM kills, restarts | 5, 0, 0 | 0, 0, 0 | almost none, 0, 0 | 0, 0, 0 |
| Moves | 3,555 | 3,560 | | 1,195 |

- **Against the first V2,** on `33cd63e`: at 20 players the load p95 fell from 681 to 200 ms and the opponent's from 1,097 to 528.
  At 40 they fell from 7.0 s to 0.19 and from 13.5 s to 0.49. Google's worst 10 minutes at 20 fell from 0.223 to 0.108 vCPU.
- **The app's change (`D121`)** brought the requests at 20 players from 6.5 a second to 4.5. In the run before, without it, the
  worst 10 minutes were 0.145 vCPU, so the CPU gate passes because of it. Older APKs still load twice.
- **40 players leave room:** 0.17 to 0.19 vCPU in a full minute, where Google throttles at 0.25 in the long run. It did not
  throttle, at 100 players either, but those lasted only 2 minutes and used about 0.31.
- **At 100 players the pool is the limit,** as expected: all five connections were in use 60% of the time. A load that found five
  or fewer requests in progress took 112 ms (p50, at the server), and one that found more took 328.
- **It was far better than the laptop had suggested** (3.7 s for a load, 7.3 s for the opponent). All 100 players joined, which the first
  V2 did not manage.
- **Conditions:** the server had been up for 100 minutes and through the runs above, so Java was mostly done compiling. All
  accounts had fresh tokens, as in the first V2. The recorder, removed since, took 0.002 vCPU.

**`jattach` stays installed on stage, 2026-12-30.** The owner approved it, so that the running server can be diagnosed
without a restart. This replaces V1's note above that it was purged and that `bootstrap.sh` does not install it.

- **Installed:** Debian's `jattach` 2.2-1, the only package that apt added. `bootstrap.sh` now installs it, so a rebuilt VM
  has it too. Its tests pass, but only the V7 rebuild proves it on a real VM.
- **It works, on `28c9611`:** `VM.version`, `JFR.check`, `Thread.print` and `GC.class_histogram` all answered.
- **Test recording:** 30 s from 03:46 America/Chicago, 388 KB, with 355 MiB available before and 348 after. It opened on the
  laptop and had no `InitialEnvironmentVariable` event, and no database address with a password. Every copy is deleted.
- **The server did not restart:** the same process before and after, `/health` still named `28c9611`, `/health/database`
  answered `ok`, and no unit failed.
- **Standing approval, on stage only and until the owner says otherwise:** the commands and limits listed in the runbook,
  *Diagnose the running server*. A heap dump, a restart, a JVM setting change (native memory tracking included) and any use
  on production still need the owner's approval first.

**Approved by the owner, 2026-12-30: eight server optimizations,** built, released and tested one after the other, in the
order below. In the owner's own numbering they are items 1, 5, 3, 2, 4, 6, 7 and 8. The approval covers a push of `claude-autopilot` and a fast-forward of `main` after each, applying the logging
change to the stage VM, the stage tests with synthetic accounts, and signing one APK (instead of `D040`'s rule, for this work
only). It covers no migration, new dependency or cost, larger VM, JVM setting, heap dump, production, DNS or Supabase setting.

1. **Friends and group lists in one query.** `GET /friends` read each friend in a transaction of its own, so a caller with
   10 friends waited 595 ms (p50) on stage, 606 at the 95th percentile, on `28c9611`. Friends, a group's members and the
   groups with their member counts now take one query each, however long the list. Order, contents, access checks and status
   codes are the same: `PeopleListTripsTest` compares them with one read per person and counts the trips to the database.
2. **A pool of 6 connections, not 5.** The database threads follow it. This replaces the rule above that the pool stays at 5.
   Supabase's session pooler allows 15 connections on this plan, and two servers that overlap while Render replaces one
   need 12 at most.
3. **An accepted command's answer reads nothing after its commit.** The statement that locks the series returns its status
   too, a command that locks only the game reads the status with that lock, and usernames are remembered in memory, 5,000 at
   most. A move makes 11 trips to the database instead of 13, and an undo or a redo 10 instead of 12. The first answer about
   a player whose name the server has not seen since it started still makes 2 more. A refused command reads the series again,
   as before. The locks and their order are the same. `LeaveRacesCommandsTest` runs a Leave against a move, an undo and an
   undo request in both orders.
4. **A checked sign-in is remembered for three minutes (`D122`).** While it is, a request checks no signature and makes no
   trip to find out who is asking: 9 trips for a move, 3 for a game load, 8 for an undo. Only callers with a username are
   remembered, by a hash of the token, never past its expiry, and at most 5,000 of them. `RememberedSignInTest` covers both
   expiries on a fake clock, claiming a name, attaching to a user, refused tokens, simultaneous requests and the limit.
5. **A connection is tested only after 30 seconds unused, not half a second.** Each test was one more trip to the
   database, on nearly every request of a normal game. The setting alone was not enough: with all six connections cut, the
   next read failed, because a transaction is tried three times and met a cut one each time. So the first cut connection
   found now closes the idle ones, and the next attempt opens a new one. `IdleConnectionTest` cuts every connection with
   `pg_terminate_backend`, and one in the middle of a move: the next reads and moves succeed, and each move is there once.
6. **Shorter logs, kept once.** Caddy's line for a request has only the time, level, client address, method, host, path,
   User-Agent, status, duration and size. The server's own line names the caller's internal user ID. On the VM, `rsyslog`
   and its socket are off, because the journal has every line already. Google's startup-script units want `rsyslog`, so it
   is masked as well as disabled, and its log rotation is set aside, or `logrotate` would fail. How to check and undo it is
   in the runbook, section 2.
7. **The opponent's message brings the game (`D123`).** After an accepted command it carries that player's own view, exactly
   as their `GET` answers, so a move both players watch costs one request instead of two. The app shows it as it would a
   read, with the same sounds and motion, and still reads in every case where `D121` always did. Older apps ignore it, and
   new ones work with an older server. The load tool follows the same rules. In a game on an emulator against the local
   server, each of six moves by the opponent appeared on the board, and the server's log shows twelve moves and no game load.
8. **A move's four writes in one statement.** The game, the move, the audit event and the player's last action, for every move
   that does not end the game: 6 trips instead of 9. If the game's version has moved on, nothing at all is written. The
   locks, their order and the schema are the same. `MoveStatementTest` compares the rows with those of the four statements,
   column by column, for captures, castling, en passant, promotion, requests cleared by a move, and Redo by playing the
   retained move, and makes each part fail in turn.

**All eight together, on the laptop, 2026-12-30,** before the last one was released: `28c9611` and then the new version, each
with two processors, the VM's Java options, a fresh database, and 14 ms added each way to it. Neither run had a wrong game, a
lost or doubled move, a failed request or a dropped socket:

| p50 / p95 | 20 players, 5 min: before | after | 40 players, 10 min: before | after |
|---|---|---|---|---|
| Move to opponent | 611 / 715 ms | 249 / 298 | 590 / 688 ms | 232 / 294 |
| The move's own answer | 485 / 562 ms | 249 / 299 | 469 / 545 ms | 233 / 294 |
| Game load | 193 / 249 ms | 109 / 151 | 187 / 250 ms | 111 / 140 |
| Requests a second | 4.4 | 2.4 | 8.9 | 4.9 |
| CPU of the server | 0.049 vCPU | 0.033 | 0.045 vCPU | 0.027 |
| Working set, most | 202 MB | 198 | 209 MB | 206 |
| Connections in use, mean | 0.9 | 0.9 | 1.8 | 1.2 |

The laptop has CPU to spare and a different processor, so only stage can say what the VM saves.

**Released, 2026-12-30.** Each had its own green CI run on `claude-autopilot` and on `main` and its own stage release, with no
rollback: `4c20913`, `69b3108`, `6c0a50c`, `6f07403`, `516fa4c`, `ae799e9`, `634a589` and `4e480ab`, in the order above. After
each, stage and the Render beta were healthy on that commit, no unit had failed, and two synthetic players made about 20 moves.

**The logging change on the VM,** at 07:54 America/Chicago, while two synthetic players played: `bootstrap.sh`'s steps by hand,
with the old Caddyfile kept aside until all was checked. Caddy reloaded in the same process, both sockets stayed open, and none
of 48 moves was lost. Caddy's lines are about 250 bytes each instead of 800. The five files
that `rsyslog` wrote before, 75 MB, were deleted from `/var/log` later that day with the owner's approval. Of their 166,235 lines,
all but 12 startup messages from Google's VM agent had matched the journal.

**All eight on stage, 2026-12-30,** on `4e480ab`, by the method of the run on `28c9611` above: the same load tool with the new
rules, a 12-minute warm-up, fresh tokens and the recorder. From 08:58 to 09:46 America/Chicago, and 80 players from 09:52.
**Every gate passed.** The readings, minute by minute, are in `infra/gce/measurements/v2-4e480ab.csv`.

| p50 / p95 | 20 players, 30 min: `28c9611` | `4e480ab` | 40 players, 15 min: `28c9611` | `4e480ab` | Gate |
|---|---|---|---|---|---|
| Move to opponent | 453 / 528 ms | 173 / **214** | 428 / 489 ms | 165 / **201** | p95 1 s |
| The move's own answer | 343 / 393 ms | 173 / 214 | 320 / 366 ms | 165 / 202 | none |
| Game load | 151 / 200 ms | 102 / **206** | 143 / 191 ms | 93 / **194** | p95 500 ms |
| Dashboard | 190 / 236 ms | 138 / 191 | 181 / 228 ms | 135 / 185 | none |
| Reconnect and refresh, p95 | 3.5 s | **3.3 s** | 3.5 s | **3.4 s** | 10 s |
| Wrong games, failures, missed updates, drops | 0 | **0** | 0 | **0** | 0 |
| CPU by Google's meter, worst 10 minutes | 0.108 vCPU | **0.050** | 0.178 | 0.078 | 0.125 at 20 |
| CPU as the VM counts it, worst 10 minutes | 0.064 vCPU | 0.034 | 0.107 | 0.056 | shown beside it |
| Requests a second | 4.4 | 2.5 | 8.9 | 4.9 | |
| Garbage collection | 0.0006 vCPU | 0.0004 | 0.0013 | 0.0011 | |
| Connections in use, mean | 0.9 | 0.3 | 1.7 | 0.6 | |
| Lowest available memory | 359 MiB | **385** | 357 MiB | **382** | 300, then 200 |
| Java's resident memory, most | 244 MiB | **236** | 246 MiB | 236 | 400 at 20 |
| Steal, worst minute | 0.3% | **0.2%** | 0.9% | **0.2%** | 10% |
| Pages swapped in, OOM kills, restarts | 5, 0, 0 | **22, 0, 0** | 0, 0, 0 | **115, 0, 0** | almost none, 0, 0 |

For information only:

| p50 / p95 | 80 players, 15 min | 100 players, 2 min: `28c9611` | `4e480ab` |
|---|---|---|---|
| Move to opponent | 168 / 211 ms | 701 / 1,230 ms | 164 / 187 |
| Game load | 98 / 204 ms | 314 / 595 ms | 94 / 184 |
| CPU by Google's meter | 0.124 vCPU, worst 10 minutes | 0.31, full minute | 0.14, full minute |
| Connections in use, mean | 1.3 | 4.1 | 1.7 |
| Lowest available memory | 361 MiB | 337 MiB | 383 |

- **A move reaches the opponent in 40% of the time,** and the mover's own answer in half. The two now take the same time,
  because the opponent no longer reads the game.
- **The CPU gate passes with room:** less than half of the limit, where the last run used 86% of it.
- **80 players use less than expected:** the estimate was 0.19 vCPU and 2 to 3 connections. Google throttles at 0.25 in the
  long run.
- **At 100 players the pool is no longer the limit.** All six connections were seen in use once in two minutes, where all five
  had been in use 60% of the time.
- **No gain in a slow game load.** Its p95 is the same, 206 ms against 200. There are far fewer loads, 157 instead of 3,731, and
  most now follow a reconnect, so the two runs do not measure quite the same thing. The median fell by a third.
- **A little more swap-in,** 2.6 MB at most in a minute and only as new players joined, with 390 MiB available.
- **One hiccup:** at 09:11:30, five moves took 0.7 to 1.1 s at the same moment. Neither the server nor the VM logged anything.
- **Which change did what** was not measured apart, except for the lists: `/friends` with 10 friends went from 595 / 606 ms to
  124 / 132. In the short checks, about 20 moves each on a server that had just started, a move reached the opponent in 965, 663,
  692, 605, 623, 545, 507 and 249 ms (p95), release by release.
- **Short checks before it:** two players for 2 minutes, a move every 2 seconds, 191 / 233 ms, where `33cd63e` took 495 / 644
  when warm. 20 players for 5 minutes, 175 / 208 ms.
- **Afterwards:** the recorder is removed. The server is the same process as at 08:28, with no warning in its log, no unit has
  failed, and today's logs hold no database password and no token.

**The signed APK, 2026-12-30:** `0.1.25-m24.9`, version code 106, built from `4e480ab` for the beta server with the owner's beta
key. `scripts/verify-beta-apk.sh` passed, its certificate is that of `0.1.3-beta` and `0.1.4-beta`, it forbids cleartext, and on
an emulator it signed in and opened the dashboard. It has not been installed on a phone or sent to anyone.

**Left in `M24.9`:** V3's renewal rehearsal, V4 on the two devices, V6's cost after 3 to 7 days, V7's rebuild, V8, and then the
design's estimates and its section 7. Each needs the owner, a device or time.

**V0's results,** from 02:50 to 14:20 America/Chicago on 2026-12-28, with no server on the VM. Every memory reading
is in `infra/gce/measurements/v0-idle-memory.csv`, labelled with its group.

| Group | Readings | Available memory |
|---|---|---|
| Before the changes | 103, from 04:20 to 12:50 | 579 to 603 MiB, median 591 |
| Add-ons off | 3, from 12:55 to 13:05 | 593 to 610 MiB, median 596 |
| Add-ons and `exim4` off | 15, from 13:10 to 14:20 | 615 to 628 MiB, median 623 |

- **Left out of the table:** the 18 readings from 02:50 to 04:15 (541 to 586 MiB, median 567.5). They are also from
  before the changes, but the 04:15 restart itself raised the level.
- **The gain:** the median rose by 32 MiB across both changes, and every reading in the last group is above the
  highest one before the changes. About 38 MiB was expected: 24 for the add-ons and 14 for `exim4`. With only 3
  readings between the changes, the gain cannot be divided between them.
- **CPU and steal,** averaged from the 04:15 restart to 14:20, across all three groups: 0.22% busy and 0.01% steal,
  of both virtual CPUs. At the end, ten 5-second `vmstat` samples showed no CPU use, no steal and no swapping.
- **Disk:** 2.5 GB of 20 GB used (14%), and 8% of the inodes.
- **State at the end:** no failed unit, no out-of-memory kill, and 256 KiB of swap used. `guest_telemetry`,
  `mwlid_extension` and `exim4` were still off.

### Objective

Deliver a release through the whole pipeline, and measure the VM against the design's section 9.

### Acceptance Criteria

- The first release reaches the VM through the stage channel. `/health` names its commit, and
  `/health/database` answers `ok`.
- The load script for V2 is written, and tested against the local server and its disposable database
  before it runs against the VM (added by `M24.6`; no earlier task had it).
- V0–V7 run, and each gate in the design's table is recorded with its measured value. Any
  shortfall is fixed and measured again, or taken to the owner.
- **V4 uses the publicly trusted certificate** on API 22 and on the Pixel 7, and records the
  chain.
- V3 proves on the real VM: a failed release with a newer migration does not roll back, and the
  failover stop survives a reboot and a channel change.
- V5 proves the stage identity is refused a production secret.
- **V8 records whether Render, with the CAA record kept, verifies the A record and serves a
  Google certificate.** Only handshakes and `/health` go through Render's address, because that
  service is the live beta. `api-stage.<domain>` is removed from Render afterwards.
- The design's estimates are replaced by measurements, and its section 7 and `D117`'s rule 6 are
  settled from V8 with the owner. If a different hostname is needed, it is chosen now, before any
  APK uses one.

### Limits

- Synthetic accounts and the stage database only. No production credential on the VM.
- `e2-small` needs its own approval (`D119`).

---

## M24.10 — Permanent hostname, still served by Render

**Status:** BLOCKED

**Depends on:** M24.9

**Blocked on:** the owner's approval, after `M24.9` passes. The owner changes DNS and signs the
APK (`D040`).

### Objective

Move apps to `api.<domain>` while Render remains the only server (the design, section 6.1).

### Acceptance Criteria

- `api.<domain>` reaches Render through Caddy's relay. HTTPS, sign-in, a move and a held socket
  work through it.
- It presents the Google chain on API 22 and on the Pixel 7 **before** the APK is built.
- A signed APK using `https://api.<domain>` plays a full game on both devices.
- `database-availability.yml` reads its address from a GitHub variable or secret, and a manual
  run passes. No hostname is committed.
- The VM's own server still uses only the stage database.

### Limits

- Render stays active and unchanged.

---

## M24.11 — Production cutover

**Status:** BLOCKED

**Depends on:** M24.10

**Blocked on:** the owner's separate approval for the cutover window.

### Objective

Make the VM the beta's only server (the design, section 6.2).

### Acceptance Criteria

- Before the first production release, the owner is asked again whether to turn off the administrator
  bypass of GitHub's `production` environment (kept on by their decision of 2026-12-28, in `M24.9`).
- Before the window: Render runs the Java 25 image from `M24.7`; both hosts have the same commit;
  and its highest migration equals the database's.
- The runbook is followed in order. **Render is without `DATABASE_URL`, suspended, and confirmed
  down before the VM starts against the production database.** The note records the time of each
  step.
- The VM's identity can read the production secret and no longer the stage one.
- The health gate passes, then sign-in, a full game and a socket work on API 22 and the Pixel 7.
- 72 hours pass with no unexplained restart, failed uptime check or lost update.
- If the VM will not serve, it is stopped and masked before Render returns, by the runbook.
- `render.yaml`, `CLAUDE.md`, `AGENTS.md`, `docs/ARCHITECTURE.md`, `docs/DEVELOPMENT.md`,
  `docs/AUTONOMOUS-DEVELOPMENT.md` and `README.md` then describe the new hosting, including that
  updating `main` no longer changes production by itself. `D032`'s and `D117`'s status notes say
  that the cutover has happened, with its date.

### Limits

- No schema change in the window. `main` is frozen until it closes.

---

## M24.12 — Operational acceptance

**Status:** BLOCKED

**Depends on:** M24.11

**Blocked on:** the owner's approval for the drills, which interrupt the beta.

### Objective

Prove the new hosting can be run, recovered and paid for as designed.

### Acceptance Criteria

- One full failover and failback drill on the real services, with the running hosts recorded at
  each step: never two.
- One rebuild drill in 60 minutes or less, with the high-water mark set from the database.
- A full month's billing reviewed by SKU and within `D119`. Any other cost is explained or
  removed.
- Before the account's credits end, the owner confirms how the address will be paid for.
- The owner decides what happens to the CPU alert when Google starts to charge for it, not before
  September 1, 2027 (added by `M24.4`).
- The runbook holds the recurring work: a monthly billing and memory review, and a quarterly
  failover and rebuild drill.
- The design records the measured results and is marked as built.

### Limits

- Later drills and upgrades need the owner's go-ahead each time.
