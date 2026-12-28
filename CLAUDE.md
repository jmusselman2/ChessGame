# Chess MVP — Claude Project Instructions

## Project Purpose

This repository builds a multiplayer Android chess game as the first implementation of a reusable turn-based game platform.

Chess is the first ruleset, not the permanent product goal. The long-term goal is a custom turn-based deck-building game.

Build chess concretely. Do not prematurely design a universal board-game framework.

## Codebase Map

`AGENTS.md` is the working map of the code, shared with every other coding agent:
what each module owns, the key flows (startup and identity, an online move,
realtime, rematch, a local game), the build and test commands, and the sharp
edges. It describes and does not bind; this file and the documents below win
where it disagrees. Update it in the same change that makes it wrong. It is
imported here:

@AGENTS.md

## Required Reading

Before making architectural or product-behavior changes, read:

- `docs/PRODUCT.md`
- `docs/ARCHITECTURE.md`
- `docs/MVP.md`
- `docs/BACKLOG.md` (the rules, the index and the active milestones; finished
  milestones are archived under `docs/backlog/`, `D093`)
- `docs/DEVELOPMENT.md`
- `docs/AUTONOMOUS-DEVELOPMENT.md`

`docs/DECISIONS.md` is opened on demand only, never as a routine step of a session, a
task or an autopilot run. It is still the highest-precedence document. Open it when:

- the task, the code or another document cites a decision by number and its summary there
  does not settle the question at hand;
- the change would alter architecture, product behavior, security or cost, and the
  documents above do not settle whether that is allowed;
- two documents conflict;
- a decision is being recorded, amended or superseded.

Then search it by number or topic, read only the entries that matter, and check that
none has been amended or superseded. Do not read the whole file.

For independent-evaluation work, also read
`docs/INDEPENDENT-EVALUATION.md` and `docs/CODEX_EVALUATION_STATE.md`. They govern
the evaluator's branch, range, reports, checkpoints, and current progress; they
do not replace the product and architecture precedence below.

Also read `docs/PLATFORM-REVIEW.md` before any work that generalises chess into
the turn-based platform, or that designs the deck-building game. It records what
the chess MVP proved reusable, what stayed chess-specific, and what chess never
exercised at all.

Also read `docs/UNDO-STORAGE.md` before any work that designs or implements undo
history, snapshot retention, or undo persistence for the deck-builder or another
ruleset. It holds `M19.9`'s measurements and method. Its binding outcome is
`D061`: a full snapshot at every independently undoable boundary, append/truncate
persistence that refuses to truncate past a barrier, pruning in the transaction
that records a shuffle (or an equivalent event that cannot be undone correctly;
a reveal is not one), and never replaying commands through rules to restore
canonical state.

Also read `docs/GAME-STATE-VISIBILITY.md` before any work that designs or implements
game-state payloads, per-viewer projection, hidden information, randomness exposure,
caching or deduplication of game views, history views, or spectators. It holds `M19.10`'s
audit and findings. Its binding outcomes are `D069` (state leaves the server only through a
per-viewer allowlist projection, and deck order, unknown card identity, the seed, undo
snapshots and raw events never do) and `D070` (a payload is identified by
`(gameId, version, viewer)`).

Also read `docs/COMPUTE-ENGINE-DEPLOYMENT.md` before any work on hosting, deployment, release
delivery, TLS certificates, DNS, or failover, including any `M24` task. It holds the approved
Compute Engine design with its cutover, failover and failback order. Its binding outcomes are
`D117` (one VM, Render as a suspended fallback, and the host being retired always stops first),
`D118` (certificates only from Google Trust Services), `D119` (what the beta may cost) and
`D120` (no automatic rollback across a migration, and separate stage and production
credentials). The VM exists in the stage role only (`M24.8`): Render serves the beta until
`M24.11`, and each task from `M24.9` needs the owner's approval.

Also read `docs/FUTURE.md` before triaging or scheduling work that is not in the
MVP. It holds every non-MVP item under a stable `F` number, with its source, open
decisions, dependencies, value to players and rough effort. It is nonbinding: `docs/MVP.md` stays
the binding list of what is non-MVP, and the backlog holds only scheduled work
(`D072`). The autonomous loop never selects work from it.

Standalone analysis documents follow `D062`. Important or cross-cutting ones are
added to this list once they exist.

## Document Precedence

If documents appear to conflict, use this precedence order:

1. `docs/DECISIONS.md` — latest accepted or superseding decisions
2. `docs/PRODUCT.md` — intended user-facing behavior
3. `docs/ARCHITECTURE.md` — technical boundaries and system structure
4. `docs/MVP.md` — MVP scope and definition of done
5. `docs/BACKLOG.md`, with its archives in `docs/backlog/` — implementation ordering
   and task acceptance criteria (`D093`)
6. `docs/DEVELOPMENT.md` — verified developer commands and environment instructions
7. `docs/AUTONOMOUS-DEVELOPMENT.md` — working procedure

`docs/PLATFORM-REVIEW.md` is deliberately absent from this list. It is
descriptive — a review of what was built, plus design notes for a system that
does not exist yet — and it defers to every document above it. Anything in it
that needs to bind becomes a decision in `docs/DECISIONS.md` (see `D044`).
`docs/UNDO-STORAGE.md` and `docs/GAME-STATE-VISIBILITY.md` are absent for the same
reason: they are nonbinding analysis, and `D061`, and `D069` and `D070`, are their binding
outcomes. `docs/COMPUTE-ENGINE-DEPLOYMENT.md` is absent likewise: `D117`–`D120` bind.
`docs/FUTURE.md` is absent because it is nonbinding detail for items
whose scope `docs/MVP.md` already binds (`D072`). Standalone analysis documents
in general carry no precedence of their own (`D062`). `AGENTS.md` is absent too:
it is a descriptive map of the code that defers to every document above.

If a lower-precedence document conflicts with a higher-precedence document, do not silently reconcile them. Follow the higher-precedence document and update the stale lower-precedence document when appropriate.

## Core Architecture Rules

- `chess-core` (formerly `game-core`, renamed by `M20.3`) is a pure Kotlin/JVM module shared by Android and the Ktor server.
- `chess-core` must remain independent of Android, Jetpack Compose, Ktor, PostgreSQL, Supabase database APIs, HTTP, WebSockets, and UI state.
- Do not migrate `chess-core` to Kotlin Multiplatform unless a concrete non-JVM client requirement exists.
- The Ktor server is authoritative for remotely coordinated game state: any game that needs coordination across devices (`D004`, as amended by `D084`).
- Android may pre-validate moves using the shared game core, but may not directly modify canonical server game state.
- Android must not directly read or write canonical game tables through Supabase database APIs.
- Canonical operations on remotely coordinated games go through Ktor.
- Games whose players are all on this device (pass-and-play, against the computer) are the one exception (`D084`). They are device-authoritative, stored on the device, and never use Ktor or PostgreSQL. They stay reachable when server startup fails, and they are excluded from Android backup.
- SQLDelight is the default for new structured relational on-device storage (`D085`). Do not introduce Room without a decision that supersedes it. DataStore stays for preferences.
- `chess-ai` (`D086`, built by `M21.5`) is a chess-specific, pure Kotlin/JVM module. It depends only on `chess-core`, and only `chess-app` uses it (`D086`). Its `ChessEngine` interface chooses a computer's chess move. Do not generalise it into a cross-game engine abstraction.
- Commands represent requested actions.
- The server validates and applies commands using `chess-core`.
- Every accepted game-state mutation increments the game version.
- Persist current canonical state directly, plus active move history and audit events
  that are append-only during normal operation. While the product remains in beta,
  intentional hard deletion may remove any beta data, including audit rows (`D101`).
- Do not implement full event sourcing.
- Canonical undo restoration never replays commands through the rules. It restores recorded full state, or, only after measurement, exact data-level deltas that execute no rules (`D061`).
- Chess and the Deck Builder independently conform to one common history
  architecture (`D101`): canonical current state, ruleset-specific structured
  active history, retained recorded states for Undo and any Redo, separate
  normally append-only audit, and a required player projection (server-produced online,
  record-derived locally). Neither game follows the other's architecture. The
  commonality is documented invariants, not a shared generic action or undo type. If
  a ruleset retains a future, a submitted structured action with the exact recorded
  predecessor advances it; a mismatch branches (`D102`). Each ruleset defines that
  identity and snapshot with its own types.
- Do not introduce microservices for the MVP.
- Do not add speculative deck-building abstractions during the chess MVP.
- ChessGame and the Deck Builder are separate Android apps in this one repository.
  They share one Ktor server, one database and one shared user (`D082`, which
  settled `M20.1`). Each has its own pure-JVM rules module: `chess-core` (formerly
  `game-core`, renamed by `M20.3`) and `deck-core`, which is planned (`F26`) and
  not yet created, like the Deck Builder app itself. The ChessGame app is
  `chess-app` (formerly `android-app`). A chess app never depends on
  `deck-core`, a Deck Builder app never depends on `chess-core`, and the two rules
  modules never depend on each other. The server may depend on both. It dispatches
  on `game_type` with an explicit `when`. No generic `GameRules`, `GameEngine`,
  undo contract or capability system is introduced. A shared module is extracted
  only when two real implementations show the same semantics (`D044`).
- Keep user, friendship, game-series, persistence, and transport concerns outside the chess rules engine.

## Product Rules That Must Not Be Changed Silently

- Usernames are globally unique, case-insensitively.
- Authentication is invisible: no password or login screen. Identity is claimed by
  username (`D082`, implemented by `M20.4`):
  - a new name creates the shared user;
  - a name that already exists attaches this installation to that user, with no
    verification.

  This is deliberately insecure and prototype-only, and it must be replaced before
  any untrusted or public use. The anonymous Supabase session stays the
  per-installation credential, and many installations may map to one `users.id`.
  The username is never the per-request credential. Friends, groups and profile
  are shared across both apps. Games, series and history stay with their game
  type.
- Friends are added by username.
- Friendships are mutual immediately.
- Username changes wait for real authentication (`F13`, `D098`). When they exist,
  an old normalized username remains permanently reserved as an unavailable,
  non-searchable tombstone.
- A ChessGame profile is visible only to a friend or current shared-group member.
  It shows username, join month/year, the viewer-relative lifetime chess record and
  shared groups only (`D099`).
- `lastSeenAt` is tracked internally.
- A pair has at most one active chess series at a time (`D095`, superseding
  `D053` rule 1). "Play" against someone with an active series opens it; it
  never offers or creates a parallel series.
- Initial colors are random.
- Automatic rematches are the default in a series. A game against the computer has no series: it offers Play again, with colours swapped (`D086`).
- Rematch colors alternate (the two-seat case of the general seat-rotation rule, `D050`).
- Removing a friend affects the friends list only (`D053`, superseding `D013`; was: it disabled the next rematch and closed the series after the current game). It does not end a series, alter a game, or touch table/group membership. A series ends only when a participant explicitly leaves it. Leaving also ends its current chess game (`D095`): a started game is a resignation by the leaver; an unstarted game is deleted without a result.
- Groups are MVP (`D076`, superseding `D049`'s "deck-builder only"). Any member of a group may Play any other member, friend or not. Membership mirrors friendship: immediate, no owner, and leaving is the only exit.
- A normal move may be undone by its player while it remains the latest unanswered move.
- Once the opponent moves, the prior move is locked against undo by its player alone. Its player may then send an undo request on their turn, asking for that move and the reply to be undone. The opponent accepts or declines; the opponent's own Undo counts as accepting while the request waits. A request has no cancel and no timeout. Any other change to the game clears it, and an accept counts only at the version it was asked at. The one exception is a request and the opponent's undo that cross: they are combined, whichever arrives first (`D091`, amending `D016`).
- If the opponent undoes their move, the previous player's move becomes undoable again.
- A game-ending move is immediately final and cannot be undone.
- In a game against the computer, Undo is a takeback instead (`D086`). It takes back the computer's reply and the human move before it, repeatably. If the computer has not replied yet, it takes back the pending human move alone. A game-ending move is still final.
- Redo restores the exact recorded Undo operation (`D092`). Post-MVP `M22.2` corrects
  matching manual play under `D102`: if the submitted action and complete predecessor
  equal the next retained action, it consumes that action and preserves the remaining
  continuation. Only a different legal action branches and clears the suffix. Online
  play never silently performs the opponent's retained reply; a recorded computer
  reply is restored without an engine search when its turn arrives.
- At most one local game of each kind is unfinished at a time: one pass-and-play game and one game against the computer may both be kept (`D090`, superseding `D084`'s one game of either kind; built by `M21.13`). A new game of a kind deletes that kind's unfinished game, never the other kind's. Finished local games are kept for review, with no local series or statistics (`D084`).
- Resignation is immediately final after confirmation.
- The next game is created automatically after a normally completed game when the series remains active.
- Threefold repetition and the fifty-move rule are claimable draws.
- Fivefold repetition and the seventy-five-move rule are automatic draws.
- Draw offers by agreement are outside the MVP and were built as post-MVP work in
  `M22.3` (`D097`). Either player may make one during an unfinished game. One
  may be pending alongside an undo request; request-only changes preserve the
  other request, while any board, history or result change invalidates both.
- Every player-visible chess move uses required SAN. Coordinates remain canonical
  move identity but are never a UI fallback. Online notation and finished-game
  review are server projections of recorded move contexts and positions; Android
  does not replay coordinates to manufacture them (`D101`).
- Ply-by-ply online review is offered only for finished games, from both the game-end
  screen and History (`D100`, `D101`). Active games keep only their live
  authoritative view.

## Development Rules

- Work on one backlog item or tightly related group at a time.
- Before editing, inspect relevant code and tests.
- Add or update tests for behavioral changes.
- Run the narrowest relevant tests first, then the affected-module verification.
- Do not claim completion while tests/builds fail.
- Fix failures caused by your changes before proceeding.
- Never weaken, delete, or rewrite a correct requirement-backed test merely to make an implementation pass.
- Do not silently change product requirements.
- Record meaningful architectural decisions in `docs/DECISIONS.md`.
- Update `docs/BACKLOG.md` when work is completed. Leave a milestone `Active` after
  its currently scheduled tasks are `DONE`; archive it only when the owner explicitly
  closes it (`D093`, `D103`).
- Document analysis and decision tasks per `D062`. Each gets a concise backlog completion note or pointer, and each binding conclusion gets a numbered decision. A standalone analysis document is chosen by the nature of its evidence and its likely reuse, not its length, and it states its status, method, assumptions, and relationship to binding decisions. When a later decision changes its recommendations, update it in the same change.
- Prefer immutable domain state where practical.
- Keep rule logic out of Compose.
- Keep persistence DTOs out of the pure game domain.
- Prefer standard Kotlin/Android/Ktor conventions over custom frameworks.
- Avoid unnecessary interfaces, wrapper layers, and one-use abstractions.

## Independent Evaluation

Requests to evaluate milestones independently follow
`docs/INDEPENDENT-EVALUATION.md` and the active state in
`docs/CODEX_EVALUATION_STATE.md`, not the autonomous implementation loop below.
Independent evaluation runs only on `codex-autopilot`, changes no production
code, and creates one pushed and remotely verified evaluator checkpoint per
milestone. A confirmed production defect stops the evaluation only after its
complete milestone checkpoint is pushed and verified; production remediation
then occurs on `claude-autopilot`.

Evaluator checkpoint pushes to `codex-autopilot` are the one exception to
Claude pushing `claude-autopilot` only (`D094`). They must not touch `main`,
modify `claude-autopilot`, combine milestones, or rewrite published history.

## Continuous Autonomous Development

When asked to run autonomously (for example "start the autopilot", "work the
backlog", "continue autonomously"), follow `docs/AUTONOMOUS-DEVELOPMENT.md`. The
normal task loop is exactly:

1. Resume an `IN PROGRESS` task that may resume, or else select the highest-priority
   unblocked `TODO` (Task Selection Order in `docs/BACKLOG.md`). Each stop for the owner,
   and each answer to it, is added to the task's backlog entry in order with its date.
   A task resumes first when its entry records, after its latest stop, an answer that
   clears it (the owner's approval, the arrival of files it was waiting for, or the
   owner's word that the blocker is fixed; never a rejection), or when it was interrupted
   partway with nothing pending from the owner. A task waiting for the owner without
   such a later record stays stopped, and no `TODO` is selected meanwhile. A task that
   finishes together with a later one (`M23.5` after checkpoint 1) is not resumed on
   its own.
2. Mark it `IN PROGRESS` (a resumed task already is).
3. Implement it.
4. Add/update tests.
5. Run targeted verification.
6. Run `./gradlew build`.
7. Fix failures until local verification passes.
8. Mark the task `DONE` and add its completion note.
9. Review `git status` and `git diff`.
10. Commit the verified task on `claude-autopilot`.
11. Push `claude-autopilot` to `origin`.
12. Wait for the required GitHub Actions run for that pushed commit, unless
    the commit changes Markdown files only (`D094`).
13. If CI fails, diagnose and fix it, rerun local verification, commit, push
    `claude-autopilot` again, and wait for CI again (same escalation ladder).
14. Once CI is green for the pushed commit (or it is documentation-only), the
    workflow may select and begin the next backlog task.
15. Continue automatically across milestone boundaries.

Key clarifications:

- **Documentation-only commits do not wait for CI** (`D094`). When every
  changed path is a `*.md` file, push `claude-autopilot` and carry on: `ci.yml`
  does not run for a push that changes only Markdown. An earlier commit that changed
  anything else still needs its own green run before the next task starts, even with
  a documentation-only commit after it.
- **`DONE` vs. advancing are different gates.** A task may be marked `DONE` once
  its required **local** verification succeeds (implementation + acceptance
  criteria + `./gradlew build`). The workflow may **not** advance to the next
  task until the pushed `claude-autopilot` commit has passed required remote CI.
  `DONE` = task-level implementation gate; green remote CI = branch-level
  progression gate.
- **Tasks whose acceptance criteria require GitHub Actions itself to run
  successfully (e.g. `M1.7`)** are not `DONE` until that CI run has actually
  succeeded.
- **Remote CI monitoring:** prefer the GitHub CLI (`gh`) to find and watch the
  run for the pushed commit; verify the run's head SHA matches the commit just
  pushed rather than trusting the latest unrelated run. If `gh` is unavailable,
  unauthenticated, or cannot reach the repo, treat it as a missing external
  prerequisite and stop per the Stop Conditions — do not silently skip remote
  CI verification.
- **Completing the current tasks in a milestone neither archives it nor stops the
  loop.** Leave it `Active` until the owner explicitly closes it, and continue to
  the next eligible `TODO`, including one in a later active milestone (`D103`).
- A normal compile error, test failure, lint failure, failing GitHub Actions
  run, or implementation bug is **not** a reason to stop — diagnose and fix it.
  Work the escalation ladder in `docs/AUTONOMOUS-DEVELOPMENT.md` (targeted
  fixes, then wider investigation, then — only after genuinely different
  attempts fail the same way — stop and report with a full diagnosis).
- Stop and ask only for a genuine blocker: contradictory authoritative
  requirements, unavailable required credentials/infrastructure (including `gh`
  unavailable for the Remote CI Gate), a significant difficult-to-reverse
  architecture change, a meaningful new recurring cost, a production/destructive
  operation, a new or changed security decision, a repeated verification failure
  implicating the documented architecture itself, an owner-approval stop that a task's
  backlog entry schedules, waiting for files the owner has agreed to supply, or an
  empty unblocked backlog. A planned owner-approval stop inside a task does not exclude
  that task from selection; only a stop that would be hit before any useful work does.
- Implementing an authentication, authorization, or trust model that the
  authoritative documentation already specifies is normal autonomous work. The
  security stop condition applies only when the task would need a security
  decision the documents have not made, or a change to the approved security
  model.
- Work happens on `claude-autopilot`, and Claude pushes that branch only
  (`D094`). The owner brings `main` and `codex-autopilot` up to date by hand.
  Updating `main` deploys the beta (Render auto-deploys `main`), so that is the
  owner's step too.
- Preserved guardrails: no force-push of any branch, and no rewriting published
  history, without the owner's explicit authorization. If `main` diverges from
  `claude-autopilot`, carry on with `claude-autopilot` and report the divergence;
  do not reconcile them unless the owner asks.
  Production deployment still needs explicit authorization.

## Verification Commands

Use `docs/DEVELOPMENT.md` as the authoritative source for build, test, formatting, lint, server-run, and environment commands.

The single aggregate verification command is `./gradlew build` (Windows: `.\gradlew.bat build`). It runs `ktlintCheck`, every module's unit tests, Android lint, the Android APKs, and the server distribution. CI runs the same command with `--continue`, so a red run reports every failing task instead of stopping at the first; that affects how completely failures are reported, not what is verified. See `docs/DEVELOPMENT.md`.

Before completing affected work:

- run the narrowest relevant tests,
- run the affected-module build or check,
- run `ktlintCheck` for Kotlin changes,
- run `./gradlew build` when the change can affect multiple modules or Android lint, and always before marking a backlog task `DONE`,
- inspect `git status` and `git diff`,
- do not proceed while required verification is failing,
- do not treat pushed work as verified while required CI checks are failing.

In the autonomous workflow, local `./gradlew build` success lets a task be
marked `DONE`, but a green required GitHub Actions run for the pushed
`claude-autopilot` commit is a separate gate that must pass before the next task
is started (see **Continuous Autonomous Development** and
`docs/AUTONOMOUS-DEVELOPMENT.md`).

## Decision Rule for Unspecified Details

When an implementation detail is unspecified:

1. Prefer the simplest solution consistent with the documented architecture.
2. Prefer maintainability and testability over cleverness.
3. Prefer established Kotlin/Android/Ktor conventions.
4. Do not add infrastructure for hypothetical future needs.
5. If a choice is easy to reverse, make the recommended choice and record it if meaningful.
6. Ask the user only when the decision materially changes product behavior, requires a new or changed security decision (not merely implementing an already-specified security model), introduces meaningful cost, touches production data, or creates difficult-to-reverse architecture.

## Completion Standard

A task is complete only when:

1. implementation is finished,
2. relevant tests pass,
3. affected modules build/check successfully,
4. no known regression caused by the change remains,
5. documentation/backlog is updated when required,
6. required CI checks pass for pushed work.

## Git / Safety

Routine autonomous work may include:

- editing files,
- running Gradle builds/tests/checks,
- inspecting `git status`, `git diff`, and history,
- making local commits on `claude-autopilot` after verified tasks,
- pushing `claude-autopilot` to `origin` so CI can run.

### `claude-autopilot` branch workflow

- Work happens on `claude-autopilot`. One focused commit per completed, verified
  backlog task; the message names the task id.
- Do not commit directly on `main`; work reaches it only from `claude-autopilot`.
- Claude pushes `claude-autopilot` only. The owner brings `main` and
  `codex-autopilot` up to date by hand, in whatever way suits them (`D094`).
  `main` and `codex-autopilot` may lag `claude-autopilot` by any number of commits.

### Pre-commit hygiene

- Run `git diff --check` before every commit; it must report nothing. Fix any
  trailing-whitespace or leftover-conflict-marker errors it flags on touched
  lines first. This check is part of the autonomous pre-commit review (see
  `docs/AUTONOMOUS-DEVELOPMENT.md` and the `docs/DEVELOPMENT.md` verification
  policy).
- Do not create `.bak`, `.backup`, `.orig`, `.old`, `~`, or similarly-named
  manual backup copies of tracked files. Git history is the recovery mechanism;
  use a branch, `git stash`, or `git worktree` instead.
- A temporary backup file the tooling itself creates during an in-place edit may
  be removed by that same tooling once the operation succeeds. Never delete
  unknown or user-created untracked files (deleting untracked user work still
  requires explicit authorization).

Do not perform any of the following without explicit authorization:

- destructive production actions,
- production deployment, and beta deployment by updating `main` (`D094`),
- credential changes,
- destructive database operations,
- `git reset --hard`,
- deleting untracked user work,
- force pushing any branch,
- pushing to `main` or `codex-autopilot`, other than the milestone checkpoint
  procedure in `docs/INDEPENDENT-EVALUATION.md` (`D094`),
- rewriting published history.
