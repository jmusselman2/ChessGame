# Chess MVP

A native Android multiplayer chess game built as the first implementation of a reusable turn-based game platform.

The long-term goal is not to remain a chess application. Chess is being used to learn and validate the architecture needed for a future custom deck-building strategy game.

## Current Stack

- **Android:** Kotlin + Jetpack Compose
- **Shared game logic:** pure Kotlin/JVM `chess-core`
- **Backend:** Kotlin + Ktor
- **Computer opponent:** pure Kotlin/JVM `chess-ai`
- **Database:** PostgreSQL 18 locally/CI; beta on `ChessGame Dev`'s PostgreSQL
- **Persistence:** JetBrains Exposed + HikariCP; Flyway + SQL migrations; SQLDelight for local games
- **Authentication:** Supabase anonymous authentication for MVP
- **Realtime:** HTTPS commands + WebSocket updates
- **Build:** Gradle Kotlin DSL
- **Repository:** Monorepo

## Repository Structure

```text
.
├── AGENTS.md               -- the working map of the code
├── CLAUDE.md
├── README.md
├── chess-core/             -- chess rules, pure Kotlin/JVM
├── chess-ai/               -- the computer opponent, pure Kotlin/JVM
├── chess-app/              -- the ChessGame Android app
├── server/
├── database/
│   ├── README.md
│   ├── init/
│   └── migrations/
├── infra/gce/              -- files for the Compute Engine VM (M24)
├── scripts/                -- beta checks; theme art and sound generators
├── evals/                  -- independent milestone evaluation reports
└── docs/
    ├── PRODUCT.md
    ├── MVP.md
    ├── FUTURE.md               -- non-MVP work, not scheduled (D072)
    ├── ARCHITECTURE.md
    ├── PLATFORM-REVIEW.md
    ├── UNDO-STORAGE.md
    ├── GAME-STATE-VISIBILITY.md
    ├── COMPUTE-ENGINE-DEPLOYMENT.md
    ├── DECISIONS.md
    ├── BACKLOG.md              -- rules, index and active milestones (D093)
    ├── backlog/                -- finished milestones, archived by phase
    ├── DEVELOPMENT.md
    ├── AUTONOMOUS-DEVELOPMENT.md
    ├── INDEPENDENT-EVALUATION.md
    └── CODEX_EVALUATION_STATE.md
```

## Source of Truth

Read the project documents before making architectural or behavioral changes.

Start with:

1. `docs/PRODUCT.md`
2. `docs/ARCHITECTURE.md`
3. `docs/MVP.md`
4. `docs/BACKLOG.md`

`docs/DECISIONS.md` outranks them all, but is long: open it on demand, for the decision
you need.

The root `CLAUDE.md` defines document precedence and autonomous-development rules.

## Current Status

**`docs/BACKLOG.md` is the source of truth for task-level status.** This section
summarises where the project has got to and does not restate task counts, which
is what made the previous version of it wrong.

The chess MVP is complete, deployed, and has been played by someone other than
the developer. The arc:

- `M1`–`M13` — the chess engine, the authoritative Ktor server, and the Android
  components.
- `M14` — Android wired into an integrated multiplayer application, proved with a
  two-client play-through.
- `M15` — the Ktor server deployed to Render Free against `ChessGame Dev`'s
  PostgreSQL.
- `M16` — client and network hardening.
- `M17` — a signed beta APK handed to a real tester, who installed it on their own
  physical Android device, got through onboarding unaided, and played an online
  game to the end without developer intervention. Since then the home screen
  names its player, and an "All users" page lets testers add friends without
  typing exact names. Game screens now fit compact and rotated windows, HTTP
  calls have an overall deadline, promotion choices are readable, foreground
  returns refresh immediately, and the app supports Android 5.1/API 22
  (`M17.3`, `M17.5`–`M17.10`). User settings were added in `M23.5`
  (formerly `F35`).
- `M18` — a review of what the chess implementation proved about the platform
  underneath it, in `docs/PLATFORM-REVIEW.md`.
- `M19` — the platform generalized to tables and typed participants, parallel
  series, explicit series exit, persisted seat rotation, engagement timestamps,
  and failure logging, plus two analyses: undo storage
  (`docs/UNDO-STORAGE.md`) and game-state visibility
  (`docs/GAME-STATE-VISIBILITY.md`). The independent re-evaluation's one
  finding, `M19-01`, has been remediated. `M22.1` later restored one active
  chess series per pair (`D095`).
- `M20` — separate apps on one server, and sign-in by claiming a username (below).
- `M21` — games against the computer, saved local games, undo requests and Redo.
- `M22` — draw offers, profiles, win/loss records, drag-and-drop, standard move
  notation and review of finished online games.
- `M23` — themes, sound and haptics, animations, captured pieces and board
  accessibility.
- `M24` — active: moving the beta server to one Compute Engine VM. Its files are
  written and tested (`M24.1`–`M24.7`), the VM is set up for testing (`M24.8`), and it
  gets stage releases while it is validated (`M24.9`, in progress). Each later task waits
  for the owner's approval, and Render still serves the beta.

Implemented foundations include:

- a pure Kotlin/JVM chess engine covering legal moves, terminal results, draw
  rules, active history, undo, and resignation,
- a Ktor server with Supabase JWT verification, PostgreSQL persistence,
  friends, series, authoritative commands, WebSockets, automatic rematches,
  dashboard/history queries, idempotency safeguards, and safe logging,
- a Flyway-managed PostgreSQL schema exercised against disposable PostgreSQL in
  local development and CI,
- a Compose Android app covering anonymous auth, onboarding, friends,
  dashboard, online play, history, local pass-and-play, and games against the
  computer,
- aggregate Gradle verification with ktlint, Android lint, JVM tests, Android
  unit tests, APK assembly, and server distributions.

Independent evaluation (`evals/`) runs on its own track. The fresh sequential
M1-M19 evaluation on `codex-autopilot` is complete, with no open findings.
`docs/CODEX_EVALUATION_STATE.md` is the source of truth for its baseline,
evidence, and findings.

The multi-game architecture decision `M20.1` was signed off on 2026-09-26 as
`D082`:

- ChessGame and a future Deck Builder are separate Android apps in this
  repository;
- they share one Ktor server, one database and one user account;
- each has its own pure-JVM rules module.

It was not part of the fresh M1-M19 independent evaluation. `M20.3` renamed the
chess modules `chess-core` and `chess-app` (formerly `game-core` and
`android-app`). `M20.4` implemented the prototype username claim: a name that
already exists attaches the installation to that user (`D082`, `D083`).

The N >= 3 continuation flow moved out of the backlog to `F37` in
`docs/FUTURE.md`, because it needs a real Deck Builder ruleset. Work outside the
MVP is listed, unscheduled, in `docs/FUTURE.md`; the backlog holds only scheduled
work (`D072`).

## Getting Started

Use the committed Gradle wrapper. Verified commands are in `docs/DEVELOPMENT.md`.

Before the first build, follow **Prerequisites** in `docs/DEVELOPMENT.md`: a JDK to
start the wrapper, and the Android SDK's location in `ANDROID_HOME` or
`local.properties`.

Single aggregate verification (also what CI runs; on Windows, `.\gradlew.bat build`):

```bash
./gradlew build
```

Common narrower commands:

```bash
./gradlew :chess-core:test
./gradlew :server:test
./gradlew :server:run          # then GET http://localhost:8080/health
./gradlew :chess-app:assembleDebug
./gradlew ktlintCheck
```

Database-backed server tests require `TEST_DATABASE_URL`; CI supplies it and
the local Docker setup is documented in `docs/DEVELOPMENT.md`.

## Continuous Autonomous Development

This repository is set up for continuous autonomous implementation of the
backlog. See `docs/AUTONOMOUS-DEVELOPMENT.md`. In short: work happens on the
`claude-autopilot` branch, one verified backlog task per commit, continuing
across milestone boundaries and stopping only for genuine blockers.

Independent milestone evaluation on `codex-autopilot` follows
`docs/INDEPENDENT-EVALUATION.md`, which covered M1 through M19: one milestone
and one committed, pushed, remotely verified checkpoint at a time. Historical
reports are consulted only after each fresh phase. A confirmed production bug
is fully documented and checkpointed before the run stops for remediation on
`claude-autopilot`; production code is never changed on the evaluation branch.
