# Development and Verification Guide

This file records the exact commands and environment details used to build, run, and verify the project.

The engine, authoritative server, database integration, and the Android
application all build successfully. Database migrations and local PostgreSQL are
configured. The Android multiplayer flow has been verified end to end on two
emulators against a development server and the `ChessGame Dev` Supabase project
(`M14.18`, 2026-08-31) — see **Reaching the development server from an
emulator**. The beta server is deployed and serving (`M15`, 2026-09-02) — see
**Beta Deployment** — and a beta APK can be signed and handed out (`M17.1`,
`D040`) — see **Distributing a beta build**.

Do not treat an unverified example command as authoritative. When you add or
change a command, run it, then record it here with `Status: VERIFIED` and the
date.

## Environment Versions

Verified during bootstrap:

- JDK: 24 for `chess-core`, `server`, and CI
- Server image runtime: Java 25 (`eclipse-temurin:25-jre-alpine`, `M24.7`); its build stage stays on 24
- Android Studio local runtime: bundled JDK 25
- Gradle: 9.5.0
- Kotlin: 2.2.10
- Android Gradle Plugin: 9.3.1
- Android compileSdk: 37
- Android minSdk: 22
- Android targetSdk: 37
- Ktor: 3.5.2
- ktlint Gradle plugin: 14.2.0
- SQLDelight: 2.4.0 (plugin and runtime); Android driver 2.2.1, the last supporting
  minSdk 22 (see **The local-game database**)
- PostgreSQL: 18.6 (Docker `postgres:18-alpine`, host port 55432, or 55433 for tests — see **Local PostgreSQL**)

Use the Gradle wrapper committed to the repository.

## Prerequisites

Expected:

- Git.
- A JDK 17 or newer to start the Gradle wrapper, through `JAVA_HOME` or `java` on
  `PATH`. Android Studio's bundled JDK (`<Android Studio>\jbr`) will do. Gradle finds
  or downloads the rest itself: JDK 25 for its daemon
  (`gradle/gradle-daemon-jvm.properties`) and JDK 24 for `chess-core` and `server`
  (`jvmToolchain(24)`).
- The Android SDK, usually installed by Android Studio. Gradle must be told where it
  is, or `build` fails with "SDK location not found". Either set `ANDROID_HOME`, or
  put a `local.properties` at the repository root, which Git ignores:

      sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

  Opening the project in Android Studio writes that file for you.
- Docker, only for the disposable local PostgreSQL (see **Local PostgreSQL**).
  Without `TEST_DATABASE_URL` the database-backed server tests are skipped, and
  `build` still passes.
- The Gradle wrapper committed to the repository. `gradlew` is committed
  executable (`100755`), so a fresh Linux or macOS checkout should need no `chmod`.
  CI no longer runs one. Its first run after `M21.8` lands confirms this.

Status: VERIFIED (2026-09-30, `M21.8`). On a fresh clone with no `local.properties`
and no `ANDROID_HOME`, `.\gradlew.bat build` failed with "SDK location not found".
With `ANDROID_HOME` set and nothing else, it passed.

Keep these versions synchronized with `gradle/libs.versions.toml`, Android build
configuration, `compose.yaml`, and CI.

## Verified Commands

Run all Gradle commands from the repository root.

### Single Aggregate Verification Command

Windows:

    .\gradlew.bat build

Linux/macOS/CI:

    ./gradlew build

Status: VERIFIED (2026-08-28; 134 tasks, BUILD SUCCESSFUL)

`build` is the one command that verifies the whole repository. Across every
module it runs:

- `ktlintCheck` (the ktlint plugin wires it into `check`, and `build` depends on
  `check`),
- `chess-core` unit tests,
- `server` unit tests and the server distribution (`distZip`/`distTar`),
- Android debug + release unit tests,
- Android lint,
- the Android debug and release APKs.

CI runs the same tasks but one, with the server tests started first and `--continue` added:

    ./gradlew :server:test build --continue -x :chess-app:lintVitalAnalyzeRelease

`build` already includes `:server:test`; naming it first only changes the order. The task
left out is an analysis whose result nothing uses (see **CI**). Locally, keep using
`./gradlew build`.

`--continue` changes reporting, not the verdict. Without it Gradle stops at the
first failing task, so on a red commit whether `:server:test` or
`:chess-app:testDebugUnitTest` actually executes depends on scheduling, and
the same commit can report a different set of failures from one run to the next
— which makes the number of outstanding failures impossible to read off a
single run. With it, every independent task runs and the run reports the
complete set. Tasks that depend on a failed one are still skipped, and the
build still fails if anything failed (verified 2026-09-10: a green build is
still `BUILD SUCCESSFUL` with the flag).

Locally, plain `build` is usually what you want; add `--continue` when you are
trying to see everything that is broken at once rather than fixing the first
thing.

Use `build` as the affected-work verification for any change that can affect
more than one module, and as the final gate before marking a backlog task
`DONE`. Prefer the narrower commands below for fast iteration while
implementing.

### Aggregate Quality Check (no packaging)

Windows:

    .\gradlew.bat check

Linux/macOS/CI:

    ./gradlew check

Status: VERIFIED (2026-08-25)

`check` runs the verification lifecycle only — ktlint, Android lint, and all
module tests — without assembling the APKs or the server distribution. It is a
faster subset of `build`.

### Kotlin Formatting Check

Windows:

    .\gradlew.bat ktlintCheck

Linux/macOS/CI:

    ./gradlew ktlintCheck

Status: VERIFIED

### Kotlin Auto-format

Windows:

    .\gradlew.bat ktlintFormat

Linux/macOS:

    ./gradlew ktlintFormat

Status: VERIFIED

Review `git diff` after auto-formatting.

### Game Core Tests

Windows:

    .\gradlew.bat :chess-core:test

Linux/macOS/CI:

    ./gradlew :chess-core:test

Status: VERIFIED

### Engine Tests

Windows:

    .\gradlew.bat :chess-ai:test

Linux/macOS/CI:

    ./gradlew :chess-ai:test

Status: VERIFIED (2026-10-01, `M21.5`)

The computer opponent's engine (`D086`, `D088`, `D089`). The budget test prints how
long each level took; add `-i` to see it. It takes about two minutes, most of it
Hard's searches and Medium's self-play openings.

### Engine Matches

Windows:

    .\gradlew.bat :chess-ai:match

Linux/macOS/CI:

    ./gradlew :chess-ai:match

Status: VERIFIED (2026-10-01, `M21.11`)

The seeded matches between the computer's levels (`D089`): Medium against Easy, and
Hard against Medium, twelve games each with alternating colours, adjudicated on
material after 160 plies. The clock stands still, so every level searches to its full
depth and the result is the same on any machine. `build` and CI never run them; they
take about eight minutes on a 12-core desktop, most of it Hard. Add
`--tests "*mediumBeatsEasy*"` to run one match. `D089` records the results.

### Engine Timings on a Device

`EngineTimingDeviceTest` (`chess-app/app/src/androidTest`) logs, for each level and a
few positions, how long the device took to answer and how long the full search takes
there, under the tag `EngineTiming`. Run it like the other device tests (below), with
`"-Pandroid.testInstrumentationRunnerArguments.class=com.jmussel.chessgame.computer.EngineTimingDeviceTest"`,
then read `adb logcat -d -s EngineTiming`. It takes several minutes on a slow device,
because it times each level's full search too. `D089` records the results.

### Android Unit Tests

Windows:

    .\gradlew.bat :chess-app:testDebugUnitTest

Linux/macOS/CI:

    ./gradlew :chess-app:testDebugUnitTest

Status: VERIFIED (2026-08-25)

Host-side JVM unit tests for the Android module. Do not rely on Android manual
testing for chess-rule correctness — that belongs in `chess-core` tests.

### The local-game database (SQLDelight)

Status: VERIFIED (2026-10-01, `M21.1`)

Pass-and-play and computer games are stored on the device in SQLDelight (`D084`,
`D085`). The schema is the `.sq` files in `chess-app/app/src/main/sqldelight`; the
Kotlin is generated into `build/` on every build and is never committed.

The store's tests run on the JVM against a real SQLite file, through SQLDelight's JDBC
driver, as part of the Android unit tests:

    .\gradlew.bat :chess-app:testDebugUnitTest --tests "com.jmussel.chessgame.local.*"

`LocalGameStoreDeviceTest` runs the same store through the Android driver on a device
(see **Android Device Tests**); it deletes the database before and after.

**Changing the schema.** Released schemas are kept as
`src/main/sqldelight/databases/N.db`, starting with `1.db`, and
`verifySqlDelightMigration` (part of `check`, so of `build`) proves that the
migrations turn each one into the current `.sq` schema. To change it:

1. Edit the `CREATE` statements in the `.sq` files.
2. Add `N.sqm` in the same package directory, with the statements that turn version
   `N` into the new one. The schema version becomes `N + 1`.
3. Run `.\gradlew.bat :chess-app:generateDebugLocalGameDatabaseSchema` to write the new
   snapshot, and commit it with the change.

Never edit a released `.sqm` or `N.db`. Keep the SQL within what Android 5.1's SQLite
(3.8) supports: no `UPSERT`, window functions, `STRICT` tables or `RENAME COLUMN`.

**Why two SQLDelight versions.** The plugin must be 2.4.0, the first release that works
with AGP 9's built-in Kotlin (2.2.1 fails with "KotlinSourceSet with name 'main' not
found"). The Android driver from 2.3.0 on declares minSdk 23, which the manifest merger
refuses for this app. Driver 2.2.1 runs on runtime 2.4.0, whose API only added to
2.2.1's. Raising minSdk to 23 would drop Android 5.1 devices; that is the owner's call.

The plugin is applied in `chess-app` only. Declaring it in the root build's `plugins`
block, even with `apply false`, fails configuration with "Cannot find a version of
'org.jetbrains:annotations' that satisfies the version constraints".

### Theme art (`M23.6`)

A preset's art is drawn by a script in `scripts/themes/` from fixed seeds, and the
script and the files it writes are committed together: that is the art's recorded
provenance (`D108`). Nothing is downloaded. The build uses the committed files; Python
is needed only to draw them again:

    python -I scripts/themes/generate_marble_basalt.py chess-app/app/src/main/res/drawable-nodpi
    python -I scripts/themes/generate_presets.py chess-app/app/src/main/res/drawable-nodpi

They need Python 3.11 or later with NumPy and Pillow (verified with 3.11.9, NumPy 2.4.6
and Pillow 12.3.0). The first writes the same 27 `theme_marble_*` files every time; the
second, which reuses the first's piece shapes and noise, the same 108 files for Neon
Hologram, Stained Glass, Illuminated Manuscript and Clockwork Kingdom
(`theme_neon_*`, `theme_glass_*`, `theme_manuscript_*`, `theme_clockwork_*`).

### Feedback sounds (`M23.7`)

The seven sounds are synthesised by a script and committed with it, as their recorded
provenance (`D109`). Nothing is downloaded or recorded:

    python -I scripts/sounds/generate_sounds.py chess-app/app/src/main/res/raw

It needs Python 3.11 or later with NumPy, and writes the same seven `feedback_*.wav` files
(16-bit mono, 44.1 kHz) every time.

### Android Device Tests (instrumented)

The Compose UI tests under `chess-app/app/src/androidTest` run on a device or
emulator. Neither `build` nor CI runs them (`D073`). `build` does not even compile
them, so compile them after changing them or anything they use:

    .\gradlew.bat :chess-app:assembleDebugAndroidTest

Run them on one device. `ANDROID_SERIAL` picks it when more than one is attached:

    $env:ANDROID_SERIAL = "28311FDH200L1Z"
    $env:SUPABASE_ANON_KEY = "<publishable key>"
    .\gradlew.bat :chess-app:connectedDebugAndroidTest `
      "-PchessServerUrl=https://chessgame-hit7.onrender.com" `
      "-PchessVersionCode=<higher than the installed build>" `
      "-PchessVersionName=<anything>"

Status: VERIFIED (2026-09-23, `M17.7`, Pixel 7).

What the properties are for:

- **The server URL and the key.** `LocalGameRotationTest` starts the real app, signs
  in, and wakes the beta server, which can take a minute. Without both it is skipped;
  the other tests need neither.
- **The version code.** The tests install the debug build over whatever is on the
  device, and Android refuses a lower `versionCode` than the installed one. Read the
  installed one with `adb shell dumpsys package com.jmussel.chessgame | grep versionCode`.

The run **uninstalls the app afterwards**, which throws away the device's anonymous
account. That is acceptable: ChessGame data on test devices and the beta server is
disposable. A later run of `LocalGameRotationTest` claims a throwaway username.

To run one class, add
`"-Pandroid.testInstrumentationRunnerArguments.class=com.jmussel.chessgame.ui.board.GameLayoutUiTest"`.

Keep the device unlocked. The layout tests keep the screen on while they run, but they
cannot unlock it. On Android 16 the tests need Espresso 3.6.1 or later: 3.5.1 calls
`InputManager.getInstance`, which Android 16 removed, and every Compose UI test then
fails with `NoSuchMethodException`. The catalog has Espresso 3.7.0 and
`androidx.test.ext:junit` 1.3.0 since `M17.7`.

What they cover:

- `GameLayoutUiTest` and `OnlineGameLayoutUiTest` force every window in
  `GameLayoutSpecTest` with `DeviceConfigurationOverride`, at font scales 1.0, 1.3 and
  2.0. They check that the board is square, inside the window and at least the square
  floor; that every square's centre taps that square with either side at the bottom;
  that the controls are in view without scrolling with two panes where there is room
  beside the captured-piece rows (the owner's Pixel 7, the Fire HD 8 and a tablet), and
  reachable by scrolling the panel in shorter windows (`D104`); that a long history
  scrolls without moving the board; and that a short window scrolls to every square and
  control.
- `CapturedPiecesUiTest` checks the captured-piece rows (`M23.1`) at the Pixel 7's
  portrait and landscape windows and the Fire HD 8's portrait one: above and below a
  one-column board for each orientation, in the panel beside an unchanged two-pane
  board, clear of the board and the status, one summary each for a screen reader, and
  readable in the light and dark themes. The theme check reads pixels with `PixelCopy`
  and so skips itself below API 26, the Fire HD 8 included.
- `MoveHistoryUiTest` checks the move list (`M23.2`) at the Pixel 7's and the Fire HD 8's
  portrait and landscape windows, a narrow phone and a short landscape window, at font
  scales 1.0 and 2.0: Review showing only the moves up to its ply, Start, Previous, Next
  and End, one current move marked bold and named to a screen reader, a manual scroll
  kept through a recomposition or an unchanged refresh, a new move, Undo, Redo or an
  opponent's move scrolled into view, the current move kept in view when a request
  shortens the list, and nothing else moving when the list scrolls.
- `BoardAccessibilityUiTest` checks board accessibility and large text (`M23.3`, `D110`):
  each square's description and state description, no glyph text in the semantics tree,
  "selected" said once, the focus order with White at the bottom, Black at the bottom and
  face to face, and click actions only on boards that accept input. Its three large-text
  tests walk every game screen in every window at font scales 1.3 and 2.0: everything read
  scrolls wholly into view, no text is cut short, nothing read overlaps another or the
  board, and the board keeps its `D073` size. They take several minutes.
- `ReviewControlsUiTest` checks that Review's Start, Previous, Next and End keep the same
  bounds at every ply, in one-column, two-pane and short windows at font scales 1.0 and
  2.0 (`M23.14`).
- `SettingsUiTest` checks Settings' foundation (`M23.5`): the dashboard's username and
  the startup screen's Settings action (starting, waking, failed) open it, onboarding
  offers none, its sections come in order with no placeholder or disabled control, and a
  long username stays one line without moving the navigation.
- `FeedbackSettingsUiTest` checks Settings' Feedback section (`M23.7`): Sound and Haptics on
  by default and turned independently, and Haptics disabled with an explanation on a device
  that cannot vibrate.
- `ThemeUiTest` checks themes (`M23.6`): Settings offers all six presets in order with
  Classic chosen, text in the app's shell takes each scheme's colour, choosing one applies it at once to Settings itself, a narrow phone
  gets a list and a roomy screen a grid, theme names stay whole at font scale 2.0, every
  theme says the same about every square and adds nothing a screen reader reads, the
  frame takes no touch, and a full-width board keeps its size.
- `LocalGameRotationTest` recreates `MainActivity` with a local game in progress, then
  leaves it with Back and checks that "Local game" resumes it (`M21.2`). It deletes the
  device's local games first.
- `LocalDrawClaimUiTest` and the `M5*` tests are the earlier local-game screen tests.
- `LocalGameStoreDeviceTest` saves, reopens, takes back and replaces a local game
  through SQLDelight's Android driver and the device's SQLite (`M21.1`). It needs no
  server.

**Checking rotation by hand.** Install a debug build as above with
`:chess-app:installDebug` instead of `connectedDebugAndroidTest`, which keeps the
app installed. Turn auto-rotate on. Rotate the phone by hand, not through `adb`, then
check:

1. The dashboard in both orientations: the top row and the list fit.
2. A local game with a few moves played: rotate both ways. The moves are kept, the whole
   board is visible, and every square can be tapped.
3. In landscape: Back, the captured-piece rows, the status, Undo and both Resign buttons
   are in view in the right panel without scrolling, and the board fills the height. On
   a window shorter than about 400 dp the controls scroll in their own region to their
   last buttons (`D104`, `D105`).
4. In portrait: Back, the board, the status and the controls are in view.
5. In both: the last move is highlighted and in view, and scrolling the move list moves
   nothing else (`D105`).
6. An online game, and a finished one from History, in both orientations. In Review,
   Start empties the list and each step shows only the moves up to the board.
7. Back from the local game, then open it again: the same game, resumed (`D084`).

Screenshots and layout dumps for the record:

    adb exec-out screencap -p > screen.png
    adb shell uiautomator dump /sdcard/window.xml
    adb pull /sdcard/window.xml

### Android Debug Build

Windows:

    .\gradlew.bat :chess-app:assembleDebug

Linux/macOS/CI:

    ./gradlew :chess-app:assembleDebug

Status: VERIFIED (2026-08-25)

Produces the debug APK without running lint or release tasks.

### Android Build (debug + release + lint + tests)

Windows:

    .\gradlew.bat :chess-app:build

Linux/macOS/CI:

    ./gradlew :chess-app:build

Status: VERIFIED (2026-08-25)

The Android application builds, launches, and is covered by host-side tests.
Its emulator/device play-through was completed for local play (`M5.7`) and for
the full online flow (`M14.18`), and the authenticated dashboard, friends,
online game, and history screens are wired into the application entry point.
`docs/BACKLOG.md` is the source of truth for task-level status. A milestone remains
active after its current tasks are `DONE`; only an explicit owner instruction closes
it and authorizes archiving under `docs/backlog/` (`D093`, `D103`).

### Android Lint / Static Checks

Windows:

    .\gradlew.bat check

Status: VERIFIED

The current lint report completes with zero errors. At the 2026-08-28 audit it
contained 20 non-blocking warnings and 2 hints, mainly dependency-update notices
and generated-template cleanup.

ktlint is the current Kotlin formatting/style enforcement tool.

Detekt is not currently enabled because the stable 1.x release does not support the project's JVM 24/25 analysis targets.

### Server Tests

Windows:

    .\gradlew.bat :server:test

Linux/macOS/CI:

    ./gradlew :server:test

Status: VERIFIED

Most server tests exercise PostgreSQL transactions and constraints. To run them
for real locally, start the fast test database (see **The fast test database**), set
`TEST_DATABASE_URL`, and force the task:

    docker compose up -d --wait postgres-test
    $env:TEST_DATABASE_URL = "postgresql://chessgame:chessgame@127.0.0.1:55433/chessgame_test"
    .\gradlew.bat :server:test --rerun-tasks

Status: VERIFIED (2026-08-28; 366 tests, 0 failed, 0 skipped)

When `TEST_DATABASE_URL` is absent, `DatabaseTestSupport` returns without
running database assertions. Those methods are currently reported by Gradle as
passed rather than skipped, so a green local build without the variable is not
evidence that PostgreSQL integration ran. CI always supplies the variable.

`--rerun-tasks` is required here, not belt-and-braces. `tasks.test` reads the
variable with `System.getenv` at configuration time and passes it on with
`environment(...)`, and neither is a declared task input: setting or changing
the variable invalidates Gradle's *configuration cache* but leaves the test
task's own inputs untouched. When the task has usable outputs from a previous
run, it may therefore be reported `UP-TO-DATE` and the database tests do not
execute at all — verified empirically (2026-08-28), where the configuration
cache was invalidated and `:server:test` was still `UP-TO-DATE`. With no cached
outputs, or after a source change, the task runs normally; the hazard is a
*silently reused* result, not a guaranteed skip, which is exactly why a green
run without the flag proves nothing about PostgreSQL.

Keep the flag on any run whose purpose is to prove PostgreSQL integration works.
Declaring the variable as a task input in `server/build.gradle.kts` (for example
an `inputs.property` backed by `providers.environmentVariable(...)`) would fix
reuse *across* configured and unconfigured states, so an ordinary run could no
longer be satisfied by output produced without the database. It still would not
guarantee that a given invocation reached the database now: an unchanged input
set with the variable already present remains up to date whether or not
PostgreSQL is currently running. For verification meant to prove the database is
reachable and exercised at this moment, use `--rerun-tasks` regardless. The
plain `:server:test` above remains the everyday command for runs that do not
depend on the database.

### Server Build

Windows:

    .\gradlew.bat :server:build

Linux/macOS/CI:

    ./gradlew :server:build

Status: VERIFIED

### Server Run

Windows:

    .\gradlew.bat :server:run

Linux/macOS:

    ./gradlew :server:run

Status: VERIFIED

Health endpoint:

    http://localhost:8080/health

Expected response:

    ChessGame server is healthy

The endpoint has been verified to return HTTP 200.

`8080` is only the fallback. The server listens on `PORT` whenever the
environment sets it, which is how a host routes to it (`M15.2`, `D036`); a value
that is not a port number fails the start rather than quietly using `8080`.

The server starts in one of two modes:

- with `DATABASE_URL` and `SUPABASE_URL` set, it migrates the database and serves
  the authenticated users, friends, series, game-command, realtime, dashboard,
  and history APIs;
- without them it logs a warning and serves `/health` alone, so the command still
  works on a machine with no database configured.

`/health` answers `200` in **both** modes, so read the body and not only the
status. In health-only mode it says so, and names what is missing:

    ChessGame server is healthy (health-only: DATABASE_URL and SUPABASE_URL are not set)

That matters most on a host: a deploy whose environment was never filled in
passes its health check and is reported live while serving nothing.

The full database-backed application also exposes `GET /health/database`. It runs
three fixed, sequential, read-only checks through Exposed and the request pool: one
successful Flyway migration exists, and the `games` and `game_series` tables are
readable. Empty game tables are healthy. It returns only `{"status":"ok"}` (`200`)
or `{"status":"unavailable"}` (`503`), with `Cache-Control: no-store`, and is not
registered in health-only mode. Render deliberately continues polling `/health`.
At 06:23 UTC on Monday, Wednesday and Friday,
`.github/workflows/database-availability.yml` first calls `/health` with a bounded
cold-start retry budget, then calls the database route with an independent bounded
retry budget. This separates application wake/liveness failures from deployed JDBC-path
failures without making Render poll the database continuously (`M23.18`).

`ChessServerConfig` points development Android clients at
`http://10.0.2.2:8080`, which is this machine as an emulator sees it. Since
`M14.5` the manifest grants `INTERNET`, and the `debug` source set's
`res/xml/network_security_config.xml` permits cleartext to `10.0.2.2` and
`localhost` only; the release configuration forbids cleartext entirely, so beta
and release traffic remains HTTPS-only (`D033`). The two-client emulator
play-through that proves this end to end was run for `M14.18` (2026-08-31); see
**Reaching the development server from an emulator** below for the one setup
step it needs.

### Server Image (Docker)

The image Render runs. Built and run locally exactly as the host builds and runs
it, which is the only way to check a deploy without deploying (`M15.2`, `D036`).

Build:

    docker build -t chessgame-server:local .

Run it the way a host does — the port from the environment, a free instance's
memory, secrets passed in rather than baked in:

    docker run --rm -p 10000:10000 --memory 512m       -e PORT=10000       -e DATABASE_URL="postgresql://chessgame:chessgame@postgres:5432/chessgame_dev"       -e SUPABASE_URL="https://rkwymrtqayyyfahfgmbm.supabase.co"       --network chessgame_default       chessgame-server:local

Status: VERIFIED (2026-09-01)

The whole of that, plus what a deploy actually depends on, runs as one command:

```bash
bash scripts/verify-server-image.sh
```

Status: VERIFIED (2026-09-01) — 8/8. It builds the image, runs it on the compose
network against the disposable local PostgreSQL, and checks that the server runs
as a non-root user, binds the port `PORT` names, answers `/health` without
claiming health-only, gets `MaxRAMPercentage`/`UseSerialGC` through to the JVM,
carries `db/migration/V1__initial_schema.sql` inside `server.jar`, verifies an
anonymous Supabase token and serves `/me` from the database, upgrades an
authenticated WebSocket and delivers the `connected` greeting, and refuses an
unauthenticated one with `401`. It never touches the beta database — that is
`scripts/verify-beta-database.sh`.

Two things about the build worth knowing before changing it:

- **`-PserverOnly=true` leaves `:chess-app` out.** `settings.gradle.kts` reads
  it (and `CHESSGAME_SERVER_ONLY`). Without it the build image would need an
  Android SDK and would fail at configuration time. Nothing else sets either, so
  `./gradlew build` and CI are unaffected — which also means CI does **not**
  exercise this mode. Build the image after changing module wiring.
- **`database/migrations/` must stay out of `.dockerignore`.**
  `server/build.gradle.kts` copies it onto the server's classpath, and a server
  that shipped without it starts cleanly and finds no schema to apply.

Local startup inside a 512 MB container was 2.6 seconds (2026-09-01). That is a
floor for a Render cold start, not an estimate of one: the host also has to
schedule an instance and pull the image.

### Infrastructure Checks (`infra/`)

`infra/gce/` holds the files for the Compute Engine VM of `M24` (`D117`). The VM exists in the stage
role, and Render still serves the beta. One command checks all of it, and the GitHub
workflows too:

```bash
bash infra/gce/check.sh
```

It needs only Docker, and takes about 30 seconds after the first run has built its image. It runs in
containers without a network, so it cannot reach a real account:

| Check | What it does |
|---|---|
| `shellcheck` | Every shell script, and that each is executable in git |
| `tests` | `infra/gce/test/*.bats`, each file in a Debian 13 container of its own |
| `systemd` | The units as they are installed on the VM. Any message is a failure |
| `caddy` | The Caddyfile in every mode, and that Google is each site's only certificate issuer (`D118`) |
| `actionlint` | Every workflow |

`infra-check.yml` runs the same command in GitHub Actions, on pushes to `main` and
`claude-autopilot` and on pull requests to `main`, when `infra/`, `scripts/load/`, a migration or a workflow
changes. It also runs the load tool's tests.

- **A new script:** Windows does not record the executable bit. Run
  `git update-index --chmod=+x <file>`, or the check fails.
- **The plan:** `infra/gce/provision.sh` prints every resource and its cost, and calls nothing without
  `--apply`. A test compares it with `infra/gce/test/provision-plan.expected`. After an intended
  change, write that file again: `infra/gce/provision.sh > infra/gce/test/provision-plan.expected`.
- **Real values** belong in `infra/gce/config.env`, which git ignores.
- **`release-gce.yml`** publishes releases for the VM (`M24.5`). Releases are on: the owner set
  `GCE_RELEASES_ENABLED` to `true` on 2026-12-28. A push to `main` that passes CI goes to stage by
  itself, if it is still `main`'s newest commit. Production needs a run started by hand, which the
  owner approves (`D120`).
- **Procedures** for the VM are in [`infra/gce/RUNBOOK.md`](../infra/gce/RUNBOOK.md).

### Load tool (`scripts/load/`)

Status: VERIFIED (2026-12-29, `M24.9`), against the local server and its disposable database.

Simulated players for the stage VM's load test. Each does what the app does: one socket, the game in a
push shown at once (`D123`) or reloaded over HTTPS when the push has none and may bring something new
(`D121`), the app's reconnect pauses, and never a command sent again blindly. `games pushed` and `reads
after a push`, among the counts, are how often each happened. `answer limits reached`, among the counts, is how often a push waited the full 1.5
seconds for the answer to the player's own command. It is not shown when that never happened. Pairs play a
scripted legal game of 84 plies, resign, and go on with the rematch. After every move the tool checks both
players' whole move list, so a lost or doubled move is a failure and not only a slow time. It exits 1 if a
gate of the design's section 9 is missed. A gate with nothing measured counts as missed.

It refuses every address but this machine and `https://api-stage.<domain>`, and the beta's Supabase project
always. Needs Node 22 or newer and no packages:

```bash
node --test "scripts/load/*.test.mjs"
```

**Locally first.** Git ignores `scripts/load/*.local.json`. Create `local.local.json` with `serverUrl`
`http://127.0.0.1:8099`, `supabaseUrl` `http://127.0.0.1:9999` and any `publishableKey`. Then, in Git Bash,
each in a window of its own:

```bash
node scripts/load/load.mjs issuer                       # a stand-in for Supabase sign-in
docker compose up -d && ./gradlew :server:installDist
PORT=8099 SUPABASE_URL=http://127.0.0.1:9999 \
  DATABASE_URL=postgresql://chessgame:chessgame@localhost:55432/chessgame_dev \
  server/build/install/server/bin/server
node scripts/load/load.mjs accounts --target local --total 100 --every 0
node scripts/load/load.mjs run --target local --phases 20:1 --move-every 1 --drop-every 10
```

The stand-in makes a new key and forgets its accounts at each start, so then delete
`local-accounts.local.json` too. Killing the server during a run is a good test of the tool: it must report
dropped sockets and failed requests, no wrong game, and everyone back.

**Against stage,** `stage.local.json` holds the stage addresses and the publishable key, never the
`service_role` key. Accounts are kept in `stage-accounts.local.json`: their tokens are credentials.

```bash
node scripts/load/load.mjs accounts --total 100         # one every 150 s: Supabase limits sign-ups by address
node scripts/load/load.mjs run --out <file>             # 20 players for 30 min, 40 for 15, 100 for 2
```

### Reaching the development server from an emulator

Status: VERIFIED (2026-08-31, `M14.18`)

**On an Android 16/17 emulator an app cannot reach the host through
`10.0.2.2`.** Measured on both `ChessPlayer1` and `ChessPlayer2`
(`android-37.1`, `ro.build.version.release` 17, API 37): a plain
`HttpURLConnection` to `http://10.0.2.2:8080/health` returns 200 as the `shell`
user and times out after 10–15 s as the app's own uid, while the same app uid
reaches `https://example.com` and the host's LAN address on the same port
without trouble. The app therefore signs in to Supabase and then fails on its
first call to the Chess server, which the shell reports only as
`Could not reach the server`.

Use `adb reverse` and point the build at `localhost` instead:

    adb -s emulator-5554 reverse tcp:8080 tcp:8080
    adb -s emulator-5556 reverse tcp:8080 tcp:8080

Windows:

    $env:SUPABASE_ANON_KEY = "<publishable key>"
    .\gradlew.bat :chess-app:assembleDebug "-PchessServerUrl=http://localhost:8080"

Linux/macOS:

    SUPABASE_ANON_KEY=<publishable key>       ./gradlew :chess-app:assembleDebug -PchessServerUrl=http://localhost:8080

`chessServerUrl` follows the same pattern as `supabaseAnonKey`: a Gradle
property, a `gradle.properties` entry, or the `CHESS_SERVER_URL` environment
variable, defaulting to `http://10.0.2.2:8080` when none is given (`D034`).
`localhost` is already one of the two addresses the debug network security
configuration permits in the clear, and a `reverse` map does not survive the
emulator restarting, so re-run it after a cold boot. A release build is
unaffected: it forbids cleartext outright.

### Gradle Project Structure

Windows:

    .\gradlew.bat projects

Status: VERIFIED

Expected modules:

- `:chess-app`
- `:chess-core`
- `:server`

## Local PostgreSQL

Status: VERIFIED (2026-08-26)

The local database is a disposable Docker container defined in `compose.yaml` at
the repository root. It is development/test only — never a production or beta
environment — and its credentials are deliberately non-secret local values.

|                      |                                                                    |
| -------------------- | ------------------------------------------------------------------ |
| Image                | `postgres:18-alpine` (PostgreSQL 18.6)                             |
| Container            | `chessgame-postgres`                                               |
| Host port            | `55432` (so an installed local PostgreSQL on `5432` is left alone) |
| User / password      | `chessgame` / `chessgame` (local throwaway values)                 |
| Development database | `chessgame_dev`                                                    |
| Test database        | `chessgame_test`                                                   |
| Test template        | `chessgame_test_template` (made by the server tests)               |

### Start

    docker compose up -d

Status: VERIFIED (2026-08-26)

Wait until it reports healthy:

    docker compose ps

### Stop, keeping the data

    docker compose stop

### Reset — throw the database away and start clean

    docker compose down -v
    docker compose up -d

Status: VERIFIED (2026-08-26)

`down -v` removes the data volume. The next `up` re-runs
`database/init/01-create-test-database.sql`, which recreates `chessgame_test`
alongside `chessgame_dev`.

### Open a psql session

    docker compose exec postgres psql -U chessgame -d chessgame_dev
    docker compose exec postgres psql -U chessgame -d chessgame_test

Status: VERIFIED (2026-08-26)

`psql` is not needed on the host; it runs inside the container.

### Connection URLs

    postgresql://chessgame:chessgame@localhost:55432/chessgame_dev
    postgresql://chessgame:chessgame@localhost:55432/chessgame_test

These are also in `.env.example` as `DATABASE_URL` and `TEST_DATABASE_URL`.
Integration tests read them from the environment (`.env` is git-ignored); the
committed template holds only these local throwaway values.

How migrations are applied is documented in the next section.

### The fast test database

Status: VERIFIED (2026-12-29)

`postgres-test` is a second service in `compose.yaml`, and the recommended database for
server tests. It runs with `fsync`, `synchronous_commit` and `full_page_writes` off, so
PostgreSQL does not wait for the disk each time a test creates or drops a database. A crash
can lose or corrupt its data, so never keep anything worth having in it.

It is in the `test` Compose profile, so a plain `docker compose up -d` leaves it alone.
Start it by name, and wait until it is healthy:

    docker compose up -d --wait postgres-test

It listens on `127.0.0.1` only, on port `55433`, and has one database, `chessgame_test`:

    postgresql://chessgame:chessgame@127.0.0.1:55433/chessgame_test

Set `TEST_DATABASE_URL` to that. `.env.example` still names the `postgres` service's test
database on `55432`, which also works but is slower.

Stop it, keeping the data:

    docker compose stop postgres-test

Remove it and its data. Naming the service leaves `postgres` and its data alone; do not use
`docker compose down -v` for this, which removes the development database too:

    docker compose rm --stop --force --volumes postgres-test

A second checkout can run its own at the same time. In that checkout's git-ignored `.env`,
set a different port, and a `COMPOSE_PROJECT_NAME` of its own if it has none:

    CHESSGAME_TEST_DB_PORT=55434

Its `TEST_DATABASE_URL` must then use that port.

Do not put real secrets in this document.

## Database Migrations

Status: VERIFIED (2026-08-26)

Migrations are plain, forward-only SQL files in `database/migrations/`, applied by
Flyway. The SQL files are the source of truth for the schema — nothing generates
them from Kotlin.

### File naming

    database/migrations/V<version>__<description>.sql

for example `V1__initial_schema.sql`. Versions are applied in numeric order and a
file that has been applied is never edited; a correction is a new file with the
next version.

The build copies `database/migrations/*.sql` onto the server's classpath at
`db/migration` (Flyway's default), so the server and the tests migrate from
exactly the same files.

### Applying migrations

`com.jmussel.chessgame.server.db.Migrations`:

    Migrations.migrate(dataSource)        // apply everything outstanding
    Migrations.appliedVersions(dataSource) // what this database has already run
    Migrations.reset(dataSource)          // drop everything and re-apply

`migrate` is repeatable: Flyway records applied versions in `flyway_schema_history`,
so the same call is safe on a fresh database, a half-migrated one, and one that is
already current.

`reset` is destructive — it runs a Flyway `clean()`, which drops everything in the
schema — so since `M15.5` it refuses unless the database is disposable. The rule is
in `DisposableDatabase` and is deliberately narrow: only a `localhost`,
`127.0.0.1`, or `::1` host qualifies, which is the `compose.yaml` container and CI's
service container. Anything else, including a URL that cannot be parsed, is refused
with a `NotADisposableDatabaseException` naming the host, and the refusal happens
before anything is dropped. The address checked is the one the live JDBC connection
reports, not one a caller passes in.

This matters because `D035` makes the beta share the `ChessGame Dev` Supabase
project: without the guard, a `TEST_DATABASE_URL` pointing there would drop beta
data that the Supabase Free plan cannot restore. Every server test run is destructive:
`DatabaseTestSupport` calls `Migrations.reset` on its template database and drops the
test database itself, checking the same guard before each drop.

To destroy a non-loopback database deliberately, set the override to exactly this
value — no other value is accepted, so nothing already exported can enable it by
accident:

    CHESSGAME_ALLOW_DESTRUCTIVE_RESET=i-know-this-destroys-data

`migrate` is not guarded. It is forward-only and idempotent, and the server calls it
on startup against whatever database it is deployed with.

`DatabaseConfig.fromEnvironment()` builds the pooled `DataSource` from
`DATABASE_URL` (or `TEST_DATABASE_URL`).

### Running against the local database

Start the fast test database (see **The fast test database**), then run the server
tests with it configured:

    docker compose up -d --wait postgres-test

Windows (PowerShell):

    $env:TEST_DATABASE_URL = "postgresql://chessgame:chessgame@127.0.0.1:55433/chessgame_test"
    .\gradlew.bat :server:test --rerun-tasks

Linux/macOS:

    TEST_DATABASE_URL=postgresql://chessgame:chessgame@127.0.0.1:55433/chessgame_test ./gradlew :server:test --rerun-tasks

Status: VERIFIED (2026-08-26)

`--rerun-tasks` is part of the recipe: the variable is not a declared task
input, so without the flag Gradle may reuse prior output and report
`:server:test UP-TO-DATE`; when that happens, the database tests do not run. See
**Server Tests** for the detail.

When `TEST_DATABASE_URL` is not set, the database-backed tests report themselves
as passing without touching a database, so `./gradlew build` works on a machine
with no PostgreSQL. CI sets the variable against its own PostgreSQL service
container, so they always run there.

How the test database is reset: the first test in a run that needs a migrated database
builds a template, named after the test database plus `_template`, with the real
`Migrations.reset`. Each such test then drops the test database and creates it again as a
copy of the template, which is much faster than migrating it. The template is rebuilt by
every run, so it is never out of date. Tests of the migrations themselves still run them
on an emptied test database.

So the user in `TEST_DATABASE_URL` must be allowed to create and drop databases, and to
connect to the server's `postgres` database, as the ones in `compose.yaml` and CI are.
Two runs must not share a test database at the same time. If a run is stopped between the
drop and the copy, the test database is missing until the next migrated test creates it.

For a completely fresh test database, remove `postgres-test` with its data and start it
again (see **The fast test database**).

## Environment Variables

Expected categories may include:

```text
DATABASE_URL
TEST_DATABASE_URL
SUPABASE_URL
SUPABASE_ANON_KEY
SUPABASE_JWKS_URL
PORT
```

`.env.example` at the repository root is the committed template. `DATABASE_URL`
and `TEST_DATABASE_URL` point at the local disposable database (see **Local
PostgreSQL**); `SUPABASE_URL` and `SUPABASE_JWKS_URL` are filled in (see
**Supabase Development Project**), and `SUPABASE_ANON_KEY` is left blank for you
to fill in locally.

Copy it to `.env`, which is git-ignored, for local values.

`PORT` is not in `.env.example` and should not be set locally: it is supplied by
whatever runs the process. Render sets it, the server binds it, and `8080` is the
fallback for a machine where nothing does (`D036`).

Never commit:

- passwords,
- service-role secrets,
- private signing keys,
- production credentials.

## Supabase Development Project

Status: VERIFIED (2026-08-26)

The shared development environment. This is *not* the disposable local database —
that is the Docker container under **Local PostgreSQL**, which stays the target
for tests.

|               |                                                                          |
| ------------- | ------------------------------------------------------------------------ |
| Project       | `ChessGame Dev`                                                          |
| Project ref   | `rkwymrtqayyyfahfgmbm`                                                   |
| Region        | `us-east-2`                                                              |
| PostgreSQL    | 17.6 (`db.rkwymrtqayyyfahfgmbm.supabase.co`)                             |
| API URL       | `https://rkwymrtqayyyfahfgmbm.supabase.co`                               |
| Auth issuer   | `https://rkwymrtqayyyfahfgmbm.supabase.co/auth/v1`                       |
| JWKS          | `https://rkwymrtqayyyfahfgmbm.supabase.co/auth/v1/.well-known/jwks.json` |
| Token signing | `ES256` (EC key, served from JWKS)                                       |

None of the above is a secret — the project ref and API URL ship inside the
Android app. Keys are a different matter and are never committed.

### Anonymous authentication

Anonymous sign-ins are enabled (`D006`), verified on 2026-08-26 by posting to
`/auth/v1/signup` with the publishable key and receiving a session whose token
carries `"is_anonymous": true` and `amr` method `anonymous`. That check leaves a
throwaway anonymous user behind in the development project, which is harmless.

### Getting the keys

    supabase projects api-keys --project-ref rkwymrtqayyyfahfgmbm

Status: VERIFIED (2026-08-26)

Put the publishable (`anon`) key in your local `.env` as `SUPABASE_ANON_KEY`;
`.env` is git-ignored. The `service_role` key is a full-access secret: it never
belongs in the Android app, in this repository, or in a log.

The database password is not retrievable from the CLI — reset or copy it from the
project's dashboard when a direct database connection is needed.

### Building the Android app against it

The app reads the URL and publishable key as `BuildConfig` fields. Supply the key
with `-PsupabaseAnonKey=...`, a `supabaseAnonKey` entry in `gradle.properties`,
or the `SUPABASE_ANON_KEY` environment variable; the URL defaults to the project
above. Setting `SUPABASE_URL` and `SUPABASE_ANON_KEY` also switches on the live
tests — `SupabaseLiveAuthTest` (the two auth calls) and `AppStartupLiveTest`
(the app's startup path end to end) — which are otherwise no-ops:

    $env:SUPABASE_ANON_KEY = "<publishable key>"
    $env:SUPABASE_URL = "https://rkwymrtqayyyfahfgmbm.supabase.co"
    .\gradlew.bat :chess-app:testDebugUnitTest --rerun-tasks

Status: VERIFIED (2026-08-28, `M14.6`)

`--rerun-tasks` matters for the same reason it does for the server tests: the
variables are not declared task inputs, so without it Gradle can report the test
task `UP-TO-DATE` and the live tests never run.

Each live run leaves one throwaway anonymous user in the development project.

### The application schema on the Supabase database

- The schema in `database/migrations/` has been applied to the Supabase database
  since `M15.3` (2026-08-31). Under `D035` that is this same project rather than
  a separate beta one, so it now holds beta game data and the warnings under
  **Beta Deployment** apply to it.

### Building the Android beta (`M15.4`)

Status: VERIFIED (2026-09-02), including the play-through against the deployed
service on the `ChessPlayer1` emulator.

A beta build is an ordinary release build pointed at the deployed HTTPS endpoint
through the same `chessServerUrl` input a development build uses (`D034`) — the
address is build configuration, never a literal in application source:

    .\gradlew.bat :chess-app:assembleRelease `
      "-PchessServerUrl=https://chessgame-hit7.onrender.com" `
      "-PsupabaseAnonKey=<publishable key>"

What makes that a beta rather than a development build:

- **HTTPS and WSS only.** The release network security configuration forbids
  cleartext outright, and only the `debug` source set permits it, to `10.0.2.2`
  and `localhost` (`D033`). `ChessServerConfig.webSocketUrl` turns `https` into
  `wss`, so the socket is exactly as protected as the rest of the traffic.
- **Forgetting the address is a loud failure, not a silent one.**
  `ChessAppDependencies` passes `BuildConfig.DEBUG` as the cleartext allowance,
  so a release build left on the emulator-loopback default refuses at startup and
  says how to fix it. Without that it would install, launch, and fail every
  request against the network security configuration, explaining nothing.
- **No secret is committed.** The publishable key is supplied at build time
  exactly as it is for a development build, and the beta `DATABASE_URL` never
  reaches the app at all — it is the server's, and lives only in Render's
  environment.

The check is *not* a Gradle-configuration failure on purpose: `.\gradlew.bat
build` assembles the release APK with the ordinary defaults, so failing there
would break the normal build and CI with it.

**The service sleeps, and the app has to say so.** Startup and canonical reloads
retry with capped exponential backoff under a configurable deadline
(`ServerWakePolicy`, default 150 s against the 59.0 s / 64.5 s cold starts
measured in `M15.2`), and the startup screen shows *"Waking the server…"* rather
than an error while that is happening. Mutating commands are deliberately **not**
retried: a move carries the version it was decided against, and re-sending it is
settled by the server's version guard, not by a client loop (`D021`).

The deadline is checked between attempts, so every HTTP request also has an
overall 30 s limit (`httpRequestTimeout`, `D074`). Without it, one request that
never finished held startup on *"Waking the server…"* indefinitely (`M17.8`). The
realtime WebSocket is exempt.

## Local Logs

Status: VERIFIED (2026-08-26, `M16.5`)

Ktor logs to standard output through `server/src/main/resources/logback.xml`,
which is suitable locally and for a beta host that collects process output.
The root level is `INFO`; Netty, Exposed, and Hikari are reduced to `WARN`.

Request logging records only method, path, response status and, when the caller is known, internal user ID. `/health` is
filtered out. It deliberately does not record headers or bodies, so bearer
tokens, refresh tokens, the Supabase key, and duplicate copies of game state do
not enter logs.

Accepted commands log their decision at `DEBUG` because the durable audit event
already records them. Refused commands log at `INFO` with action, user id, game
id, expected version, and outcome. Do not enable generic header/body logging to
debug a request; add narrowly scoped structured context and a test proving that
credentials and canonical state are absent.

## CI

CI provider: GitHub Actions

Workflow file:

    .github/workflows/ci.yml

The other workflows are `infra-check.yml` and `release-gce.yml` (**Infrastructure Checks** above) and
`database-availability.yml`, the scheduled health probe (`M23.18`).

Triggers:

- pushes to `main`
- pushes to `claude-autopilot`
- pull requests targeting `main`

None of these starts a run when every changed file is Markdown (`paths-ignore`, `D094`).
GitHub judges a push by everything in it, and a pull request by its whole diff, so any
other changed file still starts a run.

Actions used (kept current to avoid GitHub runner deprecation warnings):

- `actions/checkout@v7`
- `actions/setup-java@v5` (Temurin, Java 24)
- `gradle/actions/setup-gradle@v6`

The job also starts a disposable `postgres:18-alpine` service container and sets
`TEST_DATABASE_URL` to point at it, so the server's database-backed assertions
run for real in CI instead of returning without exercising PostgreSQL. Its
credentials are throwaway CI values.

Before the build, a step turns off `fsync`, `synchronous_commit` and `full_page_writes`
in that container, prints the three settings, and fails if any is still on. PostgreSQL
then stops waiting for the disk, at the cost of losing data in a crash. That is safe only
because CI throws the database away with the job. Locally, only the `postgres-test` service
does the same (see **The fast test database**).

The workflow then runs a single aggregate step:

    ./gradlew :server:test build --continue -x :chess-app:lintVitalAnalyzeRelease

`:server:test` is part of `build`. It is named first so that this one long task starts
early and overlaps the rest. `--continue` reports every failing task instead of stopping
at the first. `build` covers ktlintCheck,
`chess-core` and `chess-ai` tests, `server` tests + distribution,
Android debug/release unit tests, Android lint, and the Android APKs. If a
future need arises to split CI into parallel jobs, keep `./gradlew build` as the
union of what those jobs run.

`-x :chess-app:lintVitalAnalyzeRelease` skips an unused analysis. Because `build` runs the
full `lint` in the same command, the Android plugin skips the lintVital report, which is
the only thing that reads it. Remove the flag if `lint` ever leaves the command, and after
every Android plugin upgrade check that `lintVitalReportRelease` is still skipped.

Required policy:

- CI must remain green for verified work.
- Do not ignore a failing required CI check.
- Fix failures caused by the current change before treating work as complete.
- After changing the workflow file or action versions, confirm the next run on
  `main` or `claude-autopilot` is green.

Status: the workflow is the single Gradle step above plus
PostgreSQL and the step that prepares it, using `actions/checkout@v7`,
`actions/setup-java@v5`, and `gradle/actions/setup-gradle@v6`. It was first proved green
on `claude-autopilot` commit `0ef3228d5e509faa2fb9be4df3efcd125d283042` — GitHub Actions run
[33022371135](https://github.com/jmusselman2/ChessGame/actions/runs/33022371135),
job `Build and Test`, conclusion `success` (2026-08-26) — and has gated every
task since. Do not read that run as the current state: the authoritative answer
is the run for the latest push to `claude-autopilot` that changed more than Markdown,
which `gh run list` will show.

### Remote CI Gate (autonomous workflow)

In the continuous autonomous workflow (`docs/AUTONOMOUS-DEVELOPMENT.md`), a task
may be marked `DONE` once local `./gradlew build` passes, but the workflow may
**not** start the next task until the pushed `claude-autopilot` commit has passed
its required GitHub Actions run. A push that changes Markdown files only starts no `CI`
run, so there is nothing to wait for; an earlier code commit still needs its own green
run. Claude pushes `claude-autopilot` only; the owner brings `main` and
`codex-autopilot` up to date by hand (`D094`).

Monitor the run with the GitHub CLI, and confirm it is the run for the commit
you just pushed:

    git rev-parse HEAD
    gh run list --branch claude-autopilot --limit 10
    gh run watch <run-id> --exit-status
    gh run view <run-id> --log-failed

- Match the run's head SHA to `git rev-parse HEAD`. Do not accept the latest
  unrelated run, a run for an older commit, or an in-progress run as passing the
  gate. If a Markdown-only push followed the code, match the code commit's SHA instead.
- If `gh` is not installed, `gh auth status` fails, or the repo is not
  reachable, that is a **missing external prerequisite**: stop per the Stop
  Conditions in `docs/AUTONOMOUS-DEVELOPMENT.md`. Do not silently skip the
  remote CI gate.
- A failing run is normally a config/implementation problem — diagnose, fix,
  re-run `./gradlew build` locally, commit, push, and watch CI again using the
  same failure-escalation ladder.

## Verification Policy

For every behavior change:

1. run relevant narrow tests,
2. run affected-module tests,
3. build/check the affected module,
4. run the single aggregate command `./gradlew build` when the change can touch
   more than one module (and always before marking a backlog task `DONE`),
5. run `git diff --check` and fix every reported whitespace error before
   committing,
6. inspect `git status`,
7. inspect `git diff`.

`git diff --check` must report nothing (exit 0) before any commit. If it flags
trailing whitespace or a stray conflict marker on a line the change touched, fix
that line — do not commit over it.

Do not rely on Android manual testing for chess-rule correctness.

Do not mark a test skipped or weaken an assertion merely to obtain a green build when the test represents a documented requirement.

## Beta Deployment

`M14.18` verified the Android multiplayer flow end to end on 2026-08-31, and
the project owner accepted `D032`'s free-tier provider decision and its
operational limits the same day, which completed `M15.1`. That acceptance
cleared the recurring-cost stop condition **only**. It did not authorize
creating or changing paid resources, attaching a payment method, deploying, or
handling beta credentials — `M15.2` and `M15.3` each still need their own
explicit human authorization.

Confirmed terms as of 2026-08-31 (numbers and references in `D032`):

|                                      |                                                                                              |
| ------------------------------------ | -------------------------------------------------------------------------------------------- |
| Render Free instance hours           | 750 per workspace per calendar month; Free web services suspended until next month when gone |
| Render Hobby workspace (`$0`)        | 5 GB outbound bandwidth, 500 build pipeline minutes, up to 25 services                       |
| Render Free sleep                    | spins down after 15 min without traffic; roughly a one-minute cold start                     |
| Render over-quota, no payment method | services spin down until the next month; no charge                                           |
| Render scaling                       | Free instance type is single-instance; autoscaling needs Pro                                 |
| Supabase Free                        | 2 active projects per org, 500 MB database, 1 GB storage, 5 GB egress + 5 GB cached, 50k MAU |
| Supabase Free pausing                | project paused after one week of inactivity                                                  |
| Supabase Free over-quota             | notified, grace period, then restricted under Fair Use (`402`); no charge                    |
| Supabase Free backups                | none; no point-in-time recovery                                                              |

**The beta reuses `ChessGame Dev` (`D035`).** No second Supabase project is
created. Development and beta share that project's identities (`auth.users`),
its quotas, and its availability; a pause or a Fair Use restriction stops both.
Game data does **not** mix: local development and CI keep using the disposable
Docker PostgreSQL under **Local PostgreSQL**, and the application schema goes
into the Supabase database only for the beta. That separation is the
`DATABASE_URL` / `TEST_DATABASE_URL` value, so treat those variables as the
thing protecting beta data.

Two rules follow, and `M15.5` enforces the first in code:

- **Never point `TEST_DATABASE_URL` at the Supabase database.** The server tests
  drop and re-create the database it names. Supabase Free has no backups or
  point-in-time recovery.
- **Keep the beta `DATABASE_URL` out of your `.env`.** It belongs only in the
  Render environment.

**The beta `DATABASE_URL` must go through the Shared Pooler.** Render is
IPv4-only and a Supabase project's direct database endpoint
(`db.<ref>.supabase.co`) is IPv6-only unless the paid IPv4 add-on is bought,
which the `$0` boundary forbids. Use Supavisor at
`aws-<region>.pooler.supabase.com` in **session mode on port 5432** — IPv4-only
on every tier including Free. Do not use transaction mode on port 6543: it does
not support prepared statements, which Exposed over HikariCP relies on.
Session mode also keeps a connection's `SET`s for as long as the connection is
open, which is how the request connections get their time limits (`D077`).

### Beta database connection (`M15.3`)

Status: VERIFIED (2026-08-31) for everything that does not need the database
password; applying the migrations is blocked on that one value.

The beta database is this same project's PostgreSQL (`D035`), reached through the
Supavisor **session** pooler:

    postgresql://postgres.rkwymrtqayyyfahfgmbm:<password>@aws-0-us-east-2.pooler.supabase.com:5432/postgres?sslmode=require

Every part of that is settled:

|                |                                                                                                                                                                                            |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Cluster        | `aws-0-us-east-2` — confirmed against the pooler on 2026-08-31: `aws-0` reaches password authentication, `aws-1` answers `(ENOTFOUND) tenant/user postgres.rkwymrtqayyyfahfgmbm not found` |
| Port           | `5432`, session mode — transaction mode on `6543` has no prepared statements, which Exposed over HikariCP needs (`M15.1`)                                                                  |
| Username       | `postgres.<project-ref>`, the pooler's tenant form, not plain `postgres`                                                                                                                   |
| `sslmode`      | `require`, carried in the URL                                                                                                                                                              |
| Why not direct | `db.rkwymrtqayyyfahfgmbm.supabase.co` is IPv6-only and does not resolve on an IPv4-only host such as Render, which was reconfirmed here                                                    |

`DatabaseConfig.fromUrl` now carries the query string through onto the JDBC URL
and percent-decodes the credentials, so `?sslmode=require` survives and a
generated password with escaped characters works. Before `M15.3` the query string
was dropped, which would have connected in the clear.

**The one value that is not here.** The database password cannot be read from the
CLI — `supabase projects api-keys` returns API keys, not it — so it has to come
from the project dashboard under *Settings → Database*. Put the whole URL above,
with the password filled in, into your git-ignored `.env` as `BETA_DATABASE_URL`.
It is never committed, and it must never be set as `DATABASE_URL` or
`TEST_DATABASE_URL`, which stay pointed at the disposable container (`M15.5`
enforces the second of those).

Then apply the migrations and verify the whole chain with one command — it starts
the server against the beta database, which migrates on startup, signs in
anonymously, and calls `/me` so Supabase issuing, JWKS verification, and a
database-backed write are all exercised:

```bash
bash scripts/verify-beta-database.sh
```

In normal operation `BETA_DATABASE_URL`'s value belongs in Render's environment
as `DATABASE_URL`, not in anyone's `.env`.

**TLS is the client's job here.** The pooler accepts `sslmode=disable` — verified
2026-08-31, it connected in the clear when asked — so nothing but `sslmode=require`
in the URL keeps beta traffic encrypted. Check the client's own view rather than
`pg_stat_ssl`: behind Supavisor that view describes the pooler-to-PostgreSQL hop
inside Supabase and reads `false` even over a TLS client link.

    docker compose exec -T postgres psql "$BETA_DATABASE_URL" -c '\conninfo'

Status: VERIFIED (2026-08-31) — `SSL Connection | true`, TLSv1.3,
`TLS_AES_256_GCM_SHA384`.

### Exporting the beta database

Status: VERIFIED (2026-08-31)

Supabase Free has no automatic backups and no point-in-time recovery, and since
`D035` there is no second project holding an untouched copy. This is the whole of
the recovery story, so run it before anything risky and on whatever cadence the
beta deserves:

    docker compose exec -T postgres pg_dump "$BETA_DATABASE_URL"       --schema=public --no-owner --no-acl > beta-backup.sql

`--schema=public` keeps it to the application's own tables. Without it the dump also carries Supabase's internal `auth` and `storage`
schemas, which are not yours to restore. `--no-owner --no-acl` keeps it
restorable into a database with different role names.

Write the dump somewhere outside the repository: it contains beta players' data
and `.gitignore` does not know about it.

The beta, as distinct from local development:

```text
Ktor beta host:      Render Free Web Service "ChessGame" (Oregon), Docker runtime
Beta API base URL:   https://chessgame-hit7.onrender.com  (live since 2026-09-02)
How beta deployment is performed:
                     Render builds ./Dockerfile from the tracked branch and runs
                     the image; auto-deploy fires on each commit to that branch.
                     DATABASE_URL and SUPABASE_URL come from the service's
                     environment. Nothing is deployed from a developer machine.
How Android selects beta endpoint:
                     Done — M15.4. Build configuration, not a literal in source;
                     development builds keep the emulator-loopback default
                     (D033, D034).
How beta Supabase differs from local/test (`D035`: same project as development
for auth and the beta database; local/test remain the Docker PostgreSQL):
                     Auth is the one ChessGame Dev project everywhere. The beta's
                     game data is that project's PostgreSQL, reached through the
                     Supavisor session pooler; local and CI game data stay in the
                     disposable Docker PostgreSQL. DATABASE_URL is the whole of
                     that separation.
```

### The Render service, and what is configured on it

A Render Web Service exists. It was created by hand on 2026-08-28 as an early
test of the hosting resource, **not** as M15 deployment work. **Do not create a
second service** — `M15.2` configures and deploys to this one.

Read back from the Render API on 2026-09-01, so this is the service's actual
state rather than a plan:

```text
Render service name: ChessGame
Service id:          srv-da8qq8afngtc7388b690
Workspace:           ChessGame (tea-da8qj0e7bikc73d17ov0)
Type / runtime:      Web Service, Docker
Plan:                free
Region:              oregon
Repository / branch: jmusselman2/ChessGame, main
Dockerfile / context: ./Dockerfile, .
Health check path:   /health
Auto-deploy:         yes, on commit
Instances:           1
Suspended:           no
Public URL:          https://chessgame-hit7.onrender.com
```

`render.yaml` at the repository root is that configuration written down, so a
change to it is reviewable in a diff. The service stays dashboard-managed;
adopting it into a Blueprint is a deliberate human step and applying the file as
a *new* Blueprint would create the second service `D032` warns against (`D036`).

Note what is **not** in that list: `DATABASE_URL` and `SUPABASE_URL`. They are
supplied in Render's environment and are what `render.yaml` marks `sync: false`.
Without them the service starts in health-only mode, passes its health check, and
reports as a successful deploy while serving nothing — so check the `/health`
body after the first deploy, not just the status.

Where the beta actually stands, so no step is assumed from the existence of the
service:

| State                                             | Status                                                                                                                                        |
| ------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Hosting resource exists                        | **Done**, manually, outside the backlog                                                                                                       |
| 2. Ktor is deployment-ready for Render            | **Done** — `M15.2`, verified 2026-09-01                                                                                                       |
| 3. Beta Supabase/database/auth configured         | **Done** — `M15.3`, verified 2026-08-31                                                                                                       |
| 4. Deployment succeeds and `/health` is reachable | **Done** — building since 2026-09-01; `dep-dabqj2eq1p3s73fs2sog` (`2be1f06`) is `live`, serving out of health-only mode, confirmed 2026-09-02 |
| 5. Android beta points at the deployed service    | **Done** — `M15.4`, play-through on the `ChessPlayer1` emulator 2026-09-02                                                                    |

Three deploys failed, the last of `b54a40e` on 2026-08-31, all during the Docker
build (`build_failed`). That was expected and is now addressed: the repository
had no `Dockerfile`, which was `M15.2`'s first acceptance criterion. Do not treat
those failures as a regression to chase. Every deploy since the `Dockerfile`
landed has built successfully, starting with `036a1a18` at `2026-09-01T04:44:10Z`
— note that Render's `deactivated` status means a deploy that went live and was
later superseded, **not** one that failed.

**The service has been live since 2026-09-02.** Auto-deploy fires on each commit to `main`. On
2026-12-28 it served build `937ce81`, on the Java 25 image (`M24.7`). At the first deploy,
`claude-autopilot` had been integrated into `main` (both were `2be1f06`), and deploy
`dep-dabqj2eq1p3s73fs2sog` finished `live` at `2026-09-02T04:47:28Z`.
`curl https://chessgame-hit7.onrender.com/health` returned `200`
`ChessGame server is healthy` with **no** `(health-only: ...)` suffix, so both
`DATABASE_URL` and `SUPABASE_URL` were set on the service and it was serving the
real API rather than the health-only fallback.

**M19 re-evaluation (2026-09-16).** The existing service was already
auto-deployed from `main`, then at `1f17312848a6d6c9499c0accbd7eb6401f44e657`.
A cold health request returned HTTP 200 after 54.329 seconds with
`ChessGame server is healthy (build 1f17312)`. The evaluator's authenticated
HTTPS/WSS smoke covered session reuse, usernames, friends, groups, parallel
series, a legal move and opponent update, stale-state recovery, undo,
resignation/rematch/rotation, explicit exit, unfriending, dashboard, and
history. The group flow covered eligible additions and transitive membership;
the direct `InviteEligibility` rule remains an automated local check because
`D064` deliberately gives it no table-creation API caller. Direct Flyway-history
and pre-upgrade-row inspection remains blocked without a beta database
credential, and deployed-log inspection remains blocked without a Render API
credential; local PostgreSQL migration and forced-failure tests supply the
corresponding non-beta evidence. See
`evals/runs/2026-09-17-e2b3287/M19/re-evaluation-test-report.md`.

Free-plan behaviour, now measured rather than expected: the service spins down
after about 15 idle minutes and the next request pays a significant cold start.
Measured 2026-09-02, `GET /health` over HTTPS:

| Idle before the request | First request | Warm requests after |
| ----------------------- | ------------- | ------------------- |
| ~21 min                 | **59.0 s**    | 0.43 s, 0.20 s      |
| ~20 min                 | **64.5 s**    | 0.28 s              |

A request only 7 minutes after the previous one returned in 0.25 s — inside the
15-minute window, so the instance was still up. That is the shape to expect: a
sleeping service costs about a minute, a woken one costs nothing.

Two samples are not a guaranteed upper bound (`D032` says there is none), but
they agree with Render's documented "roughly a minute" and are consistent enough
to design against: `M15.4`'s startup deadline needs comfortable headroom above
60 s, and the UI must read that first minute as *waking*, not as failure.

Do not put production or beta secrets directly in Git.

### What the live deployment needed

Steps 1–3 below were done by a human — the integration and the environment
variables between 2026-09-01 and 2026-09-02, the deploy automatically from the
commit — and step 4 was measured from here. They are kept for the record, and
nothing remains outstanding. The autonomous loop prepares and verifies
artifacts and may read service state, but does not deploy, set environment
variables, or handle credentials (`D032` acceptance, `M15` milestone note).

1. ~~**Give the service a branch that contains the `Dockerfile`.**~~ **Done** —
   `claude-autopilot` was integrated into `main`; both were `2be1f06`.

2. ~~**Put the beta environment variables on the service.**~~ **Done** — proven
   by the `/health` body, which no longer reports health-only. For reference, the
   two are `DATABASE_URL` (the session-pooler URL under **Beta database
   connection** above, with the password and `?sslmode=require`, held in the
   owner's git-ignored `.env` as `BETA_DATABASE_URL`) and `SUPABASE_URL`
   (`https://rkwymrtqayyyfahfgmbm.supabase.co`).

3. ~~**Deploy, and read the `/health` body.**~~ **Done** — builds have succeeded
   since `036a1a18` on 2026-09-01; auto-deploy then fired on `2be1f06` and
   `dep-dabqj2eq1p3s73fs2sog` went `live` at `2026-09-02T04:47:28Z`.
   `curl https://chessgame-hit7.onrender.com/health` returns
   `ChessGame server is healthy` without `(health-only: ...)`.

4. ~~**Measure cold starts.**~~ **Done** — two samples, 59.0 s and 64.5 s after
   ~20 idle minutes, against 0.20–0.43 s warm. See the table above.

5. ~~**Confirm no payment method is attached to the `ChessGame` workspace.**~~
   **Done** — confirmed by the project owner on 2026-09-02. It cannot be read
   from the repository or the service API, so this rests on that report; the Free
   plan and the single instance were confirmed from the API above.

6. ~~**Check Render usage after the play-through.**~~ **Done** — about **0.1 MB**
   of bandwidth over the whole session, including the deploy, the cold starts,
   the play-through, and the traffic to Supabase, against the Hobby workspace's
   5 GB monthly allowance. `plan: free`, `numInstances: 1`, `suspended:
   not_suspended`, no automatic upgrade.

Nothing is outstanding: `M15.2` and `M15.4` are both `DONE` as of 2026-09-02.

**Installing a beta build to test it.** A release APK built with no signing
properties is unsigned and cannot be installed at all. Signing it is what makes it
distributable, and how to do that is under **Distributing a beta build** below
(`M17.1`, `D040`). The local debug keystore is *not* the way — see `D040`.

**What the 2026-09-02 play-through showed.** Against a service that had been idle
about three hours, the app showed "Waking the server…" rather than an error,
reached username onboarding once awake, loaded the dashboard, and played `e2e4`,
which came back as version 1 with the move listed. A WSS connection to
`wss://chessgame-hit7.onrender.com/ws` delivered `{"type":"connected"}`. Two
throwaway accounts, `BetaProbe1` and `BetaProbe2`, and one game now exist in the
beta database — `D035`'s accepted tradeoff.

### Distributing a beta build (`M17.1`)

Status: VERIFIED (2026-09-02) for everything the repository controls — the
signing configuration, the build command, and `scripts/verify-beta-apk.sh`. The
key itself, and the act of handing an APK to a friend, are the project owner's
(`D040`); nothing below has been run against the real beta key.

**One-time: create the beta signing key.** Keep it outside the repository —
`~/keys/chessgame-beta.p12` or anywhere else that is backed up. Losing it means
no tester can be given an update without uninstalling first, because Android
refuses an update signed by a different key.

    keytool -genkeypair -keystore ~/keys/chessgame-beta.p12 -storetype PKCS12 `
      -keyalg RSA -keysize 2048 -validity 10000 -alias chessgame-beta `
      -dname "CN=ChessGame Beta"

**Build the APK.** The signing inputs work exactly like `-PsupabaseAnonKey`:
Gradle property, `gradle.properties`, or the matching `CHESS_KEYSTORE_*` /
`CHESS_KEY_*` environment variable. None of them is ever committed, and `*.jks`,
`*.keystore`, and `keystore.properties` are git-ignored.

    .\gradlew.bat :chess-app:assembleRelease `
      "-PchessServerUrl=https://chessgame-hit7.onrender.com" `
      "-PsupabaseAnonKey=<publishable key>" `
      "-PchessKeystoreFile=$HOME\keys\chessgame-beta.p12" `
      "-PchessKeystorePassword=<store password>" `
      "-PchessKeyAlias=chessgame-beta" `
      "-PchessKeyPassword=<key password>" `
      "-PchessVersionName=0.1.3-beta" "-PchessVersionCode=4"

The signed APK is `chess-app/app/build/outputs/apk/release/chess-app-release.apk`.
Without the keystore properties the same command produces
`chess-app-release-**unsigned**.apk` instead — that is what `./gradlew build`
and CI build, and it cannot be installed. The differing filename is the quickest
way to tell which one you have.

Raise `chessVersionCode` for every build you hand out (`versionName` is what a
tester will quote back to you). Android installs a higher `versionCode` over a
lower one and refuses the reverse — so the numbers above are an example that must
be raised, not copied. The latest beta is `0.1.4-beta`, `versionCode` 5, built
2026-10-03 from the code at `d0a68a6` (`M21.1`–`M21.18`) and installed over
`0.1.3-beta` on the Pixel 7 and the Fire HD 8. It is signed with the same key as
`0.1.3-beta`. The newest signed build is `0.1.25-m24.9`, `versionCode` 106, built
2026-12-30 from `4e480ab` with the same key (`M24.9`). Anything you send next must
exceed `versionCode` 106 or it will not install over it.

**Verify before sending it.**

    bash scripts/verify-beta-apk.sh

Status: VERIFIED (2026-09-02; 6/6). It generates a throwaway key, checks that a
signed APK verifies and carries the version and the deployed HTTPS address, that
the packaged network security configuration forbids cleartext with no debug
domain exception (`D033`), that half-configured signing fails the build instead
of quietly producing an unsigned APK, and that the default build is still
unsigned. It deletes the throwaway key and leaves the tree as CI finds it. It
needs the Android SDK build-tools and a JDK on `PATH`, and takes a few minutes
because it assembles the release APK several times.

To check a specific APK by hand:

    <sdk>/build-tools/<version>/apksigner verify --print-certs <apk>
    <sdk>/build-tools/<version>/aapt2 dump badging <apk> | head -1

**What to tell a tester.** Sideloading is normal but not silent, and a tester who
is not warned will assume the warnings mean something is wrong:

1. The APK arrives as a file (email, chat, a link) — Android will ask for
   permission to install from that app the first time.
2. Android will warn that the app is from an unknown developer, and Play Protect
   may ask for a second confirmation. That is inherent to a self-signed APK
   (`D040`), not a sign of a problem.
3. Open the app. It signs in by itself and asks for a username — that is the
   whole of onboarding (`D006`).
4. **The server sleeps.** After about 15 idle minutes the first launch says
   "Waking the server…" for up to a minute (`D037`). It is not stuck.
5. On the **Friends** screen, type the other person's exact username, tap
   **Find**, then **Add friend** — the friendship is mutual straight away, so
   only one of you needs to do it. Then either of you taps **Play** next to the
   other's name, and both of you see the same game.
