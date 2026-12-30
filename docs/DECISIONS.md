# Chess MVP — Decision Log

This file is the highest-precedence source for accepted product and architecture decisions.

When a decision changes:

- do not erase the old entry,
- add a new decision,
- mark the old one `Superseded` when appropriate,
- identify what supersedes it.

Date format: `YYYY-MM-DD`.

---

## D001 — Kotlin Is the Primary Language

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Use Kotlin for:

- Android,
- shared game logic,
- Ktor server.

Use SQL for PostgreSQL schema/migrations.

### Rationale

Using Kotlin across client, shared rules, and server reduces language switching and allows the same pure chess engine to run on Android and the JVM server.

### Alternatives Considered

- Java
- TypeScript/Node backend
- C#/Unity
- PHP

### Consequences

The backend is intentionally Kotlin/Ktor rather than a JavaScript/TypeScript serverless-first architecture.

---

## D002 — Native Android + Jetpack Compose

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Build the MVP as a native Android application with Kotlin and Jetpack Compose.

### Rationale

The immediate product target is Android, and native Compose provides a direct modern Android development path without introducing a cross-platform UI framework.

### Alternatives Considered

- Flutter
- React Native
- Unity

### Consequences

iOS/web UI is outside MVP and would require a separate future client strategy.

---

## D003 — Pure Kotlin/JVM Shared `game-core`

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Use a pure Kotlin/JVM `game-core` shared by Android and the Ktor JVM server.

Do not use Kotlin Multiplatform initially.

### Rationale

Both current consumers are JVM-based. Kotlin/JVM provides the desired game-rule sharing with less Gradle/build complexity.

The important architectural property is platform independence of the domain code, not use of KMP itself.

### Alternatives Considered

- Kotlin Multiplatform from day one
- separate Android and server rule implementations

### Consequences

`game-core` must stay free of Android/server/database dependencies so a future KMP migration remains possible if a concrete non-JVM client is added.

### Supersedes

Any earlier planning language that treated Kotlin Multiplatform as an MVP requirement.

---

## D004 — Ktor Server Is Authoritative

**Date:** 2026-08-21  
**Status:** Accepted

**Amended 2026-09-29 by `D084`:** server authority applies to games that need
coordination across devices. A game whose players are all on one device
(pass-and-play, or against the computer) is device-authoritative and governed by
`D084`; it never goes through Ktor. Everything below still holds for remotely
coordinated games.

### Decision

Canonical multiplayer game state changes are validated and committed by the Ktor server.

Android may pre-validate for UX but cannot authoritatively replace game state.

### Rationale

This supports concurrency, anti-corruption, future hidden information, and future deck-building rules.

### Alternatives Considered

- client-authoritative Firestore writes
- direct Android-to-database state mutation
- peer-to-peer state ownership

### Consequences

Game commands must go through Ktor.

---

## D005 — PostgreSQL Hosted by Supabase

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Use PostgreSQL hosted by Supabase for persistent application data.

### Rationale

The data model is naturally relational:

- users,
- friendships,
- series,
- games,
- moves,
- events.

PostgreSQL also provides strong constraints and transactional semantics useful for username races, move/undo races, and rematch idempotency.

### Alternatives Considered

- Firebase/Firestore
- self-hosted PostgreSQL
- MySQL

### Consequences

Supabase is managed infrastructure, not the application architecture. Android should not directly manipulate canonical game tables.

---

## D006 — Supabase Anonymous Authentication

**Date:** 2026-08-21  
**Status:** Accepted

**Amended 2026-09-26 by `D082`:** the anonymous Supabase subject is an
installation-scoped authentication principal, not the application's logical user.
Many subjects may map to one `users.id`, and a username claim attaches an
installation to an existing user without verification (prototype only). Supabase
anonymous sessions stay the credential.

### Decision

Use Supabase anonymous authentication for MVP.

The user should not see a conventional password/login flow.

### Rationale

The desired product experience is:

```text
install
→ choose username
→ play
```

while still retaining a secure immutable internal identity.

### Alternatives Considered

- username-only identity with no auth
- Google sign-in required up front
- email/password

### Consequences

Account recovery is deferred. Anonymous identities must be designed so they can later be linked to a permanent identity.

---

## D007 — Usernames Are Globally Unique

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Visible usernames are globally unique, case-insensitively.

Use an immutable internal `userId` for authorization and references.

### Rationale

The product should not contain confusing duplicate visible identities.

### Alternatives Considered

- duplicate display names + friend codes
- generated friend codes as primary lookup

### Consequences

A normalized username must have a database uniqueness constraint.

---

## D008 — Lost Anonymous Usernames Remain Reserved

**Date:** 2026-08-21  
**Status:** Accepted

**Amended 2026-10-14 by `D098`:** after authenticated username changes exist, an
old name remains permanently reserved as an unavailable tombstone. It is not a
searchable alias and is never assigned to another user.

### Decision

If an anonymous MVP account becomes inaccessible, do not automatically recycle its username.

*Note 2026-09-26 (`D082`):* still true literally, because a claimed name always
resolves to its existing `users.id` and never passes to a different user. The
impersonation rationale below is overtaken, though: under the prototype username
claim, anyone who types a name is attached to that user. The owner accepted this
for the prototype.

### Rationale

Automatic recycling could let a new account impersonate a previously known friend.

### Alternatives Considered

- automatic username release after inactivity
- manual immediate recycling

### Consequences

A future recovery/admin policy may be needed, but not for MVP.

---

## D009 — Friends Are Added by Username

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Users add friends by exact unique username.

Friendships are mutual immediately.

### Rationale

Unique usernames make a separate permanent friend code unnecessary and keep the UX simple.

### Alternatives Considered

- friend codes
- approval-based friend requests

### Consequences

The MVP friend system is intentionally lightweight and assumes use among known people.

---

## D010 — Track `lastSeenAt`

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Track meaningful recent activity internally.

Do not maintain constant heartbeat writes.

### Rationale

It is inexpensive to establish now and useful for future social/activity features.

### Consequences

The MVP does not need to prominently display it.

---

## D011 — One Active Game Series per Friend Pair

**Date:** 2026-08-21  
**Status:** Superseded by `D048` and `D053` (2026-09-09). A pair may now have several
active series, and Play offers an existing one rather than opening it silently
(`D065`).

### Decision

At most one `ACTIVE` series exists for a given friend pair.

### Rationale

Automatic rematches make a series the natural ongoing relationship between two players. Parallel active series would make the dashboard and rematch semantics more confusing.

### Alternatives Considered

- unlimited simultaneous games between the same pair

### Consequences

Selecting Play/Open for a friend with an active series opens that series.

---

## D012 — Game Series Have `ACTIVE` and `CLOSED` Lifecycle

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

A series has at least:

```text
ACTIVE
CLOSED
```

### Rationale

A series must have a durable lifecycle independent of the friendship record, especially when friendship removal should not destroy the current game.

### Consequences

Closed series remain available for history.

---

## D013 — Removing a Friend Finishes Current Game Then Closes Series

**Date:** 2026-08-21  
**Status:** Superseded by `D053` (2026-09-09). Removing a friend now affects the
friends list only; a series ends only when a participant leaves it (`D068`).

### Decision

Removing a friend:

1. removes/deactivates the friendship,
2. does not terminate the current game,
3. disables creation of the next automatic rematch,
4. lets the current game finish normally,
5. closes the series when the current game ends,
6. preserves all history.

### Rationale

This respects the user's explicit friend removal without abruptly destroying an in-progress game.

### Alternatives Considered

- immediately terminate the current game
- let automatic rematches continue indefinitely after friend removal

### Consequences

The server needs a race-safe `closeAfterCurrentGame` or equivalent lifecycle mechanism.

---

## D014 — Initial Colors Random, Rematch Colors Alternate

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Randomly assign colors for the first game in a series.

Alternate colors on subsequent automatic rematches.

### Rationale

Rematches should feel continuous and fair without additional setup.

---

## D015 — Automatic Rematches Are Default

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

When a game ends in an active series, the next game is created automatically.

No request, acceptance, or acknowledgement is required.

### Rationale

Seamless repeat play is a core product principle.

### Consequences

Rematch creation must be idempotent.

A future setting may disable automatic rematches, but the MVP does not need the toggle.

---

## D016 — Takebacks Are Unilateral Until Opponent Responds

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

A player may undo their latest active non-final move while it remains unanswered.

Once the opponent responds, the prior move is locked.

If the opponent undoes their response, the prior move can become undoable again.

### Rationale

This matches the desired casual play model: correct your latest move until the other player responds.

### Consequences

Undo eligibility depends on current active move history, not a permanent historical lock flag.

**Amended by `D091`:** the lock binds a player acting alone. Once the opponent has
replied, the player may send an undo request, asking the opponent to undo their move
and the reply together. The opponent accepts or declines. While a request waits on
the opponent, the opponent's own Undo counts as accepting it. A request and the
opponent's undo that cross are combined, whichever arrives first.

---

## D017 — Game-Ending Moves Are Immediately Final

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

A terminal move cannot be undone.

There is no grace period or pending-final state.

### Rationale

Adding acknowledgement before finalization conflicts with the product principle of seamless transition into the next game.

### Consequences

Game finalization and rematch creation can occur immediately after a terminal result.

---

## D018 — Resignation Is Final After Confirmation

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

The UI confirms resignation before submission.

After the server accepts it, resignation cannot be undone.

### Consequences

If the series remains active, the automatic rematch is created. If the series is closing, no next game is created.

**Superseded in part by `D053` and `D068`:** a series no longer closes after its
current game. It closes the moment a participant leaves it, and a game that ends
in a closed series gets no rematch. Resigning never leaves a series.

---

## D019 — Standard Chess Draws Distinguish Claimable and Automatic Rules

**Date:** 2026-08-21  
**Status:** Accepted

**Amended 2026-10-14 by `D097`:** draws by agreement remain outside the MVP but
exist as post-MVP work, built in `M22.3` with the request lifecycle defined there.

### Decision

Claimable draws:

- threefold repetition,
- fifty-move rule.

Automatic draws:

- fivefold repetition,
- seventy-five-move rule,
- stalemate,
- insufficient material.

Add a `ClaimDraw` action/command for valid claimable draws.

Draw offers by agreement remain outside MVP.

### Rationale

This more accurately models standard chess than automatically ending the game at threefold repetition or fifty moves.

### Alternatives Considered

- automatically draw at threefold/50
- omit draw claims entirely

### Consequences

The engine must distinguish claim entitlement from automatic terminal conditions and preserve sufficient history.

---

## D020 — Commands + Audit Events, Not Full Event Sourcing

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Use explicit state-changing commands and append-only audit events while persisting current canonical state directly.

### Rationale

Commands fit game interactions naturally, while audit events help debugging and future analytics without requiring full replay-based state reconstruction.

### Alternatives Considered

- generic CRUD state replacement
- full event sourcing

### Consequences

Normal game loads should be efficient and not require replaying the full event log.

---

## D021 — Version Every Game Mutation

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Every accepted game-state mutation increments a monotonically increasing game version.

Commands include `expectedVersion`.

### Rationale

Required for deterministic concurrency handling, especially move-vs-undo races.

### Consequences

Stale commands are rejected and clients must refresh.

---

## D022 — HTTPS Commands + WebSocket Updates

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Use HTTPS for commands and queries.

Use WebSockets for incoming realtime updates.

### Rationale

HTTP provides simple request/response semantics for authoritative commands. WebSockets improve realtime UX without becoming the source of truth.

### Consequences

Reconnect logic must reload canonical state over HTTPS.

---

## D023 — No Premature Generic Deck-Builder Framework

**Date:** 2026-08-21  
**Status:** Accepted

### Decision

Implement chess concretely first.

Do not create speculative abstractions for cards, decks, effects, action queues, hidden information, or generic game types.

### Rationale

The eventual deck-builder should inform abstractions through a second concrete implementation rather than guesses.

### Consequences

A post-chess architecture review is required before generalizing further.

---

## D024 — Server Hosting Provider Deferred

**Date:** 2026-08-21  
**Status:** Accepted. Resolved by `D032` (2026-08-28): the beta server runs on Render Free.

### Decision

Do not choose the Ktor hosting provider until deployment is required.

### Rationale

Hosting choice is operational and should not constrain application architecture prematurely.

---

## D025 — PostgreSQL Library Deferred Until Bootstrap

**Date:** 2026-08-21  
**Status:** Accepted. Resolved by `D030` (2026-08-26): JetBrains Exposed over HikariCP.

### Decision

Choose the Kotlin/JVM PostgreSQL library during bootstrap after checking current support.

### Selection Criteria

- active maintenance,
- PostgreSQL support,
- transaction support,
- Kotlin ergonomics,
- migration compatibility,
- testability.

### Rationale

Library quality changes faster than the architecture itself.

---

## D026 — Continuous Autonomous Development on `claude-autopilot`

**Date:** 2026-08-25

**Status:** Accepted

**Superseded in part by `D079`:** each commit pushed to `claude-autopilot` was
integrated into `main` by Claude once its CI run was green, and `codex-autopilot` was
fast-forwarded to it when possible. **Restored by `D094` (2026-10-14):** integrating
`claude-autopilot` into `main` is the owner's step again, as below. The rest of this
decision stands.

### Decision

After M1.1-M1.6 were reconciled and locally verified, autonomous development
switched from a "stop at every milestone boundary" checkpoint to a continuous loop:

- select the highest-priority unblocked `TODO` from `docs/BACKLOG.md` (using its
  Task Selection Order),
- implement, test, run targeted verification, run `./gradlew build`, fix
  failures, mark `DONE` (local gate), update docs, review the diff, commit,
- push `claude-autopilot` and wait for the required GitHub Actions run for that
  commit; only advance to the next task once that run is green,
- continue to the next task **across** milestone boundaries,
- stop only for the explicit blockers listed in
  `docs/AUTONOMOUS-DEVELOPMENT.md`.

`DONE` (task implementation + local `./gradlew build`) and *advancing to the
next task* (green required remote CI for the pushed commit) are separate gates.
A task whose acceptance criteria require GitHub Actions to run successfully
(e.g. `M1.7`) is not `DONE` until that CI run passes. Remote CI is monitored via
the GitHub CLI, matching the run to the pushed commit's SHA; if `gh` cannot be
used, that is a stop condition (no silent skipping).

Continuous autonomous work happens entirely on the `claude-autopilot` branch.
The autonomous loop does not merge, rebase, synchronize with, or otherwise
manage `main`; `main` stays protected (no direct pushes, no force-push, no
rewriting published history), and integrating `claude-autopilot` into `main` is
outside the loop and human-controlled. Production and beta deployment require
explicit approval.

The security stop condition covers only a *new or changed* security decision or
a change to the approved security model. Implementing an authentication,
authorization, or trust model that the authoritative documentation already
specifies is normal autonomous work.

`./gradlew build` is adopted as the single aggregate local verification command
and is what CI runs.

### Rationale

The milestone-boundary checkpoint in the original protocol was explicitly
described as a temporary safeguard to be loosened once the workflow proved
reliable. M1 bootstrap and local verification are now in place, so the
checkpoint adds friction without adding safety. Genuine risks (contradictions, missing
infrastructure, irreversible architecture changes, cost, security, destructive
operations) are covered by explicit stop conditions and a failure-escalation
ladder instead.

A single aggregate command removes ambiguity about "what counts as verified" and
keeps local verification identical to CI.

### Supersedes

The "Default Autonomy Scope" section of `docs/AUTONOMOUS-DEVELOPMENT.md` that
limited autonomous work to the current milestone and required a stop, summary,
and hand-off at each milestone boundary.

### Consequences

- `docs/AUTONOMOUS-DEVELOPMENT.md`, `CLAUDE.md`, `docs/BACKLOG.md`, and
  `docs/DEVELOPMENT.md` were updated to describe the loop, the branch workflow,
  the stop conditions, the escalation ladder, and the aggregate command.
- CI also triggers on `claude-autopilot` so autonomous commits get feedback
  before any pull request into `main`.
- Merging `claude-autopilot` into `main` remains a human step unless explicitly
  authorized.

---

## D027 — Chess Domain Types Live in `core.chess` Without a `Chess` Prefix

**Date:** 2026-08-26

**Status:** Accepted

### Decision

The chess domain types introduced by `M2.1` live in the `game-core` package
`com.jmussel.chessgame.core.chess` and are named without a redundant `Chess`
prefix:

```text
Side, PieceType, Piece, Square, Board, Move,
CastlingSide, CastlingRights,
PositionKey, DrawClaim, DrawRuleState,
GameOutcome, TerminationReason, GameResult,
GameState
```

Supporting shape decisions:

- `Square` is a `@JvmInline value class` over a `0..63` index
  (`index = rank * 8 + file`, file `0` = `a`, rank `0` = rank 1). Squares
  compare by value, not identity.
- `Board` holds only piece placement and is immutable; every mutator returns a
  new board.
- `Move` carries `from`, `to`, and an optional explicit `promotion`. Castling is
  the king's two-square move and en passant the pawn's diagonal move, so neither
  needs its own field — both are derivable from the position the move is applied
  to.
- `TerminationReason` carries `isDraw` and `requiresClaim`, so the engine can
  distinguish claimable draws (threefold repetition, fifty-move rule) from
  automatic ones (`D019`) without a second parallel type. `GameResult` rejects an
  outcome inconsistent with its reason.
- `DrawRuleState` owns the halfmove clock and repetition counts, keyed by
  `PositionKey`. The claim/automatic thresholds (3, 5, 100, 150) are constants on
  it.
- `GameState` has a nullable `result`: `null` means in progress.

### Rationale

`docs/ARCHITECTURE.md` §5 lists the expected concepts as `ChessBoard`,
`ChessMove`, and so on, while explicitly noting that "the exact class names may
change". Inside a package already named `chess`, the prefix is redundant, and
unprefixed names read better at every call site. The package keeps the chess
ruleset separated from the small amount of non-chess `game-core` surface
(`GameCore`) and leaves room for a second concrete ruleset later without
implying a generic framework (`D023`).

Encoding claim-vs-automatic on `TerminationReason` keeps `D019` expressed once,
in the type system, rather than duplicated in the engine and again on the
clients.

### Alternatives Considered

- `ChessBoard`/`ChessMove`-style prefixed names in the existing
  `com.jmussel.chessgame.core` package — rejected as redundant once the package
  names the ruleset.
- `Square` as a `data class` of file and rank — rejected; the value class gives
  the same ergonomics with no allocation and a natural array index.
- A separate `DrawClaimState` type alongside repetition counts — rejected as an
  extra type with no behavior of its own; `DrawRuleState` plus `DrawClaim`
  covers it.

### Consequences

- `docs/ARCHITECTURE.md` §5's illustrative names differ from the implemented
  ones. That section already permits this; no behavior changed, so it is left as
  written.
- Later milestones (`M3` legal moves, `M4` undo history) extend these types
  rather than replacing them. `M4.1` will add active move history, which is
  deliberately not part of `GameState` yet.

---

## D028 — `ChessRules.applyMove` Is the Single State-Transition Function

**Date:** 2026-08-26

**Status:** Accepted

### Decision

`ChessRules` is `game-core`'s entry point: `legalMoves(state)`,
`isLegal(state, move)`, and `applyMove(state, move)`. `applyMove` requires a
legal move in an unfinished game and returns the next `GameState`, updating:

- the board (including the castling rook and the en passant captured pawn),
- the side to move,
- castling rights,
- the en passant target,
- the halfmove clock,
- the fullmove number.

It deliberately does **not** decide repetition counts (`M3.12`) or terminal
results (`M3.10`, `M3.11`, `M3.13`); those tasks extend it.

Move generation is layered underneath: `PseudoLegalMoves` (geometry) →
`LegalMoves` (self-check filtering, plus the `GameState` overloads that add
castling and en passant) → `ChessRules`. A `Move` stays `from`/`to`/`promotion`;
castling is recognised as a king moving two files, and en passant as a pawn
moving diagonally onto `GameState.enPassantTarget`.

### Rationale

`M3.8`'s acceptance criteria require en passant *creation* and *expiration*,
which cannot be demonstrated without applying moves to a state. Castling-rights
maintenance has no later backlog task of its own, so it belongs with the
transition function that first exists — otherwise it would fall through the
gap between `M3.7` (validation only) and `M4` (undo).

Keeping one transition function avoids two divergent notions of "what a move
does", which is exactly the kind of duplication the server-authoritative design
cannot tolerate: Android pre-validation and the Ktor server must agree move for
move.

### Alternatives Considered

- Applying moves inside `LegalMoves` — rejected; move generation and state
  transition are different responsibilities, and the layering keeps the pure
  geometry testable on a bare `Board`.
- Encoding move kind (`CASTLE`, `EN_PASSANT`, `PROMOTION`) on `Move` — rejected
  for now; the kind is derivable from the position, and a client-supplied kind
  would be another untrusted field the server has to re-derive anyway.
- Deferring castling-rights maintenance to `M4` — rejected; it would leave
  `applyMove` knowingly wrong in the meantime.

### Consequences

- `M3.9` (promotion) extends generation; `M3.10`–`M3.13` extend `applyMove` with
  repetition counting and terminal results; `M4.1` adds active move history.
- The board-only `LegalMoves` overloads remain for ordinary movement and tests,
  but callers that need a complete legal move list must pass a `GameState`.

---

## D029 — Undo Restores a Recorded Prior Position, Not a Reversed Move

**Date:** 2026-08-26

**Status:** Accepted

### Decision

`GameState` stays the position alone. A new `ChessGame` holds the current
`GameState` plus `history: List<MoveRecord>`, where each `MoveRecord` pairs the
move played with the **complete position it was played from**.

Undo pops the last record and returns that position verbatim.

### Rationale

`M4.1` requires restoring the *exact* prior state: board, side to move, castling
rights, en passant target, halfmove clock, fullmove number, repetition counts,
and result. Reversing a move by hand would have to un-derive every one of those
— restoring a captured piece, a castling rook, an en passant pawn, rights lost
several moves earlier, and a repetition history cleared by an irreversible move.
Each is a separate opportunity to be subtly wrong, and `D016` makes undo a
normal part of play rather than a rare operation.

Keeping the history on `ChessGame` rather than inside `GameState` avoids a
recursive type: a state that contains snapshots of states.

### Alternatives Considered

- An undo delta per move (captured piece, prior rights, prior clock) — rejected;
  it is strictly more code to get exactly as correct, and the memory saved is
  irrelevant at chess scale.
- Replaying the game from the start on every undo — rejected; it is slower, and
  a series' current game would have to keep every move forever to support it.

### Consequences

- Memory holds one position per active move. Positions are immutable and the
  repetition map is cleared by every pawn move or capture, so this stays small.
- Persistence (`M6.4`, `M10`, `M11`) stores the active move history alongside
  canonical current state, which is what `D020` already calls for.
- `M4.2` adds *who* may undo and until when; `M4.3` locks a terminal move.
- **2026-09-13:** `D061` carries this decision's principle to deck-builder undo:
  restore a recorded state, never re-derive it by replay. `M19.9` had
  recommended departing from it at deck-builder scale.

---

## D030 — Exposed over HikariCP for PostgreSQL Access

**Date:** 2026-08-26

**Status:** Accepted

### Decision

The Ktor server reaches PostgreSQL through:

- **JetBrains Exposed 1.5.0** (`exposed-core`, `exposed-jdbc`,
  `exposed-java-time`) — the typed SQL DSL, not the DAO/entity layer,
- **HikariCP 7.1.0** for connection pooling,
- **PostgreSQL JDBC 42.7.13** as the driver (runtime only).

Migrations stay plain SQL files under `database/migrations/`; Exposed's schema
generation is not the source of truth. The migration tool itself is `M6.3`.

This settles the choice `D025` deferred.

### Rationale

Against the selection criteria in `M6.2`:

- **Maintained** — Exposed 1.5.0 is JetBrains' current stable line (the
  `org.jetbrains.exposed:exposed-core` metadata on Maven Central was last
  updated the same day this was chosen); HikariCP and the PostgreSQL driver are
  both long-standing and current.
- **PostgreSQL support** — first-class, over the standard JDBC driver.
- **Transaction support** — explicit `transaction { }` blocks with the isolation
  level under our control, which is what the move/undo races in `D021` need.
- **Kotlin ergonomics** — a Kotlin-first typed DSL, so queries are checked by
  the compiler rather than assembled as strings.
- **Migration compatibility** — Exposed does not insist on owning the schema, so
  plain SQL migrations remain the source of truth.
- **Testability** — it runs against the real disposable PostgreSQL from `M6.1`,
  so integration tests exercise actual PostgreSQL behaviour (constraints,
  isolation) rather than an in-memory substitute.

The DAO layer is deliberately unused: it is an ORM-style abstraction the MVP has
no need for, and `CLAUDE.md` asks for the simplest thing consistent with the
architecture.

### Alternatives Considered

- **Plain JDBC + HikariCP** — the smallest dependency set, but every query
  becomes a hand-written string with manual `ResultSet` mapping. Rejected as
  more error-prone for no architectural gain.
- **Ktorm** — comparable Kotlin DSL, smaller community and slower release
  cadence than Exposed.
- **jOOQ** — excellent SQL fidelity, but code generation against a live schema
  adds a build step, and its commercial licensing model is a consideration the
  MVP does not need to take on.
- **R2DBC / reactive drivers** — asynchronous access does not pay off at this
  scale and complicates transactional reasoning.

### Consequences

- `server/build.gradle.kts` declares the three Exposed modules and HikariCP,
  with the PostgreSQL driver as `runtimeOnly`; versions live in
  `gradle/libs.versions.toml`. Resolution and `./gradlew build` were verified on
  2026-08-26.
- Exposed 1.x lives under the `org.jetbrains.exposed.v1.*` packages, which is
  what `M6.5` will import.
- Persistence code and its DTOs stay in `server`; `game-core` gains no database
  dependency (`D003`).

---

## D031 — Android Talks to Supabase Auth Directly, Without the Supabase SDK

**Date:** 2026-08-26

**Status:** Accepted

### Decision

The Android app calls the two Supabase auth endpoints it needs —
`POST /auth/v1/signup` for an anonymous session and
`POST /auth/v1/token?grant_type=refresh_token` to renew it — with the Ktor HTTP
client, rather than adding the Supabase Kotlin SDK.

The pieces are `SupabaseAuthClient` (the two calls), `AnonymousSession` (tokens,
subject, expiry), `SessionStore` (a DataStore-backed store on the device, an
in-memory one in tests), and `AnonymousAuthenticator`, which restores, refreshes,
or creates a session under a mutex so two screens starting at once cannot create
two anonymous accounts.

The publishable key is never committed. It reaches the app as a `BuildConfig`
field from `-PsupabaseAnonKey`, `gradle.properties`, or the `SUPABASE_ANON_KEY`
environment variable; the Supabase URL is public and has a default.

### Rationale

`D004` already forbids Android from touching canonical game tables, and `D022`
routes commands and realtime through the Chess server. So of everything the
Supabase SDK offers — Postgrest, Realtime, Storage, Functions — the app is only
allowed to use auth, and of auth only anonymous sign-in and refresh. Two HTTP
calls against a documented, stable API is less to carry and far easier to test:
the whole flow runs against Ktor's `MockEngine` on the JVM, with no Android
runtime and no network.

The app needs a Ktor HTTP client for its own server regardless, so this adds no
new kind of dependency.

### Alternatives Considered

- **supabase-kt** — the conventional Kotlin client. It would bring session
  persistence and refresh scheduling for free, but also a large surface the
  architecture forbids using, and its own HTTP stack to test around. Worth
  revisiting if the app ever legitimately needs Realtime or Storage from
  Supabase.
- **Rolling session storage on `SharedPreferences`** — DataStore is the current
  Android convention and is coroutine-friendly, which the rest of this code
  already is.

### Consequences

- Token refresh, expiry margin, and recovery from a dead refresh token are this
  repository's code and are covered by tests, rather than being the SDK's
  problem.
- `SupabaseLiveAuthTest` exercises the real project when `SUPABASE_ANON_KEY` is
  present, so a change in Supabase's response shape is caught locally; it is a
  no-op elsewhere, including CI.
- The session is stored in app-private storage. That is the platform's
  protection, and it is enough here because the server trusts no client (`D004`)
  and the token only ever represents an anonymous account.

---

## D032 — Beta Runs on Free Tiers: Render Free Web Service + a Second Supabase Free Project

**Date:** 2026-08-28

**Status:** Accepted

**Amended 2026-12-16 by `D119`:** the beta may pay for one public IPv4 address, about $3.65 a
month. **Superseded in part by `D117`, from its cutover:** Render Free then becomes the suspended
fallback rather than the serving host. Until then this decision's hosting stands.

### Decision

The beta environment targets `$0` out of pocket while it remains within the
providers' current free quotas:

- **Ktor server:** one Render Free Web Service, deployed as a Docker image
  because Kotlin/JVM is not one of Render's native runtimes. No payment method
  is attached to the Render workspace, and the service is never upgraded
  automatically.
- **Auth and PostgreSQL:** a second Supabase Free project, `ChessGame Beta`,
  separate from `ChessGame Dev`. The Free plan allows two active projects, so
  development data and beta data never share a database.
  **Superseded 2026-08-31 by `D035`:** the beta reuses `ChessGame Dev` instead,
  and no second project is created. Everything else in this decision stands.

If a free-tier limit gets in the way, the beta stops until a human decides
whether to reduce usage, wait for a quota reset, or authorize paid hosting.

### Acceptance

Accepted by the project owner on 2026-08-31, in conversation, together with the
operational limits below: Render Free sleep and cold starts and the rest of the
free-tier limits, Supabase Free limits and inactivity pausing, no paid backups
or point-in-time recovery, no automatic upgrade to a paid tier, and stopping or
suspending the beta rather than incurring cost whenever a free limit is reached.
The beta must remain `$0`/month.

That acceptance clears the recurring-cost Stop Condition for this decision. It
authorizes nothing else. It explicitly does **not** authorize creating or
changing paid resources, attaching or using a payment method, deploying the beta
server, triggering a Render deployment, or handling beta database credentials
beyond what planning requires. `M15.2` and `M15.3` remain gated on their own
separate human authorization.

### Rationale

The beta exists to answer questions that do not need paid infrastructure: can
Android authenticate against a real project, reach an internet-hosted Ktor
server over HTTPS, hold a WebSocket, and let two people play from different
places. A free tier answers all of them.

Render's free tier gives public HTTPS, WebSockets, environment secrets, health
checks, and Docker deploys, and does not scale past a single instance — which
matches the process-local `RealtimeHub` (`ARCHITECTURE.md` §12) instead of
fighting it.

### Alternatives Considered

- **Railway Free or Hobby** — still viable. Railway currently describes its
  Free tier as `$0` with a small usage allowance and Hobby as `$5` minimum usage
  with `$5` of monthly usage included. Render is proposed because its documented
  no-payment-method failure mode makes the hard `$0` boundary explicit and its
  idle-sleep model is acceptable for this beta.
- **Render's free PostgreSQL** — rejected: free databases expire after 30 days,
  which would destroy beta data mid-test. Supabase's free project has no such
  expiry and is already the authentication provider.
- **A single Supabase project for both development and beta** — rejected here:
  it would mix disposable development data with beta players' games, and `M15.3`
  existed precisely to keep them apart. **Reversed 2026-08-31 by `D035`**, which
  accepts that mixing for the identity pool and the quotas, keeps game data
  apart through `DATABASE_URL`, and adds `M15.5`'s destructive-reset guard to
  replace the protection separation gave.

### Consequences

Limitations to accept explicitly before changing this decision to `Accepted`:

- **The server sleeps.** After roughly 15 minutes with no HTTP request or
  WebSocket traffic, Render spins the instance down; the next connection wakes
  it, and a cold start can take about a minute. That is not a guaranteed upper
  bound. Android needs a conservative, configurable deadline with capped
  retry/backoff, and a first call after idleness should read as "waking up"
  before it becomes an actionable failure.
- **The socket drops when it sleeps, and whenever the instance is replaced.**
  Render imposes no fixed WebSocket idle timeout but closes every connection
  when an instance is replaced, by a deploy or by platform maintenance, and asks
  services to send keepalive ping/pong frames and clients to reconnect with
  exponential backoff. That is the reconnect path `M12.3` and
  `M14.12` already specify — canonical state reloads over HTTPS — so sleeping
  costs latency, not correctness.
- **A free Supabase project pauses after about a week of inactivity.** A beta
  that goes quiet for a week needs the project resumed before the next session,
  or the server will fail to reach its database.
- **Free quotas are hard operating limits.** Rechecked 2026-08-31: Render
  grants 750 Free instance hours per workspace per calendar month and suspends
  every Free web service in the workspace until the next month once they are
  gone. The Hobby workspace (`$0`) includes 5 GB of outbound bandwidth and 500
  build pipeline minutes, and caps the workspace at 25 services. Without a
  payment method, exceeding bandwidth spins the workspace's services down until
  the start of the next month rather than creating a charge; exhausting pipeline
  minutes stops new builds for the rest of the month. This is the mechanism that
  makes the hard `$0` boundary enforceable at the provider rather than by
  convention. Render revised its workspace plans on 2026-04-23, so these
  numbers are the post-revision ones.
- **The external database is public-internet traffic.** Render counts traffic
  to Supabase as service-initiated outbound traffic and may suspend a Free
  service for unusually high volume. Usage must be monitored during the beta.
- **Render and Supabase need a compatible database route.** Render is IPv4-only
  while a Supabase Free direct database endpoint is IPv6-only. The server must
  use the Shared Pooler (Supavisor) in session mode on port 5432. Transaction
  mode on port 6543 is unsuitable because it does not support prepared
  statements. PostgreSQL SSL settings must survive `DATABASE_URL` parsing and
  be verified before deployment.
- **Supabase Free has data limits but no managed recovery guarantee for this
  beta.** Rechecked 2026-08-31: 500 MB database, 1 GB file storage, 5 GB egress
  plus 5 GB cached egress, 50,000 monthly active users, and no automatic backups
  or point-in-time recovery. Exceeding a Free quota does not create a charge —
  Supabase notifies the billing address, allows a grace period, and then applies
  service restrictions under its Fair Use Policy, with the project answering
  `402` and a reason such as `exceed_egress_quota` while the dashboard still
  reaches the data. Beta data is not treated as durable unless a manual export
  process is documented.
- **Two active Free projects is the whole allowance.** Under `D035` the beta
  reuses `ChessGame Dev`, so one slot stays spare — but that single project may
  no longer be paused or deleted casually, because it now holds beta data as
  well as development identities.
- **One instance only.** Do not scale the Render service horizontally while
  `RealtimeHub` is process-local; a second instance would silently fail to
  deliver moves between players connected to different processes.
- Free-tier terms change. Re-check both providers' current limits at deploy
  time rather than trusting this record.

### Current State

The Render side of this proposal has a resource already: a Free Web Service
named `ChessGame` at `https://chessgame-hit7.onrender.com`, created by hand on
2026-08-28 to test the hosting path. It is not functional — its first Docker
build failed, there being no `Dockerfile` — and creating it does not accept
this decision or complete any `M15` task.

`M15.1` completed the recheck and the owner accepted the decision on 2026-08-31,
so the status above is now `Accepted`. Two facts about the Render workspace
itself — that no payment method is attached and that the service uses the Free
instance type — are account state this repository cannot read and cannot keep
true. They must be confirmed by a human in the Render dashboard before `M15.2`,
and they are what the `$0` boundary rests on.

### Provider References

Checked 2026-08-28; rechecked in full for `M15.1` on 2026-08-31:

- [Render Free services and limits](https://render.com/docs/free)
- [Render outbound bandwidth](https://render.com/docs/outbound-bandwidth)
- [Supabase database connection modes](https://supabase.com/docs/guides/database/connecting-to-postgres)
- [Supabase IPv4/IPv6 compatibility](https://supabase.com/docs/guides/troubleshooting/supabase--your-network-ipv4-and-ipv6-compatibility-cHe3BP)
- [Supabase pricing and Free-plan limits](https://supabase.com/pricing)
- [Supabase Free-project pausing](https://supabase.com/docs/guides/platform/free-project-pausing)
- [Railway pricing](https://railway.com/pricing)
- [Render web services (HTTPS, health checks, secrets)](https://render.com/docs/web-services)
- [Render WebSocket support](https://render.com/docs/websocket)
- [Render scaling (autoscaling is Pro and above)](https://render.com/docs/scaling)
- [Render new workspace plans, 2026-04-23](https://render.com/docs/new-workspace-plans)
- [Render outbound IP addresses (IPv4)](https://render.com/docs/outbound-ip-addresses)
- [Supabase billing FAQ (Free plan is restricted, not billed)](https://supabase.com/docs/guides/platform/billing-faq)

---

## D033 — The Android Shell Is a Back Stack and a `ViewModel`, and Only Debug Builds Talk Cleartext

**Date:** 2026-08-28

**Status:** Accepted

### Decision

The Android application shell is three small pieces:

- `AppNavigation` — an immutable list of `Destination`s with `open`,
  `restartAt`, and `back`. No navigation library, no routes, no deep links.
- `ChessAppViewModel` — holds that navigation and owns `ChessAppDependencies`,
  closing it in `onCleared`.
- `ChessAppDependencies` — one Ktor `HttpClient` shared by Supabase auth and the
  Chess server, plus the `AnonymousAuthenticator` and `ChessApiClient` built on
  it, constructed from the application context and never from a composable.

Navigation state is not persisted. After process death the app starts at
`Destination.Startup` again and reaches the dashboard through the stored
session, which is the only thing that has to survive (`D006`).

Transport security is set by a network security configuration rather than by
`usesCleartextTraffic`: the release configuration forbids cleartext entirely,
and the `debug` source set replaces that file with one permitting cleartext to
`10.0.2.2` and `localhost` only.

### Rationale

The MVP has seven destinations and no deep links, so `androidx.navigation` would
add a dependency, a serialization format for arguments, and a second state
model, to replace a list and three methods. A plain immutable stack is free of
Compose and Android, so every transition the app supports is tested on the JVM.

The dependencies have to outlive the `Activity` — rotating the device must not
sign in again or drop the HTTP client — and must not outlive the app's state, or
nothing would ever close the client. A `ViewModel` is exactly that lifetime, and
holds no `Activity` reference, so a recreated screen attaches to the state
already there.

A developer runs the Chess server over plain HTTP on their own machine; a beta
player's device must never send a session token in the clear. Splitting the
configuration by source set makes that difference a build-time fact rather than
a runtime flag someone can leave on.

### Alternatives Considered

- **`androidx.navigation` (or Navigation 3)** — the conventional choice, and the
  right one when destinations are numerous, deep-linked, or contributed by
  feature modules. None of that is true here. Worth revisiting if deep links or
  a multi-module client appear.
- **Dependencies in an `Application` subclass** — process-lifetime is simple, but
  gives no close point at all and makes the container awkward to substitute in
  tests.
- **`android:usesCleartextTraffic="true"` on debug only** — equivalent for the
  emulator, but it permits cleartext to *anywhere* in a debug build rather than
  to the development server.

### Consequences

- Adding a destination means adding a `Destination` and a branch in `ChessApp`;
  there is no route table to keep in step.
- Nothing survives process death except the session, so any screen state worth
  keeping (for example a loaded game) must be reloaded from the server rather
  than restored — which `D004` requires anyway.
- A beta or release build cannot reach a plain-HTTP server at all. `M15.4`'s
  endpoint has to be HTTPS, which is what `D032`'s hosting provides.

---

## D034 — The Development Server Address Is a Build Input, Because `10.0.2.2` Does Not Work on Android 16/17

**Date:** 2026-08-31

**Status:** Accepted

### Decision

`BuildConfig.CHESS_SERVER_URL` supplies the Chess server address the Android app
uses, filled from a `chessServerUrl` Gradle property, a `gradle.properties`
entry, or the `CHESS_SERVER_URL` environment variable, and defaulting to
`http://10.0.2.2:8080` when none is given. `ChessAppDependencies.create` reads
it; `ChessServerConfig`'s own default is unchanged.

A development build running against an Android 16/17 emulator is built with
`-PchessServerUrl=http://localhost:8080` and paired with
`adb reverse tcp:8080 tcp:8080`.

### Rationale

`10.0.2.2` is the emulator's alias for the host loopback and has been the
development address since `M14.5`. It does not work on the emulators this
project actually has. Measured during `M14.18` on both `ChessPlayer1` and
`ChessPlayer2` (`android-37.1`, Android 17, API 37, the project's own
`compileSdk`/`targetSdk`), a plain `HttpURLConnection` to
`http://10.0.2.2:8080/health`:

- returns 200 as the `shell` uid,
- times out after 10–15 s as the app's uid,

while that same app uid reaches `https://example.com` and the host's LAN address
on port 8080 without trouble. So it is neither the app's HTTP stack, nor the
`INTERNET` permission, nor the debug cleartext configuration, nor a general
local-network restriction — connections from an ordinary app uid to the
`10.0.2.2` host-loopback alias simply do not complete.

`adb reverse` puts the server on the device's own loopback, which an app uid
reaches normally. `localhost` was already one of the two addresses the debug
network security configuration permits in the clear (`D033`), so nothing about
the trust boundary changes.

Making the address a build input rather than moving the default keeps the
documented behaviour for anyone on an older emulator or a physical device, and
matches how `SUPABASE_URL` and `SUPABASE_ANON_KEY` are already supplied.

### Alternatives Considered

- **Change the default to `http://localhost:8080`** — would silently require
  every developer to have run `adb reverse`, and would break a physical-device
  or older-emulator setup that works today.
- **Point the app at the host's LAN address** — verified to work, but it hard-codes
  a machine-specific address, stops working off that network, and puts session
  tokens on the LAN in the clear.
- **Keep `10.0.2.2` and find the kernel-level cause** — the behaviour is a
  property of the emulator image, not of this repository, and no change here
  would alter it.

### Consequences

- A debug build carries whatever address it was built with, so a build made for
  an emulator is not automatically right for a device, and vice versa.
- `adb reverse` maps do not survive an emulator restart; the map has to be
  re-established after a cold boot.
- A release build is unaffected: `D033` forbids cleartext outright, so it can
  reach only an HTTPS server, which is what `M15.4` will configure.

---

## D035 — The Beta Reuses `ChessGame Dev` Rather Than a Second Supabase Project

**Date:** 2026-08-31

**Status:** Accepted

**Supersedes:** the "second Supabase Free project" half of `D032`. The rest of
`D032` — Render Free for the Ktor server, the hard `$0` boundary, the
single-instance topology, and the Supavisor session-mode database route — is
unchanged.

**Amended by `D117`, from its cutover:** the beta `DATABASE_URL` lives in Secret Manager, and in
Render's environment only during a failover.

### Decision

The beta uses the existing `ChessGame Dev` Supabase project for both
authentication and the beta PostgreSQL database. `ChessGame Beta` is not
created.

Development and beta therefore share one Supabase project. What that does and
does not mix:

- **Shared: identities.** `auth.users` holds development, test, and beta
  anonymous accounts together. Every debug app launch and every
  `SupabaseLiveAuthTest` / `AppStartupLiveTest` run adds a throwaway account to
  the same pool beta players are in.
- **Shared: quotas and availability.** One 500 MB database, 5 GB egress, 1 GB
  storage, one 50,000-MAU allowance, one pause-after-a-week timer, one Fair Use
  restriction. Development usage counts against the beta, and a pause or
  restriction takes both down at once.
- **Not shared: game data.** Local development and CI keep using the disposable
  Docker PostgreSQL from `docs/DEVELOPMENT.md`. The application schema goes into
  the Supabase database only for the beta, so `users`, `games`, `moves`, and
  the rest exist in two unrelated databases and never mix. The separation is
  the `DATABASE_URL` / `TEST_DATABASE_URL` value, not the project.

### Rationale

Nothing in the implementation, the migrations, the auth configuration, or the
remaining roadmap requires two projects. Checked directly:

- **Migrations.** `database/migrations/V1__initial_schema.sql` creates every
  table in `public` and never references Supabase's `auth` schema.
  `users.auth_subject` is an opaque `text ... unique` holding the Supabase
  subject. The application schema is fully decoupled from Supabase auth and can
  be applied to any PostgreSQL.
- **Auth configuration.** The beta needs exactly what development needs:
  anonymous sign-ins enabled (`D006`). There are no redirect URLs, OAuth
  providers, or other per-environment settings to diverge.
  `SupabaseTokenVerifier` checks the signature against the project's JWKS, the
  issuer `<SUPABASE_URL>/auth/v1`, and the `authenticated` audience — identical
  for both.
- **Server configuration.** `SUPABASE_URL` and `DATABASE_URL` are independent
  environment variables, and the server needs no exclusive ownership of the
  database: `Migrations.migrate` is idempotent and runs with Flyway's clean
  disabled.
- **Roadmap.** `M15.4` (Android beta endpoint), `M16.1`/`M16.2` (interruption
  and restart), `M17.1` (small beta distribution), and `M18.1` (architecture
  review) need a reachable beta, not a second project.

The separation in `D032` was blast-radius hygiene, not a technical constraint,
and the project owner has chosen to trade it for a simpler single-project setup.
Reusing the project also leaves a Free project slot spare instead of consuming
the organization's whole allowance of two.

### Consequences

Accepted costs of sharing:

- **Beta user counts are approximate.** Anonymous accounts created by
  development and by the live tests are indistinguishable from beta players'.
  `M17.1` observes onboarding against a pool that includes developer noise.
- **The project can no longer be wiped freely.** Deleting or recreating
  `ChessGame Dev` to clear development clutter would destroy beta data, and the
  Free plan has no backups or point-in-time recovery.
- **One outage, both environments.** A week of inactivity pauses the project, and
  a Fair Use restriction (`402`) stops development sign-in as well as the beta.
- **A development token is valid at the beta server.** Both environments trust
  the same issuer. This does not change the trust model in kind — every MVP
  identity is anonymous and unprivileged (`D004`, `D006`), and the server
  already treats every client as untrusted — but development and beta are no
  longer isolated identity domains.

Required safeguard, because sharing removes the one that separation provided:

- **`Migrations.reset` must refuse a non-disposable database.**
  `DatabaseTestSupport.withMigratedDatabase` calls it on every server test run,
  and it performs a Flyway `clean()` that drops everything in the schema, driven
  entirely by whatever `TEST_DATABASE_URL` names. Under `D032` a developer's
  `.env` never held beta credentials, so this could not reach beta data. Under
  this decision the same project holds both, so one mistaken environment
  variable destroys the beta irrecoverably. `M15.5` adds the guard, and `M15.3`
  depends on it.
- The beta `DATABASE_URL` belongs only in the Render environment. It must not be
  put in a developer's `.env`, and `.env.example` says so.

### Alternatives Considered

- **Keep `D032`'s second project** — the safest option and the reason `D032`
  specified it. Rejected by the owner in favour of a single project; the cost is
  the shared identity pool, quota, and availability listed above.
- **One project, separate PostgreSQL schema for the beta** — putting beta tables
  in a `beta` schema rather than `public` would survive a `clean()` aimed at
  `public`. Rejected as the primary safeguard: it depends on Flyway's configured
  schema staying right, which is the same class of mistake it is meant to
  prevent, and `M15.5`'s guard addresses the actual hazard directly. Worth
  revisiting only if the beta later shares a database with something else.
- **A separate Supabase project for auth only, sharing the database** — mixes the
  two concerns in the least useful direction: identities are the cheap thing to
  separate and the database is the expensive one.

---

## D036 — The Beta Server Ships as a Two-Stage Docker Image That Takes Its Port and Its Secrets From the Host

**Date:** 2026-09-01

**Status:** Accepted

**Relates to:** `D032` (Render Free, one instance), `D035` (the beta reuses
`ChessGame Dev`), `M15.2`

### Decision

The Ktor server is deployed as a `Dockerfile` at the repository root, built in
two stages: a JDK image runs `:server:installDist`, and a JRE image runs the
resulting distribution as a non-root user. Six things follow from the host being
a container platform rather than a developer's machine:

- **The build leaves `:android-app` out.** `settings.gradle.kts` includes it only
  when `-PserverOnly=true` (or `CHESSGAME_SERVER_ONLY=true`) is absent. A build
  image carries no Android SDK, and configuring that module without one fails
  before any server code compiles.
- **The port comes from `PORT`.** `serverPort` reads it and falls back to `8080`
  only when nothing sets it. A value that is not a port fails the start rather
  than falling back.
- **Secrets come from the environment, never the image.** `DATABASE_URL` and
  `SUPABASE_URL` are supplied by the host. The image holds no credential and is
  not itself a thing that has to be kept secret.
- **`/health` stays `200` in health-only mode, and says so in its body.** A
  server with no database still answers, because that is a documented local
  affordance; the body names the missing variables so a misconfigured deploy is
  one `curl` away from being understood rather than a healthy-looking service
  that serves nothing.
- **The WebSocket transport sends keepalive frames** — a 30-second ping with a
  60-second answer window — because a hosted connection crosses proxies that
  close a silent socket, and a game is silent while a player thinks.
- **The JVM is told the container's size.** `-XX:MaxRAMPercentage=75.0` instead
  of the default quarter of 512 MB, and `-XX:+UseSerialGC` because a free
  instance is a fraction of one CPU.

`render.yaml` records the service's configuration in the repository. The
`ChessGame` service stays dashboard-managed; the file is the reviewable copy of
those settings, not a second service.

### Rationale

Every one of these is a difference between "runs on a laptop" and "runs on
Render", and each was a way the first deploy could have failed or, worse,
succeeded while serving nothing. Doing them as configuration the repository owns
means the next host change is a diff rather than a dashboard archaeology
exercise.

Excluding the Android module is the least obvious and the most necessary: the
repository is a monorepo whose root build configures an Android application, and
a JDK build image has no SDK. Making it conditional in `settings.gradle.kts`
keeps the exclusion in the one place that decides what a build contains, rather
than spreading `-x` flags through a Dockerfile that could not fix it anyway,
because the failure is at configuration time.

### Consequences

- **`-PserverOnly=true` is a supported build mode that CI does not run.** A
  change that breaks it — a new server dependency on `:android-app`, say — is
  caught by building the image, not by `./gradlew build`.
  `scripts/verify-server-image.sh` is where that is checked.
- **A health-only deploy looks successful to Render.** The health check passes
  because the process is alive. Whoever deploys must read the body, which is why
  it names the missing variables.
- **The image must be rebuilt to pick up a migration.** The SQL lives on the
  server's classpath, so `database/migrations/` has to stay out of
  `.dockerignore`; the verification script asserts the migrations are inside the
  image for exactly that reason.
- **`render.yaml` can drift from the dashboard.** Nothing enforces the match
  while the service is dashboard-managed. Adopting the service into a Blueprint
  would remove the drift and is a deliberate human step, not something the
  autonomous loop does.

### Alternatives Considered

- **Build the distribution outside Docker and `COPY` it in.** Faster builds, but
  the image would then depend on an artifact built somewhere else, and Render
  builds from a repository checkout. Rejected: the Dockerfile has to be
  self-contained to be what Render runs.
- **Install an Android SDK in the build image.** Hundreds of megabytes and
  several minutes of a 500-minute monthly budget to build a module the server
  does not use. Rejected outright.
- **Make `/health` fail in health-only mode.** It would turn a misconfigured
  deploy into a failed deploy, which is arguably the louder signal. Rejected
  because health-only is a deliberate local affordance and `/health` is the
  liveness check; the body carries the distinction instead.
- **A Blueprint-managed service created from `render.yaml`.** Rejected for now:
  the service already exists and was created by hand, and applying the file as a
  new Blueprint would create the second service `D032` warns against.

---

## D037 — A Sleeping Beta Is Waited Through, Said Out Loud, and Never Retried for a Command

**Date:** 2026-09-02

**Status:** Accepted

**Relates to:** `D021` (every mutation carries its expected version), `D032`
(Render Free sleeps), `D033` (only a debug build may use cleartext), `D034` (the
server address is a build input), `M15.4`

### Decision

The beta's free instance spins down after about fifteen idle minutes, and the
first request afterwards took **59.0 s** and **64.5 s** when `M15.2` measured it.
Three things follow.

- **Safe requests wait, rather than failing.** `ServerWakePolicy` and
  `withServerWake` retry with capped exponential backoff under an overall
  deadline — 150 s, 1 s growing to 8 s, all constructor parameters. The cap
  matters: an uncapped backoff spends its last sleep overshooting the deadline,
  so a long wake becomes a steady poll instead. Applied to the startup probe and
  to canonical reloads (the game and the dashboard), which are reads and safe to
  repeat. The session is safe too: `AnonymousAuthenticator` holds a mutex, so a
  retry cannot create a second anonymous account (`D031`).
- **Waking is a state, not an error.** `StartupState.Waking` is distinct from
  `Failed`, and the startup screen says *"Waking the server…"* with the reason,
  plus a retry that genuinely restarts the wake rather than a dead button. A cold
  start reported as a failure is a beta tester filing a bug about the free tier.
- **A mutating command is attempted exactly once.** `MakeMove`, `UndoMove`,
  `ClaimDraw`, and `Resign` do not go through the retry. Each carries the version
  it was decided against, which is what makes it unique, so re-sending one is
  settled by the server's version guard and the canonical state attached to the
  refusal (`D021`, `M16.3`) — not by a client loop that cannot know whether the
  attempt it lost the reply to was applied.

A failure the server actually issued is never waited through, by either path: a
`ChessApiException` or a refused command means the service is awake and has
answered, and so does a `SupabaseAuthException`, since Supabase is a separate
always-on service. Only transport failure looks like a cold start.

Separately, the beta endpoint stays build configuration (`D034`'s
`chessServerUrl`), and `ChessServerConfig` refuses a cleartext address when the
build forbids cleartext — `ChessAppDependencies` passes `BuildConfig.DEBUG`. A
release build left on the emulator-loopback default therefore fails immediately
and by name instead of installing and failing every request against the network
security configuration (`D033`).

### Rationale

The alternative to waiting is a beta whose normal first request of the day fails,
which is not a beta anyone can test. The alternative to *saying* it is waiting is
a screen that looks broken for a minute. Both are properties of the free tier
rather than of this code, and `D032` accepted the free tier deliberately.

The command exception is the important half. Retrying a command is exactly the
hazard the versioning rules exist to remove, and doing it in the client would put
a second mechanism against the same problem — one that, unlike the server's, has
no way to tell "the request was lost" from "the reply was lost". `M16.3` already
proved exactly-once holds at the API boundary; a client retry loop would be the
one way to reintroduce the question.

### Alternatives Considered

- **A single long timeout instead of retrying.** Simpler, but it cannot report
  progress, and it turns a server that comes back after 20 s into a 150 s wait.
- **Retrying commands too, with an idempotency key.** The version already *is*
  the idempotency key (`D021`), and a refusal carries the canonical state, so the
  client can already see its own effect. Adding a retry would buy nothing and
  risk the one invariant that must not bend.
- **Failing the Gradle build when a release build has a cleartext URL.** The
  loudest option, and rejected: `./gradlew build` assembles the release APK with
  the ordinary defaults, so it would break the normal build and CI. The refusal
  happens at construction instead, where it still names the cause.
- **Fitting the deadline to the measurements.** Rejected — `D032` records that
  Render publishes no guaranteed maximum, so the deadline is deliberately
  generous against what was seen rather than derived from it.

### Consequences

- The default deadline is a guess informed by two samples. If beta cold starts
  prove longer, `ServerWakePolicy` is the one place to change.
- A genuinely dead server costs a player up to 150 s before the error appears.
  That is the deliberate trade against reporting a sleeping server as broken, and
  the retry button is offered throughout.
- Tests that assert retrying happens must use a policy whose deadline is real
  against the wall clock. The deadline is measured with `System.nanoTime` even
  under `runTest`, which skips the `delay` but not the clock, so a very short
  deadline makes such a test pass without a single retry. This was found by
  wiring commands through the retry on purpose and watching the test still pass.
- **Starting and retrying are separate methods, and must stay so.**
  `MainActivity` calls `start()` from `onCreate`, so it runs again whenever the
  activity is recreated. `start()` is therefore idempotent and never interrupts a
  wake; only `retryStartup()`, which the retry button calls, does. The first
  version of this work conflated them, and the emulator play-through found it:
  the activity relaunched during a cold start, which would have reset the
  deadline and, on a device that recreates the activity repeatedly, meant the
  wake could never finish.
- A test that fails through Ktor's engine cannot observe the wake: the engine
  runs on its own dispatcher, so the failure is invisible to `runTest`'s virtual
  clock and the model still reads `Loading`. Fail through something read on the
  calling coroutine — the session store — instead.

---

## D038 — A Draw Claim May Be Declared on the Next Move, and Bishops Are Dead by Colour Complex, Not by Count

**Date:** 2026-09-02

**Status:** Accepted

**Relates to:** `D019` (claimable versus automatic draws), `M3.11`, `M3.12`,
`M3.13`, `M3.14`, `PRODUCT` *Draw Semantics*, `ARCHITECTURE` §23

### Decision

Two standard-chess rules that `M3` implemented only in part.

- **Claim entitlement is also prospective, and the declared move binds it.**
  Standard chess lets the player to move claim a threefold repetition or the
  fifty-move rule on the position their *declared next move* is about to
  produce, not only on the position already in front of them. `ChessRules`
  therefore gains declared-move overloads of `availableDrawClaims`,
  `canClaimDraw`, and `claimDraw` (on both `GameState` and `ChessGame`). The
  move is part of the claim: it must be legal, and only that exact move counts.
  The existing no-move overloads keep their meaning — the claims valid for the
  position as it stands — so an entitlement that depends on a declaration is
  never granted without one.

  A granted claim ends the game from the position it was made in; the declared
  move is never played. A declared move that delivers checkmate offers no draw
  claim, mirroring the precedence `terminalResult` already applies. Captures and
  pawn moves reset the halfmove clock and clear the repetition history, so they
  can never be the move a claim is declared on — that falls out of the rules
  rather than being special-cased.

- **Insufficient material is decided by colour complex, not by piece count.**
  Once no pawn, rook, or queen remains, a position is dead when at most one
  piece besides the kings remains, **or** when every remaining piece is a bishop
  and every one of those bishops stands on the same square colour — whatever the
  count, and whoever owns them. A bishop never leaves its square colour, so
  bishops confined to one complex can only check a king standing on that
  complex, and that king always keeps neighbouring squares of the other colour
  which no bishop attacks, no remaining piece can occupy, and the opposing king
  cannot cover without standing next to it.

### Rationale

`PRODUCT` *Draw Semantics* requires the engine to decide claims "according to
the game history and current/prospective legal move state", and `ARCHITECTURE`
§23 requires it to expose enough information for "any relevant prospective legal
move condition". Neither was reachable: every public claim query took the
current state alone.

The material rule had been written as a list of the *named* textbook endings —
including "king and bishop versus king and bishop on the same square colour" as
a two-bishop special case — and rejected everything with more than two pieces
left. Promotion makes that wrong: a side can hold two or more bishops on one
colour against a bare king, which is dead, and which the count test reported as
live. Stating the rule by colour complex covers the textbook cases and the
promoted ones with less code than enumerating them.

### Alternatives Considered

- **Make the existing no-move claim query answer "could this player claim by
  declaring something?"** Rejected. It would let a claim be granted with no
  move behind it — the server's `ClaimDraw` command carries no declared move —
  which is effectively an unconditional claim one ply early, and a silent change
  to product behavior at the 99-halfmove and second-occurrence boundaries.
- **Special-case two same-coloured bishops.** Rejected: it fixes one arrangement
  and leaves three, four, or mixed-ownership same-colour bishop sets wrong.
- **Model dead positions by search rather than by material.** Rejected as far
  beyond MVP; the colour-complex rule is exact for the material that remains
  after pawns, rooks, and queens are gone.

### Consequences

- `ChessRules` has three claim queries in two shapes each. The no-move shape
  stays the one the server and Android already call, so no caller changes.
- A future transport that wants prospective claims must carry the declared move;
  today's `ClaimDraw` command deliberately does not, and so continues to answer
  the current-position question only.
- Evaluating a declared move costs an `applyMove`, which computes a terminal
  result. That is one query, not a loop, and buys exactness.
- More positions now end automatically as `INSUFFICIENT_MATERIAL`. Opposite-
  colour bishops and any position still holding a knight alongside a second
  piece stay live, because a cooperative mate remains possible there.

---

## D039 — A `401` From the Chess Server Means the Token, So Startup Renews It Once

**Date:** 2026-09-02

**Status:** Accepted

**Relates to:** `D004` (the server is authoritative and trusts no client), `D006`
(invisible anonymous accounts), `D031` (the app talks to Supabase auth directly),
`D035` (the beta was re-pointed at `ChessGame Dev`), `M16.2`

### Decision

When `GET /me` refuses startup with `401`, the app asks the authenticator for a
newly issued token and tries once more. If that is refused too, the refusal is
reported as it was before.

This is sound because of what a `401` can and cannot mean. The server resolves a
verified token to an internal user, **creating it on the first request from a new
anonymous account** (`D006`). So a token that verifies always has a user, and a
`401` is therefore always about the token — never about the account having gone
missing.

Renewal reuses the rule already in `AnonymousAuthenticator`: refresh the session,
and if the refresh token is dead too, create a new anonymous account rather than
leave the app unusable. The only new part is the trigger.

### Rationale

The app can only judge a token by the expiry it stored with it. A token that was
*invalidated* rather than expired looks perfectly valid: a rotated signing key, a
build pointed at a different Supabase project, or a device whose clock is wrong
all produce exactly that. Before this, such a token turned every launch into
`Failed(canRetry = true)` — a retry button that could never work, because
retrying sent the same dead token again. The only way back into the app was to
clear its data, which also destroys the anonymous account and every game with it.

`MVP` *Reliability* requires "App restart restores state". A launch that can
never succeed is the sharpest way to fail that.

### Alternatives Considered

- **Renew on `401` for every request, not just startup.** Rejected for now as
  more than the problem needs. After startup the token is known good, a token
  that dies mid-session degrades to an ordinary error whose retry works, and the
  next launch recovers. Doing it everywhere invites several calls renewing at
  once for one underlying cause.
- **Discard the session and create a new account on `401`.** Rejected: it throws
  away a live account, and its games, on evidence that may be a server-side
  problem. Renewal reaches the same place when the refresh token really is dead,
  and does nothing irreversible when it is not.
- **Leave it and tell testers to clear app data.** Rejected: it destroys the
  account to fix a token.

### Consequences

- One `401` at startup costs one extra auth round trip and one extra `/me`.
- Exactly one further attempt is made, so a genuinely refused caller is still
  told, and this cannot become a loop. `AppRestartTest` locks both halves.
- `AnonymousAuthenticator.renewedSession()` forces what `currentSession()` does
  only near expiry. The mutex still serialises it, so two screens cannot race
  into two anonymous accounts.
- A token that dies mid-session is still surfaced as an error until the next
  launch. That is the deliberate boundary above, and the place to revisit if the
  beta shows it happening.

---

## D040 — The Beta Is a Signed APK Handed Over Directly, and Its Key Never Enters the Repository

**Date:** 2026-09-02

**Status:** Accepted

**Relates to:** `D032` (the beta runs on free tiers, at a hard `$0`), `D033`
(only debug builds talk cleartext), `D034` (the server address is a build
input), `D035` (the beta reuses `ChessGame Dev`), `M17.1`

### Decision

A beta build is distributed as a signed release APK, given to a handful of
friends directly, and installed by sideloading. No app store, console, or
distribution service is involved.

The signing key is created and held by the project owner, outside this
repository. The build reads its location and passwords the same way it reads the
Supabase publishable key — `-PchessKeystoreFile`, `-PchessKeystorePassword`,
`-PchessKeyAlias`, `-PchessKeyPassword`, or the matching `CHESS_KEYSTORE_*`
environment variables — and none of them is ever committed. `*.jks`,
`*.keystore`, and `keystore.properties` are git-ignored so that a key placed in
the working tree cannot be added by accident.

Naming a keystore is what turns signing on. Supplying nothing is the normal case
and leaves the release APK unsigned exactly as before, so `./gradlew build` and
CI are unchanged. Naming a keystore without its passwords, or naming one that
does not exist, **fails the build**.

### Rationale

The `$0` boundary decides most of this. Google Play requires a one-time $25
registration; Firebase App Distribution is free but means another account,
another console, and testers signing in to it. A handful of friends do not need
either — `M17.1` is a *small* beta, and an APK sent directly is the whole
mechanism.

Signing is not optional, though: Android refuses to install an unsigned APK at
all. Before this, `docs/DEVELOPMENT.md` told a developer to sign the release APK
with the local **debug** keystore to try it out. That is fine as a private
convenience and wrong as distribution — the debug key is shared by every Android
developer's machine, is not the app's identity, and cannot be used to ship an
update anyone would trust.

Failing loudly on half-configured signing is the important half of the decision.
The natural failure is silent: a forgotten password variable produces a perfectly
good *unsigned* APK, and nothing goes wrong until a friend cannot install it and
says so a day later.

### Alternatives Considered

- **Google Play internal testing.** Rejected for the MVP beta: a $25 fee against
  a hard `$0` budget, plus review and release-track process for an audience of a
  few friends. Revisit if the beta outgrows sideloading.
- **Firebase App Distribution.** Free, and genuinely nicer for updates, but it
  adds a Google Cloud project, another console, and tester onboarding to a beta
  small enough not to need any of it. Also revisit later.
- **Keep signing with the debug keystore.** Rejected: it is not the app's
  identity, it is a key every machine already has, and it makes "who built this"
  unanswerable.
- **Commit a keystore for the beta and treat it as throwaway.** Rejected. A
  committed signing key is published to everyone with repository access, and the
  key is not throwaway in practice: Android will not install an update signed by
  a different key, so replacing it later means every tester uninstalls first.
- **Generate a key inside the build when none is supplied.** Rejected: it would
  make every machine's APK a different app to Android, and hide the real
  requirement instead of stating it.

### Consequences

- The owner must create the beta keystore once and keep it safe. Losing it means
  no tester can be given an update without uninstalling first.
- The autonomous loop cannot produce an installable beta APK on its own, and
  should not: the key is a credential, and handling credentials and distributing
  builds are human steps (`D026` stop conditions). It prepares and verifies the
  configuration instead.
- `versionCode` and `versionName` became build inputs alongside the rest, so a
  second beta build can install over the first and a tester's report can name a
  build.
- `scripts/verify-beta-apk.sh` proves the whole arrangement against a throwaway
  key it generates and deletes, including that the ordinary build stays unsigned.
- The beta APK is self-signed, so Android will warn about an unknown source and
  Play Protect may ask for confirmation. That is inherent to sideloading, and is
  something to tell testers rather than something to fix.

---

## D041 — The Local Board Says "Check", and a Draw Claim Is Declared by Tapping the Move It Depends On

**Date:** 2026-09-04

**Status:** Accepted

**Relates to:** `D038` (declared-move draw claims), `D019`, `M5.4`, `M5.6`,
`M5.7`, `PRODUCT` *Game Screen* and *Draw Semantics*, `ARCHITECTURE` §23,
independent M5 evaluation findings `M5-01` and `M5-02`
(`evals/runs/2026-09-17-e2b3287/M5/critic-report.md`)

### Decision

Two gaps between the local pass-and-play screen and what `game-core` already
knows.

- **A live check is part of the status line.** `PRODUCT`'s *Game Screen* asks a
  board to show a check indication, and the online screen already does
  (`"Your move • Check"`). The local screen said only `"<side> to move"` for
  every position that had not ended. The status line now reads
  `"BLACK to move — Check"` when `ChessRules.isInCheck` says so, and a terminal
  result still takes precedence over everything — a checkmated game reads
  `"BLACK wins — CHECKMATE"`, not a check. The text moved out of the composable
  into `GameControls.statusFor`, next to the other questions the screen asks
  `game-core`, so it is testable without rendering.
  **Amended 2026-10-23 by `M23.17`, at the project owner's request:** the side is written
  "White" or "Black", so the line reads `"Black to move — Check"`; the same holds for
  Review's turn line and the computer game.

- **A move a draw claim depends on is declared, not played.** `D038` gave
  `ChessRules` declared-move claim overloads, but the local screen could only
  ask the current position, and its destination tap committed the move at once.
  A player one move from the third occurrence or from the hundredth halfmove
  therefore could not claim: playing the move handed the position — and the
  claim with it — to the other player. Tapping such a destination now raises a
  `DeclaredMove` holding that exact move and the claims declaring it would
  entitle, and the screen offers the claim, playing the move anyway, or backing
  out. Claiming ends the game from the position in front of the player and
  never plays the declared move, exactly as `D038` specifies.

  What is offered is what declaring the move *adds*: `availableDrawClaims(game,
  move)` less `availableDrawClaims(game)`. A claim the position already carries
  is already a button on screen and needs no declaration, so it raises no
  prompt and the tap plays normally.

### Rationale

Both were found by an independent M5 evaluation against
`8afe530cf8dd467a6063c5514767eb7814bcc0f4` and reproduce unchanged on the
current branch; neither is new behavior in `game-core`, and neither adds a chess
rule to the UI. The check is `ChessRules.isInCheck`; the entitlement is
`ChessRules.availableDrawClaims`.

Interrupting the tap is how this screen already handles a move that needs a
decision: a pawn reaching the last rank raises the promotion prompt rather than
moving, because the player must choose the piece (`M5.4`). A move carrying a
claim is the same shape of choice, and it is the only point at which the exact
contemplated move is known and the entitlement still exists. Subtracting the
current-position claims keeps the interruption rare: the fifty-move prompt can
only appear at halfmove 99, and the threefold prompt stops once the claim
stands on the board for both players.

### Alternatives Considered

- **Offer prospective claims as buttons beside the board while a piece is
  selected, leaving the tap alone.** Rejected. It computes a claim for every
  legal destination of the selected piece rather than the one move the player
  named, and an ordinary tap on the destination silently throws the entitlement
  away — the failure the finding is about.
- **Let the no-move claim query answer "could this player claim by declaring
  something?"** Already rejected by `D038`: it grants a claim with no move
  behind it. The local screen keeps calling that query for exactly what it
  means, and `GameControls.canClaimDraw` is unchanged.
- **Recompute check in the composable.** Rejected: rule logic stays out of
  Compose, and the status line belongs with the rest of `GameControls`.

### Consequences

- A destination tap no longer always plays the move. It plays it unless the
  move needs a choice first — the promotion piece, or a draw claim only that
  move entitles. `M5.4`'s and `M5.6`'s notes record this.
- Local play now exercises `game-core`'s declared-move claim overloads, which
  until now no caller used. The server still does not: today's `ClaimDraw`
  command carries no declared move (`D038`), and that is unchanged here.
- The online screen is untouched. It already shows check, and its claims come
  from the server.

---

## D042 — The Client Pings Its Own Socket, and Reconnects Back Off

**Date:** 2026-09-05

**Status:** Accepted

**Relates to:** `D021` (every mutation carries its expected version), `D022` (a
realtime message is a nudge, never state), `D032` (Render Free sleeps), `D037`
(a sleeping beta is waited through), `M16.1`, `M16.6`, `M17.1`'s two-device
verification

### Decision

A socket can die without ever being closed. `M17.1`'s two-device verification
found a client left on a game screen across a spin-down holding a connection
that was dead but never ended: nothing arrived, and nothing ended either, so
`ChessAppViewModel.watchUpdates` — which reconnects when the message flow
*ends* — never ran. The screen kept a position the server had moved past for
four minutes, saying "Your move" when the move was no longer the player's.

Two things follow.

- **The client pings.** `webSocketPingInterval` is 30 s, matched to the server's
  own `webSocketPingPeriod`, so an unanswered ping is noticed when the next one
  falls due. Only traffic the client sends itself can discover a peer that is
  gone; a client that only ever *reacts* cannot tell a quiet connection from a
  dead one. The server's pings already wake the radio on that period, so pinging
  back costs no extra wake-up. Detection is bounded at two periods, against the
  four minutes that was observed.
- **Reconnect attempts back off.** The pause after an attempt that reached
  nothing doubles from 3 s to a 60 s cap, and a connection that carried a
  message resets it. Detection without this would be the worse bug: a phone on a
  game screen would poll a sleeping instance every three seconds for the whole
  of a fifteen-minute spin-down. Unlike a request a player is waiting on, the
  socket has no deadline to fail against (`D037`) — it never gives up, it only
  slows down.

**The ping must be configured on the engine, not on Ktor's WebSockets plugin.**
This is the part worth recording, because the obvious fix does nothing. Ktor
3.5.2's `WebSockets { pingIntervalMillis }` is inert under the OkHttp engine:
`OkHttpWebsocketSession` already implements `DefaultWebSocketSession`, so
`WebSockets.convertSessionToDefault` hands it back unwrapped and never attaches
a pinger, and the engine only ever *reads* an interval off the `OkHttpClient` —
falling back to the plugin's value for a property that nothing then pings from.
The one thing that sends a ping and fails a socket whose pong never comes is
OkHttp's own `RealWebSocket`, driven by `OkHttpClient.pingInterval`. So
`ChessAppDependencies.defaultHttpClient` now names `OkHttp` explicitly and sets
the interval through `engine { config { pingInterval(...) } }`.

### Rationale

The mitigation was already in place and is why this was not a blocker: a stale
client's next command is refused on its version and the board is replaced with
the truth (`D021`), and reopening the app shows the truth. But turn clarity is
the product, and a screen that is confidently wrong about whose move it is for
minutes at a time is the kind of thing a beta tester reports as "it stopped
working".

Naming the engine is a real constraint and is accepted deliberately: the
keepalive is now an OkHttp setting, so swapping engines would silently remove
it. That is recorded here and in the comment at the call site, because the
failure it would reintroduce is invisible — everything still compiles, connects,
and works, right up until a peer goes away quietly.

### Alternatives Considered

- **Set Ktor's `pingIntervalMillis` and stop there.** What the backlog task
  proposed, and it would have looked correct while changing nothing. Verified
  against the 3.5.2 bytecode before being rejected, not assumed.
- **An app-level heartbeat message from the server, with a client-side idle
  watchdog.** Works, but it puts a second keepalive on a protocol that already
  has one, and it needs a server change to fix a client defect.
- **Rely on the server noticing instead.** The server already does (`M16.6` did
  not change it), and it does not help: it closes *its* end of a connection that
  no longer reaches the client, which is exactly the case where the close frame
  cannot arrive.
- **A fixed reconnect pause, kept short.** Rejected by `D037`'s reasoning: a
  free instance is asleep for fifteen minutes at a time, and a three-second poll
  across all of it is a battery cost paid for nothing.

### Consequences

- The app is pinned to the OkHttp engine for as long as the keepalive matters.
- A dead socket now ends the message flow, so the existing `connected` refresh
  (`M16.1`) recovers the screen without the player touching anything.
- A server that comes back after a long sleep may be found up to a minute later
  than before, which is the price of the cap. An asynchronous game absorbs that;
  anything the player actually does still goes through `withServerWake`.

---

## D043 — An Identity, a Throttle Window, and an Expiry Are Only Given Up on Evidence

**Date:** 2026-09-08

**Status:** Accepted

**Superseded in part by `D080`:** item 2's rethrow no longer reaches the request.
`LastSeenTracker` still hands a failed write's window back and rethrows, but the
authentication provider now logs that failure and lets the authenticated request
go on, rather than answering `500`. The rest of this decision stands, including
the rest of item 2.

**Relates to:** `D004` (the server trusts no client), `D006` (invisible anonymous
accounts), `D008` (a username is never released), `D010` (no continuous
heartbeat), `D031` (the app talks to Supabase auth directly), `D039` (a `401`
means the token), `M7.2`, `M7.3`, `M7.5`

### Decision

Three places in M7 acted on the absence of a success as if it were a proof.
Each now needs the actual evidence:

1. **`AnonymousAuthenticator` replaces the stored account only when Supabase
   refuses the refresh token itself** — the `400` (`invalid_grant`) or `401` it
   answers an unknown, revoked, or consumed token with. A `429`, any `5xx`, a
   dead network, and a reply that could not be parsed all propagate to the
   caller with the stored session untouched.
2. **`LastSeenTracker` spends a throttle window only after the write lands.** A
   claim whose `touchLastSeen` throws is handed back — unless a later caller has
   already taken the window, whose claim is not ours to reverse — and the
   exception is rethrown.
3. **`SupabaseTokenVerifier` requires a readable expiry.** A verified token whose
   `exp` is absent, or present but not a time, is rejected.

### Rationale

For an anonymous player the session *is* the account (`D006`, `D008`). Signing
up again does not "recover" anything: it abandons the username — permanently,
since a name is never released — along with the friends and the games behind it.
Treating every `SupabaseAuthException` as a dead refresh token meant a Supabase
rate limit or a few minutes of Supabase downtime could silently do that to a
real player, in exchange for nothing a retry would not have got. `D039` already
draws this line for the Chess server's `401`; this is the same line on the
Supabase side, and `AppStartup` already turns the propagated refusal into a
retryable `Failed`.

The throttle exists because writing `last_seen_at` per request would be the
heartbeat `D010` rules out — it is a statement that the activity is *already
recorded*. When the write fails nothing is recorded, so keeping the claim turns
one refused write into five minutes of activity that is silently dropped, and
the stored value drifts arbitrarily far from the truth `M7.5` promises.

An expiry that is only checked when present is not a check. A signed token with
no usable `exp` is a bearer credential that never stops working, which is the
one property a stolen token must not have; `M7.3` requires expiry verification,
and every token Supabase issues carries one, so requiring it costs nothing real.

### Alternatives Considered

- **Treat every `4xx` refresh refusal as a dead token.** Rejected: `429` is a
  `4xx` and is exactly the transient case that motivated this.
- **Read Supabase's `error` code out of the body instead of the status.**
  Rejected as more coupling for no more certainty: `invalid_grant` arrives as
  `400` regardless, and the body is not part of any contract the repository
  states. The status is what `SupabaseAuthClient` already exposes.
- **Retry the refresh inside the authenticator.** Rejected: the caller knows
  when asking again is worth it. `AppStartup` already waits through transport
  failure and offers a retry for a refusal, and a hidden retry would fight it.
- **Clear the stored session on a transient failure instead of keeping it.**
  Rejected outright — the same account loss with an extra step.
- **Write `last_seen_at` before claiming the window.** Rejected: the claim is
  also what serialises concurrent callers into one write, and moving it after
  the write would let a burst write several times.
- **Let a failed `last_seen_at` write be swallowed rather than thrown.**
  Rejected as a separate product change: the route's current behaviour (a 500)
  is not what this defect was about, and the immediate retry now succeeds.
- **Require `exp` with java-jwt's `withClaimPresence`.** Rejected as
  insufficient: it accepts an `exp` that is present but not a number, which
  java-jwt then declines to validate. Asking for the parsed instant covers both.

### Consequences

- A Supabase outage or rate limit now shows the player a retryable startup
  failure instead of silently issuing them a new, empty account.
- A refresh that genuinely died still recovers exactly as before, on `400` and
  on `401`.
- A refused `last_seen_at` write is retried by the next request rather than
  after the throttle, so at most one write is lost instead of a window's worth.
  Repeated failures cost one attempt per request, which is bounded by the same
  requests that are already failing.
- Any future non-Supabase token source must issue an `exp`. Every real one does.

---

## D044 — Nothing Is Extracted Until a Second Ruleset Exists, and These Are the Six Things to Extract Then

**Date:** 2026-09-08

**Status:** Accepted

**Relates to:** `ARCHITECTURE` §5, §8, §31, §32, `M18.1`,
`docs/PLATFORM-REVIEW.md`

**Superseded in part 2026-09-26 by `D082`:** only "nothing is … renamed now", and
only for module names. `game-core` becomes `chess-core` and `android-app` becomes
`chess-app` (`M20.3`). Nothing is extracted or generalised, and the rest of this
decision governs `D082` unchanged.

**Superseded in part 2026-09-29 by `D086`:** only "No engine interface". The AI
opponent establishes one chess-specific seam for choosing the computer's move,
`ChessEngine`, in `chess-ai`. It is not a rules engine and not a cross-ruleset
abstraction. The prohibition on a generic `GameEngine` or any other cross-ruleset
engine abstraction stands, and so does the rest of this decision.

### Decision

`M18.1` reviewed the finished chess MVP for what is genuinely reusable. The
findings are in `docs/PLATFORM-REVIEW.md`. Two things are decided here.

**Nothing is extracted, generalised, or renamed now.** No engine interface, no
command hierarchy, no seat abstraction, no generic action table, no platform
module. The chess implementation stays exactly as concrete as it is until a
second ruleset exists to compare it against.

**When that second ruleset exists, these six are the candidates**, and each is
extracted only if the second implementation actually wants the same shape:

1. **The seat**, in place of `white_user_id`/`black_user_id` and
   `yourSide`/`sideToMove` — the mapping from a user id to a participant, kept
   separate from turn order, which chess proved only the simplest case of.
2. **The server-computed capability list** — `yourTurn`, `canUndo`,
   `availableDrawClaims`: what the viewer may do right now, answered by the
   authority so the client never decides entitlement.
3. **The versioned state document** — one authoritative row, one opaque
   serialised domain state, a guarded `update ... where version = ?`, a
   persistence DTO in the server and a domain type that never learns about JSON.
4. **The command service shape** — a `sealed` result with one case per refusal
   reason carrying the canonical state, a service owning the transaction, routes
   that only parse and render.
5. **`RealtimeHub`**, moved rather than reimplemented; it already contains no
   game concepts.
6. **The account and social layer** — users, usernames, friendships,
   `lastSeenAt`, the token verifier — and only if a second *application* exists,
   not merely a second ruleset.

`ARCHITECTURE.md` §31's list of fourteen concepts "expected to survive" is
replaced by the review, which measured them instead of predicting them.

### Rationale

`ARCHITECTURE.md` §31 already said to compare concrete implementations before
extracting further, and §32 already rejected a premature universal framework.
This decision is what makes those enforceable at the moment they are most likely
to be broken — the review that names reusable concepts is exactly the point at
which extracting them feels overdue.

The review's own evidence is why waiting is right. Two-thirds of the server never
mentions chess, and `SeriesService` — the whole series lifecycle, rematches,
colour alternation, friend-removal closure — touches chess on two lines, both
`ChessGame.newGame()`. That separation was produced by a dependency rule, not by
an abstraction, and it is already the benefit an extraction would be claiming to
deliver. There is nothing left to buy.

Against that, the cost of extracting from one example is specific and known:
`ChessRules`' real signatures are `canUndo(game, side)`,
`availableDrawClaims(state, declaredMove)`, `claimDraw(game, claim)`,
`resign(game, side)`. Any interface over one implementation is either a union of
one ruleset's vocabulary or narrow enough (`apply(state, action): state`) that
every caller casts straight back to the concrete type — a description of chess
with the word "chess" removed, which then has to be unpicked when the real second
game disagrees with it.

Naming the six is the other half. "Extract later" with nothing written down
becomes rediscovery, and the deck-builder's designers would have to re-derive
which parts of the chess server were load-bearing. Two of these matter more than
they look: the capability list becomes mandatory rather than convenient once
information is hidden, because a client holding a hand of cards cannot compute
its own entitlement even in principle; and the seat/turn-order split is where a
game with more than two participants or with non-alternating turns will first
break something.

### Alternatives Considered

- **Extract the six now, while the chess implementation is fresh.** Rejected.
  Freshness is the argument for writing them down, which this does; it is not
  evidence about what a second implementation needs. Every one of the six would
  have to invent its second use case from imagination.
- **Extract only the "obviously safe" ones — `RealtimeHub` and the account
  layer.** Rejected as churn with no beneficiary. Both are already free of game
  concepts, so moving them into a module changes build files and import lines and
  nothing else; the move is equally easy the day a second consumer appears, and
  then it is justified.
- **Generalise the schema now** — seats instead of colours, an action table
  instead of `moves`. Rejected as the most expensive version of the same
  mistake: it is a migration on live beta data, in exchange for column names
  chosen without knowing what a deck-builder action is.
- **Record the review only in `ARCHITECTURE.md` §31 and skip a decision.**
  Rejected. §31 is a statement of intent about the future and was already wrong
  in places; the review that corrects it is long, and the part that binds future
  work — extract nothing until there are two — is a decision, which belongs here.
- **Delete `ARCHITECTURE.md` §31 entirely.** Rejected: the question it asks is
  real and the section is where a reader looks for it. It now points at the
  measurement instead of holding a prediction.

### Consequences

- The chess implementation stays as it is. `M18.1` produced a document and no
  code change.
- A future task that proposes extracting a platform abstraction before a second
  ruleset exists is refused by this decision, and the refusal has a written
  alternative: add it to the six.
- `docs/PLATFORM-REVIEW.md` is descriptive and carries no precedence of its own.
  Where it and this decision differ, this decision governs.
- The review names what chess did **not** prove — hidden information, randomness
  inside a game, undo under hidden information, per-action history cost,
  multi-action turns, and scale beyond one process. Those are the parts of the
  platform that are unvalidated, and design work on the deck-builder starts
  there rather than assuming the chess answers carry.
- Undo is the one of those with an answer already. The review first concluded the
  deck-builder would likely have none; the project owner corrected it, and the
  corrected finding stands: `D016`'s *mechanism* — a stack of actions each stored
  with the whole position before it, undo as a pop, eligibility as a pure function
  of the stack's top — carries unchanged. Only the lock predicate widens. Chess's
  lock is entirely retrospective, so it can flip back when the opponent takes
  their reply back; a hidden-information game adds an intrinsic lock, because an
  action that moved information from hidden to known for **anyone, the actor
  included**, does not reopen on its own. Drawing a card and playing one face up
  are the same case. Both locks restrain the *actor alone* — `D016` is titled
  *Takebacks Are Unilateral Until Opponent Responds* — so undo by mutual agreement
  remains available past either, and the deck-builder is to be built so a consented
  undo can reach past a lock even before the permission flow exists. That costs one
  field on the history record, so undo is a seventh thing worth carrying forward
  rather than a chess-only rule.
- `docs/PLATFORM-REVIEW.md` gained a **Design notes for the deck-builder**
  section on the same date, covering the action stack in storage, how far back
  prior state is kept, and seeded randomness. It is design input for a system that
  does not exist, it binds nothing, and anything that survives contact with the
  real second ruleset earns its own decision then. It is recorded there rather
  than here for exactly that reason. **Since decided:** how far back prior state
  is kept (`D055`), and how it is stored and restored (`D061`, which rejects the
  notes' per-closed-turn checkpoint).

---

## D045 — A Nameless Caller Is Refused `POST /friends`, Rather Than Every View Learning to Hide One

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D006`, `D009`, `M8.2`, `M8.3`, `PRODUCT.md`,
`evals/runs/2026-09-17-e2b3287/M8/critic-report.md` (`M8-01`)

### Decision

`POST /friends` refuses a caller who has not claimed a username yet, with **403
Forbidden** and the sentence "Claim a username before adding friends".

That completes the endpoint's answers: 400 for a malformed name or yourself, 403
for a caller with no name of their own, 404 for a name belonging to nobody, 409
for a duplicate in either direction, 200 for an add that happened.

The target of an add already had to have a username. Requiring one of the caller
too is what makes the stored friendship symmetric — both sides of every row can
be shown to the other.

### Rationale

Authentication creates the internal user on that subject's first request
(`D006`), so an authenticated caller does not necessarily have a name yet. The
add route validated only the person being added. A nameless subject could
therefore add `Alex`, receive 200, and commit an active friendship row that
`GET /friends` cannot show to Alex — the list maps each friend through
`toSummaryOrNull`, which drops a user with no name. `D009` makes a friendship
mutual the moment it is made; a row only one side can see is not that.

The Android app routes a new player through onboarding before the Friends
screen, so it never sends this request. That is not the point: the authenticated
server API is the authority, and it cannot assume its callers are the
first-party app.

The alternative was to leave the add alone and make every representation total —
teaching friends lists, the dashboard, history, and series summaries to render a
friend with no name. That is the larger change and the worse one. It would need
a placeholder identity invented in four places for a user who has deliberately
not chosen one, and `SeriesSummary` would have to stop requiring an opponent
name, which is a real invariant rather than an oversight. Refusing at the one
boundary that can create the row keeps the impossibility in one place.

403 rather than 400 because the request is well-formed and the name asked for
may well exist; what is missing is the caller's own standing to make it. That
matches `POST /series`, which already answers 403 when the caller is not
entitled to what they asked for.

### Consequences

- A client must claim a username before adding friends. The Android app already
  does, so no client change follows from this; the app repeats the server's
  sentence if it ever does see the refusal.
- No new friendship row can have a nameless side. The `toSummaryOrNull` drops in
  `GET /friends`, `DashboardEntry.of`, and `SeriesHistoryEntry.of`, and the
  `requireNotNull`s in `SeriesSummary.of` and `GameView.of`, are kept as defence
  for rows written before this decision rather than removed as dead code.
- `DELETE /friends/{username}` is deliberately unchanged. A caller with no name
  can no longer have a friendship to remove, so it already answers 404
  `Not friends with ...`; adding a second gate there would only restate that.
- The refusal is not retrospective. A friendship row created before this
  decision keeps whatever shape it has, and the defensive handling above is what
  reads it.

---

## D046 — Series Creation Does Not Verify the Relationship; the Invite UI Is the Gate

**Date:** 2026-09-09

**Status:** Accepted

**Supersedes in part:** `D013`'s consequence note ("the server needs a race-safe
`closeAfterCurrentGame` or equivalent lifecycle mechanism"), for the
series-creation window only. Removal's own behaviour is unchanged.

**Relates to:** `D009`, `D011`, `ARCHITECTURE` §7, §15, §16, §17, `M9.1`,
`evals/runs/2026-09-17-e2b3287/M8/critic-report.md` (`M8-03`)

### Decision

**There is no server-side friendship or acquaintance verification when a series
is created — now or going forward.** The `areFriends` check in `POST /series` is
removed outright. It is not replaced with a lock, a re-check, a shared
transaction, or any other race-safety mechanism.

The client's invite UI is the only gate. A player can only ever select from
people they already know, and the server trusts that selection rather than
re-deciding it.

`POST /series` therefore answers 400 for a malformed name or yourself, 404 for a
name belonging to nobody, and 201/200 for everyone else. The 403 it used to
answer is gone.

*Superseded in part by `D081`:* `POST /series` answers 403 again, but only to a
caller who has not claimed a username. That is about whether the caller can be
seen, not about the relationship, so there is still no relationship check.

**The accepted consequence, stated plainly:** a caller who bypasses the app and
calls the API directly can open a series with someone who is not their friend.
That is accepted for the MVP.

Separately, and not decided here: joining a series is automatic once it is
created, with no accept or decline step.

### Rationale

`M8-03` reported the check as a race — `POST /series` read `areFriends` in one
transaction while `DELETE /friends` committed in another, so a series could
commit moments after the friendship it had just verified was removed. That
framing takes the check's existence for granted and asks how to make it atomic.
The answer is that the check should not exist.

It was never load-bearing. It re-decided, on the server, a question the app had
already answered by only ever showing the player their own friends. What it
actually bought was a second opinion about a UI affordance — and the price was a
cross-aggregate invariant between `friendships` and `game_series` that would
need a lock protocol spanning three call sites to hold under concurrency. There
is nothing left to race once the check is gone, so the race is closed by
deletion rather than by serialisation.

This is deliberately a **narrow, named exception** to `ARCHITECTURE` §7, which
says the Android client is untrusted. That rule is about canonical state: the
client may not assert a board position, a version, a result, or whose turn it
is, and none of that changes. What is conceded here is one relationship
assertion whose only consequence is which two people a series is between. A
misuse produces an unwanted series, not a corrupted game — the game rules,
turn order, and version guard all still refuse everything they refused before.
The exception is written down precisely so it stays one exception rather than
becoming a precedent.

### Alternatives Considered

- **A shared lock or transaction spanning the friend check, series creation, and
  friend removal.** The obvious reading of `M8-03`, and rejected: it is real
  concurrency machinery across three call sites, bought to defend a check that
  should not be there. It also makes friendship removal and series creation
  contend with each other for no user-visible benefit.
- **Re-checking the friendship after the series commits, and rolling back.**
  Cheaper to write and still wrong: it keeps the coupling and adds a compensating
  path that can itself fail.
- **Keeping the check and accepting the race as a known defect.** Rejected
  because a check that is only usually right is worse than no check — it invites
  callers to depend on it.

### Consequences

- `seriesRoutes` no longer takes a `FriendshipRepository`. `POST /series` cannot
  answer 403. (*Superseded in part by `D081`:* it answers 403 to a caller with no
  username, and to nobody else.)
- **A series may exist between users who are not friends.** Anything reading
  series, dashboards, or history must not assume the pair are currently friends.
  Nothing did assume it; this records that it must stay that way.
- `FriendshipRepository.remove` still marks the pair's existing `ACTIVE` series
  to close after its current game, and `D013` is otherwise untouched. What is no
  longer promised is that this covers a series committing concurrently with the
  removal — that series is left open, deliberately.
- Because of the above, `RemoveFriendResult.seriesMarkedToClose` — and the
  sentence the endpoint builds from it — describes the series that existed when
  the removal ran, not any that commit alongside it.
- **Superseded in part by `D053` (`M19.5`):** removing a friend no longer marks or
  closes any series, so the two bullets above no longer apply. What stands is that
  a series may exist between users who are not friends.
- The `M8-03` regression is kept and re-pointed: it still drives the same
  deterministic interleaving, and now asserts the outcome this decision accepts,
  so reintroducing a gate here fails a test that names this decision.
- `M9.1`'s completion note recorded "403 for someone who is not a friend"; it is
  corrected rather than left to contradict this.

---

## D047 — `friendships` Carries a `status` Column Now, So an Approval Flow Is Additive Later

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D009`, `D013`, `V2__friendship_status.sql`

### Decision

`friendships` gains `status text not null default 'ACTIVE'`, constrained to
`ACTIVE`, `PENDING`, or `DECLINED`.

**MVP writes `ACTIVE` and nothing else.** User-visible behaviour is unchanged:
a friendship is usable the moment it is made, with no accept step (`D009`).
`PENDING` and `DECLINED` are reserved for a later approval-toggle setting and
are never written today.

Removal keeps `removed_at`. The two columns record different facts — whether a
friendship was ever approved, and whether it has since ended — and folding
removal into `status` would destroy the history `D013` requires.

Reads that mean "are these two friends right now" require `removed_at is null`
**and** `status = 'ACTIVE'`, so a `PENDING` row cannot leak into a friend list
on the day the value first appears.

### Rationale

This is a deliberate exception to the project rule against building
infrastructure for hypothetical future needs, made with that rule in mind and
kept as small as it can be.

The cost of adding the column later is not one migration. It is a migration plus
a retrofit of every read that currently equates "row exists and is not removed"
with "these two are friends" — `friendsOf`, `areFriends`, `remove`, and the
`add` dispatch. Each would have to be found and corrected at once, and a missed
one is a `PENDING` friendship silently behaving as an accepted one, which is a
privacy failure rather than a bug. Adding the column now makes that later change
additive: new values and new transition logic, against reads that already ask
the right question.

What makes the exception acceptable is that it buys a **column and a
predicate**, not a mechanism. There is no state machine, no pending table, no
approval endpoint, no interface, and no branch that MVP code can reach. If the
approval flow is never built, what is carried is one unused enum value in a check
constraint.

`add` refuses a row that is neither active nor removed with an `error()` rather
than a plausible-looking `AlreadyFriends`. Nothing can reach it today; when
`PENDING` becomes writable, the omission announces itself instead of hiding.

### Alternatives Considered

- **Add it when the approval flow is built.** The default answer, and normally
  the right one. Rejected here for the retrofit-risk reason above, and because
  the beta already holds real friendship rows (`D035`), so the later migration
  would run against live data rather than an empty table.
- **A separate `friendship_requests` table.** A real mechanism for a feature
  with no design yet, and a second source of truth about the same relationship.
- **Reuse `removed_at` with a sentinel, or a nullable `approved_at`.** Both
  encode the state implicitly and force every reader to know the convention; a
  named status with a check constraint says what it means in the schema.

### Consequences

- One migration, `V2__friendship_status.sql`. `add column ... not null default`
  does not rewrite the table on PostgreSQL 11+, and existing rows — including
  the beta's — become `ACTIVE`, which is what they already meant.
- `StoredFriendship` carries `status`; `isActive` is now
  `removed_at is null && status == ACTIVE`.
- The column is not exposed through the API. No response shape changes.
- This decision does **not** extend to series, participants, or membership.
  Tables and multi-participant series do not exist in this codebase — it is
  strictly two-player, keyed by `white_user_id`/`black_user_id` — and that
  concept belongs to the future platform work (`D044`), not here.

---

## D048 — The Table Replaces the Friend Pair as the Unit of Continuity

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D009`, `D011`, `D013`, `D044`, `PRODUCT` *Friends* / *Game
Series*, `ARCHITECTURE` §15–§17, deck-builder design interview A1–A4

**Supersedes:** `D011` (the schema change is in `D053`)

**Scope:** Governs deck-builder / multi-participant platform design. Changes no
current code or schema; the chess implementation and the live beta are untouched
until `M19` tasks act on it.

### Decision

There are four social entities, not two:

| entity     | shape                                    | role                    |
| ---------- | ---------------------------------------- | ----------------------- |
| person     | one account (`users`)                    | identity                |
| friendship | 2 people, symmetric (exists today)       | relationship            |
| group      | *n* people, standing named pool (`D049`) | invite convenience only |
| table      | 2–4 participants, one per game/series    | **unit of continuity**  |

- A **table** is a creator-assembled set of 2–4 participants. It, not the friend
  pair, is what a series belongs to. A series is keyed to a table's **exact
  participant set**.
- **Table size is game-defined, not a platform constant.** The platform carries a
  per-game-type minimum and maximum; a table knows its own valid range
  independent of which game is played. Chess: exactly 2. Deck-builder MVP: 2–4
  humans. (A future deck-builder solo mode of 1–4 humans plus the enemy is a
  named non-MVP item.) A table always has at least 2 *participants* total; the
  scripted enemy (`D051`) counts toward that floor.
- **Invite-eligibility runs through the creator only.** Each invited participant
  needs a relationship to the creator/host — a friendship, or co-membership in
  one of the creator's groups. Participants need no relationship to each other,
  and eligibility propagates transitively through a group.
- **Series identity is exact-set match.** A different participant set is a
  different series; there is no substitution tolerance and no "mostly the same
  table" rule. Series *revival* — the identical set later resuming a prior
  series's identity for stat-tracking — is a named future feature, not MVP.
  Per-table statistics are out of MVP scope.

### Rationale

The "friend pair" was a database artifact — `game_series.user_a_id`/`user_b_id`
and `games.white_user_id`/`black_user_id`, ordered-pair keys — not a design
principle. The thing that actually recurs is a specific set of people who sat
down together, which is 2 for chess and 2–4 for the deck-builder.

"Table" was chosen over *match*, *party*, and *lineup*: it scales 2→4 without
rewording, it is the term board and card games already use, and it does not
collide with "group".

Exact-set series identity is the only rule that stays coherent. "How much roster
overlap counts as the same series" has no principled answer, and every fuzzy
version needs a roster-mutation concept the platform is better off without.

### Alternatives Considered

- **Keep pair-keying and special-case N > 2.** Rejected: the pair is welded into
  three tables and every series and game query.
- **Fuzzy series identity (majority overlap = same series).** Rejected: no
  principled threshold, and it forces a "table with a hole in it" state.
- **Table size as a platform constant.** Rejected: the deck-builder genuinely
  varies 2–4, and a future mode varies 1–4.

### Consequences

- `games.white_user_id`/`black_user_id` and `game_series.user_a_id`/`user_b_id`
  become a participants relation — `(game_id | table_id, seat_index,
  participant_ref)` — with chess mapping its two seats onto it. `M19` work.
- The one-active-series-per-pair rule and its partial unique index are removed
  (`D053`, migration V3).
- A 2-participant table is behaviourally identical to today's pair, so chess is
  unaffected until `M19` acts on this.
- New `groups` / `group_members` and `tables` / `table_participants` tables are
  `M19` work; their shape depends on the module-structure decision (`M19.1`,
  now `M20.1`).
  **Superseded in part 2026-09-16 by `D063`:** neither shape depends on
  that decision. Groups were built without it (`M19.2`). The tables and
  participants schema is built without it too, with player-count ranges stored
  per game type (`M19.3`).

---

## D049 — Groups Are a Standing Invite Pool With No Structural Role in Games

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D009`, `D047`, `D048`, deck-builder design interview A1, A4;
future-work notes: "suggest friends" prompt, per-user approval setting

**Scope:** Governs deck-builder / multi-participant platform design. Changes no
current code or schema. **Superseded in part by `D076`:** groups are part of the
chess MVP too, and in chess a group member can be played like a friend. The rules
below are unchanged.

### Decision

- A **group** is a named, standing pool of people. Its only function is
  invite-eligibility: members of a group are eligible to be invited to each
  other's tables (`D048`). A group has no presence in game state, series
  identity, the dashboard, or any game rule.
- **Membership rules mirror friendship (`D009`):** any member may create a group
  they belong to; any member may add one of their own friends; membership takes
  effect immediately with no confirmation step; any member may leave
  unilaterally at any time.
- **Invite-eligibility through a group is transitive.** If the creator's group
  contains A, B, and C, then A may invite B and C to a table even though A, B,
  and C are not friends with one another.
- Adding a friend to a group therefore places that friend in invite-range of
  people they have no direct relationship with. Unilateral leave is the release
  valve.
- A **"suggest friends"** prompt for table co-participants who are not yet
  friends is a named future feature, higher priority than most, not MVP.
- A future **per-user approval setting** (require approval for friend requests
  and/or game invites) is anticipated. `D047`'s `friendships.status` column is
  the room already made for the friend-request half. This decision makes **no**
  equivalent provision for group or table membership; those entities do not
  exist yet and `D044` governs when they are built.

### Rationale

Friendship is two-person and symmetric. Assembling a four-person table by
requiring all six pairwise friendships is impractical; a group lets one
relationship — to the host — stand in for the rest.

Mirroring friendship's "immediate, no accept step" keeps a single mental model
for "someone added me to something", rather than one rule for friends and a
different one for groups.

### Alternatives Considered

- **Require full pairwise friendship for a table.** Rejected: impractical at
  N = 4.
- **Group membership requires acceptance.** Rejected for MVP: inconsistent with
  friendship, and the anticipated approval setting covers both uniformly later.
- **Group as a game-state concept (a shared series across a whole group).**
  Rejected: the *table* is that concept, and it is deliberately per-game.

### Consequences

- New `groups` / `group_members` tables (`M19`, shape gated on `M19.1`, now
  `M20.1`).
  **Superseded in part by `D063`:** the shape was not gated. `M19.2` built them
  in `server` with no answer to that decision.
- Table-invite eligibility resolves to: the target is a friend of the creator,
  **or** shares a group with the creator.
- Leaving a group revokes future invite-eligibility and touches no existing
  table, series, or game.

---

## D050 — Seat Rotation by Cycle; Chess's Colour Alternation Is Its Two-Seat Case

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D014` (generalised; the chess statement stands), `D048`, `D051`,
deck-builder design interview A6

**Scope:** Governs deck-builder / multi-participant platform design. `D014` is
unchanged and is now understood as the N = 2 instance of this rule.

### Decision

Turn-order advantage is handled by **cycle rotation**, defined for any number of
rotating participants N.

- A **cycle** is N consecutive games at a table. At cycle start a fixed **base
  seat order** is set. Game 1 of the cycle picks the first player at random; each
  later game rotates the base order by one position (every participant moves one
  seat earlier; the first wraps to last).
- Over one full cycle, **every seat is first exactly once and last exactly
  once** — one operation delivers both fairness guarantees, with no rejection
  sampling or anti-clustering logic.
- **Cycle boundary, N ≥ 3:** the next cycle's base order must not be *any
  rotation* of the immediately preceding cycle's base order — the whole
  rotation-family is excluded, not just the prior arrangement. Only the one
  preceding cycle is excluded.
- **N = 2:** exactly one rotation-family exists, so the boundary constraint is
  vacuous. The mechanism reduces to per-game alternation — `D014`'s existing
  chess behaviour, unchanged.
- **N = 3:** two families; cycles strictly alternate between them.
- **N = 4:** six families; each new cycle's base order is drawn from the five not
  excluded.
- **N = 1:** degenerate; nothing rotates.
- The **scripted enemy** (`D051`) is *not* a rotating participant. It is excluded
  from the rotation function entirely and always takes the **final turn** of
  every game, in every mode. A computer player standing in for a human in a
  normal mode (`D051`) *is* a rotating participant and rotates exactly like a
  human. The rotation function's parameter is therefore **"rotating
  participants"**, never "human seats".

### Worked Example

N = 4, base order `[A, B, C, D]` chosen at random for cycle 1:

| game | order after rotation | first | last |
| ---- | -------------------- | ----- | ---- |
| 1    | `[A, B, C, D]`       | A     | D    |
| 2    | `[B, C, D, A]`       | B     | A    |
| 3    | `[C, D, A, B]`       | C     | B    |
| 4    | `[D, A, B, C]`       | D     | C    |

Cycle 1 covers every seat as first once and last once.

Cycle 2's base order is drawn at random from the orders that are **not** a
rotation of `[A, B, C, D]` — i.e. excluding
`{[A,B,C,D], [B,C,D,A], [C,D,A,B], [D,A,B,C]}`, leaving five candidates. Say
`[A, C, B, D]` is drawn; cycle 2 rotates it:
`[A,C,B,D] -> [C,B,D,A] -> [B,D,A,C] -> [D,A,C,B]`.

Cycle 3 excludes rotations of `[A, C, B, D]` only; rotations of `[A, B, C, D]`
are eligible again.

With the enemy present (3 humans + enemy), the enemy is never in the base order.
If the humans rotate `[H1, H2, H3]`, game 1's turn sequence is
`H1, H2, H3, Enemy`; game 2's is `H2, H3, H1, Enemy`; and so on. The enemy is
always last and is never an input to the rotation.

### Required Test (M19)

A property test over N ∈ {2, 3, 4} asserting:

1. within any single cycle, every seat is first exactly once and last exactly
   once;
2. for N ≥ 3, consecutive cycles' base orders are not rotations of each other;
3. for N ≥ 3, a cycle's base order *may* equal a rotation of the cycle two
   before it (only the immediately preceding cycle is excluded);
4. an enemy participant is absent from every base order and present as the final
   turn of every game.

### Rationale

Turn order confers real advantage in every turn-based game; a deterministic
rotation makes fairness auditable rather than merely statistical. The single
rotate-by-one operation yields both "first once" and "last once" per cycle for
free — separate anti-clustering logic would be more code and more failure modes.

The cycle-boundary rule stops a table from permanently freezing seat *adjacency*
— who always plays immediately after whom — which rotation alone does not
prevent. Excluding only the immediately preceding cycle keeps the constraint
satisfiable at small N (N = 3 has only two families).

### Alternatives Considered

- **Re-randomise every game independently.** Rejected: loses the per-cycle
  "first once / last once" guarantee and can cluster.
- **Rotate by one forever, no cycle boundary.** Rejected: seat adjacency never
  changes, so relative advantage between two specific players is fixed for the
  life of the table.
- **Exclude every prior cycle's family, not just the last.** Rejected: becomes
  unsatisfiable quickly at small N.

### Consequences

- The rotation function takes rotating participants only; the enemy is filtered
  out before it is called and appended as the last turn afterward.
- Chess keeps `D014` verbatim; `D014` is now labelled the N = 2 instance here.
- Cycle length N and the previous cycle's base order must be persisted per table.

---

## D051 — Participants That Are Not Users: the Enemy Lord and Future AI Players

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D006`, `D044`, `D048`, `D050`, deck-builder design interview A8;
future-work note: AI players for normal modes

**Scope:** Governs deck-builder / multi-participant platform design. Changes no
current code or schema.

### Decision

- Only real human accounts get rows in `users`. A **non-human participant is a
  distinct participant kind** — not a `users` row, not a boolean flag on a game.
- A non-human participant carries persistent per-instance state (a deck, a
  discard, draw behaviour) through that kind's own storage, subject to the same
  reload and audit guarantees as a human's canonical state.
- Two mechanically distinct non-human kinds are already foreseen:
  - **Enemy Lord** (deck-builder MVP): a fixed pre-built deck; no market
    purchases — its "acquire" sends the card to an exhausted pile, not its deck;
    in practice never reshuffles; excluded from seat rotation (`D050`); always
    takes the final turn.
  - **Future AI player** (normal modes, not MVP): deck and market behaviour
    identical to a human; included in seat rotation like a human. Nearer to a
    real player than the Enemy Lord is.
- The **"participant" concept must span chess and the deck-builder.**
  Game-specific notions — market, deck, acquisition, hand — must not appear in
  what "participant" means at the chess level.

### Architecture Note (recommendation, not a decision)

Subtyping the two non-human kinds is defensible: the shared behaviour is deep —
both own a deck, draw, may reshuffle, touch the market. The one genuine Liskov
risk is the acquisition outcome (deck vs. exhausted pile). It dissolves if the
shared contract is written one level up — *"remove a card from the market and
apply this participant's acquisition effect"* rather than *"add the card to the
participant's deck"*. Whoever implements must write the contract at that level.

### Rationale

A `users` row for the Enemy Lord would leak it into friend lists, dashboards,
`lastSeenAt`, and username uniqueness — everything that treats a `users` row as a
person. A bare flag cannot hold a deck, and the enemy has real per-game state
that must persist across its turns and survive a reload. Naming the two kinds now
keeps the type hierarchy honest: the participant abstraction has to admit at
least "human", "scripted enemy", and "AI player", and `D050`'s rotation
parameter had to be phrased around that.

### Alternatives Considered

- **A reserved `users` row for the enemy.** Rejected: every person-shaped query
  would need an exception.
- **One "bot" kind covering both.** Rejected: their rotation status and
  acquisition behaviour genuinely differ, forcing `if enemy` branches
  downstream.
- **Model the enemy as server code with no stored state.** Rejected: its deck
  order and hand are canonical game facts under the same reload/audit rules as a
  human's.

### Consequences

- A participants row references either a `users.id` or a non-user participant id,
  discriminated by kind.
- Seat rotation (`D050`) filters on kind: humans and AI players rotate; the Enemy
  Lord does not.
- The chess-level participant type stays free of deck-builder vocabulary;
  deck/market/hand live in the deck-builder's own participant extension.

---

## D052 — Resignation, Series Exit, and Rematch Continuation for N Participants

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D013`, `D015`, `D018`, `D048`, `PRODUCT` *Resignation* /
*Automatic Rematches*, deck-builder design interview A5

**Scope:** Governs deck-builder / multi-participant platform design. Chess (N = 2)
behaviour is unchanged.

### Decision

- **Automatic rematch is unchanged for a clean game end.** A game that ends
  normally in an active series auto-starts the next series game with zero
  confirmation from anyone, at any table size — exactly as chess does today
  (`D015`).
- **Resigning a game and leaving a series are separate actions.**
  - Mid-game resignation ends only the resigner's participation in *that game*.
    The remaining participants (and the enemy, if present) play on.
  - After a resignation, and before any rematch auto-starts, the resigner is
    asked whether they want to continue at this table.
  - If the resigner declines, the automatic rematch for the **whole table** is
    cancelled — the full original participant set does not auto-continue.
  - The remaining participants are then offered the option to continue among
    themselves. In the data model this is a **new table and a new series**
    (different exact set, per `D048`). The prompt wording invokes continuity
    ("keep playing with the people still here") for retention, but there is no
    persistent "same table" state and no special post-accept UI branch — it is
    the ordinary new-table flow.
- Any participant may **leave a series** at any point between games. Leaving ends
  the series (no further auto-rematches for that exact set) and does not disturb
  a game already in progress.

### Rationale

At N = 2, resignation ends the game and the series question is trivial. At N ≥ 3
the game continues without the resigner, so "does the table carry on" becomes a
real choice — one only the resigner can trigger and only the remainder can
accept.

Making "continue among the remainder" an ordinary new-table creation avoids a
second lifecycle: no "partial table" state, no rules for what a table with a hole
in it means. Exact-set series identity (`D048`) already implies a table minus one
player is a different series; this gives that transition a prompt instead of a
silent drop.

### Alternatives Considered

- **Resignation always ends the whole series** (chess behaviour lifted directly).
  Rejected: punishes three players for one player's resignation.
- **The table auto-continues with the remaining players as "the same series".**
  Rejected: breaks exact-set identity and needs a roster-mutation concept.
- **No prompt; the remainder silently get a fresh series.** Rejected: loses the
  retention moment and surprises players who expected the table to be over.

### Consequences

- A resignation in an N ≥ 3 game raises a post-game "continue at this table?"
  decision for the resigner, then a "continue among yourselves?" offer for the
  remainder.
- "Continue among the remainder" is implemented as new-table + new-series, not a
  series mutation.
- *Backlog split 2026-09-16 (`D063` amendment):* the parts chess alone can
  exercise — resignation separate from series exit, and explicit series exit —
  are `M19.8`. The N ≥ 3 parts above (the game continuing after a resignation,
  both prompts, cancelling the table's auto-rematch) are `M20.2`, which depends
  on `M20.1`. How chess-only series exit works is `D068`.
  *Moved 2026-09-26 (`D082`):* `M20.2` left the backlog. It is `F37` in
  `docs/FUTURE.md`, Deck Builder work that waits for a real N ≥ 3 ruleset. The
  rules above are unchanged.
- Series exit is now an explicit player action, not a side effect of the friend
  graph — `D013`'s "removing a friend closes the series" is separately removed
  (`D053`).

---

## D053 — Chess Product Rules That Change: Parallel Series, and Unfriending No Longer Closes a Series

**Date:** 2026-09-09

**Status:** Accepted; rule 1 superseded by `D095` (2026-10-14). Rule 2 remains.

**Relates to:** `D011` (removed), `D013` (removed), `D014` (kept, see `D050`),
`D046`, `D047`, `CLAUDE.md` *Product Rules That Must Not Be Changed Silently*,
`PRODUCT` *Friends* / *Removing a Friend* / *Game Series* / *Automatic
Rematches*, deck-builder design interview A7, E3

**Supersedes:** `D011` entirely; `D013` entirely.

**Scope:** These are changes to **chess** product rules, made deliberately and
recorded here because `CLAUDE.md` marks them "must not be changed silently". The
code and schema changes are `M19` work (migration V3); nothing changes in this
commit beyond the documentation of the rules themselves.

### Decision

Two rules change, for chess as well as the deck-builder:

**1. "One active series per friend pair" is removed.**

Two people may have several concurrent independent series, the same way they
could sit at two physical boards at once. The restriction (`D011`) was a
dashboard-simplicity choice with no deeper justification, and it is meaningless
once the **table** (`D048`), not the pair, is the unit of continuity.

- **Schema:** the partial unique index `game_series_one_active_per_pair` **must
  be dropped** — it is the enforcement, so removing the rule is a migration
  (**V3**, `M19`), not a code change alone.
- `SeriesService.openWithGame` currently opens the existing active series if one
  exists. With the rule gone, "Play" against a friend who already has a series
  must **offer** opening it or starting another, rather than silently reusing it.

**2. Removing a friend no longer closes a series.**

Unfriending affects the friends list only. It does not end a series, does not set
`close_after_current_game`, and does not touch table or group membership.
Friendship matters only at the moment of invite-eligibility (`D048`, `D049`);
once a table or series exists it persists independently of the friend graph.
Series exit is now an explicit player action (`D052`).

- **Schema:** this removes the entire `close_after_current_game` lifecycle path
  from `D013`. `game_series.close_after_current_game` becomes dead and is dropped
  in the same **V3** migration.

`D014` (initial colours random, rematch colours alternate) is **kept**, and is
now the N = 2 case of `D050`.

### Rationale

Both rules were shaped by the two-player pair model. `D011` kept the dashboard
legible when a pair could only mean one thing; `D013` kept friend removal from
stranding a game. Neither reasoning survives tables that outlive the friend
graph.

Removing a friend to end a shared game is an odd coupling — it uses the social
graph as a game control. `D052` gives series exit its own action, which is
clearer and works at N ≥ 3 where "unfriend" has no single target.

Doing this for chess too avoids maintaining a chess/deck-builder behavioural fork
for rules that have no chess-specific reason to differ.

### Alternatives Considered

- **Keep both rules for chess, change only the deck-builder.** Rejected: a
  permanent fork for no benefit, and the pair-keyed schema would have to stay.
- **Keep "one active series per pair" as a soft default** (reuse unless asked).
  Folded in: "Play" offers the choice, but nothing forbids parallel series.
- **Leave the indexes as harmless no-ops.** Rejected:
  `game_series_one_active_per_pair` actively rejects a second series, so it must
  go before parallel series can exist.

### Consequences

- **Migration V3 (`M19`):** drop index `game_series_one_active_per_pair`; drop
  column `game_series.close_after_current_game`. The pair columns themselves are
  handled by the table migration (`D048`). *Implemented as two migrations:* `V6`
  dropped the index (by then rebuilt on `table_id`, `D064`) in `M19.4`, and `V7`
  dropped the column in `M19.5`, beside the code that still read it.
- `CLAUDE.md` *Product Rules That Must Not Be Changed Silently* and `PRODUCT.md`
  (*Friends*, *Removing a Friend*, *Game Series*, *Automatic Rematches*) are
  updated in **this** change to state the new rules and mark the old ones
  superseded.
- `PRODUCT.md`'s "If the friendship is later restored, a new active series may be
  started" line becomes moot and is removed.
- The `M8-03` remediation (`D046`, removing the `areFriends` check at series
  creation) is consistent with this and needs no further change.

---

## D054 — The Client Computes Legality in the Deck-Builder Too, Because Nothing Legal Depends on Hidden Contents

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D004`, `D021`, `ARCHITECTURE` §7 §11, `D044`,
`PLATFORM-REVIEW` *What chess did not prove — hidden information*, deck-builder
design interview D2

**Scope:** Governs deck-builder client design. Changes no current code.

### Decision

- The deck-builder client **computes and pre-validates legal actions locally**
  for immediate UI feedback, exactly as the chess client does. The server stays
  authoritative and independently re-validates every submitted action; `D004` is
  unchanged.
- This is **full local validation, not a safe subset.** It is sound because
  legality in this ruleset never depends on information the client does not
  legitimately hold: the player's own hand, fully public state, and opponents'
  hand **counts** — which are always rendered, never concealed.
- **Load-bearing fact:** opponent hand size is public and on screen at all times,
  and legality depends on hidden *contents* nowhere. **If any future card or rule
  makes an action's legality depend on hidden contents rather than counts, this
  reasoning must be revisited for that action type** — the client cannot
  pre-validate what it cannot see.

### Rationale

Chess's instant-tap feel came from local pre-validation. Losing it to hidden
information would be a real UX regression, and it turns out not to be necessary
here. The alternative pattern — the server enumerates every legal action into a
capability list — is the right tool for a ruleset where the client genuinely
cannot compute entitlement. This ruleset is not that case.

### Alternatives Considered

- **Server-enumerated legal-action list, client renders buttons only.** Rejected
  for MVP as unnecessary latency; kept on the shelf for any future
  hidden-contents rule.
- **Send hidden state to the client and have it decline to render it.** Rejected
  outright. Foreclosed by existing decisions (client untrusted; seed and deck
  order must never reach a client), and "the app chooses not to display it" is
  not a boundary against decompilation or traffic inspection.

### Consequences

- The deck-builder client links the deck-builder rules module the same way the
  chess client links `game-core`.
- Every action still carries the version it was decided against; a stale or
  illegal submission is refused with canonical state attached (`D021`).
- Design checklist item: any new card whose legality reads hidden contents
  triggers a per-action review against this decision.

---

## D055 — Undo Reaches Back to the Last Shuffle, and That Sets the Storage Cost

**Date:** 2026-09-09

**Status:** Accepted

**Relates to:** `D016`, `D021`, `D029`, `D044`,
`PLATFORM-REVIEW` *Prior state is kept to a turn horizon* / *Randomness is
materialised*, deck-builder design interview D3

**Scope:** Governs deck-builder undo design. Changes no current code.

### Decision

- Undo depth is **unlimited within a shuffle boundary.** Any number of actions
  may be taken back, as far as the most recent shuffle, provided the required
  consent is given for each locked step (`D016`'s retrospective and intrinsic
  locks, plus mutual agreement to pass either). There is no turn-based or
  fixed-N cap.
- A **shuffle is a hard, global, permanent barrier**: no undo crosses it, with
  or without agreement. (Already recorded in `PLATFORM-REVIEW`; restated here as
  the bound on retention.)
- **Accepted cost, stated plainly:** full prior-state snapshots must be retained
  for every action since the last shuffle, and that span can be arbitrarily long
  — a deck that never exhausts is never barred. Combined with the per-action
  whole-`state`-blob rewrite in the current persistence model, and with up to
  five participants' decks, hands, and discards in that blob (`D048`), this is
  `O(actions-since-shuffle x blob-size)` retained and `O(blob-size)` written per
  action.
- **This cost was accepted without being measured.** Before `M19` implements
  undo, the persistence approach must be **costed against a realistic
  deck-builder state size and action count** — specifically whether
  `position_before` snapshots move to a compressed or delta form, and whether
  the `state` blob is written whole or in parts. The `append` / `truncateTo`
  command-log change already noted in `PLATFORM-REVIEW` is a prerequisite either
  way.
- **Resolved 2026-09-13 by `D061`:** one full snapshot at every independently
  undoable command boundary, append/truncate persistence, and pruning at the
  shuffle or an equivalent barrier, in the transaction that records it. The
  storage operation itself refuses to truncate past the barrier. No restoration
  replays commands through rules. Delta encoding and writing `state` in parts
  are not adopted. Exact data-level deltas stay available only after the real
  implementation has been measured. The undo depth and barrier rules above are
  unchanged.

### Rationale

Players expect "undo my mistake" to work regardless of how many small actions a
turn contained; a fixed cap would cut off legitimate takebacks mid-turn. The
shuffle barrier already gives a natural, meaningful bound — it is where hidden
information genuinely resets — so an additional arbitrary cap buys storage at the
price of a rule players must learn.

Naming the cost as un-costed is the point: D3 was answered on player experience,
and the mechanism underneath it (whole-blob rewrite, uncompressed snapshots) was
never sized. That sizing is a real task, not a footnote.

### Alternatives Considered

- **Fixed depth cap** (last N actions, or current turn only). Rejected: cuts
  legitimate takebacks and adds a rule to explain.
- **Cap consented undo at the current turn boundary.** Rejected as a *limit*;
  still available as the *implementation* of retention (checkpoint per closed
  turn). **Superseded in part 2026-09-13 by `D061`:** a checkpoint per closed
  turn is no longer an available retention implementation. It would either lose
  intermediate action states this decision keeps reachable, or reach them only
  by replay.
- **Decide the storage form now.** Deferred: it needs a realistic state-size
  model that does not exist until the deck-builder's state shape is designed.
  **Decided 2026-09-13 in `D061`**, after `M19.9` measured it.

### Consequences

- `M19` undo work carries an explicit sizing sub-task before implementation
  (`M19.9`). **Discharged 2026-09-10:** `docs/UNDO-STORAGE.md` measures it. The
  retention cost accepted above survives measurement (74 KB for a typical span,
  2.4 MB pathological); the *mechanism* does not — `save(wholeGame)`'s per-action
  rewrite makes the total quadratic, at 42× amplification already measurable in
  chess. Its recommendations are delta snapshots with a full checkpoint at each
  barrier, per-seat state rows, and card instances as ids against a static
  catalogue. They are recommendations: the undo task decides and records.
  **Decided 2026-09-13 in `D061`.** It rejects restoring by replay from a
  checkpoint and adopts full snapshots at every independently undoable boundary.
  It adopts `append` / `truncateTo`, a `truncateTo` that refuses to cross the
  barrier, and pruning in the transaction that records the barrier. It does not
  adopt per-seat rows or delta encoding without measurements of the real
  implementation. The card-id recommendation is left to state-shape design.
- `undoBarrierSeq` (the last-shuffle sequence number) is the retention floor:
  snapshots at or after it are kept, earlier ones may be pruned. (`D061`:
  `undoBarrierSeq` records the most recent barrier of either kind, a shuffle or
  an equivalent event that cannot be undone correctly, and it is the barrier
  entry's own sequence number. For a draw that forces a reshuffle, that is the
  `Reshuffle` entry, not the `Draw`. History before the barrier is inaccessible
  and is pruned in the transaction that records the barrier, and `truncateTo`
  refuses to cross it. The audit trail is not pruned.)
- The command signature must change to `append` / `truncateTo`
  (`PLATFORM-REVIEW`); the current `save(wholeGame)` cannot express a bounded
  rewind and forces the O(N) rewrite.

---

## D056 — Players Get a Readable History View, Which Reshapes the "Audit Never Leaves the Server" Rule

**Date:** 2026-09-09

**Status:** Accepted

**Amended 2026-10-15 by `D101`:** the endpoint returns ruleset-specific
structured display entries with required human-readable text, rather than bare
formatted strings. The entries are derived from canonical actions and recorded
outcomes; clients do not reconstruct them by replaying rules.

**Relates to:** `D020`, `D022`, `D044`,
`PLATFORM-REVIEW` *Randomness is materialised* (projection checklist),
deck-builder design interview D4

**Scope:** Governs deck-builder design. Changes no current code. Does **not**
apply to a future ruleset with permanently hidden information.

### Decision

- The deck-builder gives players a **readable history view** — a human-legible
  reformatting of the actual game event log ("Turn 3: Alice played Ironclad,
  bought Sentry; Turn 4: Bob drew 2, attacked Alice for 3"), equivalent to notes
  a spectator could have written while watching.
- **No per-viewer projection is required for this view**, because this game has
  **no permanently hidden information**: the active player's hand is public
  during their turn, and every drawn card is revealed in play. The view reports
  only events that actually occurred; a card still in a deck when the game ended
  was never an event, so there is no conceal/reveal decision to make about it.
- This changes the standing understanding that audit/event data never leaves the
  server. The correct statement for the deck-builder is: **raw `game_events`
  rows and the canonical `state` are server-only; a derived, replay-equivalent
  history view is a legitimate player-facing surface.** The two reconcile through
  the derivation — the view exposes only what a participant was entitled to
  observe as it happened, which for this ruleset is everything that occurred.
- For a future ruleset **with** permanently hidden information this does not hold
  and the history view would need per-viewer redaction. Out of scope; flagged so
  the reconciliation above is not over-generalised.

### Rationale

A history view is a normal expectation for a strategy game and there is no reason
to withhold it when nothing is permanently secret. The old "audit never leaves
the server" framing was written for chess, where the audit and the board are the
same information, and for the general worry that event payloads (which will
record what was drawn) could leak hidden state. In a no-permanent-secrets
ruleset that worry does not bite. Stating the boundary precisely keeps a future
hidden-info game from inheriting a rule that was safe only here.

### Alternatives Considered

- **No history view for MVP.** Rejected: cheap here and expected.
- **Expose raw `game_events` through the API.** Rejected: couples the client to
  the audit schema and would leak hidden state in a future ruleset. The derived
  view is the interface.
- **Keep "audit never leaves the server" verbatim, treat the view as an
  exception.** Rejected: better to state the actual boundary than carry a rule
  the main new feature immediately contradicts.

### Consequences

- A history-view endpoint derives ruleset-specific structured display entries
  from canonical actions and recorded outcomes server-side. Each entry includes
  required human-readable text. It returns neither raw `game_events` rows nor a
  generic cross-ruleset event union.
- `PLATFORM-REVIEW.md`'s projection checklist gains: "history view — safe to
  expose in a no-permanent-secrets ruleset; needs per-viewer redaction
  otherwise."
- The `(gameId, version)`-identity consequence of per-viewer **state**
  projection is separate and unrecorded; it is carried as an `M19` task, not
  here. (That task is `M19.10`. Under `D062` it produces one focused game-state
  visibility and security document, plus a decision for each binding conclusion.
  Done 2026-09-16: `docs/GAME-STATE-VISIBILITY.md`, `D069`, `D070`.)
- "Replay-equivalent" above means equivalent to what an observer saw, derived
  from recorded events. It does not mean rerunning commands through rules, which
  `D061` forbids for canonical restoration.

---

## D057 — A Display Read Verifies Its Own Version Instead of Taking a Lock

**Date:** 2026-09-10

**Status:** Accepted

**Relates to:** `D021`, `M10.2`, `M16.7`, evaluation finding `M10-01`

### Decision

`GameRepository.load` — the read behind `GET /games/{gameId}` and behind the
canonical state attached to a refusal — reads the game row, reads its move
history, and then **re-reads the version**. A version that has not moved is proof
the pair belongs to one committed state; a version that has moved means a `save`
committed between the two statements, and the read is simply taken again against
what that save left. After three attempts it falls back to the locked read
`loadForUpdate` already used by mutating commands, which cannot be torn.

A refresh therefore returns either the state before a concurrent move or the
state after it, never a mixture — and in the concurrent case, the newer one.

### Rationale

A game is stored across two tables and READ COMMITTED gives every statement its
own snapshot, so reading them in sequence can take the row from before a
competing commit and the history from after it. That produces a `StoredGame`
matching no committed state: the old version and old position carrying the move
just played. `M16.7` fixed this for *commands* with a row lock (`loadForUpdate`);
`M10-01` is the same tear on the display path, where `M10.2` promises a stale
client can refresh from the answer.

The version is already the thing that orders canonical state (`D021`) and it only
ever goes up, so it is also the cheapest possible witness that nothing committed
in between — one extra primary-key read, no lock, no isolation-level change.

### Alternatives Considered

- **`SET TRANSACTION ISOLATION LEVEL REPEATABLE READ` for the read.** Correct and
  a one-liner, but it answers with the state from *before* the concurrent commit,
  and it changes the transaction semantics of a shared `transaction(database)`
  helper for every statement inside it.
- **`SELECT ... FOR SHARE` on every display read.** Correct, but it makes an
  ordinary refresh block a command that is trying to commit, which inverts the
  priority: reads are frequent and cheap to repeat, writes are not.
- **`loadForUpdate` for display reads too.** Rejected for the same reason, more
  strongly — every board refresh would serialise against every move.
- **One query joining `games` and `moves`.** A single statement is atomic and
  would work, but the row/history split is what makes the mapping readable, and a
  join returns the game row once per ply.

### Consequences

- The three-attempt bound is what makes the loop terminate; reaching it needs a
  commit inside every attempt, so the locked fallback is a guarantee rather than
  a path expected to run.
- `loadForUpdate` keeps taking the lock, unchanged: a command must not decide
  against a snapshot that can move under it, and re-reading is not enough there.
- `M10AdversarialTest` is the retained regression.

---

## D058 — Realtime Fan-Out Is Per-Connection and Bounded by a Send Deadline

**Date:** 2026-09-10

**Status:** Accepted

**Relates to:** `D022`, `M12.2`, evaluation finding `M12-01`

### Decision

`RealtimeHub.publish` sends to every connection **concurrently**, each in its own
child coroutine and each under a `withTimeout` of `realtimeSendTimeout`
(5 seconds). A send that throws or exceeds its deadline drops that connection and
nothing else. Cancellation of the request that is publishing stays cancellation:
it is rethrown, not filed as a dead socket, so a cancelled publish unsubscribes
nobody. The deadline is a `RealtimeHub` constructor property, so a test can
assert what it does without waiting for it.

### Rationale

Best-effort delivery (`D022`) was implemented as a sequential loop that dropped a
connection only when `send` *threw*. A socket that neither throws nor completes —
under backpressure, or half-open without having closed — is therefore
indistinguishable from an infinitely slow one: every recipient behind it hears
nothing, and because the game routes await `announce` before responding, the HTTP
response to a command that has already committed is withheld too. The player who
moved then retries a move the server took, and the retry arrives stale.

Isolation is what fixes the fan-out; the deadline is what fixes the response.
Both are needed: isolation alone still leaves the publish, and so the response,
waiting on the slowest client.

### Alternatives Considered

- **Publish outside the request, on an application-scoped coroutine.** Removes
  the response coupling entirely and is probably where this ends up under real
  load, but it is a larger change to lifecycle and error reporting than the
  defect calls for, and delivery-before-response is currently what the realtime
  tests observe.
- **A bounded per-connection outbound queue, dropping on overflow.** The
  general answer to a slow consumer, and unjustified at two players per game.
- **A longer deadline aligned with `webSocketPongTimeout` (60s).** Rejected: that
  timeout decides whether a *connection* is dead, which is a different question
  from whether this message will ever be taken. Five seconds is already orders of
  magnitude more than a healthy socket needs for a few dozen bytes.

### Consequences

- One stalled client costs every command response at most one 5-second deadline,
  and costs other recipients nothing.
- A dropped connection reconnects and reloads canonical state over HTTPS, which
  it does on reconnect anyway (`D022`), so dropping one loses no information.
- `M12AdversarialTest` is the retained regression; `RealtimeFanOutTest` covers the
  deadline, the concurrency, and the cancellation rule.

---

## D059 — Asynchronous Results Are Installed Forwards Only

**Date:** 2026-09-10

**Status:** Accepted

**Relates to:** `D021`, `D022`, `M14.10`–`M14.16`, `M16.1`,
evaluation findings `M14-01`, `M14-02`, `M14-03`

### Decision

Three ordering rules in `ChessAppViewModel`, one per surface:

1. **Which game is on screen** is `shownGameId` — the game named by
   `Loading`, `Ready`, *or* `Failed` — not only by `Ready`. A realtime
   `game-updated` naming it reloads it, whatever state the screen is in.
   **Amended by `D121`:** not when the screen already has the version it announces, and
   not until the answer when a game command is waiting for one.
2. **A same-game view is installed forwards only.** A response whose `version` is
   lower than the one on screen does not replace the board; its *message* is still
   shown, and `submitting` is still cleared, because the player asked for
   something and is owed the answer.
3. **Dashboard reads are numbered as they are issued, and only the freshest is
   shown.** Overlapping reads are legitimate — a finished game asks what the
   series did next without waiting for a reload in flight — so an answer is
   discarded outright, `loading` included, if a later-issued read has already
   landed.

### Rationale

The server is authoritative (`D004`) and its state is version-ordered (`D021`),
but the client had no ordering of its own, so three legal request orderings each
produced a screen the server never described:

- a `game-updated` arriving while its own game was still opening looked like news
  about a *different* game, so the read already in flight — decided before the
  move — landed as the answer and the game stayed a move behind (`M14-01`);
- a command response delayed behind the reload that the opponent's next move
  triggered overwrote it, taking that move back off the board (`M14-02`);
- `followSeries` replaced `dashboardJob` with an uncoordinated fetch, so an older
  dashboard response finishing last erased the rematch the completion refresh had
  just found (`M14-03`).

The canonical version is the right key for a game because the server maintains it
for exactly this purpose. The dashboard has no version, so request-issue order is
the only ordering available — and it is sufficient, because what has to be
prevented is an answer to an *older question* winning.

### Alternatives Considered

- **Queue the completion refresh behind the dashboard read in flight.** The
  symmetric-looking fix, and wrong: that read was decided before the game ended
  and cannot contain the rematch, so the player would sit on "finding out what
  happens next" for the whole of someone else's request — a cold start, at worst.
- **Cancel the in-flight read instead.** Loses whatever asked for it, which is
  the defect `M16.1` fixed.
- **Give the dashboard a server-side version.** The principled answer, and a
  server change to fix a client ordering bug; worth revisiting if the dashboard
  ever grows overlapping writers.
- **Ignore a stale command response entirely, message and all.** Rejected: a
  failed send with no explanation is the failure a player cannot tell apart from
  never having tapped.

### Consequences

- `loadDashboard` and `followSeries` share one loop shape (`beginDashboardLoad`),
  so a completion refresh cannot drift to a different discipline again.
- The three `NetworkInterruptionTest` cases are the retained regressions;
  `StaleResponseOrderingTest` covers the message-survives-a-stale-response rule.
- Nothing here weakens `D004`: the client still installs only what the server
  sent. It now chooses *which* of the server's answers is the current one.

---

## D060 — Three Activity Timestamps, Because They Answer Three Questions

**Date:** 2026-09-10

**Status:** Accepted

**Relates to:** `D006`, `D010`, `ARCHITECTURE` §14, `M19.11`,
deck-builder design interview item `C`

**Scope:** `users` schema and internal engagement tracking. Changes no
user-facing behaviour and no API response.

### Decision

`users` carries three activity timestamps beside `created_at`, and they are not
interchangeable:

| column           | when it is written                 | accuracy                                                    |
| ---------------- | ---------------------------------- | ----------------------------------------------------------- |
| `last_seen_at`   | any authenticated request (`D010`) | **throttled** — at most one write per user per five minutes |
| `last_login_at`  | a session starting: `GET /me`      | exact, unthrottled                                          |
| `last_action_at` | a command being **accepted**       | exact, unthrottled, in the command's own transaction        |

- **`last_seen_at` keeps its existing meaning and mechanism exactly** (`D010`,
  `LastSeenTracker`). It is the "recently around" marker, it is deliberately
  approximate, and it is deliberately not a heartbeat.
- **`GET /me` is what "session start" means on the server.** Every other
  authenticated route is a session being *used*; the app restores or creates its
  anonymous session and then asks this one who it belongs to, so this is the only
  place the server can tell starting from using apart. The write is not allowed
  to affect the response — a failure to record engagement is logged and the
  player gets into the app.
- **"Accepted command" means an accepted mutation, not a successful request.** A
  refused command — wrong turn, stale version, illegal move, not a participant —
  writes nothing, and neither does reading a game. `GameCommandService.load`
  returns `CommandResult.Applied` too, which is exactly why the write hangs off
  the accepted-mutation path rather than off that result type.
- **`last_action_at` is written inside the command's transaction**, so it commits
  with the mutation it describes or not at all. A timestamp can never claim an
  action the database did not take.
- **Both new columns are nullable with no backfill**, and **neither is exposed
  through the API**. No response shape changes.

### Rationale

Interview item `C` asked for engagement tracking, and `last_seen_at` cannot
provide it: it cannot distinguish opening the app from playing a move, and it
rounds both to five minutes. "Came back but has not played" and "played" are the
two states engagement questions actually turn on, and they are the two
`last_seen_at` cannot tell apart. Retention needs the first; activity needs the
second.

Exactness is the reason the new columns are unthrottled. `D010`'s throttle exists
because *any request* can move `last_seen_at`, so an unthrottled version would be
the continuous heartbeat it rules out. A session start and an accepted command are
discrete and infrequent — one per app launch, a handful per game — so there is no
heartbeat to avoid, and an approximate answer to "when did they last play" is not
an answer.

No backfill because there is nothing true to backfill with. Defaulting either
column to `now()` or to `created_at` would invent activity that did not happen,
and the first question anyone asks of this data is "how many accounts are
dormant".

### Alternatives Considered

- **One column with a "kind" beside it.** Rejected: the three have different
  write frequencies, different accuracy guarantees, and one of them is throttled.
  A single column would need the throttle to apply to all three or none.
- **Throttle the new columns like `last_seen_at`.** Rejected: it would make
  "when did they last play" accurate to five minutes for no benefit, since
  neither event is frequent enough to need protecting against.
- **Record `last_action_at` at the route layer**, beside `realtime.announce`,
  which also fires only on accepted commands. Rejected: it would be outside the
  command's transaction, so a commit that failed after responding could leave a
  timestamp for an action that did not happen. The transaction is the guarantee.
- **Write `last_login_at` on every authenticated request.** Rejected: that is
  `last_seen_at`, which already exists.
- **Expose them through the API.** Rejected: nothing in the product shows them,
  and `ARCHITECTURE` §14 keeps account internals off the wire (`D006` for the
  same reason about the auth subject).

### Consequences

- `V4__engagement_timestamps.sql` adds both columns, nullable.
- `UserRepository.touchLastLogin` and `touchLastActionInTransaction`; the latter
  is named for the fact that it must not open a transaction of its own.
- `GameCommandService` takes an optional `UserRepository`, so a test that only
  cares about rules need not wire one.
- `StoredUser` carries all three. It is a persistence type, and `toCurrentUser`
  and `toSummaryOrNull` enumerate what the API sees, so nothing leaks —
  `EngagementTimestampTest` asserts that on the wire rather than trusting it.
- If `GET /me` ever becomes a route the client polls, `last_login_at` needs
  `LastSeenTracker`'s throttle for the reason `D010` gives. It is not polled
  today: the app calls it once per startup.

---

## D061 — Undo Restores a Full Snapshot Taken at Every Independently Undoable Boundary, and Never Replays Rules

**Date:** 2026-09-13

**Status:** Accepted

**Relates to:** `D016`, `D020`, `D021`, `D029`, `D044`, `D055`, `D056`,
[`M19.9`](backlog/M18-M20.md#m199--undo-storage-sizing-spike-before-undo-is-built),
[`docs/UNDO-STORAGE.md`](UNDO-STORAGE.md), `PLATFORM-REVIEW` *The action
history should be a stack in storage* / *Prior state is kept to a turn horizon*
/ *Randomness is materialised*

**Resolves:** the storage-form question `D055` deferred ("whether
`position_before` snapshots move to a compressed or delta form, and whether the
`state` blob is written whole or in parts").

**Supersedes in part:** `D055`'s *Alternatives Considered* note that a checkpoint
per closed turn "is still available as the *implementation* of retention".

**Scope:** Governs undo storage and restoration for the deck-builder and any
later ruleset. Changes no current code. Chess already satisfies the restoration
half — it restores a recorded prior position (`D029`) — and keeps its current
`save(wholeGame)` write pattern, as `D044` and `docs/UNDO-STORAGE.md` leave it.
This decision holds under any repository, module, or server layout and does not
bear on `M20.1` (formerly `M19.1`), which remains open. *Since decided
2026-09-26 (`D082`):* the ruleset defines what a barrier means, and server
persistence owns the snapshots, append/truncate and pruning. Nothing here changes.

### Decision

The binding policy, as approved by the project owner:

> Start with one full, restorable state snapshot at every independently undoable
> command boundary. Persist snapshots using append/truncate semantics and prune
> inaccessible history at shuffle or equivalent hidden-information barriers.
> Canonical restoration must never replay commands through the game's mutable
> rules implementation. After measuring the real implementation, snapshots may
> be replaced with exact data-level deltas if those deltas preserve exact
> restoration without executing game rules.

**Terms, kept distinct throughout the documentation:**

- **Replay** — rerunning recorded gameplay commands through a rules
  implementation, from any starting point: the game's start, a checkpoint, or a
  seed.
- **Data-level delta restoration** — directly applying recorded state changes to
  stored state, without executing gameplay rules.
- **Snapshot** — the complete canonical state at one boundary, restorable by
  loading it.

Restoring a recorded full snapshot is safe across later rule-code changes.
Replay is not necessarily safe.

**What a boundary is.**

- "One snapshot per action" means one snapshot for every state transition a
  player can **independently undo**. A turn may contain many such actions, and
  in a deck-building game usually does.
- Automatic effects that belong to one command, and resolve as part of it, do not
  need snapshots of their own unless a player can independently undo to one of
  those intermediate states.
- Prompted choices, reactions, and other separately undoable transitions — the
  *pending decision* in `PLATFORM-REVIEW` *Turn structure and sequencing* — may
  need their own boundaries.
- A closed turn is **not** a pruning point. Under `D055`, every action back to the
  most recent shuffle stays reachable by consented undo, so the snapshot at each
  of those boundaries is kept.

**What a snapshot contains.** The complete canonical state needed for exact
restoration: every zone including hidden ones (deck order), randomness state,
counters, turn and sequencing state, pending choices, and any other
rule-relevant state. History and audit records are **not** recursively embedded
in each snapshot — a snapshot does not contain earlier snapshots, for the reason
`D029` kept history outside `GameState`.

**Persistence.** Undo history is written with append/truncate semantics
(`append` / `truncateTo`, as `PLATFORM-REVIEW` and `docs/UNDO-STORAGE.md`
describe), not by rewriting the whole history on every write.

**The storage layer enforces the barrier itself.** These requirements are
binding:

- **`undoBarrierSeq` records the most recent barrier of either kind** — a shuffle
  or an equivalent barrier (below). It is the sequence number of the barrier
  entry itself, and it advances in the transaction that writes that entry. It is
  not only "the last-shuffle sequence number", which is how `D055` first
  described it.
- **`truncateTo` refuses to cross the most recent barrier** (`undoBarrierSeq`).
  A truncation that would remove the barrier entry, or anything before it, is
  refused by the storage operation itself, whatever the caller asks for. The
  rules layer's eligibility check (`seq > undoBarrierSeq`) is the first guard,
  not the only one, so a rules bug cannot rewind past a barrier.
- **Pruning happens in the transaction that records the barrier.** The history
  that a new barrier makes inaccessible is deleted in the same transaction that
  writes the barrier. Unreachable history is never left behind for a later
  cleanup job, and there is no window in which it still exists.

**Barriers and pruning.** A shuffle is a hard undo barrier (`D055`). Another
event is an **equivalent** barrier only if, like a shuffle, it **cannot be undone
correctly**. Restoring the prior state would present information players have
already seen as still hidden, and not restoring it would re-roll the outcome
(`PLATFORM-REVIEW` *Prior state is kept to a turn horizon*). **A reveal is not a
barrier.** Drawing a card or playing one face up moves information from hidden
to known, but it does not stop undo. It locks unilateral undo only (`D016`, and
the intrinsic lock in `D044`), and undo by agreement may still reach past it
(`D055`), so the snapshots before it are kept. Undo history before the most
recent barrier is inaccessible and is pruned, as described above. Pruning
applies to undo history only: the append-only audit trail (`D020`,
`game_events`) and the history view derived from it (`D056`) are not undo
history and are not pruned by this.

**Restoration.** Canonical undo restoration loads a stored snapshot — or, if the
measured optimisation below is later adopted, applies stored data-level deltas.
It never replays commands through rules.

**The measured optimisation, and what is not adopted.** Once the real
implementation exists and has been measured, snapshots may be replaced with exact
data-level deltas, provided the deltas restore exactly without executing rules.
Nothing is adopted speculatively: not replay, not event sourcing through rules,
not per-seat state splitting, not delta encoding, not compression.

**What became of `M19.9`'s recommendations** (`docs/UNDO-STORAGE.md`):

| recommendation (2026-09-10)                                                                                                                                    | outcome                                                                                                                                        |
| -------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- |
| Store the action and its inverse, with a full checkpoint at each barrier, and reach earlier states by replaying from the checkpoint                            | **Rejected** — it restores by replay. Full snapshots are adopted instead. Exact data-level deltas remain a later option that needs measurement |
| Write `state` in parts, per seat plus a shared row                                                                                                             | **Not adopted.** It may be revisited with measurements of the real implementation                                                              |
| `append` / `truncateTo` as a prerequisite; `truncateTo` refuses to cross `undoBarrierSeq`; prune below the barrier in the transaction that records the shuffle | **Adopted**, all three, and pruning covers equivalent barriers too                                                                             |
| Card instances as ids against a static catalogue                                                                                                               | **Not decided here** — it is a question about state shape, not undo storage                                                                    |

The measurements themselves stand, and remain the evidence for the sizes above.

### Rationale

`M19.9` measured the cost `D055` accepted. **Retention is affordable**: about
74 KB of snapshots for a typical span between shuffles, and about 2.4 MB for a
pathological game that never shuffles (modelled, five participants). **The write
pattern was not affordable**, because `save(wholeGame)`'s per-action rewrite makes
the total quadratic. Append/truncate fixes that whichever form each record takes.
Once the quadratic term is gone, a full snapshot costs a few kilobytes per
boundary, and in exchange restoration is exact and simple.

The recommendation to replay from a checkpoint rested on determinism: the rules
are deterministic and randomness is materialised, so a replay cannot reshuffle
differently. That holds only while the rules code is unchanged. Rules are
expected to change rarely, but bug fixes still change rule behaviour, and that
alone is enough. A fix to a card's effect would make every in-flight game replay
into a state the players never had, silently and with no error.
`PLATFORM-REVIEW` already made this argument about seed replay. It applies to
replay from any starting point. `D029` reached the same conclusion for chess, and
`D020` already rejected replay-based state reconstruction.

Data-level deltas do not have that problem. They record *what changed*, not *how
to recompute it*, so a rules change cannot alter what they restore. They are a
legitimate optimisation, but they add encode/apply code whose own correctness has
to be proven and make debugging harder. The only numbers so far come from a
synthetic model, so they have to be justified against the real implementation.
Per-seat state rows are in the same position, and also have to keep `D021`'s
version guard on a single row.

The barrier is enforced in storage as well as in the rules because it is
permanent. `D055` allows no undo past a shuffle, even by agreement, so a rewind
across one is not a recoverable mistake. It would restore a deck order players
have already seen. If a precondition on `truncateTo` is what makes that
impossible, then a bug in the eligibility check cannot cause it. Pruning in the
barrier's own transaction is cheap, because the barrier is already a write. It
also means "inaccessible" and "deleted" never disagree: there is no period in
which history exists that nothing may reach, and no separate cleanup job that
could fail or fall behind.

### Alternatives Considered

- **Action plus inverse, replayed from a barrier checkpoint** (`M19.9`
  recommendation 1). Rejected: it restores by replay.
- **Replay from the start of the game, or event sourcing through rules.**
  Rejected for the same reason, and already rejected by `D020` and `D029`.
- **A checkpoint per closed turn, pruning per-action snapshots as the turn
  closes** (the turn horizon in `PLATFORM-REVIEW`; `D055`'s alternatives).
  Rejected: a closed turn's intermediate states would either be lost, although
  `D055` keeps them reachable, or be reachable only by replay.
- **Data-level deltas now.** Deferred until the real implementation can be
  measured. The ~250× figure is from a synthetic model.
- **Per-seat state rows now.** Deferred for the same reason.
- **Per-row compression.** Not adopted: 1.95× measured on real chess data.
- **Enforce the barrier only in the rules layer's eligibility check.** Rejected:
  one bug there would allow an irreversible rewind across a shuffle. The storage
  precondition costs one comparison.
- **Prune inaccessible history later, in a background cleanup job.** Rejected: it
  leaves unreachable history in place for a while, adds a job that can fail or
  fall behind, and saves nothing, because the barrier is already a write.

### Consequences

- Whichever task implements deck-builder undo builds to this decision. A proposal
  to move to data-level deltas or per-seat rows must bring measurements of the
  real implementation, show exact restoration without executing rules, and be
  recorded as a decision that supersedes the relevant part of this one.
- `docs/UNDO-STORAGE.md` now records this outcome next to each recommendation it
  changed. `D055`, `D029`, `D044`, `PLATFORM-REVIEW`, `ARCHITECTURE` §31, and
  `M19.9`'s completion note point here.
- The shuffle barrier's own reasoning is unchanged (`D055`, `PLATFORM-REVIEW`).
  `Reshuffle` and `Draw` stay separate log entries, and **the barrier is the
  `Reshuffle` entry itself**, not the action that caused it. When a draw from an
  empty deck forces a reshuffle, `undoBarrierSeq` is the `Reshuffle` entry's
  sequence number. The `Draw` that follows it is independently undoable, and its
  snapshot is the post-reshuffle state. Where `PLATFORM-REVIEW` says the barrier
  is "inclusive of the action that triggered the shuffle", the split governs.
- Two unrelated uses of "replay" are unaffected. `D056`'s "replay-equivalent"
  history view means a record equivalent to what an observer saw, derived from
  recorded events, and it reruns no rules. The chess Android client's
  `OnlineGame.replayOf` rebuilds a position for *previewing* legal moves on the
  client. It is not canonical restoration.
- Snapshots contain hidden state, so they stay server-side and are never
  projected to a viewer (`PLATFORM-REVIEW` *Undo*). How per-viewer projection
  works is `M19.10`'s to decide.
- Chess changes nothing.

---

## D062 — Analysis Tasks Get a Backlog Pointer, a Decision per Binding Conclusion, and a Standalone Document Chosen by Its Evidence

**Date:** 2026-09-13

**Status:** Accepted

**Relates to:** `D044`, `D055`, `D061`, `M18.1`, `M19.9`, `M19.10`, `CLAUDE.md`
*Required Reading* / *Document Precedence*, `docs/AUTONOMOUS-DEVELOPMENT.md`

**Scope:** How analysis and decision work is documented. It decides no product or
architecture question, and in particular does not bear on `M20.1` (formerly
`M19.1`), which remains open (*since decided 2026-09-26, `D082`*). It applies from now on and to `M19.9` and
`M19.10`. It does not restructure earlier completion notes retroactively, or the
evaluation reports under `evals/`, which follow `docs/INDEPENDENT-EVALUATION.md`.

### Decision

**Where each part of an analysis goes.**

- Every completed analysis task receives a concise completion note or pointer in
  `docs/BACKLOG.md`.
- Every binding conclusion receives a numbered entry in `docs/DECISIONS.md`.
- Whether to write a standalone analysis document depends mainly on **the nature
  of the evidence and its likely future reuse**, not on raw length.

**When a standalone document is warranted.**

- Deliberately nonbinding analysis gets a standalone document unless the whole
  analysis is trivial.
- "Too short to justify a standalone document" means the complete analysis fits
  in one concise paragraph, roughly 150 words or fewer, and contains no reusable
  method, measurements, calculations, table, decision matrix, threat model, or
  material likely to be cited by later work.
- This is a guideline, not a hard line-count rule. **When uncertain, prefer a
  standalone document.**
- Security-sensitive analysis may get a standalone document even when short.

**Consolidation of game-state security.**

- Closely related game-state security topics go in **one focused document**
  rather than many small files. The topics are per-viewer projection,
  hidden-state exposure, deck order and randomness secrets, viewer-specific
  payload identity, caching, history visibility, spectators, and the validation
  and testing concerns that go with them.
- That document is not a repository-wide security catchall. Authentication,
  logging, infrastructure, and unrelated security topics stay in their existing
  documents.

**Backlog entries and discoverability.**

- When a standalone analysis exists, the backlog entry is normally a short pointer
  plus the essential outcome, not a duplicate essay. It may be slightly longer
  when important operational context must stay visible in the backlog, but it
  should never approach a 500-word duplicate.
- Backlinks from `docs/BACKLOG.md` and `docs/DECISIONS.md` are enough for
  ordinary discoverability.
- Important or cross-cutting standalone documents are also added to `CLAUDE.md`'s
  conditional required-reading list, once they exist.

**What a standalone document must say, and keeping it fresh.**

- Every standalone analysis document states its **status**, its **evidence or
  method**, its **assumptions**, and its **relationship to binding decisions**.
- When a later decision adopts, modifies, rejects, or supersedes a standalone
  document's recommendations, that document is updated **in the same change**
  with the outcome and a backlink to the decision.
- Freshness takes priority. A known contradiction is not left in place because
  the passage was historically accurate. History is kept by labelling it clearly,
  and the current rule is made unambiguous.

**Applied now.**

- `M19.9`: `docs/UNDO-STORAGE.md` stays its standalone evidence document and now
  carries `D061`'s outcome. The backlog completion note is condensed to a pointer
  plus the essential result. The backlog task, the document, and `D061` link to
  each other. `CLAUDE.md` lists the document under conditional required reading.
- `M19.10`: its required output is one focused game-state visibility and security
  document consolidating the topics above, a concise backlog pointer, and a
  numbered decision for each binding conclusion. It reuses an appropriate
  existing document rather than duplicating one. The document is added to
  `CLAUDE.md` when it is created. This decision does not anticipate any of its
  conclusions.

### Rationale

`M19.9` showed both failure modes. Its analysis was right to be a standalone
document: measurements, a method, tables, and recommendations a later task would
cite. But the backlog completion note restated most of it, at roughly 700 words.
When the recommendations were later changed, three places (the document, the
note, and `D055`) all described the superseded position, and the backlog was not
the place a reader would expect to find it corrected. One home for the evidence,
one home for the binding conclusion, and a short pointer between them makes the
next change a single edit per fact.

Length is the wrong test, because a short threat model or a single measured
table gets reused and a long narrative often does not. Security-sensitive
material is exactly what later work has to cite precisely. The game-state topics
are listed together because they are one question — what may a given viewer see,
and how is that kept true — so splitting them would scatter the same invariants
across several files.

### Alternatives Considered

- **A line-count threshold.** Rejected: it measures the wrong thing, and a hard
  line invites splitting and padding to get around it.
- **Keep everything in backlog completion notes.** Rejected: the backlog is a task
  ledger, and a long note there duplicates and outlives its evidence.
- **A repository-wide `SECURITY.md` for all security analysis.** Rejected: it
  would mix game-state visibility with authentication, logging, and
  infrastructure, which already have homes.
- **Record the policy only in `docs/AUTONOMOUS-DEVELOPMENT.md`.** Rejected: that
  document is lowest in precedence and covers the autonomous loop, while this
  policy applies to all analysis work, including human-directed work.

### Consequences

- `CLAUDE.md` (*Required Reading*, *Document Precedence*, *Development Rules*) and
  `docs/AUTONOMOUS-DEVELOPMENT.md` point here.
- `docs/UNDO-STORAGE.md` and `docs/PLATFORM-REVIEW.md` now state their status,
  method, assumptions, and relationship to binding decisions.
- `M19.9`'s completion note is condensed. `M19.10`'s acceptance criteria name the
  required outputs.
- Standalone analysis documents carry no precedence of their own. `CLAUDE.md`
  already said so of `docs/PLATFORM-REVIEW.md` (`D044`), and it now says so of
  `docs/UNDO-STORAGE.md`.

---

## D063 — The Deck-Builder's Repository Layout Is Deferred Until Deck-Builder Code Needs It

**Date:** 2026-09-16

**Status:** Accepted

**Relates to:** `D044`, `D048`, `D049`, `D051`, `D052`, `M19.2`, `M19.3`,
`M19.8`, `M19.9`, `M20.1` (formerly `M19.1`), `M20.2`,
`docs/PLATFORM-REVIEW.md` *Still open*

**Supersedes in part:** the `M19.1` gating sentences in the *Consequences* of
`D048` and `D049`

**Scope:** Backlog dependency and schema-design constraint only. It **does not
decide** the deck-builder's repository, server process, or module structure, or
where game-specific rules live. That remains `M20.1`, which still needs human
sign-off.

**Resolved 2026-09-26 by `D082`:** the owner signed off `M20.1`. The deferral below
has ended, and `M20.2` has left the backlog: it is `F37` in `docs/FUTURE.md`. The
per-game-type player ranges and the chess-only registration stand.

**Amended 2026-09-16 — the deferred task moved to `M20`.** The task this decision
defers was `M19.1`. It is now `M20.1`, "Decide and establish multi-game
rules/module architecture", the first task of a new `M20` milestone, with its
substance and sign-off requirement unchanged. The trigger below fired on `M19.8`,
whose N ≥ 3 resignation needs a game that continues after a resignation. Rather
than leave `M19.8` waiting, that part moved to `M20.2`, which depends on
`M20.1`. `M19.8` keeps only what chess alone can complete, and no `M19` task
depends on `M20.1` in a way that blocks it. References below read `M20.1`.

### Decision

- **`M20.1` is deferred.** It stays open and needs human sign-off, and it blocks
  no chess-only work. It becomes a dependency of the first task that actually
  requires deck-builder-specific code, or a concrete decision about where
  game-specific rules are implemented. That task lists `M20.1` under
  **Depends on**, and the autonomous loop stops there and asks. That task is
  now `M20.2`.
- **`M19.3` does not depend on `M20.1`.** It builds the participants schema in
  `server` for chess alone. It neither assumes nor forecloses any of `M20.1`'s
  layouts.
- **Player-count constraints are stored per game type.** Each game type carries
  a minimum and a maximum participant count, and table creation validates
  against them. There is no platform constant and no hard-coded 2.
- **Chess is registered as exactly 2 players** and is the only game type
  registered.
- **The schema must stay able to host a 2–4-player deck-builder.** Nothing caps a
  table at 2. Adding such a game type is a new registration with its own range,
  not a schema change. No deck-builder type, rules, or module is added now
  (`D044`).

### Rationale

`D048` said the tables schema's shape depends on this decision (then `M19.1`),
but no concrete part of it does. Every layout `M20.1` is choosing between keeps canonical state in a Ktor
server that must replace today's pair keys with a participants relation (`D048`).
Even "new project, own server" would need that same relation. `M19.2` and `M19.9` already had their `M20.1`
dependencies revised on the same grounds. Holding `M19.3`–`M19.8` and `M19.10`
behind a decision they don't use would stall all chess-side generalisation. It
would also push the owner to settle a difficult-to-reverse layout before any
deck-builder code exists to inform it.

Storing the range per game type is what `D048` already requires ("table size is
game-defined, not a platform constant"). With only chess registered, it is the
cheapest form that keeps 2–4 a registration rather than a migration.

### Alternatives Considered

- **Decide `M20.1` now.** Rejected by the owner for now. It would be decided from
  one implementation, the situation `D044` warns about.
- **Keep `M19.3` blocked.** Rejected: nothing in its acceptance criteria turns on
  the layout.
- **Register the deck-builder's 2–4 range now.** Rejected: that is deck-builder
  code with no ruleset behind it, and a test-only range proves the same thing.

### Consequences

- `docs/BACKLOG.md`: `M20.1` is deferred and needs human sign-off. `M19.3` has
  no dependency and its acceptance criteria follow the bullets above.
  `M19.4`–`M19.8` and `M19.10` are unblocked through `M19.3`. N ≥ 3 resignation
  is `M20.2`, which depends on `M20.1`.
- `docs/PLATFORM-REVIEW.md` *Still open* no longer says `M20.1` gates most `M19`
  work.
- When `M20.1` is decided, its decision states what, if anything, the work
  already done without it needs changed.

---

## D064 — A Table Is Keyed by Its Canonical Participant Set, Seats Are Turn Order, and Invite Eligibility Stays Out of Table Creation

**Date:** 2026-09-16

**Status:** Accepted

**Relates to:** `D044`, `D046`, `D048`, `D049`, `D051`, `D063`, `M19.2`, `M19.3`,
`ARCHITECTURE` §16, §18, §27

**Scope:** The implementation choices `M19.3` had to make that `D048` and `D063`
left open. Decides no repository or module layout (`M20.1`).

### Decision

- **Exact-set identity is a unique key.** `tables.participant_set` is the
  canonical form of the set — each participant as `KIND:ref`, sorted by id,
  comma-joined — and `(game_type, participant_set)` is unique. *Corrected
  2026-09-17 (`M19-01`):* sorted by id **and then kind**, and a participant is
  its kind and id together (`D067`). A user and a non-user participant that share
  an id are two participants, and ordering by id alone left their order to the
  caller. Every set without such a tie, including every stored one, keeps its
  key. The same people
  find the same table in any order; any other set is another table, and so
  another series. `V5__tables_and_participants.sql` computes the same string for
  the pairs it carries over, so a migrated pair and a newly requested one meet.
- **A table's seats are in id order (then kind) and mean nothing else.** Turn order belongs
  to each game: `game_participants.seat_index` is turn order. Chess maps White to
  seat 0 and Black to seat 1 in one place (`ChessSeats`), so the relation itself
  carries no colour. `D050`'s base orders will be per-cycle state, not table
  seats.
- **The range is a row.** `game_types(min_participants, max_participants)` is
  read on every table creation. Chess is `('CHESS', 2, 2)`. Registering a type is
  an insert, not a schema change (`D063`).
- **Invite eligibility is not checked when a table is created.** `M19.2`'s note
  asked `M19.3` to call `InviteEligibility.canInvite` at table creation. `D046`
  says series creation performs no server-side relationship check "now or going
  forward", and chess's `POST /series` behaviour must stay identical (`M19.3`).
  `D046` governs: `canInvite` remains the rule for whatever *offers* invitees
  (the invite UI, `D046`'s gate), and table creation checks only what belongs to
  the table — size within range, nobody seated twice.
- **Participant kind is a column now, admitting `USER` only.** A `USER`
  participant always names a `users` row. `M19.7` widens the check (`D051`).

### Rationale

A key column makes "same set, same table" a database fact that survives a race
(concurrent requests for a new table get one row), rather than a query that two
transactions can both answer "none". A string of sorted refs is the simplest key
PostgreSQL can make unique, and it already has room for a non-user kind.

Separating the table's seat order from turn order is what lets rematch colours
alternate without the table changing, and it is the separation `D044`'s first
extraction candidate ("the seat … kept separate from turn order") asked for.

Enforcing eligibility at table creation would reverse a decision the owner made
explicitly, for a check `D046` showed could only be raced, and it would change
chess.

### Alternatives Considered

- **No key; find a table by comparing participant rows.** Rejected: not
  race-safe without a lock protocol.
- **Colour columns kept on `games` beside the participants.** Rejected: two
  sources of truth for who is White.
- **Wire `canInvite` into `POST /series`.** Rejected under `D046`.

### Consequences

- `ARCHITECTURE` §16, §18 and §27 describe tables, seats and the removed pair
  columns.
- The one-active-series index is rebuilt on `table_id` as
  `game_series_one_active_per_table`. That is the index `M19.4` drops; its
  criteria name the old `game_series_one_active_per_pair`.
- If a per-user approval setting (`D049`) or any server-side invite gate is ever
  wanted, it is a new decision superseding `D046`, not an extension of this one.

---

## D065 — Play Answers `409` With an Offer When the Pair Already Has a Series, and the Table Lock Replaces the Unique Index

**Date:** 2026-09-16

**Status:** Superseded by `D095` (2026-10-14).

**Relates to:** `D011` (superseded by `D053`), `D021`, `D046`, `D053`, `D064`,
`M16.4`, `M19.4`, `ARCHITECTURE` §16, `PRODUCT` *Starting a Game*

**Scope:** How `D053`'s "Play offers opening it or starting another" is carried by
the API, and what keeps a double tap from starting two series once the index is
gone. Chess only; no layout decision (`M20.1`).

### Decision

- **`POST /series` (body: a username) never silently reuses a series.**
  - The pair has no active series: a series and its first game are started, and
    the answer is `201` with the `SeriesSummary`, exactly as before.
  - The pair has one or more: **nothing is started**, and the answer is `409
    Conflict` with a `SeriesOffer { existing: [SeriesSummary] }`, newest first.
    This is the offer. The `200` "opened the existing one" answer is gone.
- **`POST /series?another=true`** is the player's answer "start another". It
  always starts a new series with its first game and answers `201`.
- **The offer's "Open"** needs no request. The app opens the newest offered
  series' current game with the ordinary `GET /games/{gameId}`.
- **A double tap still starts one series.** `V6` drops the partial unique index
  that used to settle it. Instead, `SeriesService.play` locks the pair's `tables`
  row (`SELECT … FOR UPDATE`) before asking whether an active series exists, and
  creates the series and its first game in that same transaction. A concurrent
  second tap waits, sees the first's series, and is offered it.
- **"Start another" is not deduplicated.** It is an explicit choice made from the
  offer, and the app keeps the offer up and disabled while that request runs. A
  direct caller who sends it twice gets two series, which is what they asked for.
- **The app** shows one dialog for the offer, whichever screen Play was tapped on:
  "Open" or "Start another", and dismissing it changes nothing.

### Rationale

`409` is the honest status: the request as sent ("play this friend") conflicts
with state the player has not yet decided about, and the body carries exactly
what they need to decide. A `200` carrying either a series or an offer would make
every client branch on the body shape. A separate "does this pair have a
series?" read would reopen the race it is meant to settle.

The lock is what the index was really doing for `M16.4`'s "both players tap Play
at once" case. With parallel series allowed, only a lock can still turn two
simultaneous "is there one?" questions into one series. Locking the table row
keeps it narrow: unrelated pairs never contend. The test
`simultaneousOpensProduceExactlyOneActiveSeries` fails when that lock is removed.
This was checked, and eight racing opens then create two series.

### Alternatives Considered

- **Keep `POST /series` reusing, and add `another` alongside it.** Rejected: that
  is the silent reuse `D053` removed.
- **An idempotency key for "start another".** Not needed yet. The choice is
  deliberate and made from a disabled-while-busy dialog.
- **A unique index on "series created within N seconds".** Rejected: a time
  window is not a rule.

### Consequences

- `V6__parallel_series.sql` drops `game_series_one_active_per_table`.
  `game_series.close_after_current_game` is dropped by `M19.5`, together with the
  code that still reads it.
- Older app builds, including the beta APK, read a `409` from Play as a refusal
  and show its body. They cannot start a second series, and they can still open
  the existing game from the dashboard. That limit is acceptable, because the beta
  must be rebuilt before it is handed out again anyway.
- `GameSeriesRepository.openOrCreate` stays as a storage primitive ("newest
  active or new", under the same lock), for fixtures. The product path is
  `SeriesService.play`.

---

## D066 — Seat Rotation Is Kept per Series, and at Two Seats a Cycle Boundary Carries the Rotation On

**Date:** 2026-09-16

**Status:** Accepted

**Relates to:** `D014`, `D050`, `D051`, `D053`, `M19.6`, `ARCHITECTURE` §25, §27

**Scope:** How `D050` is implemented. It resolves two points `D050` left open or
that later decisions made ambiguous. Chess behaviour is unchanged.

### Decision

- **The rotation state is persisted per series, not per table.** `M19.6`'s
  criteria say "per-table persistence". But a table may hold several active series
  at once (`D053`, implemented in `M19.4`). A table-wide cycle would interleave
  their games. A rematch in one series could then keep the previous game's colours,
  because a game of the other series had advanced the shared cycle. That breaks
  `D014` within a series. `game_series.seat_rotation` holds the cycle length, the
  current base order, the game reached in the cycle, and the previous cycle's base
  order. For a table with one series, this is the per-table state the criterion
  describes.
- **When no base order is left to draw, the rotation carries on.** `D050` says the
  cycle-boundary exclusion is "vacuous" at N = 2 and that the mechanism "reduces to
  per-game alternation". Read literally, "draw the next base order at random from
  those not excluded" would let game 3 repeat game 2's colours half the time,
  whichever way "vacuous" is taken. So when the candidate set is empty (N = 2, and
  N = 1), the next cycle keeps the finished cycle's base order. The rotation then
  continues unbroken, and chess alternates every game across cycle boundaries.
  N ≥ 3 is exactly as `D050` states.
- **Base orders are drawn from an enumerated candidate list.** A base order is one
  uniform draw (`Random.nextInt`) from the enumerated permutations that are not
  rotations of the previous base order. There is no retry loop. At the four seats
  `D048` foresees, that is 24 orders.
- **The enemy is outside the function.** `SeatRotation` rotates the participants it
  is given. `turnOrder(cycle, finalTurn)` appends the participants who always move
  last, and refuses one who also rotates. Deciding who is which by kind is `M19.7`'s
  (`D051`).
- **Series from before `V8`** have no stored rotation. Their next rematch starts a
  cycle whose base order is the finished game's seat order. This reproduces
  `D014`'s reversal, so no backfill is needed.

### Rationale

`D050` was written for "a table", in the same interview that allowed parallel
series (`D053`). When a table had one series at a time, the two could not diverge.
Now that they can, `D014`'s promise ("rematch colours alternate") can hold only
where a rematch comes from, and that is a series.

At N = 2, carrying the rotation on is the only reading of "vacuous" under which
`D050` reduces to `D014`, and `D050` says in so many words that it does.

### Alternatives Considered

- **Per-table state, as the criterion reads.** Rejected: interleaved parallel
  series break `D014`.
- **Re-draw at every N = 2 boundary.** Rejected: that is not alternation.
- **Shuffle and reject rotations of the previous order.** Rejected: it is
  unbounded under a scripted `Random`, and it is less direct than enumerating.

### Consequences

- `V8__seat_rotation.sql` adds `game_series.seat_rotation` (`jsonb`, nullable).
- `SeriesService` takes every game's seat order from the rotation. The first game's
  draw is the coin toss for White. Test coins script `nextInt` alongside
  `nextBoolean`: heads draws the first candidate, and tails the last.
- `SeatRotationTest` is `D050`'s required property test over N ∈ {2, 3, 4}. With
  the exclusion disabled, four of its tests fail.

---

## D067 — Participant Kinds Are Named for What the Platform Does With Them: `USER`, `COMPUTER`, `SCRIPTED`

**Date:** 2026-09-16

**Status:** Accepted

**Relates to:** `D044`, `D050`, `D051`, `D063`, `D064`, `M19.7`, `ARCHITECTURE` §18,
§27

**Scope:** How `D051`'s non-user participant is represented. Adds no game type and
no rules, and takes no `M20.1` decision.

### Decision

- **Three kinds, named by platform behaviour rather than by the deck-builder's
  characters:**

  - `USER` is a person with a `users` row, and rotates.
  - `COMPUTER` is not a person, plays a seat as a person would, and rotates. This
    is `D051`'s future AI player.
  - `SCRIPTED` is not a person, never rotates, and always takes the final turn.
    This is `D051`'s Enemy Lord.

  Rotation is the only thing the platform knows about a kind
  (`ParticipantKind.rotates`). Everything else these participants do belongs to a
  game type's rules, and none exist yet.

- **A non-user participant is a row in `non_user_participants`.** The row holds an
  id, a kind, and `state jsonb`. The platform stores that document and never reads
  it. That is `D051`'s "persistent per-instance state" without inventing its shape.

- **A seat names exactly one reference, and the database checks it.** A seat's
  `user_id` is set if and only if its kind is `USER`, and its
  `non_user_participant_id` is set if and only if it is not. A composite reference
  `(non_user_participant_id, kind) → non_user_participants (id, kind)` stops a seat
  from claiming a kind its participant does not have. Nobody, person or not, takes
  two seats at a table or in a game.

- **In Kotlin, a seat is a `Participant(kind, ref)`.** `userId` is non-null only for
  a person. Anything person-shaped reads `userIds` and never sees anyone else: the
  dashboard's and history's opponent, realtime recipients, and chess's
  White/Black. Seat rotation filters on kind (`rotating()`, `finalTurn()`) before
  and after `SeatRotation` (`D050`).

- **The canonical set key stays `KIND:ref`** (`D064`), and stored rotations now
  store `KIND:ref` too. A bare id still reads as a user.

### Rationale

`D051` names two characters from a game that does not exist yet. Naming kinds
after them (`ENEMY_LORD`, `AI_PLAYER`) would put deck-builder vocabulary into the
chess-level participant type, which `D051` itself forbids, and would amount to
registering deck-builder concepts before `M20.1` (`D063`). What the platform
actually needs to tell apart is who is a person and who rotates. The names say
that, and a game type can seat its own characters as one of them.

### Alternatives Considered

- **A `rotates` boolean instead of a kind.** Rejected: `D051` requires
  discrimination by kind, and "is it a person" is a second axis.
- **Kind columns without the composite reference.** Rejected: the kind would then
  be recorded twice, with nothing keeping the two copies equal.
- **Typed state per kind.** Rejected until a ruleset defines one (`D044`).

### Consequences

- `V9__non_user_participants.sql`, `NonUserParticipantRepository`, and
  `Participant` / `ParticipantKind`.
- `SeriesService` seats scripted participants last and rotates the rest. Chess
  never seats one: its tables are two users.

---

## D068 — Leaving a Series Ends It at Once and Leaves Its Current Game to Be Finished

**Date:** 2026-09-16

**Status:** Superseded in part by `D095` (2026-10-14). Leaving now ends the
current game; the participant-only, idempotent route remains.

**Relates to:** `D004`, `D012`, `D015`, `D022`, `D049`, `D052`, `D053`, `M19.8`, `M20.2`,
`ARCHITECTURE` §16, §17

**Scope:** How `D052`'s explicit series exit works with chess as the only ruleset. N ≥ 3
resignation and the continue prompts are `M20.2` and are not decided here. *Moved
2026-09-26 (`D082`):* they are now `F37` in `docs/FUTURE.md`.

### Decision

- **Leaving closes the series immediately, and touches no game.** `POST
  /series/{seriesId}/leave` closes the series under its row lock and records a `SeriesLeft`
  audit event naming who left. The series' current game — under way, or a rematch nobody has
  moved in yet — is left exactly as it is and can be played to its end. It is the last game:
  a game ending in a series that is no longer active gets no rematch (`D015`'s existing
  rule).
- **Leaving is available at any time, not only when no game is under way.** Automatic
  rematches (`D015`) mean an active series always has a current game, so "between games"
  (`D052`) never occurs as a state with no game. `D052`'s other clause, "does not disturb a
  game already in progress", is what leaving honours instead.
- **The last game stays reachable.** The dashboard lists a closed series while its current
  game is unfinished, marked `seriesActive: false`, and drops it once that game ends. The
  game view carries the same `seriesActive` flag. Without this, leaving would hide a game in
  progress from both players, which disturbs it.
- **Leaving is idempotent and participant-only.** Leaving a series that has already ended
  answers `200` with the ended series and writes nothing. A series the caller is not in
  answers `404`, as a group does (`D049`).
- **The other player is told.** When a leave ends the series, both players' connections get
  `game-updated` for the last game, so their dashboards reload (`D022`). A repeat announces
  nothing.
- **Resigning is unchanged and is not leaving.** At N = 2 a resignation ends the game, and an
  active series carries on to its rematch.

### Rationale

Closing at once, rather than marking the series to close after its game (the removed `D013`
mechanism), keeps one lifecycle: a series is `ACTIVE` or `CLOSED`, and the existing
"no rematch for a closed series" rule already produces "this is the last game". A mark
would have needed a third state and a second place where a series ends.

A leave and a game-ending move take the same series row lock, so they happen in one order
or the other. Either no rematch starts, or the rematch already started becomes the last
game. A closed series never points at a game other than its newest.

### Alternatives Considered

- **Refuse to leave while a game is in progress.** Rejected: automatic rematches mean there
  is always one, so nobody could ever leave.
- **Abandon or delete an unstarted rematch on leaving.** Rejected: it adds a game outcome
  that does not exist (`D012` keeps games), and the game is harmless to leave. Either
  player can resign it.
- **Keep the dashboard to active series only.** Rejected: the game in progress would vanish
  from both dashboards.

### Consequences

- `server`: `SeriesService.leave`, `POST /series/{seriesId}/leave`, `seriesActive` on
  `GameView` and `DashboardEntry`, and the dashboard query including a closed series with an
  unfinished game. `DashboardTest.aClosedSeriesDropsOffTheDashboard` was corrected to this
  rule, with the reason in the test.
- Android: "Leave series" on the game screen, asked about first. The dashboard marks the
  last game, and the friends list offers Play for a friend whose series was left.
- No migration. `game_series` already has `status` and `closed_at`.

---

## D069 — State Leaves the Server Only Through a Per-Viewer Projection, Built as an Allowlist

**Date:** 2026-09-16

**Status:** Accepted

**Amended 2026-10-15 by `D101`:** raw undo snapshots and persistence rows still
never leave the server. A ruleset may expose a purpose-built, field-by-field
position view derived from a recorded snapshot when that view passes the same
visibility rules; completed chess review does so.

**Amended 2026-12-30 by `D123`:** for chess only, and among trusted players, a realtime message to a
player may carry that player's own projection. The rule below that realtime messages carry no state
stands for every other ruleset until its own design decides otherwise.

**Relates to:** `D004`, `D022`, `D051`, `D054`, `D056`, `D061`, `D062`, `M19.10`,
[`docs/GAME-STATE-VISIBILITY.md`](GAME-STATE-VISIBILITY.md) (findings 1–3, 6, 7)

**Scope:** Every ruleset's game-state payloads. Chess already satisfies it, and no code
changes. Where a ruleset's projection code lives is `M20.1`. *Since decided 2026-09-26
(`D082`):* projection semantics are pure behaviour in each rules module, and the server
makes sure only the right projection is serialized to each viewer.

### Decision

- **Every payload carrying game state is a per-viewer projection of canonical state.** That
  includes the state attached to a refused command, which is projected exactly like a read.
  `GameView.of` is chess's projection. It projects perspective only, which is correct for a
  complete-information game. A hidden-information ruleset has its own projection that also
  decides visibility.
- **A projection is an allowlist.** Response types are built field by field from canonical
  state. No route serializes a stored state document, with or without fields removed. A
  field added to storage reaches no client until a projection is changed to carry it.
- **Never projected raw, in any ruleset:** deck order (a deck is a count), the identity of any
  card whose position the viewer does not know (absent or anonymous, never a flagged
  identity), the seed and any counter, undo snapshot or `position_before` persistence
  documents (`D061`), raw `game_events` rows (`D056`), and
  `non_user_participants.state`. An undo or review answers with a purpose-built
  allowlisted projection of a recorded position, never the stored document itself
  (`D101`). The seed and counter are also kept out of log lines.
- **Realtime messages carry no state**, only identity and version (`D022`), so they never
  need projecting.
- **Visibility is decided by the viewer's role**, not by a seat index or a colour, and the
  number of viewers is not capped. A spectator, when spectators exist, sees at most what no
  seat hides.
- **Validated by payload-shape tests.** Each game-state route has a test asserting the exact
  key set of its JSON. Each hidden zone, when it exists, has a two-viewer test that searches
  the other viewer's raw response text, and the attached refusal state, for any identity from
  that zone.

### Rationale

Chess needs no visibility projection, so the risk is building the first hidden-information
ruleset on habits that were only safe because nothing was secret. The allowlist is the
existing property that makes the current code safe, stated so it survives: a denylist fails
open when storage gains a field. The refusal path and undo are listed because they are the
two places a second, unprojected copy of state is easiest to add.

Deck order and the seed come first because they leak the rest of the game, not one turn.

### Alternatives Considered

- **Send full state and let the client hide what it should not show.** Rejected, as `D054`
  already did: not a boundary against a decompiled client or inspected traffic.
- **Project by removing hidden fields from the stored document.** Rejected: fails open.
- **Give spectators an omniscient view.** Not decided for a future product, and rejected as
  the default: it turns any spectator into a channel for a player.

### Consequences

- [`docs/GAME-STATE-VISIBILITY.md`](GAME-STATE-VISIBILITY.md) holds the audit and the projection checklist. `PLATFORM-REVIEW.md`'s
  checklist points there.
- No code changes for chess. The two-viewer and seed tests have nothing to exercise until a
  hidden zone exists, and they are written with the first ruleset that has one.

---

## D070 — A Game Payload's Identity Is `(gameId, version, viewer)`, and Version Orders State Without Naming a Payload

**Date:** 2026-09-16

**Status:** Accepted

**Relates to:** `D021`, `D022`, `D059`, `D069`, `M19.10`,
[`docs/GAME-STATE-VISIBILITY.md`](GAME-STATE-VISIBILITY.md) (findings 4–5)

**Amended 2026-12-30 by `D123`:** a chess `game-updated` message may also carry the game. Its
identity and version still say only that the game changed; the game in it is a payload, identified by
`(gameId, version, viewer)`, and is sent to that viewer alone.

**Scope:** Anything that identifies, caches, deduplicates, or marks as seen a game payload.
No current code changes.

### Decision

- **`(gameId, version)` identifies a canonical state, not a payload.** Once projection is
  per viewer, a payload is identified by `(gameId, version, viewer)`.
- **`version` keeps its meaning:** the count of accepted mutations of one game, the command
  guard (`D021`), and the order in which one viewer's payloads are installed.
- **A client may order by version within one viewer's payloads.** `D059`'s forwards-only
  rule stands. A client that could hold payloads for more than one viewer — a spectator
  changing seats, or accounts sharing a device — puts the viewer in the comparison.
- **Every cache, dedup, or "seen this update" record of a payload keys on the viewer.** That
  covers any server-side view cache, any HTTP cache in front of the server (whose key must
  vary by the authenticated viewer), and any client persistence. Unread markers and
  notifications key on `(gameId, version, userId)`.
- **Realtime messages stay `(gameId, version)`.** They carry no state (`D069`), and "this
  game changed" is the same fact for every viewer. Deduplicating those messages by
  `(gameId, version)` stays safe.

### Rationale

The version is shared by every viewer because it describes canonical state, and it is the
right key for everything about canonical state. It stops being a sufficient key only for
things that hold a *projection*. Nothing in the code caches or deduplicates a projection
today, so the decision is cheap now and expensive to discover later — a cache keyed on
`(gameId, version)` would serve one player's hand to another with no error anywhere.

### Alternatives Considered

- **A per-viewer version.** Rejected: it duplicates the canonical count and breaks the single
  command guard.
- **A content hash of the payload as its identity.** Rejected: a derived identity with no
  ordering, when `(gameId, version, viewer)` already identifies and orders it.
- **Leave it until caching is added.** Rejected: the rule belongs where it will be read
  before the cache is written.

### Consequences

- No client or server change for chess: the app holds one viewer's payloads and caches none.
- [`docs/GAME-STATE-VISIBILITY.md`](GAME-STATE-VISIBILITY.md) records where each existing use of the version stands.

---

## D071 — An "All Users" Page Lists Every User, as a Temporary Testing Aid

**Date:** 2026-09-23

**Status:** Accepted. Amended the same day by `M17.6`: the page first listed only people
the caller could add, and now lists friends too, below everyone else. Amended again the
same day by the project owner: the page is part of the MVP, and removing or restricting
it is parked post-MVP work (`F12` in `docs/FUTURE.md`, `D072`) with no deadline. It
was "before the app has real users".

**Relates to:** `D008`, `D009`, `D010`, `D069`, `M17.5`, `M17.6`

### Decision

- **`GET /users` lists every user**, to any signed-in caller: everyone with a username
  except the caller. People the caller could add come first, then the caller's
  friends, marked as friends and with nothing to tap. The Friends screen reaches it
  through a "Browse all users" button, on a page of its own. It lists friends because
  a page called "All users" that leaves them out reads as incomplete (`M17.6`).
- **It is a testing aid, decided by the project owner.** Nobody but testers uses the
  app, and a fresh anonymous account on every install makes typing exact names the
  slowest part of testing. Letting every signed-in user see every username is
  acceptable on those terms. It is a product decision, not an open security question.
- **Always on.** No on/off switch, no config flag, and no admin role.
- **Part of the MVP. Removing it, or restricting it to admins, is post-MVP.** It is
  parked as `F12` in `docs/FUTURE.md` with no deadline, and the choice between
  removing and restricting is the project owner's. Restricting it means a
  permission check in the route and a field in `/me` that tells the app whether to
  show the button. Both are added then, not now.
- **Adding goes through the existing add.** The page calls the same `POST /friends`
  and the same view-model logic as adding by exact name, so it adds no second way to
  become friends. Exact-name lookup (`D009`) stays the product's way to find someone.
- **As little as the page needs.** Each entry is a user id, a username, and whether
  they are a friend, and nothing more (`D069`). Each group is ordered by most recently
  seen (`last_seen_at`, `D010`) so that accounts abandoned by a reinstall, whose names
  stay reserved (`D008`), sink. The time itself is not sent. The list is capped at 200,
  filled with people to add before friends, with no paging.

### Rationale

The need is getting test accounts friended quickly from the phone. A page of its own,
rather than a section inside Friends, keeps it removable by deleting it, without
editing screens that stay. A switch would guard against nothing the project has yet,
and deleting the route turns it off for every installed APK at once. An old APK then
gets a "not available" message on that page, and nothing else changes.

`last_seen_at` rather than `last_action_at` (`D060`): any request moves it, so a new
test account that has not played yet still counts as active.

### Alternatives Considered

- **A section inside the Friends screen.** Rejected: removing it would mean editing
  the Friends screen's state and layout, which are staying.
- **A debug-build-only screen.** Rejected: the beta APK is a release build (`M17.1`),
  so it would never reach the phones testing is done on, and the server route would
  still need its own guard.
- **Type-ahead search in the lookup box.** Rejected for this purpose: it changes a flow
  that stays and does not show everyone at once. It is the likely successor if finding
  friends needs help once the page is gone.
- **A server switch, off by default.** Rejected for now: it solves problems the
  project does not have, and it can be added in an hour if an APK reaches people
  outside testing before this page's future is decided.

### Consequences

- `M17.5`'s completion note lists every place removing the page touches.
- `PRODUCT.md`'s Friends section and `ARCHITECTURE.md` §15 describe it as part of
  the MVP, with removing or restricting it parked as `F12` in `docs/FUTURE.md`.

---

## D072 — Non-MVP Work Lives in `docs/FUTURE.md`, and the Backlog Holds Only Scheduled Work

**Date:** 2026-09-23

**Status:** Accepted

**Relates to:** `D062`, `D071`, `docs/MVP.md`, `docs/FUTURE.md`, `docs/BACKLOG.md`

**Scope:** Where work outside the MVP is recorded. It moves no item into or out of
the MVP.

### Decision

- **`docs/BACKLOG.md` holds only scheduled work.** No parked, post-MVP or
  "someday" task is kept there, not even as `BLOCKED`.
- **Non-MVP work lives in `docs/FUTURE.md`.** Each item has a stable `F` number
  that is never reused, its source, the decisions still open for the project
  owner, its dependencies, its value to players, and a rough effort.
- **An item enters the backlog only when the project owner schedules it.** It then
  becomes an ordinary backlog task and is removed from `FUTURE.md`. The autonomous
  loop never selects work from `FUTURE.md`.
- **`docs/MVP.md` stays the binding list of what is non-MVP.** `FUTURE.md` is
  nonbinding and carries no precedence (`D062`). The two hold exactly the same
  items, under the same `F` numbers, and a change to one is made to the other in
  the same change. Where they differ, `MVP.md` governs.
- `D071`'s parked task, which briefly sat in a parked section at the end of the
  backlog, is `F12`.

### Rationale

The project owner does not want post-MVP items in the backlog. The backlog is what
the autonomous loop reads, so anything in it is one status change away from being
built. A separate document keeps "not now" visibly apart from "next", while still
recording what is known about each item so it is not rediscovered when it is
scheduled.

Keeping `MVP.md` binding keeps scope where the precedence order already puts it.
`FUTURE.md` only adds detail, so it can be edited freely without changing scope.

### Alternatives Considered

- **A backlog section of `BLOCKED` tasks.** Tried first, for `F12`. Rejected by the
  project owner: parked work does not belong in the list of scheduled work, and
  `BLOCKED` already means "scheduled but waiting".
- **GitHub Issues with a `post-mvp` label.** Rejected: it would sit apart from the
  decisions it cites, and a session would need extra tools to read it.
- **Notion.** Rejected for the same reasons.

### Consequences

- `docs/FUTURE.md` exists and is listed in `CLAUDE.md` as nonbinding reading for
  triaging or scheduling non-MVP work.
- `MVP.md`'s *Explicitly Not Required for MVP* is a list of names with their `F`
  numbers.
- The parked section is removed from `docs/BACKLOG.md`. `D071`, `PRODUCT.md`,
  `ARCHITECTURE.md` §15, `M17.5` and `MVP.md` now refer to `F12`.

---

## D073 — The Game Screen Fits the Window It Is Given: Two Panes When It Is Wide, a Board Sized to Fit

**Date:** 2026-09-23

**Status:** Accepted

**Relates to:** `D041`, `M17.7`, `docs/PRODUCT.md` *Game Screen*, `docs/DEVELOPMENT.md`

**Superseded in part 2026-09-29 by `D084`:** only local-game lifetime and
persistence. "A local game in progress survives rotation, and only rotation" no
longer holds: local games are saved on the device and resumable (`M21.2`). The
layout rules are unchanged.

**Amended 2026-10-18 by `D105`:** only the scrolling-container rules change when
`M23.2` is built. The move history gets its own bounded scroll while the board,
status and actions stay outside it. Board sizing, square floors, orientation and
one-pane/two-pane selection remain unchanged.

### Decision

- **Landscape is supported.** The game screens (the local game and the online game,
  including a finished game opened from history) fit whatever window they are given. The
  layout is decided from that window's size after system insets, never from the device's
  orientation. One pure function decides it, `GameLayoutSpec.forWindow(width, height)`,
  and `GameLayout` draws it for both screens.
- **Two panes** when the window is at least as wide as it is tall, a board of at least
  352 dp fits its height, and a 280 dp panel fits beside it. The board is on the left:
  `min(height, width − 280 dp, 640 dp)`, with no vertical padding. The panel is on the
  right and scrolls on its own. It holds Back, then the status and controls, then the
  move list. The board never moves.
- **One column** otherwise: Back as a compact row, the board, the status and controls,
  then the move list, which scrolls on its own. The board is `min(width − 2 × 16 dp,
  height − 160 dp)`: 160 dp is kept for Back, the status line and one row of buttons at
  font scale 1.0. The board and the controls stay put however long the history grows.
  Controls that do not fit their space scroll within it rather than being cut off.
- **The square floor is 48 dp in one column and 44 dp in two panes.** A 48 dp square is
  the touch-target standard, so a one-column board is at least 384 dp. Two panes accept
  44 dp squares (a 352 dp board) because a phone in landscape is not tall enough for
  48: a stock Pixel 7 has 411.4 dp, less the 28 dp landscape status bar, which leaves at
  most 383.4 dp with 3-button navigation. Gesture navigation's bottom bar leaves less.
  The project owner chose smaller squares over scrolling the board. Where two panes
  would give squares under 48 dp but one column fits a 384 dp board without scrolling,
  one column is used.
- **Two exceptions to the floor, both in one column:**
  - **Narrow:** when the width cannot hold 384 dp plus margins, the margins go. When it
    cannot hold 384 dp at all, the board is as wide as the window and its squares are
    smaller. Nothing scrolls sideways.
  - **Short:** when neither mode fits a full-size board, the board stays at 384 dp (or
    the width, if narrower) and the whole game screen scrolls. This is the only case in
    which the board may be taller than the visible window. Every square and every
    control can be scrolled to.
- **The game screens have no shared top row.** Each draws its own Back with a 48 dp
  touch target: first in the panel with two panes, a compact row above the board in one
  column, and in the loading and failed states too. The dashboard, friends, history and
  "All users" keep the top row.
- **The board is sized by its caller and clipped to that size.** Piece glyphs are sized
  in dp, so the system font scale does not change them. The rest of the text still
  follows the font scale.
- **A local game in progress survives rotation, and only rotation.** It is held in
  `ChessAppViewModel`, not saved: a new process starts without it. Opening the local
  game starts a new one, and leaving it with Back ends it, as before.
- **The layout's UI tests are instrumented, run on a device, and not run by CI.**
  `GameLayoutSpec` is tested on the JVM by `./gradlew build`. `docs/DEVELOPMENT.md`
  says how to run the device tests.

### Rationale

The board sized itself from the width alone, so in landscape it could never fit the
height. On a Pixel 7 the local game drew a 2085×2085 px board in a 2086×839 px slot,
with three ranks off-screen. The online game scrolled the whole page, so a player
scrolled to see the board and again to reach the controls.

Deciding from the window rather than the orientation covers split screen, foldables and
tablets with the same rule, and it is a pure function that can be tested on the JVM.
Two panes use a landscape window's width for what a phone's height cannot hold.

Measured on the project owner's Pixel 7 (density 356, 3-button navigation): in landscape
the display cutout takes 136 px on the left, the navigation bar 107 px (48 dp) on the
right, and the status bar 62 px (28 dp) at the top, which leaves 969×457 dp. That gets
two panes with a 457 dp board (57 dp squares). The framework's
`status_bar_height_landscape` is 28 dp, which gives the 383.4 dp figure above for a
stock Pixel 7 at density 420.

Holding the local game in the view model is the smallest change that survives a
rotation. Saving it for process death was not asked for: a pass-and-play game is played
with the phone in hand.

Instrumented tests because the layout needs real measurement: Robolectric was ruled out,
and CI has no device. Forcing each window with `DeviceConfigurationOverride` lets one
device cover every size and font scale.

### Alternatives Considered

- **Lock the app to portrait.** Rejected: Android 16 ignores an orientation lock on
  displays at least 600 dp wide for apps targeting API 36 or later, so tablets and
  foldables would still rotate. It would also not help split screen.
- **One column with the board capped at the window's height.** Rejected: in landscape
  that leaves a small board with a wide empty margin and the controls below the fold.
- **Keep 48 dp squares in two panes.** Rejected by the project owner: a stock Pixel 7
  and most phones in landscape would then get the scrolling fallback.
- **Hide the status bar in landscape.** Rejected: a product change for a gain of 28 dp,
  and phones about 360 dp wide would still scroll.

### Consequences

- `ChessBoard` takes a `side`. `GameLayout.kt` holds `GameLayoutSpec`, `GameLayout` and
  `GameBackButton`.
- `ShellChromeContent.hasChrome` is false for the local and online game screens.
- `LocalGameScreen` has a stateless form, used by the app with `ChessAppViewModel`'s
  `localGame`. A stateful form keeps the old signature for previews and screen tests.
- `docs/PRODUCT.md` *Game Screen* describes both layouts. `docs/DEVELOPMENT.md` says how
  to run the device tests and check rotation by hand.
- The instrumented tests need Espresso 3.6.1 or later on Android 16. The catalog has
  Espresso 3.7.0 and `androidx.test.ext:junit` 1.3.0.

---

## D074 — Every HTTP Request Has an Overall Time Limit

**Date:** 2026-09-24

**Status:** Accepted

**Relates to:** `D021`, `D037`, `M16.6`, `M17.8`

### Decision

- **The app's HTTP client gives every request 30 s**, from sending it to having
  the whole reply (`httpRequestTimeout`, through Ktor's `HttpTimeout`). A request
  that runs out fails as a transport failure (`HttpRequestTimeoutException`, an
  `IOException`).
- **Its failure is handled like any other transport failure.** Startup and
  canonical reloads wait through it under `D037`'s deadline. A command reports it
  and is not retried (`D021`, `D037`).
- **The realtime WebSocket is exempt.** Ktor does not apply the request timeout to
  WebSocket requests. The socket's liveness stays the ping interval's job
  (`M16.6`).
- **`D037`'s deadline stays 150 s and stays a limit on retrying.** It is checked
  between attempts and never interrupts one. The worst case before startup reports
  a failure is therefore the deadline plus one attempt, not unbounded.

### Rationale

`M17.7`'s device verification found startup on *"Waking the server…"* for more
than three minutes while the server was up, and "Try again" worked at once. The
deadline was never reached because the attempt in flight never ended. OkHttp's
defaults limit only the TCP connect and the gap between two reads, ten seconds
each. Nothing limited DNS, waiting for a connection, or a reply that arrives a few
bytes at a time, and the app set no overall limit. `StalledRequestTest` shows the
real client waiting forever on a reply that sends a byte every 200 ms.

The limit goes on the transport rather than in `withServerWake` for two reasons.
It also bounds commands, which never go through the wake loop and could hang the
same way. And a coroutine timeout inside the loop would run on the test
dispatcher's virtual clock. `MockEngine` answers on `Dispatchers.IO`, and
`runTest` skips ahead to the next timed event whenever its own dispatcher is idle,
so the timeout could fire while a request was still being answered. Model tests
would see spurious timeouts.

30 s is three times OkHttp's read timeout. A request still making ordinary
progress finishes well inside it, so it catches only stalls.

### Alternatives Considered

- **OkHttp's `callTimeout` in the engine configuration.** Same effect for HTTP,
  but it is OkHttp's alone, so no `MockEngine` test could exercise it, and whether
  it touches the WebSocket would depend on OkHttp internals. Ktor's plugin works
  with any engine and exempts WebSockets explicitly.
- **A per-attempt timeout in `withServerWake`.** Rejected for the virtual-clock
  reason above, and because it leaves commands unbounded.
- **Shortening the backoff cap.** Not the cause. The cap is 8 s, so a server that
  has woken is noticed within 8 s plus one request.

### Consequences

- `installAppPlugins` in `ChessAppDependencies.kt` holds the plugins the real
  client uses. Tests that need the real limit put it in front of a `MockEngine`.
- A move whose request stalls now fails after 30 s with the ordinary
  transport-failure message and canonical state, where before it could wait
  indefinitely.
- Cutting off a sign-up or a refresh whose reply is on its way loses that reply,
  as a dropped connection, OkHttp's read timeout, or a "Try again" tap already
  could. For a sign-up that leaves an orphaned anonymous user the device never
  saw. For a refresh it leaves a rotated token the device never received. The
  limit adds one more way to lose a reply, and only after 30 s.

---

## D075 — Coming Back to the App Reloads the Screen and Replaces the Socket

**Date:** 2026-09-23

**Status:** Accepted

**Relates to:** `D022`, `D037`, `D042`, `M16.1`, `M16.6`, `M17.10`

### Decision

- **When the player comes back to the app, what is on screen is reloaded over
  HTTPS at once.** "Coming back" means the activity starts after a stop that was
  not a configuration change: Home, another app, or the screen turning off. The
  reload is the same one a `connected` greeting triggers (`M16.1`), so it waits
  through a sleeping server (`D037`).
- **The realtime socket is replaced, not trusted.** The loop is cancelled, which
  closes the old connection, and started again. The new socket's greeting then
  reloads once more, which costs one read (`D022`).
- **A start that is not a return does nothing.** The activity's first start and
  the start after a rotation have no stop before them that the model hears about,
  so they reload nothing and keep the socket.
- **Nothing happens before startup is `Ready`.** Startup loads the screen and
  opens the socket itself.
- **The ping stays as it is (`D042`).** It still bounds staleness for an app that
  stays in front of the player. This decision covers only the return.

### Rationale

`M17.10`'s two-device check found the Pixel 7 (Android 16) showing the position
it left for about 35 s after coming back from Home, with "Undo" offered for a
move the opponent had already answered. There was no close frame, no process
death, and no freezer event. The socket looked open and carried nothing. Only
the next ping noticed, after up to one ping period, and then the 3 s reconnect
pause ran. The Kindle Fire (Android 5.1) kept its socket and caught up at once.

The stale window was safe: tapping the stale Undo was refused on its version
(`D021`) and the screen corrected itself. But a player who comes back to check
whether it is their move is exactly the player the stale screen misleads.

Reloading does not depend on the new socket connecting. A sleeping server would
hold the greeting back for as long as the wake takes, and the reload already
knows how to wait through a wake.

### Alternatives Considered

- **A shorter ping interval.** It would shorten the window everywhere, at the
  cost of waking the radio more often for every open app. It still would not
  make a return immediate.
- **Reloading without replacing the socket.** The screen would be right, but
  the next move would still be missed until the ping noticed the dead socket.
- **`ProcessLifecycleOwner`.** It needs the `lifecycle-process` dependency, and
  its stop is delayed 700 ms. There is one activity, so the activity's own
  `onStart` and `onStop` say the same thing.

### Consequences

- Every return to the app costs one or two game or dashboard reads and a new
  socket. A socket that was still alive is replaced anyway.
- Turning the screen off and on counts as a return.

---

## D076 — Groups Are Part of the Chess MVP, and a Group Member Can Be Played Like a Friend

**Date:** 2026-09-23

**Status:** Accepted

**Supersedes in part:** `D049`'s scope ("Governs deck-builder / multi-participant
platform design") and `PRODUCT.md`'s statement that groups are "not part of chess".
`D049`'s rules for membership and eligibility are unchanged.

**Relates to:** `D009`, `D046`, `D049`, `D053`, `D064`, `D075`, `M19.2`, `M17.11`

### Decision

- **Groups are part of the MVP**, decided by the project owner. The app gets a
  Groups screen (`M17.11`). The server routes `M19.2` built are used as they are.
- **In chess, a group does what `D049` says a group does: it makes people
  playable.** A player can Play any other current member of a group they are in,
  whether or not the two are friends. Eligibility is transitive, as `D049` says:
  one friendship with whoever added them is enough.
- **Play from a group is the same Play as from Friends.** The same `POST /series`
  with a username, the same offer when the pair already has a series (`D053`), and
  the same game screen. The server does not check the relationship at series
  creation (`D046`, `D064`), so no server change is needed. The Groups screen is
  the invite UI that `D046` makes the gate.
- **Membership is `D049`'s, unchanged.** Any member creates a group, any member
  adds one of their own friends, membership is immediate, and anyone may leave.
  There is no owner, no rename, no delete, and no removing anyone else.
- **Groups are reached from the Friends screen**, through a "Groups" button, not
  from the dashboard's top row. The top row already holds Friends, History and the
  player's name, and a group is built from friends.
- **Groups stay out of the dashboard and the friends list.** A group member who is
  not a friend is not listed under Friends. A game with them appears on the
  dashboard like any other, under the opponent's name.
- **Leaving a group removes the Play button, not the games.** Series with its
  members carry on until a participant leaves the series (`D053`).
- **Group changes are not pushed.** A group screen reloads when it is opened and
  when the player comes back to the app (`D075`). Being added to a group is seen
  the next time Groups is opened.

### Rationale

The project owner wants groups in the MVP, not saved for the deck-builder. A group
whose members could not play each other would be an address book with no use in a
two-player game. Playing is the only thing chess has for a group to make possible,
and it is exactly the invite eligibility `D049` defined.

Reusing Play keeps one way to start a game. `D046` already accepts that the API
lets anyone open a series with anyone, so letting the app do it for group members
concedes nothing new.

### Alternatives Considered

- **Groups as named lists of friends only, with Play limited to friends.**
  Rejected: it contradicts `D049`'s transitive eligibility, which is the reason
  groups exist.
- **A dashboard section per group.** Rejected: `D049` keeps groups out of the
  dashboard, and the dashboard's job is whose turn it is.
- **A server-side eligibility check at series creation.** Rejected under `D046`
  and `D064`. `InviteEligibility.canInvite` stays the rule the invite UI follows.
- **A Groups button in the dashboard's top row.** Rejected for now: there is
  little room left on a narrow phone. It is easy to move later.

### Consequences

- `PRODUCT.md` has a *Groups* section. *Starting a Game* and *Removing a Friend*
  mention group members.
- `MVP.md` lists groups under *Required Capabilities*.
- `ARCHITECTURE.md` §15.1 describes the Groups screen as the invite UI and no
  longer says table creation will check eligibility.
- `D049`'s scope line points here.
- `M17.11` builds the screen.

---

## D077 — Request Connections Carry Statement, Idle-Transaction and Lock Limits; Migrations Get Their Own Connections

**Date:** 2026-09-24

**Status:** Accepted

**Relates to:** `D021`, `D035`, `M15.3`, `M17.12`

### Decision

- **Every pooled connection the server uses for requests has three limits:** a
  30 s statement timeout, a 60 s idle-in-transaction timeout, and a 10 s lock
  timeout. `ConnectionTimeouts` in `DatabaseConfig.kt` holds the values, and
  `DatabaseConfig.dataSource()` applies them.
- **They are set on the connection, not the role.** Hikari's `connectionInitSql`
  runs three `SET`s as each connection opens. The server connects as `postgres`,
  which is also the Supabase dashboard's role, so `ALTER ROLE` would limit the
  dashboard and everything else too. A `SET` lasts for the session, and through
  Supabase's session pooler a session is one client connection, so the limits
  hold for as long as Hikari keeps the connection.
- **Migrations run on connections of their own, with no limits.**
  `DatabaseConfig.migrationDataSource()` is a small pool (three connections,
  because Flyway holds more than one at once), opened for the migration and closed
  before the request pool opens. A migration may rightly run longer than any
  request. Turning a pooled connection's limits off for Flyway instead would send
  it back into the pool without them.
- **A request that hits a limit fails as an ordinary server error.** Nothing
  catches it: Ktor logs it at `ERROR` and answers `500`. Its transaction is rolled
  back, and commands are version-guarded (`D021`), so the player's retry is safe.

### Rationale

Before this, a request that hung inside a transaction held whatever it had locked,
a game row taken `FOR UPDATE` included, until the connection died. Every query the
server runs takes about a millisecond (the 2026-09-24 review), so the limits end
only what is stuck.

The lock limit is shorter than the statement limit because waiting on a lock is
the case that spreads: every command for that game queues behind the holder.

### Alternatives Considered

- **`ALTER ROLE postgres SET …`.** Rejected: it limits the dashboard, the SQL
  editor and Flyway along with the server.
- **The JDBC URL's `options` parameter.** Rejected: whether Supabase's pooler
  passes startup options through is not something the project has verified, and
  `connectionInitSql` works either way.
- **Flyway's `initSql` turning the limits off.** Rejected: it would run on a
  pooled connection and leave that connection without limits afterwards.

### Consequences

- `Databases.connectAndMigrate` takes the `DatabaseConfig`, not a `DataSource`.
- Tests that need a limit to fall due quickly pass a short `ConnectionTimeouts` to
  `DatabaseTestSupport.withMigratedDatabase`, which also resets the schema through
  a migration connection, as the server does.
- A migration that must not be cut short needs nothing special.

---

## D078 — Every Audit Event Names Who Caused It and Which Series It Belongs To

**Date:** 2026-09-24

**Status:** Accepted

**Relates to:** `D020`, `D051`, `D056`, `D067`, `M17.13`

### Decision

- **`game_events.actor_id` is the player whose request caused the event.** For
  `MoveMade`, `MoveUndone`, `DrawClaimed` and `PlayerResigned` that is the player
  who sent the command. `GameEnded` and `RematchCreated` happen in the same request
  as the command that ended the game (the final move, a draw claim, or the
  resignation), so they carry that player too. An automatic draw is ended by the
  move that caused it. `SeriesLeft` carries the player who left.
- **No event in chess lacks an actor.** Every event is written while a player's
  request is handled. `actor_id` stays nullable, for a caller that has no player,
  such as a test calling a repository directly.
- **Every event about a game records the game's series.** `GameRepository` reads
  `series_id` from the game row it is already writing. So
  `GameSeriesRepository.auditEvents(seriesId)` returns a whole series in order:
  its games' moves, undos, claims, resignations and endings, and its rematches and
  leave.
- **`SeriesLeft` keeps `userId` in its payload.** It now repeats `actor_id`.
  Removing it would change a record's shape for no reader's benefit, and events
  already written have it.
- **The actor is a user.** `actor_id` references `users`. A computer participant
  (`D051`, `D067`) acting in a later ruleset would need the column to name a
  non-user participant too; that belongs to `M20` and is not decided here.
  *Carried forward 2026-09-26 by `D082` (point 12):* the long-term actor is a
  participant. The schema change is required before any computer or scripted
  participant produces audited actions (`F7`, `F26`, `F29`), and it is not made
  now.

### Rationale

`actor_id` was created in `V1` and never written. Chess could work out who acted
from the seats, the version and the result, but `D056` derives the deck-builder's
player-facing history from this log ("Turn 3: Alice played Ironclad"). With three
or more players who acted cannot be worked out afterwards. The 2026-09-24 wipe had
just emptied the log, so nothing needed backfilling.

### Alternatives Considered

- **Leave `actor_id` empty and derive the actor when needed.** Rejected: it works
  only for two players.
- **Drop the column.** Rejected: `D056` needs it.
- **No actor on `GameEnded` and `RematchCreated`, as system events.** Rejected:
  both happen only because a player's command ended the game, in that request.

### Consequences

- `GameRepository.save` takes an `actor`, and `SeriesService.settleAfter` passes
  the finishing player through to `RematchCreated`.
- `StoredGameEvent` carries `actorId` and `seriesId`.
- `ARCHITECTURE.md` §9 says what the two columns hold.

---

## D079 — `main` and `codex-autopilot` Are Fast-Forwarded to Pushed Work Once CI Is Green

**Date:** 2026-09-24

**Status:** Superseded by `D094` (2026-10-14). The owner updates `main` and
`codex-autopilot` by hand again, and Claude pushes `claude-autopilot` only.

**Amended:** 2026-09-24 — the first version merged `origin/main` into
`claude-autopilot` when they had diverged, and put a merge commit (`fc8b692`) on
`main`. The owner rolled `main` back by hand. `main` must stay linear, so a
diverged `claude-autopilot` is now rebased onto `main`, or squashed when a rebase
is not workable, and never merged.

**Corrected:** 2026-10-01 — this decision was first recorded as fast-forwarding
`main` and `codex-autopilot` straight after the push, without waiting for CI. That
was entered wrong. The owner's order is: push `claude-autopilot`, wait for its CI
when needed, then bring `main` and `codex-autopilot` up. Work from 2026-09-24 to
2026-10-01 followed the wrong order. In that time one commit whose CI run failed
reached `main`: `6c87605` (2026-09-27); the next commit, `35da49a`, was green.

**Amended:** 2026-10-01 — a commit that changes Markdown files only does not wait for
CI, at the owner's instruction.

**Supersedes in part:** `D026` (integrating `claude-autopilot` into `main` was a
human step)

### Decision

- **The order after each commit:**
  1. Push `claude-autopilot`.
  2. Wait for that commit's required GitHub Actions run, unless every changed path
     is a Markdown file (`*.md`).
  3. If the run is red, fix it on `claude-autopilot` and repeat from step 1. `main`
     and `codex-autopilot` stay where they are.
  4. Once it is green, or straight away for a Markdown-only commit, fast-forward
     `main`, then `codex-autopilot`.

  This holds for any finished coding task, inside the autonomous loop or not. It is
  done by Claude, with no human step.
- **A Markdown-only commit does not wait for CI.** Its run still happens, because
  CI runs on every push, and a red one is handled when it is seen. The exemption is
  that commit's alone: an earlier commit that changed code, build files or the
  workflow still needs its own green run before `main` moves or the next task starts.
  `git diff --check`, and a green local `./gradlew build` before a task is `DONE`,
  still apply.
- **`main` only moves by fast-forward, and its history stays linear.** Before
  any push to `main`, `origin/main` must be an ancestor of `claude-autopilot`,
  and there must be no merge commits between them.
- **Claude never merges `main` into `claude-autopilot`.** If `claude-autopilot`
  has diverged, Claude rebases it onto `origin/main`. If the rebase can't be done
  cleanly, it squashes the branch's new commits into one commit on top of
  `main`. If even that won't resolve cleanly, or the rebased build fails for a
  reason the task did not cause, it stops and reports, and `main` is left alone.
- **After a rebase, `claude-autopilot` is updated on GitHub with
  `--force-with-lease`, and only that branch.** The rebased head's CI must then
  pass before `main` moves. `main` still moves only by fast-forward and is never
  force-pushed.
- **`codex-autopilot` is fast-forwarded to the new `main` when it is an ancestor
  of it.** When it is not, it is left alone. Claude never merges into, rebases
  or force-pushes that branch, and never merges it into `main`.
- **The same green run gates the next task.** The next task starts only after the
  required CI run for the pushed commit is green, which is also when `main` moves.
- **Updating `main` deploys the beta**, because Render auto-deploys `main`. The
  owner authorized that with this decision. No force-push, and no rewriting
  published history, still apply to every branch, except the
  `--force-with-lease` update of a rebased `claude-autopilot`.

Both branches move only by fast-forward. They differ only when that is
impossible: `claude-autopilot` is rebased onto `main` first; `codex-autopilot`
is skipped.

The procedure is in `docs/AUTONOMOUS-DEVELOPMENT.md`, **Updating `main` and `codex-autopilot`**.

### Rationale

The owner merged every verified `claude-autopilot` commit into `main` by hand
anyway. Waiting for a person added delay and nothing else. Waiting for CI does
not: `main` deploys the beta and is the evaluator's starting point, so it should
only ever hold commits CI has passed. The wait costs nothing, because the next
task was already gated on the same run. GitHub has no protection on `main`, and an
ordinary push is refused unless it is a fast-forward, so nothing anyone else pushed
can be overwritten.

Waiting is unnecessary for documentation (the owner, 2026-10-01). The build compiles,
lints and tests no Markdown, so a Markdown-only commit cannot change what CI finds;
its run repeats the previous commit's result.

The owner wants `main`'s history linear. A merge commit on `main` makes it
harder to read, revert and bisect. Rebasing the working branch instead keeps
every commit on `main` a single step. `claude-autopilot` is Claude's own branch,
so rewriting it after a rebase costs nobody anything. `--force-with-lease` still
refuses the push if someone else moved that branch in the meantime.

### Alternatives Considered

- **Fast-forward `main` before CI.** Rejected: a commit CI then failed would sit on
  `main` and the beta until a fix landed. This decision recorded it by mistake until
  the 2026-10-01 correction.
- **Skip CI entirely for documentation (`paths-ignore`).** Not chosen: it changes
  the workflow file for no gain, and a run that costs nobody's attention is harmless.
- **Merge `origin/main` into `claude-autopilot` when they diverge.** This
  decision's first version did this. Rejected by the owner once it put a merge
  commit on `main`: `main` must stay linear.
- **Merge `codex-autopilot` into `main` too.** Rejected: the evaluator's
  checkpoints reach `main` only through the owner. A fast-forward moves the
  evaluator's branch onto work it has not seen, but adds none of Claude's
  judgement to it.

### Consequences

- `CLAUDE.md` and `docs/AUTONOMOUS-DEVELOPMENT.md` describe the order and drop
  "`main` is human-controlled".
- A red CI run never reaches `main` or the beta; the fix does, once it is green.
- A rebased `claude-autopilot` gets new commit ids. Its CI runs again for the
  rebased head, and `main` waits for that run.
- The evaluator should fetch before it starts, as `docs/INDEPENDENT-EVALUATION.md`
  step 1 already requires, because `origin/codex-autopilot` may have moved.

---

## D080 — A Failed `last_seen_at` Write Never Fails an Authenticated Request

**Date:** 2026-09-24

**Status:** Accepted

**Supersedes in part:** `D043` item 2 (a failed `last_seen_at` write was rethrown
into the request)

**Relates to:** `D010`, `D039`, `D060`, `M7.5`, `M16.5`

### Decision

- **Recording `last_seen_at` is best effort.** When `LastSeenTracker.record`
  throws, the authentication provider logs it at `WARN` and still establishes
  the principal. The request then runs as though the write had succeeded.
- **The boundary is that one call and nothing else.** A missing, invalid or
  expired token still gets the same `401`. A failure to resolve or create the
  user still fails the request before any route runs. Only exceptions are
  caught: an `Error` propagates, and so does cancellation.
- **The tracker is unchanged.** The throttle is still five minutes, and a failed
  write still gives its window back and rethrows (`D043`), so the next
  authenticated request retries it. Whether a failure matters is the caller's
  decision, and this caller has decided it does not.
- **The log line names the user, the method and the path, and carries the
  exception.** It never carries a header. The tracker is given only a user id
  and a time, so the token cannot reach the exception either (`M16.5`).
- The provider guards both HTTP and the `/ws` upgrade, so both behave this way.

### Rationale

The write runs after the token is verified and the user is resolved, so by then
the request is valid. Letting it throw made engagement telemetry decide
whether a real request succeeded. On `GET /me` that meant the app could not
start: startup asks `/me` who the session belongs to, and a `500` there stops
it. A database that refuses one small `UPDATE` would have locked every player
out, for data nobody sees (`D010`: "the MVP does not need to prominently display
it").

`D043` rejected swallowing the failure because it would be "a separate product
change". It was fixing a different defect, where a failed write still spent its
throttle window, and chose to leave the `500` alone. `D060` has since settled the
question for engagement data in general: a failed `last_login_at` write is
logged and the player gets into the app. `last_seen_at` is the same kind of data
and is written on the same request. Treating it more strictly than the exact
timestamp would make no sense.

Giving the window back is what keeps this cheap. A failed write costs at most
that one write, because the very next request tries again. Nothing is silently
dropped for five minutes.

### Alternatives Considered

- **Make `LastSeenTracker.record` swallow the failure itself.** Rejected: the
  tracker would then decide what matters to a request it knows nothing about,
  and `D043`'s tests of the give-back rely on the failure being visible. The
  call site knows the request is already valid.
- **Catch around all of `onAuthenticate`.** Rejected: that would also swallow a
  failure to resolve or create the user, and an unresolvable user is not a
  caller.
- **Catch `Throwable`.** Rejected: an `OutOfMemoryError` or `LinkageError` is not
  a lost telemetry write, and turning it into a successful sign-in would hide
  it.
- **Record `last_seen_at` after the response, or asynchronously.** Rejected as
  more machinery than the defect needs. It would also move the write out of the
  request whose activity it records.

### Consequences

- A database that refuses `last_seen_at` writes shows up as one `WARN` per
  authenticated request, not as a `500`. It is noticed in the log rather than by
  players.
- While writes keep failing, every request retries one, as `D043` already
  accepted. That load is bounded by requests that now succeed rather than fail.
- `LastSeenTest` covers `/me`, the retry and throttle over HTTP, bad tokens, a
  user-resolution failure, and `/ws`, each with the write refused.
- `M7AdversarialTest.failedAuthenticatedActivityIsPersistedByTheImmediateRetry`
  asserted the `500` that this decision removes. Its first request now expects
  `200` with nothing recorded. The retry assertion, which is what the test is
  for, is unchanged.

---

## D081 — A Nameless Caller Is Refused `POST /series`, as It Is `POST /friends`

**Date:** 2026-09-26

**Status:** Accepted

**Supersedes in part:** `D046`'s "`POST /series` cannot answer 403", for a
caller with no username only

**Relates to:** `D006`, `D045`, `D046`, `D053`, `D065`, `M9.1`,
`evals/runs/2026-09-24-f941135/M9/critic-report.md` (`M9-U01`)

### Decision

`POST /series` refuses a caller who has not claimed a username yet. It answers
**403 Forbidden** with the sentence "Claim a username before starting a game".
The check runs before the body is read and before any table, series or game is
written. It applies with or without `another=true`.

The endpoint's answers are now: 400 for a malformed name or yourself, 403 for a
caller with no name of their own, 404 for a name belonging to nobody, 409 with a
`SeriesOffer` when the pair already has an active series (`D053`), and 201 for a
series that was started.

The person asked for already had to have a username. With this, both players of
every new series have a public identity.

### Rationale

This is `D045` applied to the third endpoint that can create something between
two people. Authentication creates the internal user on a subject's first
request (`D006`), so an authenticated caller may have no name. When `D046`
removed the friendship check from `POST /series`, it also removed the only thing
that had kept a nameless caller away from series creation, because `D045` had
already kept them from making friends. A nameless subject could then play
`Alex`, receive 201, and commit a series and game that Alex's dashboard cannot
show: `DashboardEntry.of` drops an opponent with no name. Alex has a live game
they never asked for and cannot find.

`D046` trusts the client about who a player picks. It does not trust the client
about whether the caller can be seen by the person they picked, and it never
said it did. This check does not reintroduce a relationship check. It is a
property of the caller alone, stored on their own row, and it cannot race with
anything `D046` worried about.

403 matches `POST /friends` and `POST /groups`. The request is well formed, and
the person asked for may exist. What is missing is the caller's own standing.

### Alternatives Considered

- **Teach the dashboard, series summaries and game views to render an opponent
  with no name.** Rejected for the reasons `D045` gives: a placeholder identity
  invented in several places for a user who has not chosen one, and
  `SeriesSummary` would lose a real invariant.

### Consequences

- No client change. The Android app routes a new player through onboarding
  before Play, so it never sends this request.
- It is not retrospective. A series written before this decision keeps its
  shape, and the defensive `toSummaryOrNull` drops that read it stay.
- `OpenSeriesTest.theEndpointRefusesACallerWithoutAUsername` pins the status,
  the sentence, and that no table, series or game row exists afterwards, for
  both plain Play and `another=true`. The evaluator's
  `M9AdversarialTest.aNamelessCallerCannotStartAOneSidedInvisibleSeries` pins
  the dashboard consequence.

---

## D082 — ChessGame and the Deck Builder Are Separate Apps on One Platform: One Repository, One Server, Separate Rules Modules, One Shared User Claimed by Username

**Date:** 2026-09-26

**Status:** Accepted

**Owner sign-off:** given by the project owner in conversation on 2026-09-26, as
the difficult-to-reverse architecture change `M20.1` required. The credential model
below is the owner's own answer to the one question put to them, and the owner
revised the wording of four points before approving.

**Resolves:** `M20.1`, "Decide and establish multi-game rules/module architecture"
(formerly `M19.1`), and so the deferral in `D063`

**Supersedes in part:** `D044`'s "nothing is … renamed now", for module names only.
Nothing else in `D044` changes, and its extraction rule governs everything below.

**Amends:** `D006`. The anonymous Supabase subject is an installation-scoped
authentication principal, not the application's logical user, and many subjects
may map to one user.

**Relates to:** `D003`, `D007`, `D008`, `D023`, `D027`, `D031`, `D039`, `D044`,
`D045`, `D046`, `D048`, `D049`, `D051`, `D052`, `D054`, `D061`, `D063`, `D064`,
`D067`, `D068`, `D069`, `D071`, `D072`, `D076`, `D078`, `D081`,
`docs/PLATFORM-REVIEW.md`, `docs/FUTURE.md` (`F7`, `F13`, `F26`, `F29`, `F37`)

**Scope:** Documentation and backlog only. No code or schema changes in this
commit. The two changes the decision orders now are backlog tasks: `M20.3` renames
the chess modules, and `M20.4` implements the identity claim.

### Decision

**1. One repository.** ChessGame and the Deck Builder live in this repository. The
identity, social, table and series platform is shared on purpose, and copying it
into a second project, or publishing it for one, buys nothing at this stage.
Sharing a repository does not make them one product to users.

**2. One server, one database, one deployment.** Both products use one Ktor server,
one database and one backend deployment. No microservices and no second backend
for the Deck Builder. The two Android apps release independently even though the
backend does not. Whether the backend should release independently is reconsidered
only on actual operational evidence.

**3. Two separate Android apps.** ChessGame and the Deck Builder are separate
products. Someone who installs one need not know the other exists. Each has its
own Android application module, application/package ID, name, icon and branding,
navigation, Play Store listing, release pipeline, and game-specific dependencies.

The repository moves toward this layout:

```text
chess-core      pure JVM: chess rules (today's game-core)
deck-core       pure JVM: Deck Builder rules
client-common   only code both clients genuinely share
chess-app       the ChessGame Android app
deck-app        the Deck Builder Android app
server          the one Ktor server
```

Dependency rules:

- `chess-app` may depend on `chess-core` and `client-common`. It never depends on
  `deck-core`.
- `deck-app` may depend on `deck-core` and `client-common`. It never depends on
  `chess-core`.
- `server` may depend on both rules modules.
- `chess-core` and `deck-core` never depend on each other. Both stay pure JVM,
  usable by Android and the server, and independent of Android, Compose, Ktor,
  persistence, HTTP and WebSockets (`D003`).
- **A shared pure-JVM rules/support module is allowed later**, something like
  `shared-game-core`, and both rules modules may then depend on it. It is created
  only when real Chess and Deck Builder implementations show genuinely identical
  semantics, never speculatively from chess alone. `D044` governs that extraction.
- `client-common` is extracted when `deck-app` exists and not before. That is
  `D044` item 6's condition, a second *application*, now foreseen but not yet met.

**4. `game-core` is renamed `chess-core`.** It is the chess rules implementation,
not a generic engine, and its name should say so. Nothing in the repository makes
the rename unusually disruptive: it is two Gradle paths, their directories, and the
build files and scripts that name them. `android-app` is renamed `chess-app` in the
same task. The application ID `com.jmussel.chessgame`, the Kotlin packages
(`core.chess`, `D027`), signing and the app name do not change, so the beta
upgrades in place. That is `M20.3`. The Deck Builder's rules module, when it is
created, is the sibling `deck-core`.

**5. No speculative generic engine.** Two games do not justify a universal
`GameRules`, `GameEngine`, generic undo contract, generic capability system, or
anything like them. `D044` continues to apply unchanged: an interface or shared
abstraction is extracted only after the real Deck Builder implementation shows that
it and chess need the same semantic shape. The shared abstraction is learned from
two implementations, not designed from chess with the word "chess" removed.

Until then dispatch is explicit, and a plain `when` is acceptable architecture:

```kotlin
when (gameType) {
    CHESS -> chessCommandService.execute(...)
    DECK_BUILDER -> deckCommandService.execute(...)
}
```

**6. The shared platform, and the rulesets on top of it.** These are platform
concerns shared by both products: users and identity, usernames, friends, groups,
tables, participants, series, and the realtime and history/audit infrastructure
where it really is shared. Chess rules and Deck Builder rules are separate domains
layered on that platform. `M19.2`–`M19.12` are not rewritten to look as though they
anticipated this layout. Integration changes are made only when a real second
ruleset needs them.

**7. One shared user across both apps.** Identity and social relationships belong
to the platform, not to a game. There is one backend user record. A friendship made
in ChessGame appears in the Deck Builder when the same user uses it, and the same
goes for groups and profile data. Neither app describes this as "your ChessGame
friends" or otherwise reveals the other product. It is simply the user's friends
list. Tables, games, series and history stay associated with their game type and
product, and one app never shows the other's.

**8. Prototype identity: claiming a username.** For the current prototype, identity
is claimed by username, deliberately simply and insecurely. On first launch of
either app:

1. The app asks for a username.
2. Usernames are globally unique across the shared platform (`D007`).
3. If the username does not exist, the shared user is created.
4. If it exists, the installation is attached to that existing user.
5. There is no password, Google sign-in, email verification, ownership challenge,
   or any other verification.

So `jordan` created in ChessGame and `jordan` entered later in the Deck Builder
resolve to the same `users.id`. Friends, groups and profile data are shared because
they belong to that user. Two users are never created and merged later. Whether a
name "exists" follows the repository's existing username normalization and
uniqueness semantics (`D007`, `usernameNormalized`). This decision adds no new
matching rule.

This is deliberate, and it is **prototype-only**. It must be replaced by real
authentication before any untrusted or public production use.

**9. The username is not the credential.** The username is used only to claim an
identity. It is never sent to authenticate a request.

- **The installation's credential stays the anonymous Supabase session** (`D006`,
  `D031`, `D039`). The current anonymous Supabase subject is the
  **installation-scoped authentication principal**. It is not the application's
  logical shared user identity. The Supabase session or token authenticates that
  principal on every request.
- **`users.id` is the permanent logical user identity.** A separate mapping,
  conceptually `user_auth_subjects(auth_subject UNIQUE, user_id → users)`, replaces
  the unique `users.auth_subject` column, so many subjects can map to one user.
- **Claiming** an unused name creates a new `users` row and maps the current
  subject to it. Claiming an existing name maps the current subject to that
  existing `users.id`, with no ownership check.
- In short: the username is the human-facing shared identity, `users.id` is the
  permanent backend identity, and the Supabase session is the credential for this
  installation.

Keeping Supabase as the credential keeps Supabase's account-linking path open.
Real authentication can later replace the insecure claim step without changing
friendships, groups, tables, series, history, or anyone's `users.id`. No production
authentication system is built now. That is `M20.4`.

**10. Each ruleset owns its semantics. The server owns storage and what leaves it.**

- A rules module owns its domain state, its legal commands, its state transitions,
  its terminal and minimum-player rules, its viewer-specific projection semantics,
  and what an undo barrier and a snapshot mean for it.
- Projection is pure ruleset behaviour. The server makes sure only the correct
  projection is serialized and sent to each viewer (`D069`, `D070`).
- Persistence DTOs stay outside the pure rules modules. Each ruleset may have its
  own server-side persistence/state document, as chess has `GameStateDocument`.
  Chess and the Deck Builder are not forced into one generic state type.
- For Deck Builder undo under `D061`, the ruleset decides that a boundary such as a
  shuffle stops undo there. The server and persistence code owns snapshot storage,
  append/truncate, transactions and physical persistence. Server infrastructure does
  not need to understand what a "shuffle" means in the game.

**11. Dispatch by game type.** The existing `game_type` is the discriminator. Table,
series and social infrastructure is not duplicated per game. Shared platform routes
and services stay shared where that remains natural. At the application or service
boundary, explicit routing reaches the concrete chess or Deck Builder
implementation. No generic rules abstraction is created only to make dispatch look
polymorphic.

**12. `game_events.actor_id` cannot name a non-user actor.** It references `users`
(`D078`), so a `COMPUTER` or `SCRIPTED` participant (`D067`) cannot be recorded as
the actor of an event. The long-term concept is that an audited game action is
performed by a **participant**, which may or may not be a person. The audit schema
is not redesigned now: nothing scheduled needs a non-user actor. It is **required
work before any computer or scripted participant has to generate auditable
actions**. That is the chess AI opponent (`F7`), the Deck Builder's scripted enemy
(`F26`, `D051`), and AI players in the Deck Builder (`F29`). Each lists it as a
prerequisite.

*Consequence noted 2026-09-29 (`D086`):* the chess AI opponent is now entirely
device-authoritative (`D084`), scheduled as `M21`. It produces no audited server
actions, so it no longer needs this migration. Point 12 still applies to every
future non-user participant that does produce server-audited actions, including
`F26` and `F29`.

### Former `M20.2` moves to the Deck Builder's future work

"N ≥ 3 resignation and continue-among-remainder" is not ChessGame work. Chess is an
N = 2 game and cannot honestly exercise it. The real Deck Builder ruleset is its
consumer, and no fake or test-only ruleset is built to prove it. It leaves the
backlog entirely. It is not deferred, blocked or done there, and it no longer counts
as unfinished ChessGame work.

There is no separate Deck Builder backlog. Non-MVP work lives in
`docs/FUTURE.md` (`D072`), where the Deck Builder's items are, so it is now **`F37`**
there, with its requirements, rationale, dependencies and open questions intact.
`D052` remains the binding source of its product rules. Its dependency chain is
`M20.1` (this decision), then the first real Deck Builder rules (`F26`), then `F37`.
The ID `M20.2` is not reused.

### Scope changes

| task or item                      | change                                                                                                                                                                                                                                                                                                                                                                                             |
| --------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `M19.2`–`M19.12`                  | Stay `DONE`. Nothing needs changing now. The integration points a second ruleset will meet are named, not changed: `games.state` holds a chess `GameStateDocument`, `GameCommandService` applies `ChessRules`, `game_types` registers only `CHESS`, and dashboards, history and series lists are not scoped by game type because only one type exists. `users.auth_subject` changes under `M20.4`. |
| `M19.8`                           | Stays the implemented chess N = 2 resignation and series-exit behaviour (`D068`).                                                                                                                                                                                                                                                                                                                  |
| `M20.1`                           | `DONE`, by this decision.                                                                                                                                                                                                                                                                                                                                                                          |
| former `M20.2`                    | Removed from the backlog. It is `F37` in `docs/FUTURE.md`.                                                                                                                                                                                                                                                                                                                                         |
| `M20.3` (new)                     | Rename `game-core` → `chess-core` and `android-app` → `chess-app`. It proceeds now.                                                                                                                                                                                                                                                                                                                |
| `M20.4` (new)                     | Username claim and the subject-to-user mapping. It proceeds now.                                                                                                                                                                                                                                                                                                                                   |
| `F26` and later Deck Builder work | `M20.1` is satisfied. They build inside this layout: `deck-core`, `deck-app`, the shared server. They stay unscheduled until the owner schedules them (`D072`).                                                                                                                                                                                                                                    |
| `F7`, `F26`, `F29`                | Gain the non-user-actor audit change (point 12) as a prerequisite.                                                                                                                                                                                                                                                                                                                                 |
| `F13`                             | Becomes the place where real authentication replaces the prototype claim.                                                                                                                                                                                                                                                                                                                          |

### What proceeds now, and what waits for real Deck Builder code

**Now:** `M20.3`, then `M20.4`. Both are ChessGame work, and neither needs a line
of Deck Builder code.

**Deferred until real Deck Builder implementation exists:**

- creating `deck-core` and `deck-app`;
- extracting `client-common`, or any shared rules/support module;
- registering the Deck Builder game type in `game_types`;
- the `when (gameType)` dispatch, and the Deck Builder's own state document;
- scoping dashboards, history and series lists by game type;
- the non-user actor in the audit schema;
- `F37`.

### Rationale

The platform half of the server is already game-agnostic. `D044` measured that
two-thirds of it never mentions chess, and `M19` finished moving series, tables,
seats and participants off chess's pair model. One repository and one server keep
that platform in one place, with one schema and one deployment, which is what a
shared user and a shared friend graph need. Splitting the backend now would mean
cross-service identity for a benefit nobody has measured.

The products are separate because they are different games for possibly different
people, and neither should advertise the other. Separate application modules and
separate rules modules make "ChessGame does not ship Deck Builder code" a build
fact, not a convention.

The rename is the one place this goes beyond `D044`'s letter. It makes the code
more concrete, not more general: `game-core` suggests a generic engine that does
not exist, and `chess-core` says what the module is.

Dispatching with an explicit `when` keeps `D044`'s rule honest at exactly the point
where a second game makes an interface feel overdue. The seam will be visible in
one place, and it can be extracted when two implementations agree.

Treating the Supabase subject as an installation's principal, not as the user, is
what makes a shared user possible without replacing authentication. It is also what
lets real authentication arrive later without touching a single friendship or game.

### Alternatives Considered

- **A separate repository for the Deck Builder.** Rejected: it would duplicate or
  have to publish the whole identity, social, table and series platform.
- **A second backend, or microservices.** Rejected for now. It needs cross-service
  identity and buys release independence nobody has needed yet. It can be
  reconsidered on operational evidence.
- **One Android app with two modes.** Proposed by the local draft branch `M19.1`
  (`1b9b1df`, never signed off or merged). Rejected by the owner: the products are
  separate, and neither should expose the other. The draft is not applied.
- **A generic rules interface or engine now.** Rejected under `D044`.
- **One user per app, merged later if the same person appears in both.** Rejected:
  merging friendships, groups and history is harder than never splitting them.
- **The username as the per-request credential.** Rejected: it would make the
  insecure step permanent and tie every request to a mutable, human-facing string.
- **Server-issued random installation tokens in place of Supabase sessions.**
  Rejected by the owner. Supabase already gives every installation a credential,
  and keeping it preserves `D006`, `D031`, `D039` and the account-linking path.
- **Keep the name `game-core`.** Rejected: it names a generic engine that does not
  exist.

### Consequences

- **Identity:**
  - `CLAUDE.md`'s product rules, `PRODUCT.md`, `MVP.md` and `ARCHITECTURE.md`
    §4–§6, §9, §13, §14, §30 and §31 are updated in this change to the rules above.
  - The claim model contradicts `D006`'s rejected alternative ("username-only
    identity with no auth") in spirit, and overtakes `D008`'s impersonation
    rationale. `D008` still holds literally, because a name never passes to a
    different `users.id`.
  - With the "All users" page (`D071`), anyone can find any username and claim
    it. That is the accepted cost of the prototype, and the reason it must be
    replaced before untrusted use.
- **Backlog:**
  - `docs/BACKLOG.md` marks `M20.1` `DONE`, removes `M20.2`, and adds `M20.3` and
    `M20.4`.
  - `M20.4` changes the requirement behind `M7.4`'s "a taken name is refused".
    Those tests change with the requirement.
- **Future work:** `docs/FUTURE.md` gains `F37` and the actor prerequisite, and
  `docs/MVP.md` lists `F37`.
- **Earlier decisions:** `D006`, `D044`, `D052`, `D061`, `D062`, `D063`, `D068`,
  `D069` and `D078` carry dated pointers here. `docs/PLATFORM-REVIEW.md`,
  `docs/GAME-STATE-VISIBILITY.md` and `docs/UNDO-STORAGE.md` record that `M20.1`
  is decided (`D062`).

*2026-09-28:* `M20.3` renamed the chess modules (point 4), and `M20.4` implemented
points 7–9. `D083` settles the one thing point 9 left open: what a claim does from an
installation that is already mapped to a user.

## D083 — A Claim Attaches Only a Nameless Installation, and the Nameless User It Replaces Is Deleted

**Date:** 2026-09-28

**Status:** Accepted

**Resolves:** the question `M20.4` left open: what a claim does from an installation
that is already mapped to a user

**Relates to:** `D006`, `D007`, `D008`, `D045`, `D076`, `D081`, `D082`, `M7.4`,
`M20.4`

### Decision

Authentication still maps a new Supabase subject to a new, **nameless** user on its
first request (`D006`). Every installation is therefore already mapped to a user
when it claims a name. What the claim does depends on that user:

| the installation's user | the name                       | result                                                                                  |
| ----------------------- | ------------------------------ | --------------------------------------------------------------------------------------- |
| nameless                | nobody has it                  | the nameless user takes it                                                              |
| nameless                | somebody has it (`D007` match) | the installation's subject is re-pointed to that user, and the nameless user is deleted |
| named                   | its own name, in any casing    | nothing changes: `200` with the stored name                                             |
| named                   | any other name, new or taken   | refused with `409`, as a rename is                                                      |

- **Attaching deletes the nameless stand-in** in the same transaction, so after
  any claim a person is exactly one `users` row. That is safe because a nameless
  user owns nothing another row refers to: making a friend, a series or a group
  refuses a nameless caller (`D045`, `D081`, `D076`), and nobody can add a nameless
  user to anything, because everything is added by name. The foreign keys would
  refuse the delete, and so the claim, if that ever stopped being true. A named user
  is never deleted, so `D008` holds: a name is never released.
- **A named installation cannot move to another user.** Claiming another user's
  name from an installation that already has one is refused exactly like a rename.
  It would be a rename by another route, and it would let a mistyped name silently
  leave a player's own account. An installation starts again only with a new
  anonymous session, as after a reinstall.
- **Claiming your own name again is harmless**, whether the installation took the
  name or was attached to it.
- **The reply is the same for taking and attaching**: `200` with the name as
  stored. The app then asks `GET /me` who it is, because attaching changes the
  installation's `userId`, and reopens its realtime socket if it did.
- **Races.** The claim locks the caller's `users` row, so two claims from one
  installation take turns. Two nameless users claiming one new name both reach
  the update; the unique index on `username_normalized` lets one win (`D007`), and
  the loser starts again, finds the winner, and attaches. A claim whose nameless
  user another claim from the same installation has just replaced is repeated as
  the installation's current user.

### Rationale

The minimal rule keeps what the product already said, that a name is chosen once
and never changed, and adds only what `D082` requires: a nameless installation can
become an existing user. Letting a named installation switch users would make the
claim a way to change who you are, which is a rename in all but name, and it would
double the ways a typo loses someone their account.

Deleting the nameless stand-in, rather than leaving it, keeps `D082`'s invariant
honest: claiming an existing name never leaves a second user behind. Not creating a
user until a name is claimed was the alternative. It would change what every
authenticated route can assume, that a caller has a `users.id`, and the
nameless-caller refusals (`D045`, `D081`) are built on that.

### Alternatives Considered

- **A named installation may claim another existing name and move to it.**
  Rejected, as above.
- **Leave the nameless stand-in in place after attaching.** Rejected: every attach
  would leave an unreachable `users` row.
- **Create no user until a name is claimed.** Rejected: a large change to
  authentication for no gain.
- **Tell the client whether it attached.** Not needed. The app learns its user
  from `GET /me`, and the reply stays silent about whether the name was in use.

### Consequences

- `M7.4`'s "a taken name is `409`" becomes "a taken name attaches". Its tests
  changed with the requirement, and only those.
- A nameless `users` row can now be deleted. Nothing else deletes users.
- A socket the nameless user opened stays registered to that user until its client
  replaces it. Only the claiming installation ever had one, and it replaces it.
- `V11` drops `users.auth_subject`. A server built before `M20.4` cannot run against
  a database it has migrated, so rolling `main` back past `M20.4` also needs the
  column restored from `user_auth_subjects`.

---

## D084 — Games Whose Players Are All on This Device Are Stored on the Device

**Date:** 2026-09-29

**Status:** Accepted

**Amends:** `D004` — server authority applies to games that need coordination across
devices.

**Supersedes in part:** `D073`, only "a local game in progress survives rotation, and
only rotation".

**Relates to:** `D029`, `D044`, `D061`, `D072`, `D085`, `D086`, `M21`

### Decision

**Who is authoritative depends on where the players are.**

- A game that needs coordination with a participant on another device is
  **server-authoritative**, as before (`D004`): friend games go through Ktor and
  PostgreSQL.
- A game whose players are all on this device is **device-authoritative**. In
  ChessGame that is pass-and-play and a game against the computer (`D086`). Its
  canonical store is on the device, and it never goes through Ktor or PostgreSQL.

This is a project rule, not a convenience for the AI opponent.

**Local games are saved.** Pass-and-play and computer games are persisted in
`chess-app`, so pass-and-play becomes resumable: closing the app, Back, or losing the
process no longer ends it.

**One unfinished local game at a time**, of either kind.

- Opening the matching local-play entry resumes it.
- Starting any other local game while one is unfinished asks for confirmation. On
  confirmation the unfinished game is deleted and the new one is created.
- A game abandoned this way is not kept in history.

**Finished local games are kept** and can be opened later, read-only:

- a list of finished local games, newest first, with enough to identify each one;
- its result and its move history;
- the board reviewed move by move.

There is no local series, standing, win/loss statistic, account, friend or rating.

**Local games work without the server.** Reaching them does not depend on server
startup. When startup fails (no network, a server still asleep at the time limit,
or a server that is down), the app still offers the unfinished local game, new local
games and local history, alongside the existing retry. Online features stay
unavailable until startup succeeds.

**Local games stay on this installation.** The local-game database is excluded from
Android cloud backup and device transfer. A local game does not follow the player to
another device, and it is lost when the app is uninstalled.

**Storage shape.** Two tables, no more:

- `local_games`: one row per game with its canonical current or final state and
  what identifies it: id; kind (`PASS_AND_PLAY` or `COMPUTER`); status (`ACTIVE` or
  `COMPLETED`); created and completed times; the serialised chess state; the result
  and termination reason once finished; and, for a computer game, the human's colour
  and the difficulty.
- `local_moves`: the ordered move history, one row per ply. Each row holds the game
  id, the ply, the move and its recorded `positionBefore`, which is everything
  needed to rebuild the core `MoveRecord`.

There is no `local_series`, `local_users`, `local_participants` or statistics table,
and the schema is not generalised beyond what ChessGame needs (`D044`). This is the
server's model (one canonical game record, ordered move records), but not its
delete-and-rewrite-the-whole-history write.

**Writes append and truncate** (`D061`):

- a move appends its record and updates the game's state;
- an undo removes the latest record and restores the state from its recorded prior
  position;
- a two-move takeback (`D086`) removes the computer's reply and the human move
  before it, and restores the position before the human move.

Every change touching both the state and the history runs in one SQLDelight
transaction. A committed database never holds a board that disagrees with its move
history.

**Restoring never replays moves through the rules.** The stored state and the stored
move records, with their recorded prior positions, rebuild `ChessGame(state,
history)` directly (`D029`, and `D061`'s principle). SQLDelight models and
persistence DTOs stay in `chess-app`, out of `chess-core`.

### Rationale

`D004` exists to coordinate players who are on different devices. Where every
player holds the same phone there is nothing to coordinate, and routing the game
through a server would add a cold start, a network dependency and server concepts
that assume every seat is a user (`StoredGame`, `DashboardQueries`,
`HistoryQueries`, `SeriesService.play`) for no gain. Pass-and-play already ran
entirely on the device; it was only not saved.

One unfinished game keeps the entry points simple and needs no local list of games
in progress. Keeping finished games is cheap, and a player can look back at them.
Excluding the database from backup keeps "stored on this device" literally true.

### Alternatives Considered

- **Store AI games on the server.** Rejected. It would need computer seats in the
  server's user-shaped chess model, authorisation for moves the human's phone sends
  for the computer, the `D082` point 12 audit change, and dashboard, history and API
  changes, all to support a game only one phone plays.
- **Play locally, upload finished games.** Rejected for now: it adds a second way to
  create a game, plus identity, idempotency and replay validation.
- **One table with the history as a serialised column.** Rejected by the owner in
  favour of a move table, which appends and truncates naturally.
- **Keep pass-and-play unsaved.** Rejected: the store exists anyway.

### Consequences

- `CLAUDE.md`, `ARCHITECTURE.md` §3, §7, §11 and §29, and `PRODUCT.md` describe the
  two kinds of authority.
- `M21.1` builds the store and excludes it from backup; `M21.2` moves
  pass-and-play onto it; `M21.3` adds local history; `M21.4` adds the offline entry
  and corrects the manifest comment that says the app is useless offline.

**Superseded in part by `D090`:** there may be one unfinished local game of each
kind, so an unfinished pass-and-play game and an unfinished game against the computer
can both be kept. Starting a game of one kind no longer asks about, or deletes, the
other kind's game. A new game of the same kind still asks first and deletes it.

---

## D085 — SQLDelight Is the Standard for Relational On-Device Storage

**Date:** 2026-09-29

**Status:** Accepted

**Relates to:** `D084`, `F36`

### Decision

New structured, relational storage inside an Android or JVM client uses
**SQLDelight** by default, not Room.

- It does not mean that all client state belongs in SQLDelight. DataStore stays for
  preferences and settings.
- Room is not introduced unless a later decision supersedes this one with a
  documented reason.
- It implies no move to Kotlin Multiplatform. `CLAUDE.md`'s module and platform
  rules are unchanged.

### Rationale

The owner's choice. SQLDelight is SQL-first: the schema and queries are written as
SQL, and typed Kotlin is generated from them. Its migrations are explicit, and the
data model stays visible. That matches the project's preference for explicit
database structure, the same direction as `F36` (jOOQ on the server).

### Alternatives Considered

- **Room.** The conventional Android choice. Rejected by the owner in favour of SQL
  written as SQL.
- **DataStore or a JSON file.** Rejected for games: history, review and the
  one-unfinished-game rule want queries and transactions.

### Consequences

- `M21.1` adds SQLDelight to the version catalog and `chess-app`.

---

## D086 — The AI Opponent Is a Local Game with a Swappable Chess Engine

**Date:** 2026-09-29

**Status:** Accepted

**Supersedes in part:** `D044`, only "No engine interface", and only for one
chess-specific seam, `ChessEngine`. `D044`'s prohibition on a generic `GameEngine`
or any other cross-ruleset engine abstraction stands.

**Relates to:** `D014`, `D044`, `D082` point 12, `D084`, `D085`, `M21`

### Decision

The AI opponent (formerly `F7`) is a `D084` local game. The server takes no part in
creating it, its moves, undo, history, its end, or Play again. Point 12 of `D082`
stays valid, and a dated note under it records that this game no longer needs the
audit migration.

**`chess-ai`** is a new pure Kotlin/JVM module:

- It depends on `chess-core` only, and has no Android dependency.
- It is used only by `chess-app`, never by the server or any `deck-*` module.
- It holds the chess-specific `ChessEngine` interface and the project's own engine.
  A future engine that needs native or platform code (for example Stockfish through
  the NDK) lives outside `chess-ai` and implements the same interface.

`ChessEngine` chooses a computer's chess move. It is not a rules engine, a ruleset
abstraction or a platform abstraction, and it is not a step toward a generic
`GameEngine`. It exists for three reasons:

- the app's tests need deterministic fake engines;
- choosing moves should be replaceable separately from the rules;
- a later engine can use the same seam.

**The first engine** takes legal moves from `chess-core` and uses alpha-beta search
with material plus simple positional evaluation. It has **three difficulty levels**.
`M21.5` sets and tests the search depths and time budgets.

**The engine contract:**

- On an unfinished position with a legal move, it returns a legal move.
- It settles on a legal fallback before searching deeper, so a spent budget still
  yields a legal move.
- It can be cancelled, and cancelling applies no move.
- It runs off the main thread.
- Any randomness it uses is seedable.
- It is never asked to move in a finished game.

**Colours.** The first game against the computer gives the human a random colour.
After a game, **Play again** creates a new local game at the same difficulty with the
colours swapped (`D014`'s alternation, applied locally). The finished game stays in
local history. There is no automatic rematch and no series.

**Takeback.** Games against the computer replace the multiplayer undo rule ("the
latest unanswered move") with a takeback:

- After the computer has replied, Undo takes back the reply and the human move
  before it, returning the player to their previous turn. It can be repeated back to
  the player's first move.
- After the human has moved but before the computer replies, Undo cancels the search
  and takes back the human move alone.
- A move that ended the game is final, whoever made it. Undo is then unavailable.

It is built from the ordinary recorded-position undo, applied once or twice.
`chess-core`'s undo semantics do not change.

**Stale engine results.** Cancelling is not enough: a search can finish at the moment
it is cancelled. Before applying an engine's move, the app checks that it still
belongs to the current game and position. A stale result never changes a game after
a takeback, a new game, leaving or replacing the game, a newer search, or the end of
the game.

**The computer's turn.** The human cannot make or begin a move during it. Reopening
an unfinished game on the computer's turn starts exactly one valid search.

**Draws and resignation.** The human may resign, with the usual confirmation, and may
make any legally available draw claim. The computer never resigns, never offers a
draw and never claims an optional draw. Automatic draws apply as in every game.

### Rationale

The owner decided that the engine runs on the phone and the server is not involved,
which `D084` makes a general rule. The owner also wants the project's engine to be
replaceable by another, which needs one interface. Keeping it chess-specific keeps
`D044`'s actual concern, a speculative cross-game abstraction, intact.

Against an engine that replies at once, the multiplayer undo window would never be
open, so games against the computer need a takeback rule of their own. It is stated
here rather than inherited by accident.

### Alternatives Considered

- **Stockfish now.** Rejected for the first engine: native builds for each ABI, and
  GPL obligations for the distributed app. The interface leaves it possible later.
- **Engine code in `chess-core`.** Rejected: `chess-core` holds the rules and ships on
  the server, which never needs an engine.
- **Automatic rematches with a local series.** Rejected by the owner in favour of Play
  again.

### Consequences

- `M21.5` creates `chess-ai`. `M21.6` builds computer turns and takeback. `M21.7`
  adds "Play the computer" to the local entry points, including the offline entry
  (`D084`).
- `CLAUDE.md`'s product rules gain the takeback, and its architecture rules gain
  `chess-ai`.
- `F7` leaves `docs/FUTURE.md` and `docs/MVP.md`'s non-MVP list. Its ID is retired
  (`D072`).

**Superseded in part by `D089`:** the computer has four levels, not three: Very Easy,
Easy, Medium and Hard.

---

## D087 — Pass-and-Play Is Drawn Face to Face

**Date:** 2026-09-30

**Status:** Accepted

**Supersedes in part:** `M5.5`'s pass-and-play behaviour, where the board turned to
the side to move after every move and every Undo. `PRODUCT.md`'s "own side at the
bottom" stands for online games and games against the computer.

**Relates to:** `D073`, `D084`, `D086`, `M5.5`, `M21.3`, `M21.7`

### Decision

A pass-and-play board is drawn as a physical board on a table between two players
sitting opposite each other:

- **The board never moves.** White is at the bottom for the whole game. Playing a
  move, taking one back, declaring a move or claiming a draw leaves the orientation
  as it is.
- **The far side's pieces are upside down.** Black's pieces are drawn turned 180°,
  so they face the player across the device. White's are upright.
- **Only the pieces turn.** The status, the controls and the move list still read
  from the bottom of the screen.

A game against the computer is not face to face: nobody sits opposite. Its board is
fixed to the human's colour, as `M21.7` already says, and every piece is upright.
Online games are unchanged: the board shows the player's own colour at the bottom,
and every piece is upright.

`BoardUiState.orientation` carries the orientation, and nothing in the interaction
layer changes it any more. `ChessBoard(faceToFace = true)` asks for upside-down
pieces, and `BoardRendering.isUpsideDown` decides which ones: on a face-to-face
board, the side that is not at the bottom.

### Rationale

The project owner asked for it (2026-09-30). A board that turns every move moves
the squares under both players' eyes and hands. That makes the position harder to
follow, and it doesn't fit a phone lying flat between two people. Keeping the
decision in one pure function keeps it testable without Compose.

### Alternatives Considered

- **Keep turning the board.** Rejected by the owner.
- **Also turn the controls for the player at the top.** Deferred. It is a layout
  change to `GameLayout` (`D073`), not a board change, and the owner asked only for
  the board and pieces.
- **Upside-down pieces against the computer too.** Rejected: the computer has no
  seat across the table.

### Consequences

- `BoardInteraction.applyMove` and `GameControls.undo` keep the current orientation
  instead of setting it to the side to move.
- The pass-and-play screen passes `faceToFace = true` to `ChessBoard`. Online games
  and, once built, games against the computer do not.
- `M21.3`'s past pass-and-play games are reviewed on the same face-to-face board.
- The tests that asserted the turning board, some of them written by the
  independent evaluator (`M5AdversarialTest`, `M5IndependentReevaluationTest`,
  `M5IndependentUiReevaluationTest`), now assert the fixed board. The requirement
  they checked changed; their other assertions are unchanged.
- An upside-down glyph turns about the middle of its drawn outline, not of its text
  box. A glyph's outline is not centred in its text box, so turning it about the box
  put it up to 4.9% of a square higher than the same glyph upright (measured on a
  Pixel 7, `M21.8`). Turned about its outline, every piece is within 1.5% of its
  upright height. `ChessBoard` finds the outline from the glyph's path at the text's
  size; this is drawing only, and no chess rule is involved.

---

## D088 — The First Engine's Three Levels

**Date:** 2026-10-01

**Status:** Accepted

**Relates to:** `D086`, `M21.5`

### Decision

`chess-ai`'s `AlphaBetaEngine` plays the three levels `D086` asks for like this:

| Level  | Stored as | Deepest search | Time budget | Chooses among moves within |
| ------ | --------- | -------------- | ----------- | -------------------------- |
| Easy   | 1         | 1 ply          | 0.5 s       | 150 centipawns of the best |
| Medium | 2         | 2 plies        | 1.5 s       | 30 centipawns              |
| Hard   | 3         | 3 plies        | 3 s         | 0 (the best)               |

- It deepens one ply at a time from a legal fallback, and plays the result of the
  deepest search it finished. Reaching the deepest search, the budget or a forced mate
  ends it.
- Among the moves within the level's margin it chooses at random, from a `Random`
  seeded with the engine's seed and the position. One seed always plays the same move
  in the same position.
- The evaluation is material (100, 320, 330, 500, 900) plus simple positional terms:
  pawn advance and centre, central minor pieces and queen, rooks on the seventh, and a
  sheltered king that comes to the centre in the endgame.
- A local game stores the level number (`local_games.difficulty`, `M21.1`), not the
  settings, so the settings can change without a migration.

### Rationale

The search goes through `ChessRules` and nothing else, so it cannot play an illegal
move and keeps no second copy of the rules. That is also its cost: one
`ChessRules.applyMove` takes about 0.4 ms on a desktop JVM, because each one checks
legality and whether the game has ended. Measured on that machine (`M21.5`), a full
search took:

| Depth | Opening    | Middlegame |
| ----- | ---------- | ---------- |
| 1     | 13 ms      | 22 ms      |
| 2     | 0.1–0.4 s  | 0.1–0.7 s  |
| 3     | 0.6–1.0 s  | 0.9–1.6 s  |
| 4     | 2.7–7.3 s  | 4.9–6.4 s  |

The second figure in a range is with a margin, which needs exact scores for more
moves. A phone is slower still. Depth 4 would leave the player waiting several
seconds a move even on a desktop, so Hard stops at 3, and its budget lets a slow phone
fall back to depth 2 instead of stalling. Easy's wide margin and one-ply view make it
take hanging material but blunder freely. Medium sees an immediate recapture.

### Alternatives Considered

- **A faster move generator inside `chess-ai`.** Rejected for now: it would be a
  second implementation of the rules. Making `chess-core` itself faster would help the
  server too, but it is a separate change to a module every game depends on.
- **Quiescence search.** Deferred for the same cost reason: every capture searched
  costs a full `applyMove`.

### Consequences

- `AlphaBetaEngine.settingsFor` holds the table. A test checks each level against its
  budget, and that Medium and Hard take a free queen and do not give one away.
- `M21.6` runs the engine off the main thread and maps `local_games.difficulty`
  through `Difficulty.ofLevel`.

**Superseded in part by `D089`:** this table's Easy is now Very Easy and its Medium is
now Easy, with the same settings; Hard is stored as 4; and a new Medium, level 3, sits
between them (`M21.11`). `M21.11` also gave Hard `D089`'s evaluation, keeping its
depth, budget and margin, and made the one-ply search always finish, so a slow phone no
longer falls back to an unsearched move (`D089`'s note of 2026-10-02).

---

## D089 — Four Computer Levels, a Medium That Plays Sensibly, and New Game

**Date:** 2026-10-01

**Status:** Accepted

**Supersedes in part:** `D086`, only "three difficulty levels"; `D088`'s level table,
whose settings move to new names as below.

**Relates to:** `D084`, `D086`, `D088`, `M21.10`–`M21.12`

### Decision

The project owner asked for this on 2026-10-01, after watching Medium play aimless
moves on both test devices (…a5, …h5, …Ra7 then …Ra8, …Kd8, 6. Bf1).

**Four levels, weakest first:**

| Level     | Stored as | Plays like                                        |
| --------- | --------- | ------------------------------------------------- |
| Very Easy | 1         | `D088`'s Easy, unchanged                          |
| Easy      | 2         | `D088`'s Medium, unchanged                        |
| Medium    | 3         | New: must not play badly (below)                  |
| Hard      | 4         | `D088`'s Hard, and at least as strong as Medium   |

- Very Easy and Easy keep `D088`'s settings and evaluation exactly: a renamed level
  plays as it did.
- `local_games.difficulty` stays the level number, weakest first. A migration moves
  stored Hard games from 3 to 4. Stored 1 and 2 keep their numbers and their
  strength, so a game played at the old Medium now reads "Easy", which is the same
  engine renamed. No stored game changes strength.

**The new Medium must not play badly.** In concrete terms, it:

- develops in the opening: central pawns and minor pieces, and castling early,
  rather than edge-pawn, rook or king moves;
- does not move a king, except to castle, or a rook before castling, in the first
  eight moves unless forced or winning material;
- does not move the same minor piece twice in the opening without a reason it can
  see (a capture, a threat to it, or a material gain);
- takes material left unprotected, and does not leave its own pieces to be taken
  for free one move later;
- beats Easy clearly in a seeded match;
- answers within a budget a player will wait for on both test devices.

How is open to `M21.11`: evaluation terms (development, castling, king safety,
mobility), a capture-only quiescence search, a smaller or zero random margin with
tie-breaking among equal moves, better move ordering, or a short opening book. The
`D088` rule stands: moves go through `ChessRules`, never a second copy of the rules.
Any speed-up to `chess-core` itself is a separate, deliberate change.
`M21.11` records the settings it chooses and its measurements here, as a dated note.

**New game, against the computer.** The computer game screen offers New game at any
time, with the same level choice as the entry and a random colour:

- on an unfinished game it asks first, because the game is deleted and not kept
  (`D084`); nothing is deleted until a level is chosen, and backing out of the choice
  returns to the game as it was;
- on a finished game it goes straight to the level choice, and the finished game is
  kept;
- Play again is unchanged: same level, colours swapped.

### Rationale

The owner's request. Keeping the two weaker levels exactly as they are means no
stored game changes how it plays, and a player who found the old Medium right can
still pick it as Easy. Stating "not badly" as checkable behaviour lets `M21.11` be
tested without pinning one move where several are reasonable.

### Alternatives Considered

- **Renumber stored levels as names.** Rejected: the column is a level number, and
  one migration line keeps it that way.
- **Fix the old Medium in place.** Rejected by the owner, who wanted it kept as Easy.

### Consequences

- `M21.10` adds New game to the computer screen. `M21.11` builds the four levels in
  `chess-ai`. `M21.12` shows them in the app and migrates the store.
- `PRODUCT.md`'s *Playing the Computer* describes the four levels and New game.

### Note, 2026-10-02: the levels as `M21.11` built them

| Level     | Stored as | Deepest search | Time budget | Margin | Evaluation           |
| --------- | --------- | -------------- | ----------- | ------ | -------------------- |
| Very Easy | 1         | 1 ply          | 0.5 s       | 150    | `D088`'s             |
| Easy      | 2         | 2 plies        | 1.5 s       | 30     | `D088`'s             |
| Medium    | 3         | 2 plies        | 2 s         | 0      | `SensibleEvaluation` |
| Hard      | 4         | 3 plies        | 3 s         | 0      | `SensibleEvaluation` |

A margin of 0 plays the best move, with the seed breaking exact ties.

**`SensibleEvaluation`** keeps `D088`'s material values and adds:

- Piece-square tables (the widely used "simplified evaluation function" ones), blended
  from opening to endgame by the material left. The king's best opening squares are the
  two it castles to.
- The opening: castled +50; each castling right kept +10; a king that has lost both
  rights without castling −30; each minor piece still at home −15; the queen out while
  a minor piece is at home −25; an a- or h-pawn pushed before castling −35; a knight past
  its fourth rank before castling −15; a minor piece in front of an unmoved d- or e-pawn
  −25; an uncastled king with an open d- or e-file −15 each.
- Structure: doubled and isolated pawns −12, passed pawns by rank, the bishop pair +30,
  rooks on open (+15) and half-open (+8) files, and −12 for each pawn missing in front of
  a castled king.
- Threats, by static exchange (capture and recapture on one square, cheapest piece
  first, from `chess-core`'s `Attacks`). At the end of a line on the engine's own turn,
  its best capture counts half. On its opponent's turn the engine does not guess: it plays
  out the opponent's three best winning captures, up to four captures deep, through
  `ChessRules`. Either way, a second piece of the side to move en prise costs half its
  value.

**The one-ply search always finishes,** even past the budget. Measuring on the Fire
found that `D088`'s 0.5 s Easy (now Very Easy) usually ran out of time before finishing
one ply in a middlegame (0.54–0.97 s there). It then played the unsearched fallback,
the first move in a fixed capture-then-alphabetical order, such as a2a3. The budget now
stops only deeper searches. No level's settings changed; Very Easy just plays as designed
on a slow phone, taking up to about 1 s.

**Hard takes the new evaluation.** `D088`'s Hard, unchanged, scored 3.5 of 12 against
the new Medium, so "at least as strong as Medium" needed it. Hard keeps `D088`'s
depth, budget and margin.

**Matches** (`:chess-ai:match`, `DEVELOPMENT.md`): twelve seeded games each, colours
alternating, adjudicated on material after 160 plies, every level at its full depth:

| Match                                | Score           |
| ------------------------------------ | --------------- |
| Medium against Easy                  | 12 of 12        |
| Hard against Medium                  | 9.5 of 12 (79%) |
| Medium against Easy, both at one ply | 12 of 12        |
| `D088`'s Hard against the new Medium | 3.5 of 12       |

All twelve Medium–Easy games ended in checkmate.

**Timings.** How long the player waited, and how long the level's full search takes:

| Level     | Desktop, full | Pixel 7, waited | Pixel 7, full | Fire HD 8, waited | Fire HD 8, full | Fire HD 8, one ply |
| --------- | ------------- | --------------- | ------------- | ----------------- | --------------- | ------------------ |
| Very Easy | 6–25 ms       | 0.07–0.25 s     | 0.07–0.14 s   | 0.3–0.96 s        | 0.3–0.97 s      | 0.3–0.97 s         |
| Easy      | 0.14–0.62 s   | 0.4–1.5 s       | 0.4–2.8 s     | 1.5 s             | 4.5–25 s        | 0.3–0.96 s         |
| Medium    | 0.05–0.26 s   | 0.23–0.78 s     | 0.22–0.76 s   | 2.0 s             | 2.5–9.4 s       | 0.3–1.1 s          |
| Hard      | 0.8 s to 3 s+ | 2.7–3.0 s       | 2.7–18 s      | 3.0 s             | 34–227 s        | 0.3–1.1 s          |

The desktop figures are the start and a middlegame; the phones' are the start and four
middlegames (`EngineTimingDeviceTest`, 2026-10-02). On the Pixel 7, Medium always
finishes its two plies well inside its budget, and Hard finishes three plies at the
start but falls back to two in a middlegame. The Fire is about 25 times slower than the
desktop, so there every level above Very Easy plays its one-ply search with whatever the
budget adds. Medium's evaluation and the one-ply capture search are what make that one
ply sensible, and the tests check Medium's choices at one ply as well as two.

**What was checked, and what was not.** At its full two plies, Medium played ten
seeded self-play openings without breaking a rule above. In ten other openings, kept out
of the tests, three games broke one: a rook move before castling in a gambit, a knight
moved twice, and castling after move 10 in sharp openings. At one ply, nine of the ten
test openings were clean; in the tenth, White traded pieces from move 7 and had not
castled by move 12. Further tuning to these games only
moved the faults around, so the remaining ones are recorded rather than fitted.

**Rejected:** a capture search at the end of every line, which made two-ply Medium
greedier: it counted every capture on its own turn in full and preferred grabbing and
threatening to developing.

---

## D090 — One Unfinished Local Game of Each Kind

**Date:** 2026-10-02

**Status:** Accepted

**Supersedes in part:** `D084`, only "one unfinished local game at a time, of either
kind" and the question asked before a local game of the other kind replaces it.

**Relates to:** `D061`, `D084`, `D085`, `D086`, `D089`, `M21.13`

### Decision

The project owner asked for this on 2026-10-02: a game against the computer should
not have to be given up to play pass-and-play with someone, or the other way round.

**One unfinished local game of each kind.** At most one unfinished pass-and-play game
and at most one unfinished game against the computer, side by side.

- "Local game" resumes the unfinished pass-and-play game, or starts one when there is
  none, whatever the computer game is doing.
- "Play the computer" resumes the unfinished game against the computer, or asks for a
  level when there is none, whatever the pass-and-play game is doing.
- Neither entry asks about, or touches, the other kind's game.
- **New game is unchanged within a kind.** On an unfinished game it asks first, and
  confirming deletes that game, which is not kept (`D084`, `D089`). A new game of one
  kind never deletes the other kind's game.

Everything else in `D084` stands: finished games are kept for review, there are no
local series or statistics, local games work offline and stay on this installation,
and writes append and truncate.

**Storage.** The unique partial index becomes one per kind: `(kind) WHERE status =
'ACTIVE'` in place of `(status) WHERE status = 'ACTIVE'`. A schema migration replaces
the index; no row changes, because today's data, with at most one unfinished game,
already satisfies it. The store's queries for the unfinished game and for replacing it
take the kind.

### Rationale

The app already has one entry per kind, so a game of each kind needs no list of games
in progress and no new screen, which was `D084`'s reason for one game. Deleting a
computer game to play a friend across the table, or the reverse, lost work the player
had not chosen to give up. Keeping one per kind, rather than any number, keeps every
entry point's meaning: each resumes exactly one game.

### Alternatives Considered

- **Any number of unfinished games.** Rejected: it needs a "games in progress" list
  and a way to choose among them, for no request yet.
- **Keep one game and keep asking.** Rejected by the owner.

### Consequences

- `M21.13` builds it: the index migration, the store and session by kind, and the
  removal of both cross-kind questions (`ComputerSetup.ConfirmReplacing` and the
  pass-and-play screen's "Delete it and play pass-and-play"). It follows `M21.12`, so
  it takes the migration after `M21.12`'s.
- `CLAUDE.md`'s product rule, `PRODUCT.md`'s *Local Games* and `ARCHITECTURE.md` §11.4
  state the rule now; `AGENTS.md` and the "as built" notes change when `M21.13` lands.

---

## D091 — A Player May Ask the Opponent to Undo an Answered Move

**Date:** 2026-10-14

**Status:** Accepted

**Amended 2026-10-14 by `D097`:** a draw offer may coexist with an undo request.
Request-only changes preserve the other request; a board, active-history or result
change invalidates both.

**Amends:** `D016`. It adds an undo request, answered by the opponent, once the
opponent has replied. `D016`'s unilateral undo is unchanged, except where an undo
request is waiting (below).

**Relates to:** `D016`, `D017`, `D018`, `D019`, `D021`, `D022`, `D029`, `D044`, `D061`,
`D068`, `D069`, `D070`, `D078`, `M21.19`, `M22.3`

### Decision

The project owner asked for this on 2026-10-14. `D016`'s lock, under which an
answered move can never be undone, was chosen to keep the prototype simple. Now that
the prototype works, it is being revisited for the players' sake. `D044` already
noted that `D016` restrains a player acting alone, so undo by agreement can reach past
it.

It applies to online games only. Pass-and-play can already undo any number of moves,
one at a time. A game against the computer has its own takeback (`D086`).

**One term.** The feature is an **undo request** everywhere: on screen ("Ask to
undo"), in these documents, and in the code (`requestUndo`, `acceptUndo`,
`declineUndo`; audit events `UndoRequested`, `UndoAccepted`, `UndoDeclined`). Players
already know Undo, so the request uses the same word.

**Asking.** Jordan plays `Nf3` and Alex replies `Nc6`. On Jordan's turn, Jordan may
ask Alex to undo `Nf3`.

- Jordan may ask only when:
  - the game is in progress;
  - it is Jordan's turn;
  - the latest move is Alex's;
  - the move before it is Jordan's;
  - Jordan has no undo request already pending in this game.
- Asking is an accepted change to the game: it increments the version (`D021`).

**Answering.** Alex may accept or decline. Either answer increments the version and
takes one tap, with no confirmation.

- **Accepting** undoes Alex's `Nc6` and Jordan's `Nf3` together. The game returns to the
  position before `Nf3`, with Jordan to move. Only that one move is undone, with the
  reply it got. The position is restored from recorded state, never by replaying
  moves (`D029`, `D061`).
- **Alex's own Undo counts as accepting.** While an undo request waits on Alex, Alex's
  "Undo your move" has exactly the effect of Accept: both moves are undone, it is
  recorded as `UndoAccepted`, and Jordan is told Alex accepted. Undoing `Nc6` alone
  would leave `Nf3` for Jordan to undo anyway, so it is treated as the agreement it
  amounts to.
- An accept counts only if the game is still at the version the request was made at.
  Otherwise it is refused as stale, like any other command (`D021`), except for the
  crossing below.
- **Declining** ends the request. Jordan may ask again at once, as often as Jordan
  likes. After a decline, Alex's "Undo your move" undoes `Nc6` alone again (`D016`).

**Jordan is told the answer.** The game keeps the last answer, and Jordan's view
shows it until the next accepted change to the game, including on opening the game
later:

- "Alex declined your undo request";
- "Alex accepted your undo request: g1f3 and b8c6 undone". The board has gone back two
  moves, and this says why.

The next accepted change to the game clears the answer, as it would a pending request.

**Jordan can still play.** While the request waits, Jordan's board stays playable, and
a move withdraws the request (below). "Waiting for Alex" describes the request, not
the game.

**What else ends a request.** Jordan cannot cancel it, and it has no time limit. Any
other accepted change to the game clears it in the same transaction: Jordan moves,
claims a draw, or resigns, or Alex resigns. Leaving the series is not a change to the
game (`D068`), so it does not clear a request.

**When an undo request and an undo cross.** Jordan's request and Alex's undo of
`Nc6` can be sent at the same moment, each from the version both last saw. Whichever
arrives second would be stale. Both players want `Nc6` undone, and Jordan wants `Nf3`
undone too, which Jordan could do alone once `Nc6` is gone (`D016`). So the second
command completes the first, and either order ends at the position before `Nf3`, with
Jordan to move:

- **The request arrives first.** Alex's undo, stale by exactly that request, counts as
  accepting it, as Alex's Undo does once Alex has seen the request.
- **Alex's undo arrives first.** Jordan's request, stale by exactly that undo, undoes
  `Nf3`, completing what Jordan asked for.

The exception to the stale check is this narrow: the second command's version must be
the version the first command was applied to, and the first command must be the only
change since. Anything else in between (a move, a decline, another request) leaves the
second command stale and refused, as always. The check runs in the game row's locked
transaction, so it cannot pass twice. The game row records the last accepted change
(what it was, who made it, the version it applied to) for this check. The audit trail
is a record, and is not read to decide it.

What each player is told, and what is recorded, follows what actually happened. Each
note shows until the next accepted change to the game.

- **Request first.** Alex's undo accepted a request that was pending. Jordan sees
  "Alex accepted your undo request: g1f3 and b8c6 undone". Alex, who undid one move
  and finds two gone, sees "Jordan had asked to undo g1f3, so both moves were undone".
  The audit trail has `UndoRequested` (Jordan), then `UndoAccepted` (Alex), marked as
  a crossing.
- **Undo first.** No request was ever pending, and Alex accepted nothing. Jordan sees
  "Alex had undone b8c6, so g1f3 was undone too". Alex sees the same note as in the
  other order. The audit trail has `MoveUndone` (Alex), then `UndoRequested` (Jordan),
  completed at once and marked as a crossing, with no `UndoAccepted`.

Each command still increments the version once.

Any other command that crosses the request is stale and refused as before, and the
screen refreshes to show the request. That is ordinary optimistic concurrency
(`D021`), not a fault.

**Finality is unchanged.** A game-ending move, a resignation and a successful draw
claim are final, and no request reaches past them (`D017`, `D018`, `D019`). A game
that has ended has no request pending.

**Who sees what.** Each player's view of the game (`D069`) says:

- whether they may ask;
- whether an undo request is pending that they sent or must answer;
- for the requester, the last answer, or the undo-first crossing;
- for the opponent, a crossing that undid both moves.

Alex sees the request with both moves it undoes: "Jordan asks to undo g1f3 and your
b8c6", with Accept and Decline.

**The dashboard.** A game with a request waiting on the viewer is listed as needing
them, beside the games where it is their move. `M21.19`, which has only undo requests,
uses the singular `pendingRequest` field to name what waits on the viewer. `yourTurn`
is not used for it, because `yourTurn` means "it is your move": it comes from the side
to move, and the game screen shows it as "Your move". Set for Alex, it would contradict
the game, which says "Jordan to move". The row also needs to say why the game needs
Alex. Jordan's own row says "Undo requested" while the request waits, from the same
field. When `M22.3` adds draw offers, it replaces that singular field with required
plural `pendingRequests` so both request types can be represented at once; `D097`
owns that beta contract break, ordering and rendering tests.

**Activity.** Asking, accepting and declining are actions by that player, and record
their last action as moves and undos do (`M19.11`).

**Draw offers.** `M21.19` does not introduce a draw offer or its unused plural API
shape. `D097` later schedules draw offers in `M22.3`, where an undo request and a
draw offer may both be pending in one game. That task owns the plural dashboard
contract and the required simultaneous-state tests.

### Rationale

Players who mis-tap, or who want a casual game to forgive a blunder, can now ask,
and nobody loses a move without agreeing to it. Undoing exactly one move plus its
reply keeps every request answerable from what is on the board.

The game version already serialises every command. Tying the accept to it, and
clearing a request on any other change, means a request is answered only against the
position it was made in. That needs no expiry timer and no cancel command. With no
timer, nothing has to run in the background, and nothing waits on push notifications
(`F25`). The pending request lives in the database, and a later push notification can
be sent from its audit event.

Counting Alex's own Undo as accepting closes a gap: without it, Alex could undo `Nc6`
and quickly play another reply, locking `Nf3` before Jordan could undo it.

Combining crossed commands means the outcome does not depend on whose message reached
the server first. Neither player is asked to tap again for something both already
wanted. The exception to the stale check is limited to the one change in between that
makes the two compatible, so a command is still never applied to a position its sender
did not see.

### Alternatives Considered

- **Undo only the opponent's reply.** Rejected: Alex can already do that alone.
- **Undo any number of moves.** Rejected for now. One move is what was asked for, and
  it is the simplest request to understand.
- **The requester may cancel, or requests time out.** Rejected for simplicity.
  Playing a move withdraws a request in practice.
- **Once declined, a request may not be repeated for that position.** Rejected by the
  owner.
- **Hide Alex's Undo while a request waits.** Rejected by the owner in favour of
  counting it as Accept.
- **"Takeback request" in the documents and code, "undo" on screen.** Rejected: one
  term everywhere.
- **Reuse `yourTurn` on the dashboard.** Rejected: it would contradict the game screen.
- **Refuse a crossed request or undo as stale.** Rejected by the owner: the result
  would depend on arrival order, and both players would have to act again.

### Consequences

- `M21.19` builds it, and it is the first `M21` task to change the server and its
  database:
  - a migration for the pending request, the last answer and the last accepted change;
  - the request, accept and decline commands, and the undo command's accept case,
    with typed refusals and audit events that name their actor (`D078`);
  - the per-viewer game and dashboard fields;
  - the online game screen and dashboard.
- `chess-core` needs nothing new: accepting is `ChessRules.undo` for Alex's side, then
  for Jordan's. Who asked and who agreed are server concerns. Realtime needs nothing
  new either: each change increments the version, which is already announced (`D022`).
- Apps built before `M21.19` do not show requests. This is a beta, and they are
  expected to update. On such an app, Alex's Undo while a request waits still counts as
  accepting, so both moves go without the request ever having been shown. The server
  cannot tell an old app from a new one, and the effect is the one Jordan asked for.
- `D016` is amended, not superseded. `CLAUDE.md`'s product rules, `PRODUCT.md`'s
  *Takebacks / Undo* and `ARCHITECTURE.md` §21 state the rule now. `AGENTS.md` changes
  when `M21.19` lands.
- Nothing here is generalised for the deck-builder (`D044`). Its consented undo is
  designed there.

---

## D092 — Redo Restores the Recorded Undo Operation Until Play Diverges

**Date:** 2026-10-14

**Status:** Accepted

**Amended 2026-10-16 by `D102`:** an accepted move that exactly matches the next
retained action advances through that recorded continuation instead of branching.
The original rule below records what `M21.21` implemented.

**Amends:** `D016`, `D084`, `D086`, and `D091` only by defining what may follow an
accepted Undo or takeback. Their eligibility and operation sizes are unchanged.

**Relates to:** `D017`, `D018`, `D019`, `D021`, `D022`, `D029`, `D061`, `D069`,
`D070`, `D085`, `D090`, `M21.19`, `M21.20`, `M21.21`, `M22.3`

### Decision

The project owner asked for Redo on 2026-10-14. It applies to pass-and-play, games
against the computer, and online games. Redo is persistent game state, not temporary
screen state.

**The unit is the accepted Undo operation.** One Redo restores exactly one preceding
Undo or takeback operation:

- pass-and-play Undo: one ply;
- unilateral online Undo: one ply;
- computer takeback: the human move and recorded computer reply together when both
  were removed, or the human move alone when no reply had been recorded;
- an accepted or crossed online undo request: its two plies together.

An operation that removed two plies is restored atomically. The player never has to
Redo its plies separately.

**The whole forward path is retained.** A game records its ordered moves, their exact
states, the boundary of each Undo operation, and an active-history cursor or an
equivalent representation. Undo moves backward without deleting the later records.
Redo moves forward through the retained operations in their original order. Repeated
Undo keeps the whole path, and alternating Undo and Redo does not discard the
operations still ahead.

Only the Redo command consumes the next retained operation. An ordinary accepted move
starts a new continuation and clears the entire remaining path in the same atomic
write, even if its coordinates happen to match the next recorded move. A resignation,
successful draw claim, or newly played game-ending move also clears the path. A
game-ending move, resignation, and successful draw claim remain final and cannot be
reached past with Undo or Redo (`D017`–`D019`). A finished game never offers Redo.

Navigation, refresh, reconnect, opening another screen, rotation, process recreation,
and app restart do not change the path. Nor does an undo-request status change that
does not change move history. Accepting or crossing an undo request does change move
history and adds its two-ply Undo operation. A Redo is a new board-changing command,
so it clears a pending undo request or last-answer note just as other board-changing
commands do.

**Restoration uses recorded state.** Redo restores the recorded moves and exact
recorded resulting states. It never reconstructs canonical state by replaying move
commands through the rules. Each retained move therefore preserves enough information
to restore the board, side to move, castling rights, en passant target, halfmove clock,
repetition counts, and result state where applicable (`D029`, `D061`). A computer move
that was already recorded is restored exactly and never chosen again by
`ChessEngine`. If a takeback removed only a human move because no computer reply
existed, Redo restores that human move and the ordinary one-search computer-turn flow
may then continue.

**Authority and persistence follow the game mode.** Local games keep the path in the
same SQLDelight database as the unfinished game (`D084`, `D085`, `D090`), in atomic
writes with canonical state and move history. Online games keep it in PostgreSQL as
canonical server state. It survives reopening from another client installation; the
client is never its authority.

For an online game, Redo is offered only to the player whose turn it is in the
position immediately before Redo. The server validates that actor, the complete next
operation, the live game state, and `expectedVersion` in the locked transaction. One
accepted Redo operation increments the version once, writes one audit event that names
the actor, game, series, restored moves, and one- or two-ply size, and uses the existing
version-only realtime announcement (`D021`, `D022`). A stale or concurrent Redo can
apply at most once.

Per-viewer APIs expose only whether Redo is available and any safe display information
the screen needs. They do not expose stored snapshots, another player's hidden data,
or persistence details (`D069`, `D070`). Redo adds no dashboard request type and does
not change `M21.19`'s singular undo-only `pendingRequest`. `M22.3` owns `D097`'s
required plural replacement when draw offers make simultaneous request types
possible.

### Rationale

Redo is useful only if Undo is reversible after leaving and reopening the screen. An
in-memory stack would make the same game behave differently after process death, and
re-running rules or the computer engine could produce a different continuation.
Treating the Undo operation as the unit also preserves the meaning players already see:
a computer takeback and an agreed online two-ply undo are each one action.

An explicit cursor or retained suffix makes repeated and alternating Undo/Redo
well-defined. Requiring the Redo command, rather than recognizing a manually repeated
move, keeps command intent, operation boundaries, online authorization, audit, and
optimistic concurrency unambiguous.

### Alternatives Considered

- **Keep one in-memory redo item.** Rejected: it loses repeated history and fails after
  Back, process death, restart, or another online installation.
- **Re-run moves through `ChessRules`, or ask the engine again.** Rejected: the restored
  state or computer reply could differ, and `D061` requires snapshot restoration.
- **Redo each ply separately.** Rejected: it splits one accepted takeback or agreement
  into actions the player did not perform separately.
- **Treat manually replaying the same coordinates as Redo.** Rejected: an ordinary move
  is a new branch, while Redo is an explicit restoration with different persistence,
  authorization, and audit semantics.
- **Let the online client own the path.** Rejected: it would disagree across
  installations and bypass server validation.

### Consequences

- `M21.21` plans the implementation across Android UI/state, local SQLDelight
  persistence, server/API, PostgreSQL, and tests. `chess-core` changes only if a focused
  `canRedo`/`redo` query-and-transition pair is genuinely needed; this decision creates
  no generic history framework.
- Both persistence layers need forward-only migrations. Undo must retain the removed
  records and their operation boundary instead of deleting them; Redo, Undo, branching,
  and terminal clearing must update the cursor/path and canonical state atomically.
- Computer Redo must invalidate a stale search before changing the game. Restoring a
  recorded reply makes no engine call; restoring a human-only operation may begin the
  normal single search afterward.
- Completed-history review remains read-only. Redo changes an unfinished game's active
  history only and does not create a new kind of dashboard wait.

---

## D093 — The Backlog Keeps Active Milestones, and Archives Finished Ones by Phase

**Date:** 2026-10-14

**Status:** Accepted

**Relates to:** `D026`, `D062`, `D072`, `CLAUDE.md` *Document Precedence*,
`docs/AUTONOMOUS-DEVELOPMENT.md`

### Decision

The project owner asked on 2026-10-14 for the backlog to stop being one file.

- **`docs/BACKLOG.md` keeps its path and its role.** It holds *Status Values*,
  *Task Selection Order*, the rules for adding and finishing milestones, a
  **milestone index** (one row per milestone: ID, title, where it is, `Done` or
  `Active`), and **every active milestone in full**. Work is read and recorded here.
- **Finished milestones are archived in `docs/backlog/`,** grouped by phase, one
  file per group, named by its range with two-digit milestone numbers, so they
  sort in order: `M01-M05.md` (local chess), `M06-M13.md` (the
  server and online play), `M14-M17.md` (the multiplayer client through the friend
  beta), `M18-M20.md` (the platform review and generalization) and `M21.md` (the AI
  opponent and local games). Task `M19.9` is in `docs/backlog/M18-M20.md`.
  Milestone headings are unchanged, so their anchors are unchanged.
- **Finishing a milestone** moves it, unchanged, into a new archive file named by
  its range, in the commit that marks its last task `DONE`. Several milestones that
  finish together may share one. **Archive files are never added to or renamed,**
  so links into them keep working.
- **Precedence is unchanged.** `docs/BACKLOG.md` and the archives share `BACKLOG`'s
  rank in `CLAUDE.md`'s precedence list.
- **Task selection reads `docs/BACKLOG.md` only.** Archived milestones are finished.
- `D072` is unchanged: the backlog still holds only scheduled work.

### Rationale

The file had reached about 9,000 lines, almost all of it finished history, while
only the active milestone is read during work. Keeping that milestone in
`docs/BACKLOG.md` leaves one file to read and edit. Grouping the history by phase
keeps it to a handful of files, each about one stretch of the project.

### Alternatives Considered

- **One file per milestone.** Tried first, the same day, and rejected by the owner
  as too scattered: twenty-two files, some under a hundred lines.
- **One archive file.** Rejected: it would be about 9,000 lines, the same problem.
- **Groups sized by line count.** Not chosen: the cuts would fall mid-phase.
- **Leave it as one file.** Rejected by the owner.

### Consequences

- `M1`–`M21` moved unchanged into the five archives, except that relative links in
  them now go up one directory. Links into a specific milestone name its archive.
- `CLAUDE.md`, `AGENTS.md`, `README.md`, `docs/AUTONOMOUS-DEVELOPMENT.md` and
  `docs/DEVELOPMENT.md` describe the layout. `evals/runs/` reports keep their old
  references, because they describe past commits.

---

## D094 — The Owner Integrates `main` and `codex-autopilot` by Hand

**Date:** 2026-10-14

**Status:** Accepted

**Supersedes:** `D079` entirely. It restores `D026`'s human integration step.

**Relates to:** `D026`, `D079`, `docs/INDEPENDENT-EVALUATION.md`

**Amended by `D117`, from its cutover:** updating `main` then produces a stage release, and
production changes only through an approved run (`D120`). Who updates `main` does not change.

**Amended 2026-12-29:** a push or pull request that changes Markdown files only no longer
starts a `CI` run, on `main` too (see *Amendment — 2026-12-29* below). It replaces "does not
wait for its run" under *Kept from before*, because there is no run.

### Decision

- **Claude commits and pushes to `claude-autopilot` only.** It does not push, merge,
  rebase or force-push `main` or `codex-autopilot` without the owner's explicit
  authorization for that action. The standing exception is the evaluator's
  checkpoints on `codex-autopilot` under `docs/INDEPENDENT-EVALUATION.md`.
- **The owner brings `main` up to date by hand**, which also deploys the beta through
  Render, and brings `codex-autopilot` up to date by hand.
- **No branch is force-pushed without the owner's explicit authorization,**
  `claude-autopilot` included. `D079`'s standing rebase-and-`--force-with-lease`
  exception goes with it. If `main` diverges from `claude-autopilot`, Claude carries
  on with `claude-autopilot` and reports the divergence; it does not reconcile them
  unless the owner asks.
- **An authorization covers the action it names, once.** It does not become a
  standing permission.
- **Kept from before:**
  - the green required CI run for a pushed `claude-autopilot` commit still gates the
    next task (`D026`);
  - a commit that changes Markdown files only still does not wait for its run (the
    owner, 2026-10-01);
  - `git diff --check`, and a green local `./gradlew build` before a task is `DONE`,
    are unchanged.

### Rationale

The owner wants to choose when work reaches `main` and the beta.

### Alternatives Considered

- **Keep `D079`.** Rejected by the owner on 2026-10-14.
- **A pull request per task.** Not chosen: the owner merges in whatever way suits
  them.

### Consequences

- `CLAUDE.md`, `AGENTS.md`, `docs/AUTONOMOUS-DEVELOPMENT.md` and
  `docs/DEVELOPMENT.md` drop the procedure for updating `main` and
  `codex-autopilot`.
- `main` and `codex-autopilot` can lag `claude-autopilot` by any number of commits.
  The evaluator still fetches before it starts (`docs/INDEPENDENT-EVALUATION.md`).

### Amendment — 2026-12-29: no `CI` run for Markdown-only changes

The project owner decided this, for `claude-autopilot` and `main` alike.

- **`ci.yml` ignores `**/*.md`** on both its triggers. A push, or a pull request to `main`,
  whose every changed file is Markdown starts no `CI` run. If anything else changed, it runs.
- **GitHub judges a push as a whole.** Code and documentation commits pushed together get one
  run, for the last commit, and it covers them all. A pull request is judged by its whole
  diff, so one that contains code still runs after a Markdown-only push.
- **An earlier code commit still needs its own green run,** or the run of the push that
  included it, before the next task starts. A Markdown-only commit after it neither replaces
  that run nor excuses it.
- **The other workflows are unchanged.** `infra-check.yml` still runs when Markdown under
  `infra/` changes, because one of its tests reads `infra/gce/RUNBOOK.md`.

**Why:** the build reads no Markdown, so such a run only repeats the previous commit's result.
`D079` had considered `paths-ignore` and not chosen it; the owner has now chosen it.

**Accepted trade-off,** which applies now, because releases to the VM have been on since 2026-12-28
(`D117`, `D120`): a release needs a passed `CI` run for that exact commit on `main`.

- A Markdown-only commit pushed to `main` by itself has no run, so it cannot be released to stage.
- If one lands while a code commit's run is still going, that code is not released
  automatically, because an automatic run publishes only `main`'s newest commit. Once its run
  is green, it can still be released by hand.

---

## D095 — One Active Chess Series per Pair, and Leaving Ends Its Current Game

**Date:** 2026-10-14

**Status:** Accepted

**Supersedes:** `D053` rule 1 (parallel chess series) and `D065`'s series-offer
contract. It supersedes `D068` where that decision leaves the current game playable;
`D068`'s participant-only, idempotent endpoint and realtime notification remain.

**Relates to:** `D012`, `D014`, `D015`, `D021`, `D050`, `D053`, `D065`, `D068`,
`D093`, `M19.4`, `M19.8`, `M22.1`, `M22.8`

### Decision

**One active chess series per exact participant pair.** Two chess players may have
at most one `ACTIVE` series together. Play opens that series when it exists and
creates one otherwise. There is no offer to start another and no supported
`another=true` path. An obsolete client asking for another series receives a conflict
that tells it to update; the server never creates the parallel series.

This is a chess rule. Whether a future Deck Builder table permits more than one
active series is designed with `F26`, not inferred from this decision.

**Existing conflicts are deleted.** `M22.1` uses a forward-only migration that keeps
the newest active chess series for each pair by deterministic
`created_at DESC, id DESC` order and deletes every older conflicting series with all
dependent games, moves, requests, state and audit/history rows. The project owner
explicitly chose deletion over preservation or compatibility for data that obstructs
this invariant. Closed historical series do not conflict and remain. After cleanup,
the database enforces uniqueness for chess only: a trigger, or equivalently strong
database mechanism, locks the table row and rejects a second `ACTIVE` chess series.
It does not decide the cardinality of another game type.

**Leaving ends the game and the series together.** `POST /series/{id}/leave` is one
locked transaction:

- if any move has ever been accepted in the current game, that game ends as a
  resignation by the leaver, with the other player winning;
- if no move has ever been accepted, the current game is deleted without a result;
- the series closes and no rematch is created.

An undone game whose active move list is empty is still a started game if a move was
accepted earlier; leaving it is resignation rather than deletion. A closed series
never has an unfinished game. Ordinary Resign remains different: it ends the current
game but leaves an active series to create its automatic rematch.

“Ever accepted” is stored as a durable `games.has_started` fact. The first accepted
ordinary move sets it in the move transaction, and Undo, Redo, request changes and
all later commands never clear it. Existing rows are backfilled from durable evidence
of an accepted move, including audit events, active history or redo history; a row
with no such evidence remains false.

The operation remains participant-only and idempotent. Every transaction that may
end a game and settle its series locks the series row before the game row; Leave uses
the same order. Whichever wins, the committed outcome contains no unfinished game in
a closed series and creates no game after the leave. The shared order is required so
the race cannot deadlock.

### Rationale

Parallel series produced indistinguishable dashboard and history entries and made one
friend row point arbitrarily at one game. More importantly, "Leave series" normally
means the player has left the game being played, not that they intend to keep playing
it while only disabling a future rematch. Ending both at once removes the otherwise
surprising closed-series/unfinished-game state.

Deleting never-started games avoids recording a loss for a game nobody played.
Treating every started game as resignation gives a clear result and prevents leaving
from erasing played activity.

### Alternatives Considered

- **Preserve or grandfather parallel series.** Rejected by the owner; obstructing
  legacy data may be deleted.
- **Return an existing series to obsolete `another=true` clients.** Rejected; no
  compatibility behavior is required.
- **Close the series but let its current game finish.** This was `D068` and was
  rejected as contrary to the meaning of leaving.
- **Delete every current game on leave.** Rejected for started games because it would
  erase play and avoid a deserved resignation result.

### Consequences

- `M22.1` is unblocked. It owns the destructive migration, constraint, removal of
  `SeriesOffer`/`startAnotherSeries`, atomic Leave behavior, UI changes and races.
- `M22.8` is closed as covered: the owner confirmed that Leave is the control for
  stopping rematches, so a second switch would add no behavior.
- `D053` rule 2 remains: removing a friend changes only the friend graph.
- Completed history remains readable. There is no dashboard projection for a closed
  series with an unfinished game after `M22.1`.

---

## D096 — Friend Rows Show a Lifetime Chess W-L-D Record

**Date:** 2026-10-14

**Status:** Accepted

**Relates to:** `D004`, `D048`, `D069`, `M22.1`, `M22.4`, `M22.5`, `F30`, `F31`

### Decision

Each friend row in the dashboard's FRIENDS section shows a compact chess record in
the form `<wins>-<losses>-<draws> W-L-D`, from the viewer's perspective.

The record counts every finished chess game between those two users across every
series, active or closed. Every draw termination counts as a draw. Unfinished games,
deleted zero-move games and games of another game type do not count.

The server computes the totals from canonical stored results and returns them in the
dashboard DTO. The Android client formats the supplied counts and exposes an
accessibility description that speaks wins, losses and draws; it never derives the
record from locally available history.

The record is a required, non-null wire field. The server always supplies explicit
counts, including a genuine `0-0-0`. A missing field is an incompatible response,
not a value the client defaults or hides. Beta APK/server versions need not
interoperate.

### Rationale

The FRIENDS row is where a player chooses whom to play and is the smallest useful
place for the relationship's record. A lifetime count has one stable meaning even
when several historical series exist, and the same statistics model can later feed
detailed profiles and statistics.

### Alternatives Considered

- **Current or most recent series only.** Rejected: it makes the record change scope
  when a series ends and hides the rest of the relationship.
- **Show it only on the game screen or a future profile.** Rejected: the owner chose
  the compact FRIENDS-row display.
- **Count on Android.** Rejected: partial client history is not canonical.

### Consequences

- `M22.4` is unblocked and supplies `M22.5`'s head-to-head record dependency.
- `F30` may add richer breakdowns later without changing this lifetime total.
- Queries and indexes must be measured against the dashboard's whole friend list;
  an N+1 query is not acceptable.

---

## D097 — Draw Offers Are Timeless Requests That May Coexist with Undo Requests

**Date:** 2026-10-14

**Status:** Accepted

**Amends:** `D019` by adding post-MVP draws by agreement, and `D091` by allowing a
draw offer and undo request to coexist instead of every request-only command clearing
the other request.

**Relates to:** `D004`, `D017`, `D018`, `D021`, `D022`, `D069`, `D070`, `D091`,
`M21.19`, `M22.3`

### Decision

Draw offers apply to unfinished online chess games. Either participant may offer a
draw at any time, whether or not it is their turn. At most one draw offer is pending
per game. It has no timer and no separate Cancel action. The opponent accepts or
declines it. Acceptance immediately finishes the game as an agreed draw and performs
the ordinary atomic series settlement.

After a decline, the game accepts no new draw offer until an ordinary chess move has
been accepted. Undo or Redo does not lift that restriction. This prevents immediate
repeat offers while keeping the rule visible and deterministic.

**Requests coexist.** A game may hold one draw offer and one undo request at the same
time, in either direction. Creating, declining, or otherwise changing request-only
metadata does not invalidate the other request. The dashboard exposes all pending
requests in a stable order: undo request, then draw offer. `yourTurn` continues to
mean only whose turn it is to move; `waitingOnYou` also becomes true for any request
the viewer must answer.

**Gameplay changes invalidate both.** Any change to the board, active move history or
result clears both pending requests in the same transaction. This includes a move,
Undo, Redo, resignation, a draw claim, accepting an undo request, and accepting a draw
offer. Declining either request is request-only and preserves the other.

An answer remains valid through intervening request-only versions but never through
an intervening gameplay change. Persistence therefore records a gameplay-state
revision separate from the general observable version, or an equivalent durable fact
that proves the board, active history and result are unchanged. The overall game
version still increments for accepted request commands so realtime clients refresh.

### Rationale

Asynchronous games may wait much longer than a useful timer, so expiry by time would
be arbitrary. Either player should be able to propose an agreement without waiting
for their turn. Requiring a move after a decline prevents harassment by repeated
offers. Draw and undo requests describe independent proposals, so merely creating or
declining one should not silently erase the other.

The existing single game version cannot by itself distinguish a request-only update
from changed play. Making that distinction explicit preserves optimistic concurrency
without contradicting the decision that both request types can coexist.

### Alternatives Considered

- **A timer.** Rejected for asynchronous play.
- **Only the side to move may offer.** Rejected; an agreement is not a chess move.
- **Allow another offer immediately after decline.** Rejected as request spam.
- **Only one request of any kind.** Rejected; the owner chose coexistence.
- **Invalidate one request whenever the other changes.** Rejected; request-only
  changes do not invalidate each other.

### Consequences

- `M22.3` follows `M22.2` and owns storage, commands, audit events, per-viewer projection,
  dashboard pluralization, UI, realtime refresh and tests.
- `M22.3` makes one beta contract break: delete singular `pendingRequest` and replace
  it with required, non-null `pendingRequests` in stable undo-then-draw order. The
  server always emits the list, including when empty; the client has no default or
  legacy fallback, so a missing field fails as an incompatible response. Old APKs
  need not work with the new server, and new APKs need not work with an old server.
- The implementation must test request-only interleavings and every gameplay change
  that clears both requests, not only ordinary moves. A move that advances `D102`'s
  retained continuation is still a gameplay change and clears both.

---

## D098 — Username Changes Wait for Real Authentication and Tombstone Old Names

**Date:** 2026-10-14

**Status:** Accepted

**Amends:** `D008` by defining how a deliberately changed old username remains
reserved.

**Relates to:** `D006`, `D082`, `D083`, `D093`, `F5`, `F13`, `F35`, former `M22.9`

### Decision

Username changes are not implemented under the prototype claim-by-username identity
model. They depend on `F13` replacing that model with real authentication. Once that
exists, only the authenticated owner of the shared user may rename it.

Every previous normalized username becomes a permanent unavailable tombstone. It is
never assigned to another user, does not resolve to the renamed account in search,
and is not accepted as a login or account-recovery alias. The immutable `users.id`
continues to own friendships, groups, profiles, games and history.

`M22.9` is removed from the scheduled milestone and restored to `docs/FUTURE.md` as
`F5`, ordered after its `F13` dependency.

### Rationale

The current prototype lets anyone claim an account by typing its username. Allowing
a security-sensitive rename under that model would make impersonation and account
takeover easier, not solve them. A permanent tombstone prevents a later user from
impersonating the old identity, while keeping the old name out of discovery respects
the reason someone may have renamed themselves.

### Alternatives Considered

- **Implement renames before real authentication.** Rejected as insecure.
- **Keep the old name as a searchable alias.** Rejected because a rename may be
  intended to leave an old public identity behind.
- **Release the old name immediately or after a delay.** Rejected because another
  user could impersonate the identity known by that name.

### Consequences

- `F13` must define authenticated account ownership before `F5` can be scheduled.
- The username schema will eventually need a tombstone/previous-name reservation
  that participates in case-insensitive uniqueness without appearing in searches.
- Existing friends continue to point to the same user ID and see the new name.

---

## D099 — Profiles Show Relationship Information to Friends and Shared-Group Members

**Date:** 2026-10-14

**Status:** Accepted

**Relates to:** `D048`, `D069`, `D076`, `D082`, `D096`, `M22.4`, `M22.5`

### Decision

The ChessGame profile for another user shows exactly:

- their current username;
- the month and year they joined in UTC, not the exact timestamp;
- their lifetime chess `W-L-D` record against the viewer (`D096`);
- the groups the subject and viewer currently share.

A viewer may open the profile only when the two users are current friends or current
members of at least one shared group. The server checks that relationship for every
read and returns only the intersection of their groups, never the subject's complete
membership. An unrelated caller receives `404`, so the response does not confirm
whether an arbitrary user or profile exists. The route identifies the subject by
immutable user ID, never by mutable username.

The profile is reachable from a friend row and another user's shared-group member
row. The viewer's own member row is not a profile-navigation entry. Because the
shared user spans products (`D082`), username and join date are shared identity data;
the ChessGame app shows its chess-specific head-to-head record. If the qualifying
relationship disappears after a row was loaded, the app presents the resulting
`404` as an ordinary unavailable profile with Back.

### Rationale

These fields help players recognize the person and understand their existing playing
relationship without creating a public profile system. Month/year is useful context
without exposing an exact account-creation timestamp. Showing only shared groups
avoids leaking unrelated memberships.

### Alternatives Considered

- **Public profiles for every signed-in user.** Rejected as unnecessary exposure.
- **Friends only.** Rejected because a shared group already authorizes the players to
  find and play each other.
- **Show every group the subject belongs to.** Rejected as a privacy leak.
- **Add avatars, biography, status or presence.** Deferred; none is needed for
  `M22.5`'s relationship profile.

### Consequences

- `M22.5` is unblocked once its `M22.4` data dependency is complete.
- Profile DTOs are per-viewer projections and must not be cached across viewers.
- Losing the last qualifying relationship removes access immediately.

---

## D100 — Online Review Is for Finished Games from the End Screen and History

**Date:** 2026-10-14

**Status:** Accepted

**Amended 2026-10-15 by `D101`:** review positions come from server projections
of recorded positions, not from replaying coordinate moves through the client's
rules.

**Amended 2026-10-18 by `D105`:** Review will render only the move prefix through
its displayed ply, identify that ply's move as current and scroll that move into
view without moving Start, Previous, Next or End. Its finished-game-only scope and
recorded-position source remain unchanged.

**Relates to:** `D004`, `D061`, `D069`, `D070`, `M21.3`, `M21.16`, `M22.7`,
`M22.10`

### Decision

A finished online chess game offers ply-by-ply Review in both places a player expects
it:

- on the game-ending screen;
- when the finished game is opened from History.

Only finished games may enter review. An active online game always opens its live,
server-authoritative board and never offers the review mode.

Review reuses the local review's Start, Previous, Next and End interaction and shows
the SAN move list from `M22.7`. For each ply, the server projects the move's
canonical coordinate form and required SAN plus a safe board-position view derived
from the recorded `MoveRecord.positionBefore`, then includes the view of the final
canonical state and result. Raw persistence snapshots do not leave the server. These
are the same records that make Undo exact; neither server nor client replays a
historical move chain to construct them. The client only steps through that read-only
projection. Missing or invalid move context is a server invariant failure and Review
is unavailable; coordinate notation is never a player-facing fallback.

### Rationale

The end screen serves immediate review, while History makes it available later.
Restricting it to completed games prevents a historical position from being confused
with the live board or used as a second interaction mode during play.

### Alternatives Considered

- **History only.** Rejected because the natural moment to review is immediately
  after the game.
- **End screen only.** Rejected because review should remain available later.
- **Review active games.** Rejected because the active screen must remain the clear
  view of authoritative current play.

### Consequences

- `M22.10` is unblocked after `M22.7` supplies SAN move lists.
- No new canonical game state or replay engine is introduced. The review endpoint
  projects state already recorded for history and Undo.
- Authorization remains the same as opening the completed game from History.

---

## D101 — Game History Uses Structured Actions, Recorded-State Undo, and Required Display Projections

**Date:** 2026-10-15

**Status:** Accepted

**Amended 2026-10-16 by `D102`:** where a ruleset retains a future, a submitted
structured action with the exact recorded predecessor advances it; a mismatch
branches. Each ruleset defines matching with its own action and state types.

**Amends:** `D020`'s audit-retention wording, `D056`, the snapshot-projection
wording in `D069`, and the review-construction part of `D100`.

**Relates to:** `D020`, `D029`, `D054`–`D056`, `D061`, `D069`, `D070`, `D092`,
`F26`, `M22.2`, `M22.6`, `M22.7`, `M22.10`

### Decision

Chess and the Deck Builder independently implement this common game-history
architecture with ruleset-specific types. Neither game's architecture is derived
from, subordinate to, or the template for the other's:

1. **Canonical current state** is stored directly and is never rebuilt by replaying
   commands.
2. **Active history** stores structured actions and the exact recorded state needed
   to restore or inspect their boundaries. Chess uses `MoveRecord(move,
   positionBefore)`; the Deck Builder uses its own ordered action records and full
   snapshots at independently undoable boundaries (`D061`).
3. **Undo retention** keeps complete removed operations and recorded states. Undo
   restores a recorded snapshot. Where a ruleset offers Redo, it restores the exact
   retained operation. Neither executes old actions through current rules.
4. **Audit history** is append-only during normal operation and separate from active
   history. Undo may remove an action from active play, but it never erases the fact
   that the action, Undo or Redo occurred. While the product remains in beta,
   intentional hard deletion may remove any beta data, including audit rows;
   append-only is not a beta-data preservation guarantee.
5. **Player-facing history** is a required projection of structured actions and
   recorded outcomes. The server produces it for remotely coordinated games;
   device-authoritative local games derive the same presentation from their local
   records. It is not raw audit data and is not reconstructed by rule replay.

For chess, every player-visible move is SAN produced from the move and its recorded
pre-move position. Wire DTOs also carry the canonical coordinate form for identity
and diagnostics, but SAN is required and the UI never falls back to coordinates.
Active move lists, draw-claim wording, undo requests, undo notes and finished-game
review all follow that rule. Accepted or crossed undo notes obtain their move context
from the retained Redo operation; pending and declined requests obtain it from active
move records.

For the Deck Builder, the projection contains ruleset-specific semantic entries and
required human-readable text derived from its action records and materialised random
outcomes. Hidden information is projected or redacted under `D069`; raw snapshots,
deck order, seeds and raw audit rows never leave the server.

The common architecture does **not** mean one generic `Action`, `HistoryEntry` or
wire DTO shared between the games. What is common is the layering and invariants
above. Chess keeps chess moves and SAN; the Deck Builder keeps card actions,
outcomes and its own wording.

### Rationale

Client replay makes display depend on the installed rules version and can produce a
different past after a rules fix. Display strings used as canonical history lose the
structure needed for Undo, validation and alternate presentation. One universal
event type would instead couple unrelated rulesets. Structured ruleset history plus
recorded states gives both games exact restoration, trustworthy review and consistent
player wording without conflating their rules.

### Consequences

- `M22.7` adds required SAN to the chess `MoveView`, replaces online string move
  lists with that structured view, and uses it for coordinate-only undo wording.
  Missing SAN or its recorded context is an invariant/protocol failure, not a
  fallback case.
- The beta cutover deletes all pre-cutover pending undo requests and last-answer
  notes and clears `last_change_kind`, `last_change_actor`, `last_change_version`
  and `last_change_move` before the new DTOs are served. No compatibility DTO or
  legacy coordinate display remains.
- `M22.10` returns a finished-game review projection built from recorded positions.
  Android steps through it but does not replay moves to manufacture positions.
- `F26` must implement the common architecture by designing Deck Builder action
  records, undo snapshots and history projection together. It may share
  infrastructure and UI contracts with chess, but neither implementation delegates
  to the other and there is no ruleset-neutral action schema.

---

## D102 — Matching Play Advances the Retained Continuation

**Date:** 2026-10-16

**Status:** Accepted

**Amends:** `D092`'s rule that only the explicit Redo command consumes retained
history and that manually repeating the same move always branches. `D092`'s Undo and
Redo eligibility, accepted operation sizes, exact-state restoration, persistence and
finality rules remain.

**Relates to:** `D017`–`D019`, `D021`, `D029`, `D061`, `D069`, `D070`, `D086`,
`D091`, `D092`, `D097`, `D101`, `M21.21`, `M22.2`, `M22.3`, `M22.12`, `F26`

### Decision

**A retained future is a continuation, not merely a Redo stack.** After Undo, the
game retains an ordered suffix of structured actions, their exact recorded states,
and the boundaries of the accepted Undo operations that removed them. Explicit Redo
continues to restore the next complete one- or two-ply operation. An ordinary
submitted action may instead advance one structured action along that same future.

**Matching requires canonical identity and the exact predecessor.** A submitted
action matches the next retained action only when its ruleset-specific structured
identity matches and the complete current canonical state equals that action's
recorded predecessor. For chess, identity is `from`, `to` and promotion. SAN,
player-facing wording and visible-board equality are not identity. Side to move,
castling rights, en passant, halfmove and repetition state, result and every other
canonical field participate in the predecessor comparison.

**Matching consumes one action and preserves the suffix.** The matching action is
accepted as the player's current action, appended to active history, removed from the
front of the retained continuation, and restored to its recorded resulting snapshot
without executing the old action through current rules. Every later retained action
stays in order. The consumed action is not still redoable; consuming the last action
empties the continuation.

Undo-operation boundaries and retained action boundaries remain distinct. If manual
play consumes the first action of a retained two-ply operation, the recorded reply
becomes the next one-action retained operation. Explicit Redo before that partial
consumption still restores the original complete operation atomically. Nothing is
duplicated, silently discarded or reconstructed from audit.

**Only a mismatch branches.** A different legal action is accepted normally, starts
a new continuation, and clears the entire retained suffix in the same atomic write.
Resignation and a successful draw claim still clear it. A matching game-ending move
is a newly accepted move: it produces its ordinary final result and clears anything
still ahead. `D017`–`D019` remain final, and a finished game never offers Undo or
Redo past that result.

**Authority follows the game mode.** Pass-and-play lets the side to move advance its
matching action. Online, the server checks participant, turn, version, canonical
predecessor and action identity in the locked move transaction, increments the
version once, and atomically writes state, active history, retained continuation and
request metadata. A manually submitted matching move is audited as `MoveMade` because
the actor used the move command; `MoveRedone` remains the event for explicit Redo.
Stale and concurrent commands keep `D021`'s behavior.

An online matching move never silently performs the opponent's retained reply. The
reply remains for that opponent, who may explicitly Redo it, submit the same move to
advance it, or make a different legal move and branch.

In a computer game, a matching human move consumes only that action. When the
recorded computer reply is next, the computer-turn driver restores that exact reply
and snapshot with no `ChessEngine` search. It first invalidates any in-flight search.
If no matching recorded reply remains, the ordinary one-search computer turn runs.

**Gameplay invalidation is unchanged.** Matching play changes the board and active
history. It clears pending undo-request metadata like every accepted move (`D091`),
and after `M22.3` it clears any pending draw offer too (`D097`). Request-only changes
still preserve the continuation and do not invalidate each other.

**The rule is part of the common history architecture.** Under `D101`, a ruleset
whose Undo retains a future distinguishes an action that matches that future from one
that diverges. Chess uses chess move records and exact positions. The Deck Builder
will use its own structured action identities, snapshots and barriers. Neither game
inherits the other's concrete type or schema, and this decision creates no generic
cross-game action model.

### Rationale

Repeating the exact action just undone does not create a different line of play. It
returns to the recorded continuation the player already had. Discarding every later
action in that case makes the retained history depend on whether the player pressed
Redo or made the same choice on the board, even though both choices reach the same
recorded action boundary.

Matching only the structured action is insufficient: two positions can show the same
pieces while differing in castling, en-passant, move-count or repetition state. The
exact predecessor requirement prevents a visually similar but canonically different
position from attaching to the wrong future. Restoring the recorded result retains
`D061`'s protection from later rules changes.

Consuming one action rather than silently restoring the rest of a grouped operation
preserves player agency online. The operation boundary still matters to explicit
Undo and Redo, while action boundaries define whether manual play follows or leaves
the recorded line.

### Alternatives Considered

- **Keep `D092` unchanged.** Rejected: an identical action is not a genuine branch
  and should not destroy later retained play.
- **Compare SAN or visible boards.** Rejected: display is not identity, and hidden
  canonical state affects future legality and draw rules.
- **Restore the complete grouped operation after its first action matches.** Rejected
  for online games because it would silently play the opponent's move.
- **Replay the matched action through current rules.** Rejected by `D061`; canonical
  restoration uses its recorded result.
- **Create one generic continuation type for Chess and the Deck Builder.** Rejected
  by `D044` and `D101`; only the history invariants are shared.

### Consequences

- `M22.2` is the second executable M22 task and implements this correction in
  `chess-core`, local SQLDelight persistence, computer state, the authoritative
  server/PostgreSQL path and Android behavior. It is not implemented by this
  decision.
- Persistence must support consuming part of a retained multi-action operation while
  preserving its remaining records and exact snapshots atomically.
- Move handling must distinguish a matching continuation from a divergent branch,
  while explicit Redo keeps its existing complete-operation behavior.
- `M22.3` tests that a matching continuation move clears both pending request types.
  `M22.12` tests that tap and drag reach the same continuation logic.
- The player UI needs no new command or confirmation. Existing Undo and Redo controls
  remain; Redo stays available whenever a retained action remains for the side to
  move.

---

## D103 — Milestones Archive Only After Explicit Owner Closure

**Date:** 2026-10-17

**Status:** Accepted

**Amends:** `D093` only where it made completion of the last task automatically
finish and archive its milestone. `D093`'s file layout, naming, immutable archives,
links, precedence and task-selection source remain.

**Relates to:** `D026`, `D062`, `D072`, `D093`, `D094`,
`docs/AUTONOMOUS-DEVELOPMENT.md`

### Decision

Completing the last currently scheduled task does not close or archive a milestone.
The milestone remains in `docs/BACKLOG.md` in full and its index row remains
`Active`, even when all of its current tasks are `DONE`. This deliberately leaves
room for the owner to add refinements before declaring the milestone finished.

Only an explicit owner instruction to close or archive a named milestone authorizes
moving it to `docs/backlog/`. Every task in it must already be `DONE`. That separate,
owner-authorized change follows `D093`'s archive naming and grouping, points the index
row to the archive as `Done`, and never adds to or renames an existing archive.

An active milestone with no `TODO` contributes no autonomous task and does not block
eligible work in a later active milestone. If no unblocked `TODO` exists anywhere,
the autonomous loop stops for an exhausted backlog and leaves every unclosed
milestone active. Existing archives `M1`–`M22` remain unchanged.

### Rationale

The owner may discover small adjustments after the initially scheduled work passes.
Automatic archiving made the milestone appear closed before that review and made a
follow-up awkward because immutable archives cannot be extended. Separating task
completion from owner closure preserves accurate task status while keeping a clear
moment for final milestone review.

### Alternatives Considered

- **Keep automatic archiving with the last task.** Rejected because it closes the
  milestone before the owner has finished adding tweaks.
- **Reopen an archive when another task appears.** Rejected because it conflicts
  with `D093`'s immutable archives and stable links.
- **Block later milestones while an all-`DONE` milestone awaits closure.** Rejected
  because closure is an owner's organisational checkpoint, not an implementation
  dependency.

### Consequences

- `docs/BACKLOG.md`, `CLAUDE.md`, `AGENTS.md`, `README.md`,
  `docs/DEVELOPMENT.md` and `docs/AUTONOMOUS-DEVELOPMENT.md` distinguish task
  completion from owner closure.
- M23 and future milestones remain `Active` until the owner explicitly closes them.
- Autonomous selection still considers every active milestone and chooses the
  lowest-numbered eligible `TODO`; a completed-but-unclosed milestone adds none.

---

## D104 — Captured Pieces and Material Are Derived Display Projections

**Date:** 2026-10-17

**Status:** Accepted

**Relates to:** `D004`, `D061`, `D069`, `D073`, `D087`, `D101`, `D102`,
`M22.7`, `M22.11`, `M23.1`

### Decision

Every live chess game screen will show two compact, non-interactive captured-piece
rows (`M23.1`). A row represents pieces captured **by** its named player, not that
player's missing army. It names the player and colour; its glyphs therefore use the
captured opponent pieces' colours. Online uses the opponent's username and "You",
the computer game uses "Computer (<level>)" and "You", and pass-and-play names White
and Black.

Rows follow board orientation rather than the current turn. The side at the top of
the board owns the upper row and the side at the bottom owns the lower. In a
one-column layout they sit immediately above and below the board. In a two-pane
layout both move near the top of the right panel, after game/player identification
and before controls, so `D073`'s maximum left-hand board size is unchanged.
Pass-and-play consequently keeps Black above and White below without turning status
or controls (`D087`). Completed-game review is outside `M23.1`.

The rows reuse the board's piece artwork and styling, stay about 36–44 dp tall, and
use a subtle theme-appropriate tint without card or control decoration. They order
pieces queen, rook, bishop, knight, pawn; repeat individual glyphs where width allows
and compact repeats to `×N` on narrow screens. An empty row keeps its label, tint and
height and draws nothing where the pieces would be; only its accessibility summary says
"No captures" (amended 2026-10-18, below). Only the side leading in the current position's material shows `+N`.
Material uses the project owner's chosen queen 9, rook 5, bishop 3.25, knight 3 and
pawn 1 scale. Quarter-point advantages are shown exactly, whole values omit `.00`, and
`+0` is never shown. Each row has one useful accessibility summary and no click action.

Capture identity comes from active recorded history. A pure query through
`ChessRules` identifies the captured `Piece` from a `MoveRecord` and its recorded
pre-move state, including ordinary captures, en passant and a captured promoted
piece; a non-capture returns none. It neither replays nor mutates the game. Local and
computer displays aggregate active records. The authoritative server projects the
same typed, optional fact from each online record, with an additive default that
older payloads can omit. Both viewers receive the same capture facts; Android never
replays online moves, parses SAN or infers missing starting material.

Material balance is a separate current-position projection, not the difference
between the captured-piece totals. A pure query through `ChessRules` sums each side's
live non-king pieces at queen 9, rook 5, bishop 3.25, knight 3 and pawn 1. It represents
those values exactly in quarter-pawn units—36, 20, 13, 12 and 4—rather than with
floating-point arithmetic. Local and computer games query their current `GameState`;
the server projects it for online games as optional
`whiteMaterialBalanceQuarterPoints`, defined as White's live total minus Black's, and
Android maps its sign and magnitude to the correct player row and pawn-value display.
Both viewers receive the same balance. An older payload without the field causes
Android to omit `+N`, not to treat the missing value as an equal-material position.

Captured-piece lists and material balance are not stored in `GameState`, SQLDelight or
PostgreSQL. They change with active history and state: Undo removes a capture and may
change the balance, while Redo or matching continuation restores the recorded line.
Summing the current live pieces values a promoted piece correctly; subtracting either
captured-piece totals or the current board from the starting inventory does not.

### Rationale

Players need a quick material summary, but the display must agree across local and
online modes and survive promotions, en passant, Undo and Redo. Recorded pre-move
positions contain the exact capture fact, while the current position contains the
exact material balance. Keeping those derivations separate follows `D061` and `D101`;
server projections preserve `D004` and avoid dependence on the Android client's
installed rules version.

### Alternatives Considered

- **Subtract the current board from the standard starting inventory.** Rejected:
  promotion can add a piece type and makes missing inventory ambiguous.
- **Use the difference between captured-piece totals as material advantage.**
  Rejected: after a pawn promotes, its later capture has the promoted piece's value,
  while the pawn it replaced is no longer an independent material loss. Summing the
  live position gives the correct balance before and after either event.
- **Replay online coordinates on Android.** Rejected by the server-authority and
  recorded-history projection rules in `D004` and `D101`.
- **Persist captured-piece lists.** Rejected as duplicate state that could disagree
  with active history after Undo, Redo or a matching continuation.
- **Place rows around the landscape board.** Rejected because it would shrink the
  board that `D073` deliberately makes as tall as the window.

### Consequences

- `M23.1` is the first scheduled M23 task and implements the query, online
  projection, responsive display and required tests. This decision does not
  implement it.
- The online capture fact and `whiteMaterialBalanceQuarterPoints` are typed, additive
  and optional for compatibility; no database migration is needed.
- Existing board coordinates and move feedback keep their drawing and interaction
  order, and review remains unchanged.
- **Recorded 2026-10-17 by `M23.1`, at the project owner's choice:** the rows lead the
  two-pane panel, so in short landscape windows they push its last controls below the
  fold, and the panel scrolls to them (`D073` already lets it scroll). Measured: a stock
  Pixel 7 in landscape (359–383 dp tall) by up to 24 dp, and a 360 dp-tall phone by up
  to 58 dp. The owner's Pixel 7 (969×457), the Fire HD 8 (962×553) and tablets keep
  every control in view without scrolling. This replaces the earlier expectation, from
  `M17.7` and later tasks' acceptance criteria, that every two-pane window shows every
  control without scrolling; the device tests now require that only where there is room
  and require the rest to be reachable by scrolling the panel.
- **Amended 2026-10-18 by the project owner:** an empty row no longer displays "No
  captures". It keeps its player and colour label, its tint and its 40 dp height, so no
  layout changes, and the space for pieces is left empty. Its single accessibility
  summary still says the player has no captures ("Black. No captures."), so a screen
  reader does not hear a bare label. This replaces `M23.1`'s original criterion to show
  the text.

---

## D105 — Move History Follows the Displayed Position and Scrolls Independently

**Date:** 2026-10-18

**Status:** Accepted

**Amends:** `D073` only where the right panel or short-screen fallback made move
history share a scroll container with the controls, and `D100` only where Review
showed its complete move list at every ply. Their board sizing, orientation,
finished-game-only Review scope, navigation and recorded-position rules remain.

**Relates to:** `D061`, `D069`, `D073`, `D100`, `D101`, `D102`, `D104`, `M22.7`,
`M22.10`, `M23.1`, `M23.2`

### Decision

**The move list describes the position on screen.** In completed-game Review, ply
zero has no visible move entries and no current move. At every later ply, the list
contains only the active prefix through that ply. If the prefix ends with White's
move, its numbered row contains White's move alone; Black's later reply is not drawn
or exposed to accessibility. The individual SAN move that produced the displayed
position is current. Start, Previous, Next and End remain the only required ways to
change the reviewed position; the list is display-only and does not seek when tapped
or scrolled.

In every live online, pass-and-play and computer game, including a finished position
still on its normal game screen, the final move in active history is current. An empty
history has no current move. Undo therefore removes inactive moves and makes the new
last active move current, while Redo and matching continuation restore the recorded
move and its current state.

**Current is an explicit typed presentation fact.** Android uses a shared typed
move-history projection whose individual entries retain at least ply index, move
number, side, required SAN and whether that entry is current. It never recovers those
facts from a rendered line. Local and computer games project active `MoveRecord`s;
online games use the server's existing required-SAN `MoveView`s; Review uses its
existing projected moves only through the selected ply. Nothing parses SAN, infers
history from the board or replays moves through current rules.

**Current is obvious but remains display-only.** Exactly one individual move is
current whenever the applicable visible history is nonempty. Its theme-appropriate
background or indicator is combined with emphasis and a concise accessibility state,
so colour is not the only distinction. The treatment has sufficient contrast in both
themes and does not resemble a button. Numbered White/Black pairing remains.

**Move history owns its scroll, not the controls.** In one-column and two-pane game
layouts, the move list is a bounded vertical scroller separate from the board and the
fixed content above it. Scrolling history does not move Back, player or game
identification, status, current-position wording, `D104`'s captured-piece rows,
Review navigation or currently available live-game actions such as Undo, Redo, draw
actions, Resign and New game. Keeping those controls merely reachable by reversing a
shared panel scroll does not satisfy this rule. Nothing scrolls horizontally.

If an extremely short window or large font scale cannot physically show all fixed
content at once, that fixed region gets its own separately bounded overflow strategy
without clipping. It never joins the move-history scroll, and scrolling the move list
does not change that controls region's position. `D073`'s board dimensions, square
floors and layout-mode choice stay unchanged, as do `D104`'s captured-row placement
and two-pane board-size preservation.

**A current-move change brings itself into sight.** Opening a nonempty live game or a
Review at its end initially shows the current move. A newly accepted local, computer
or online move, an opponent move learned by refresh or realtime, a Review step, Undo,
Redo or matching continuation scrolls the new current entry fully into view with its
move number. Start clears Review's visible list and resets it appropriately. A refresh
or recomposition that leaves the current-move identity unchanged preserves the
player's manual scroll instead of snapping back to the end.

Scroll position, current-entry emphasis and the visible Review prefix are Android
presentation state. They add no database column, migration, canonical `GameState`
field or duplicate persisted move list. The existing online live-game and Review wire
projections already contain the necessary facts and do not change merely for this UI.

### Rationale

Showing future moves while looking at an earlier board position spoils the review and
makes the list disagree with the screen. A clearly marked current SAN move links the
words to the board. Automatically revealing it makes stepping and incoming play easy
to follow, while preserving a manual scroll until the identity actually changes lets
a player inspect earlier history without fighting the UI.

Move histories can grow without bound, but the actions beside them remain useful at
every length. Giving history its own scroll keeps Undo, Review navigation and the other
controls available and preserves the board dimensions already chosen by `D073` and
`D104`.

### Alternatives Considered

- **Show all Review moves and only highlight the selected one.** Rejected because it
  reveals play that occurs after the displayed position.
- **Highlight the whole numbered row.** Rejected because a row can contain two plies
  and only one produced the displayed position.
- **Scroll one panel containing controls and history.** Rejected because inspecting a
  long game moves the actions away.
- **Always snap to the final move on recomposition.** Rejected because an unrelated
  refresh would prevent manual inspection of earlier moves.
- **Persist current-move or scroll state, or add it to server DTOs.** Rejected as
  duplicate presentation state derivable from the existing typed histories.
- **Make history entries navigate Review.** Rejected because the owner retained Start,
  Previous, Next and End as the required Review interaction.

### Consequences

- `M23.2` implements the shared typed Android presentation, current-move treatment,
  independent scrolling and required model, Compose, accessibility and physical-device
  verification. This decision does not implement it.
- `D073`'s existing shared-scroll behavior remains the current implementation until
  `M23.2`, but it is no longer the target behavior for move history. Its board-size and
  window-selection rules remain binding.
- `D100` keeps Review read-only and limited to finished games, and `D101` keeps every
  Review position and online SAN server-projected from recorded history.
- `D104`'s captured rows stay in their decided locations and do not enter Review; in a
  live two-pane panel they remain fixed above the independent move-history scroller.
- No server, database, SQLDelight, chess-rule or wire-format change is scheduled.
- **Recorded 2026-10-21 by `M23.2`, under the project owner's pre-authorization for that
  run:** a nonempty move list keeps exactly one row below the controls (its line height plus
  the highlight's padding, 22 dp in the online list and 30 dp elsewhere at font scale 1.0),
  4 dp below them, so the current move is always in view. The controls take everything else
  first, and scroll in their own region only where they and that row cannot both fit; an
  empty list is not drawn. Measured on the Fire HD 8 with forced windows, every live panel's
  gameplay controls stay wholly in view without scrolling on the Fire HD 8 (962×553) and
  tablets, and on the owner's Pixel 7 (969×457) for the panels the device tests check,
  except the densest one: with an undo request and a draw offer both waiting, Resign ends
  487 dp down a 457 dp window, so it was never wholly in view there, and the controls now
  scroll to it. A panel with Undo and two draw claims at once, which no device test checks,
  ends Resign at 442 dp: wholly in view before `M23.2`, now 20 dp into the controls' scroll.
  Shorter windows (a stock Pixel 7 in landscape, a 360 dp-tall phone) scroll their controls
  to the last ones, which the owner accepted where a window cannot show every control and a
  usable move list at once. The affected two-pane device tests use `assertPanelShows`,
  which now requires a control in a roomy window to be wholly in view, not merely partly.

---

## D106 — Play the Next Game Replaces the Finished Game on the Back Stack

**Date:** 2026-10-22

**Status:** Accepted

**Relates to:** `D014`, `D015`, `D033`, `D073`, `M23.12`

### Decision

When a finished online game's screen offers the series' next game and the player takes
it ("Play the next game"), the next game takes the finished game's place on the back
stack. Back from the next game leads to the screen the finished game was opened from:
the dashboard, Friends, a group, History or wherever else. However many next games the
player plays in a row, that is one Back. The finished game stays reachable from History,
where its Review is (`D100`).

### Rationale

The 2026-10-22 adversarial UI test (finding F8) found that pushing the next game on top
of the finished one left Back looking broken. `back()` returned to the finished game's
destination without reading it again, so the screen kept drawing the next game under the
old destination: Back appeared to do nothing, and a chain of next games needed one Back
per game. The finished game has nothing left to do on its screen; its result and the
offer of the next game were its last word. Replacing it is also the shape the dashboard
already gives a game: one entry, with Back to where the player was.

### Alternatives Considered

- **Keep the finished game behind the next one and read it again on Back.** It fixes the
  wrong board, but a chain of rematches still costs one Back per game, each showing a game
  that is over.

### Consequences

- `AppNavigation.replace` puts a destination in place of the current one;
  `ChessAppViewModel.openNextGame` uses it. Every other way into a game still opens it in
  front of the current screen (`D033`).
- Back from an online game to the dashboard still reads the dashboard again (`M21.20`).

---

## D107 — Every Promotion Prompt Offers Cancel

**Date:** 2026-10-23

**Status:** Accepted

**Relates to:** `D041`, `D086`, `M23.15`

### Decision

The question a pawn reaching the last rank raises — Queen, Rook, Bishop or Knight — offers
**Cancel** on every game screen: online, pass-and-play and the game against the computer.
Cancel takes the pawn back with nothing played, and the player may then play any move. In
pass-and-play and against the computer, tapping the board still backs out too.

### Rationale

The 2026-10-22 adversarial UI test (finding F4) found that only the online prompt had
Cancel. Locally the only way out was tapping the board, which nothing on screen said.
`D041` decided that a move needing a choice stops to ask; it did not say how to back out,
and `PRODUCT.md` was silent. One prompt, shared by the three screens, says it the same way
everywhere.

### Consequences

- `PromotionPrompt` is one composable in `ui/board`, used by all three game screens; the
  online screen's private copy is gone.
- `PRODUCT.md`'s pawn-promotion rules mention Cancel.

---

## D108 — Themes Are Complete Device-Local Visual Presets

**Date:** 2026-10-23

**Status:** Accepted

**Amended 2026-12-17:** the owner's theme rulings for `M23.6`: what Classic is, the
five new presets' fixed looks and system bars, art and its provenance, frames, storage
and backup, and the first frame and its time limit (see *Amendment — 2026-12-17*
below).

**Amended 2026-12-19 by `D116`:** Marble & Basalt, not Classic, is the default theme and
the one shown before the saved theme is read or when it cannot be.

**Relates to:** `D069`, `D073`, `D085`, `D087`, `D104`, `M23.5`, `M23.6`

### Decision

The player chooses a theme as one complete whole-app visual preset. A preset is led by
its chess-piece artwork and also supplies the board, palette, surfaces and controls
that make one coherent presentation. The player does not independently mix piece
sets, boards or colour palettes.

The six choices are **Classic**, **Neon Hologram**, **Stained Glass**, **Illuminated
Manuscript**, **Marble & Basalt** and **Clockwork Kingdom**. Classic is the current
appearance and the default for new and existing installations until the player chooses
another. The setting is stored locally through DataStore, applies across the app and
never becomes server, game or wire state. The selector is the initial real content of
Settings' Appearance section.

Themes change presentation only. Every board keeps its documented orientation,
coordinates, interaction, accessibility semantics and feedback priority. Every piece
set must remain recognisable at board and captured-row sizes. Stained Glass avoids
prominent diagonal X marks in ordinary squares; Marble & Basalt uses polished stone;
and last-move marks in Stained Glass, Illuminated Manuscript and Clockwork Kingdom use
conspicuous golden-yellow fills and inset borders on both squares so the decoration
cannot swallow the move.

### Rationale

The pieces are what makes a theme feel materially different, while separately choosing
pieces, boards and colours would multiply combinations, testing and accessibility risk.
Six curated presets give distinct experiences without turning settings into a visual
theme builder. Local persistence matches the existing ownership rule for preferences
and keeps presentation out of canonical game state.

### Consequences

- `M23.6` implements these presets in Settings' Appearance section.
- Every preset is verified on every board surface and on representative non-game
  screens, including light/dark contrast, large text and both supported physical
  devices.
- Theme artwork must be original or have a recorded distribution licence.
- `docs/images/M23.6-theme-directions.png` is a visual-direction reference, not a
  pixel-exact UI requirement or production asset.

### Amendment — 2026-12-17: theme rulings

The project owner ruled on the themes before `M23.6` started. These rulings replace any
earlier ones for this task. How `M23.6` is delivered is in `D109`'s amendment of the
same date.

1. **Classic is today's app, unchanged:** dynamic colour where the device offers it,
   the system's light or dark mode, the current board and the font-glyph pieces. The
   mockup's navy Classic is not the target.
2. **The five new presets each have one fixed look.** They ignore the system's dark
   mode and dynamic colour. The light/dark contrast check above means both of Classic's
   modes, and the light and dark elements within each fixed preset. Each preset sets
   its own status-bar and navigation-bar icon contrast where the API supports it. Where
   it does not, including the Fire HD 8's API 22, a dark or preset-coloured backing goes
   behind that bar so its light icons stay readable.
3. **The mockup is the target for the five new presets' mood, materials and finish**,
   not for their exact layout. Vector or bitmap art is allowed, including textures and
   shaded pieces. Each asset is original or has a recorded source and a licence that
   permits distribution. Each set has six piece shapes. The two sides may differ by
   colour or material, but must be easy to tell apart at captured-row size. Piece art
   must also work upside down on the face-to-face board (`D087`). The implementation
   reports how much the APK grows and checks memory use on the Fire HD 8.
4. **Replacement art comes from the owner's image tool.** If the owner rejects the
   pilot art at `M23.6`'s first approval stop, the owner generates replacement art with
   an image tool. The implementation then gives an exact asset list, with each file's
   name, pixel size, format, transparency and purpose, plus a short style description
   for each preset, and waits for the files. It records the tool, its terms and the
   date for each such asset, and adds no asset whose terms do not permit distribution.
   When the files arrive, it rebuilds Marble & Basalt with them, commits and pushes
   with green required CI, and stops at stage (a) again with the same screenshots.
   Stage (b) uses the owner's files for the presets they cover.
5. **Decorative frames are in scope for the five new presets; Classic has none.** A
   frame is drawn behind content, inside the existing 16 dp margins and other empty
   space. It must not change any size, padding or position, intercept touches, reach a
   screen reader or reduce text readability. Where there is no room, including in
   landscape and at large text sizes, it is simplified or dropped. Button colours,
   borders and textures may change; button sizes and positions may not. On narrower
   phones, such as a stock Pixel 7 at 411 dp wide, a one-column board drops its 16 dp
   side margins; there the frame stops at the board's top and bottom edges. The board
   is never shrunk to make room for a frame, and the pilot includes a 411 × 914 dp
   portrait screenshot.
6. **The theme is stored in a settings DataStore, separate from `anonymous_session`.**
   It is excluded from cloud backup and device transfer in both `backup_rules.xml` and
   `data_extraction_rules.xml`. `M23.7`'s switches use the same store.
7. **The saved theme is read before the first themed frame, unless the read outlasts
   the splash limit.** The splash stays up until that local read finishes, even if
   startup has already left Loading, but no longer than the existing 3-second splash
   limit (`LaunchSplash.LIMIT_MILLIS`), measured from the same start. If the read has
   not finished by then, or fails, the app shows Classic, and applies the saved theme
   if it arrives later. A slow or failed read never overwrites the saved choice. Tests
   cover a successful, a failed and a stalled read.

---

## D109 — Settings and Feedback Land in Three Green Checkpoints

**Date:** 2026-10-23

**Status:** Accepted

**Amended 2026-12-17:** the owner's rulings for `M23.5`–`M23.8`: their order, checkpoint
dependencies, resuming, the one owner-approval stop, tester APKs, `M23.5`'s Back and
entry points, `M23.6`'s and `M23.7`'s delivery, and `M23.7`'s sounds, events, cue
sources and device behaviour (see *Amendment — 2026-12-17* below). `M23.8`'s
animations are `D112`, which superseded `D111`. The process and the event list in the
decision below are kept as history and are replaced by that amendment.

**Amended 2026-12-17 by `D113`:** `M23.20`, which depends on `M23.8`, counts as an `M23`
task for the tester-APK rule and the `M20`–`M23` evaluation.

**Amended 2026-12-17 by `D114`:** `M23.19`, which depends on nothing, counts as an `M23`
task for the tester-APK rule.

**Amended 2026-12-19 by `D116`:** Appearance shows a sample game in the chosen theme, and
its options are compact cards in two columns, replacing "a two-column thumbnail grid on
roomy screens and a one-column card list on narrow phones". `M23.22` counts as an `M23`
task.

**Relates to:** `D033`, `D073`, `D085`, `D108`, `D112`, `D113`, `D114`, `M23.5`,
`M23.6`, `M23.7`, `M23.8`, `M23.19`, `M23.20`

### Decision

**Settings is offline-capable device UI.** The destination and screen are titled
**Settings** and do not offer username editing. The player opens Settings either by
tapping their username on the dashboard or by a clearly labeled **Settings** action on
the startup screen, including while startup is waiting for the server or has failed.
Back returns to the source dashboard or startup screen. *(Replaced by the 2026-12-17
amendment's `M23.5` rule 1, and kept as history: Back from Settings opened on the
startup screen follows where startup arrived.)* Local-game and computer-game screens do
not gain a Settings entry.

Settings has two initial sections, **Appearance** and **Feedback**. Appearance shows
`D108`'s six themes in its decided order, as a two-column thumbnail grid on roomy
screens and a one-column card list on narrow phones. A selection applies immediately
and rethemes Settings itself; there is no Save or Apply button. Feedback has separate
**Sound** and **Haptics** switches. Theme and feedback preferences are device-local,
persisted and usable without server startup, and still apply to startup,
pass-and-play and computer games while offline.

*Replaced by the 2026-12-17 amendment below, and kept as history: the event list,
precedence and cue rules in this paragraph and the next two.*

**One newly occurring chess event produces at most one feedback cue of each enabled
kind.** Sound and haptics cover an ordinary move, a capture, check and game end,
including an opponent move newly arriving anywhere in the foreground app. Precedence
is game end, then check, then capture, then ordinary move. The action, not the actor,
selects the cue: an opponent's move has no separate opponent-only cue. Game-end sounds
distinguish win, loss and draw; in pass-and-play either side's decisive victory uses
the win sound, while a draw uses the draw sound. Haptic patterns are distinct by event,
but the player controls all haptics with one switch rather than per-event switches.

Both switches default on and persist independently. Sound respects silent mode, Do
Not Disturb and media volume. Haptics require both the app switch and Android's system
vibration/touch-feedback setting. All six visual themes initially share this one sound
and haptic design; theme-specific sound sets are only a possible future extension, not
scheduled work.

Feedback is foreground-only and may occur anywhere in the foreground app. Initial
loading, navigation into an existing position, process restoration, reconnect,
refresh, realtime duplication or rediscovery of a previously known move produces
nothing. Online feedback occurs only when the app newly accepts or learns an
authoritative event; command retries and lost answers cannot duplicate it. Feedback
never determines, delays, repeats or suppresses a game action. Shipped sound assets
must have a recorded distribution licence.

*Replaced by the 2026-12-17 amendment below, and kept as history: the three-checkpoint
process that follows.*

**The implementation is one tightly related group with three owner-authorized green
checkpoints:**

1. `M23.5` creates the destination, both entry points, navigation, offline access and
   the two-section responsive screen structure. Its full build passes, then it is
   committed and pushed alone and required CI becomes green. `M23.5` remains IN
   PROGRESS.
2. `M23.6` populates Appearance with `D108`'s themes. Its full build passes, then it is
   committed and pushed alone and required CI becomes green. `M23.6` becomes DONE;
   `M23.5` remains IN PROGRESS.
3. `M23.7` populates Feedback and implements the behavior above. Its full build passes,
   then it is committed and pushed alone and required CI becomes green. This final
   commit marks both `M23.7` and `M23.5` DONE.

No later checkpoint begins before the preceding pushed checkpoint has its required
green CI. `M23.5`'s navigation shell is therefore deliberately incomplete until both
sections have been populated and verified.

### Rationale

The Settings destination must exist before either setting can be exercised, while the
theme and feedback implementations are large enough to deserve independent build and
CI evidence. Explicit checkpoints preserve focused commits without pretending that an
empty or half-populated Settings screen completes `M23.5`. Device-local ownership lets
the settings work for the app's offline surfaces and keeps presentation and sensory
feedback out of canonical game state.

Event precedence gives compound moves one clear response, and event identity prevents
ordinary server refresh and retry behavior from becoming duplicate player feedback.
Independent global switches keep the controls simple while respecting Android's own
user settings.

### Consequences

- The backlog dependencies are linear: `M23.5` foundation, then `M23.6` Appearance,
  then `M23.7` Feedback. There is no circular dependency.
- Host-side, Compose and physical-device acceptance cover triggers, precedence,
  defaults, switches, persistence, system settings, foreground scope and duplicate
  prevention, in addition to each task's more specific checks.
- Feedback state and presentation preferences are not server, wire, SQLDelight game or
  `chess-core` state.
- `M23.7` is no longer blocked. `M23.8` remains blocked on its separate animation-event
  decision and is not expanded by this decision. *(Replaced: `D112` unblocked `M23.8`
  on 2026-12-17.)*

### Amendment — 2026-12-17: owner rulings for `M23.5`–`M23.8`

The project owner ruled on `M23.5`–`M23.8` before `M23.5` started. These rulings replace
any earlier ones for these tasks, and where they differ from the decision above, they
win. The theme rulings are in `D108`'s amendment of the same date, and the animation
rulings are `D112`, which superseded `D111`. The owner corrected this amendment the
same day after a review: resuming, the single approval stop, the tester-APK rule, the
move-list comparison, the dashboard ply, the read after the player's own Leave, the
computer's reply during a slide, device settings for every task and the evaluation's
preparation are those corrections.

#### All remaining `M23` tasks

1. **Dependencies.** `M23.6` depends on `M23.5`'s checkpoint 1, `M23.7` on `M23.6`
   being DONE, and `M23.8` on `M23.7`. Each starts only when what it depends on is met
   and its required CI is green. The order of all `M23` tasks is in `docs/BACKLOG.md`.
2. **Checkpoint dependencies.** A dependency on a named checkpoint is met when that
   checkpoint is pushed and its required CI is green, even if its task is still IN
   PROGRESS. Rule 2 of the Task Selection Order says so, in `docs/BACKLOG.md` and
   `docs/AUTONOMOUS-DEVELOPMENT.md`.
3. **One owner-approval stop.** The only one is `M23.6`'s stage (a), the Marble & Basalt
   pilot. It is a stop condition, and while waiting for the owner no other task
   starts. A planned stop inside a task does not exclude the task from selection; only
   a stop condition that would be hit before any useful work does (Task Selection
   rule 3).
4. **Resuming.** Each stop for the owner, and each answer to it, is added to the task's
   backlog entry in order with its date. Before a `TODO` is selected, an `IN PROGRESS`
   task resumes when its entry records, after its latest stop, an answer that clears
   it: the owner's approval, the arrival of the files it was waiting for, or the
   owner's word that the blocker is fixed. A rejection does not clear a stop. Only such
   a record allows it to resume, and until then it stays stopped. A task interrupted
   partway with nothing pending from the owner is also resumed first. `M23.5` after
   checkpoint 1 is not resumed on its own; it finishes with `M23.7`.
5. **Tester APKs.** None goes to testers from the start of `M23.5` until every `M23`
   task is DONE, `M23.19` included, and the code is merged into `main`. Builds on the
   owner's own devices are allowed. An urgent tester fix is built from the last commit
   before `M23.5`'s checkpoint 1, plus that fix.
6. **`main` is not held.** It deploys only the server, and the owner moves it by hand
   (`D094`).
7. **Device settings, for every `M23` task.** The implementation may change settings on
   the Pixel 7 and the Fire HD 8 when a device check needs it, including ringer mode,
   Do Not Disturb, media volume, touch feedback, animation settings, display size and
   navigation mode. It records each original value first and restores it afterwards,
   even if the check fails or is interrupted, and the completion note confirms that
   every setting was restored.
8. **The `M20`–`M23` evaluation.** It starts after the owner brings `codex-autopilot` up
   to date by hand. Before it starts, `docs/INDEPENDENT-EVALUATION.md` and
   `docs/CODEX_EVALUATION_STATE.md`, which cover only `M1`–`M19` today, are updated for
   it. Minor findings become `TODO` tasks in a later milestone. Serious means a crash;
   lost or corrupted game data; a wrong game state or result; a security or privacy
   problem; a player unable to sign in or continue a game; a main feature not working;
   unreadable text or pieces; or a broken screen-reader path.

#### `M23.5` — Settings foundation

1. **Back follows where startup arrived.** For Settings opened from the startup screen:
   - If startup succeeds while Settings is open, Settings stays open, and Back goes to
     where startup arrived: the dashboard, or username onboarding for an account with
     no username.
   - If startup is still running or has failed, Back returns to the startup screen.

   This is the existing hand-over (`ChessAppViewModel.arriveAt` and
   `AppNavigation.rebasedOn`), which already keeps a local game open in the same way.
   Settings adds no navigation of its own. Tests cover all four outcomes: arrived at
   the dashboard, arrived at onboarding, still waiting, and failed.
2. **Username onboarding has no Settings entry.** The only entry points are the
   username on the dashboard and the startup screen's Settings action. A test checks
   that onboarding offers no Settings action.
3. **Checkpoint 1** shows the **Appearance** and **Feedback** headings in order, with
   no "coming soon" text and no disabled controls.

#### `M23.6` — delivery

1. **Two stages replace step 2's single commit. Only the first ends at an owner-approval
   stop:**
   1. **Stage (a).** Build the theme system, Classic, and Marble & Basalt with its
      frame. Commit and push it with green required CI, leaving `M23.6` IN PROGRESS.
      Give the owner screenshots from the Pixel 7 and the Fire HD 8, in portrait and
      landscape, showing the board, the captured rows, promotion, a dragged piece,
      every board mark, Settings and the dashboard. If the mockup's finish cannot be
      reached, say so; the target is never lowered silently. Stop until the owner
      approves. If the owner rejects the pilot art, give the asset list `D108`'s
      amendment describes, wait for the files, and do not start the other four presets.
      When the files arrive, rebuild Marble & Basalt with them, commit and push with
      green required CI, and stop at stage (a) again with the same screenshots.
   2. **Stage (b).** Build the other four presets. When all checks pass, mark `M23.6`
      DONE, then commit and push with green required CI. The completion report includes
      the same screenshots for every preset. There is no approval stop here.

   Until stage (b), Settings lists only the finished presets, in `D108`'s order. All
   six are required for DONE.
2. `M23.6`'s backlog effort estimate is Large.

#### `M23.7` — sound and haptics

1. **Sounds.** Seven original sounds: move, capture, check, win, loss, draw and
   request. A script in the repository generates them, and both the script and its
   output files are committed; that is each sound's recorded provenance. No sound is
   downloaded. The style is short, soft wooden taps, like pieces on a board, with brief
   gentle notes for game end.
2. **Events.** These replace the event list and precedence above:
   - A fifth event: an opponent's undo request or draw offer arriving. Both kinds share
     one sound and one haptic pattern. Precedence is now game end, check, capture,
     ordinary move, request.
   - Sending a request or offer, and declining or withdrawing one, is silent.
   - Undo, takeback, and accepted or crossed undo requests are silent.
   - Redo plays the cue of the latest move it restores, once.
   - Every game end plays the game-end cue: checkmate, the automatic draws,
     resignation, an agreed draw, a claimed draw, and Leave ending a started game.
   - Leave deleting an unstarted game, and a new game starting, are silent.
3. **Online, only two things can play a cue, and only in the foreground:**
   1. a command's answer, including a refusal that brings a newer game; and
   2. a read prompted by a game-updated hint.

   Opening a game, startup, returning to the foreground, reconnecting, the "connected"
   message and a manual refresh are silent. Every read still updates the last-known
   state. The player's own move plays on the server's acceptance, not on the tap.
4. **Each such read is compared with the last-known state:**
   - When the last-known move list is available, the lists are compared, not only their
     lengths. The moves after the first point where they differ are new, even if the
     history is the same length or shorter. The move cue is for the latest new move.
   - When only a dashboard entry is known, a move cue plays only if the active history
     is longer, and an unclear change is silent.
   - A game-end cue plays only if the game was last known to be unfinished.
   - A request cue plays only if a request of that kind is now waiting on this player
     and was not before.

   Nothing plays for a version at or below the last known one. The server sends hints
   to both players, so the player's own move arrives twice and plays once. If one read
   reveals several changes, one cue plays, by the precedence above. Tests cover a
   takeback and a different move arriving in one read, for one ply and for two.
5. **Off the game screen,** the app reads `GET /games/{id}` for the hinted game, with
   no server or contract change. The last-known version, ply and pending requests come
   from the dashboard entry as it was before the refresh that hint triggers. The entry
   has no ply of its own: it is 2 × (`moveNumber` − 1), plus 1 when Black is to move
   (`sideToMove`). A game not known before is recorded silently. A `404` or a failed
   read is silent. The extra read is skipped when both switches are off.
6. **The background.** A move or request that arrives while the app is in the
   background is recorded silently and never played later. The socket can stay open
   there, so this is tested explicitly.
7. **Sound** plays at media volume, but not in silent or vibrate ringer mode, and not
   while Do Not Disturb is on. These are checked explicitly, not assumed from media
   audio being muted. Where there is no Do Not Disturb API, ringer mode alone decides.
   The app requests no audio focus and never pauses the player's music.
8. **Haptics.** The `VIBRATE` permission is approved. Haptics honour the system
   touch-feedback setting on every supported API level. On a device without a
   vibrator, the Haptics switch is shown disabled with a short explanation. Physical
   haptic checks apply only to devices that can vibrate.
9. **Device settings** follow rule 7 under *All remaining `M23` tasks*, which replaces
   this task's former narrower permission.
10. **Leave and the computer's reply.** The read the app makes right after the player's
    own successful Leave counts as that command's answer and plays the game-end cue
    once; the later hint for the same version is silent. In a game against the
    computer, the reply is saved at once and, until `M23.8`, its cue plays at once,
    since nothing slides yet. `M23.8` adds the wait, and tests it (`D112`): if the
    human's move is still sliding, the reply is drawn and its cue played only when the
    slide finishes; a tap, a drag, Undo or leaving the screen still ends everything at
    once. Tests cover the Leave read and its later hint, and an instant, replayed
    computer reply playing its cue once.
11. **No approval stop; this replaces step 3's single final commit.** When the automated
    and device checks pass, mark `M23.7` and `M23.5` DONE, then commit and push with
    green required CI. Hearing and feeling each cue is listed as pending owner review
    and is not claimed as passed.
12. `M23.7`'s backlog effort estimate is Medium-large.

---

## D110 — What a Board Square Says, the Order Squares Are Visited In, and Large Text

**Date:** 2026-12-16

**Status:** Accepted

**Relates to:** `M21.17`, `M22.11`, `M23.3`, `M23.17`, `D073`, `D087`, `D104`, `D105`

### Decision

1. **A square says its coordinate, then what stands on it, in words.** `"e4, White pawn"`,
   `"g8, Black knight"`, and the coordinate alone, `"d5"`, for an empty square
   (`BoardRendering.descriptionOf`). The side is written as the status lines write it
   (`M23.17`) and the piece in lower case. The glyph is never read: it is the same solid
   shape for both sides, so its text is kept out of the semantics tree.
2. **The square's state follows as its state description, in `M21.17`'s words** — "last
   move", "king in check", "selected", "legal move", "legal capture", in drawing order and
   separated by commas. "selected" is said there alone; the square carries no separate
   selected property, so it is announced once.
3. **What is said depends on the square alone.** Which side is at the bottom, and
   pass-and-play's upside-down pieces (`D087`), change nothing that is said. `M22.11`'s edge
   labels stay out of the semantics tree.
4. **Only a board that accepts input offers taps.** Such a board keeps one click action per
   square. Review, a finished game, an online game on the opponent's turn or while a
   command is on its way, and a game against the computer while it searches pass no tap
   handler, and none of their squares offers a click action. Tapping, the long-press drag
   (`M22.12`) and the swipe that scrolls a short screen are unchanged.
5. **Squares are visited in drawing order, as one group, first.** Rank by rank from the far
   side, each rank left to right as drawn: a8 to h1 with White at the bottom, h1 to a8 with
   Black at the bottom, and White's order face to face. The board is one traversal group,
   so all 64 squares come before the controls, the captured rows and the move list.
6. **Large text never changes the board or the panes.** `GameLayoutSpec` decides the board's
   side and the choice of panes at font scale 1.0, as `D073` does. Above 1.0 the font scale
   does one thing: a one-column screen whose controls would get less than
   `MIN_CONTROLS_HEIGHT` times the font scale below the board scrolls as a whole, as `D073`'s
   short windows already do, with its board the same size. A control taller than the room
   left below the board can then still be scrolled wholly into view. The move list keeps its
   own region (`D105`).
7. **A captured-piece row keeps its height and fits its label** (`D104`). The label is given
   the room the row's pieces do not need at their most compact and unshrunk, never less than
   the 42% it had. Where it still does not fit, it is drawn smaller, but never below its size
   at font scale 1.0. Only a label too long even at that size is cut short with an ellipsis, as
   at font scale 1.0; the row's summary always says the whole name.

### Rationale

`M23.3` (formerly `F40`) asked for correct square descriptions, taps only where they do
something, a written focus order, and every game screen usable at large text. Before it, a
square's only text was its glyph, so a white rook was read as "black chess rook"; "selected"
was said twice; and every board offered 64 click actions even where none did anything,
which Switch Access and screen readers present as actions. The owner does not expect
screen-reader play, so the words are the cheapest correct ones and no announcements, click
labels or TalkBack device check were added (narrowed 2026-10-23).

### Consequences

- Of the tested windows, a 360×640 phone in portrait and a foldable's inner screen scroll as a
  whole from font scale 1.3, and the Fire HD 8 in portrait at 2.0. The Pixel 7 in portrait,
  every two-pane window and the tablet do not. At 1.0 nothing changes.
- `ChessBoard`'s `onSquareClick` is nullable; a null handler is a board that takes no input.
  Each game screen passes one only when its board can be played.
- Device tests find a piece by `PIECE_GLYPH_TAG` rather than by its glyph, and a selected
  square by its state description rather than a selected property.

---

## D111 — Moves, Captures and Check Animate, Only When They Are New

**Date:** 2026-12-17

**Status:** Superseded by `D112` (2026-12-17), before `M23.8` started.

**Relates to:** `D073`, `D087`, `D105`, `D108`, `D109`, `D110`, `M22.12`, `M23.7`, `M23.8`

### Decision

The project owner chose what `M23.8` (formerly `F9`) animates, which unblocks it. It
depends on `M23.7` and is the last task in `D109`'s order (amended 2026-12-17).

1. **Moves, captures and check animate. Game end does not.**
   - A move: the piece slides to its square in about 200 ms. Castling slides both the
     king and the rook. A dragged piece does not slide again after it is dropped
     (`M22.12`).
   - A capture: the captured piece fades as the moving piece arrives.
   - Check: the existing check mark pulses once, then stays as it is today.
2. **Only a new event animates**, by `M23.7`'s rules for what counts as new (`D109`,
   amended 2026-12-17). Opening a game, a refresh, reconnecting and returning to the app
   never animate. The Sound and Haptics switches do not affect animation.
3. **Undo, takeback and Redo change the board at once**, with no animation.
4. **Newer state or a tap ends a running animation at once** and shows the latest board.
5. **When the device's animations are turned off, every change shows at once.** No
   Settings switch is added.
6. **The same animations apply to all six themes** (`D108`) and to online,
   pass-and-play and computer games. Review does not animate.
7. **Animation is presentation only.** It never delays, repeats or suppresses a
   command, and canonical state never depends on an animation finishing.
8. **Owner-approval stop.** Commit and push with green required CI, leaving `M23.8` IN
   PROGRESS. Give the owner a Pixel 7 build and stop until the owner approves; then
   mark `M23.8` DONE.

### Rationale

A slide and a fade make an arriving move and a capture easy to follow, which is where
animation earns its place; a single pulse draws the eye to check without adding a new
mark. Game end already has its own screen, and animating Undo, takeback or Redo would
suggest that something new had happened. Sharing `M23.7`'s definition of a new event
means a cue and its animation always agree. Ending an animation on newer state or a tap
keeps the board truthful and responsive, and honouring the device's setting serves
players who turn animations off without adding another switch.

### Consequences

- `M23.8` becomes TODO and depends on `M23.7`.
- Animation progress is UI state (`docs/ARCHITECTURE.md`, 11.1). It never enters
  `chess-core`, a DTO, the server or either database.
- Tests cover each moment, castling, a dropped piece, interruption by newer state and by
  a tap, the device's animations-off setting, and that Undo, takeback, Redo, Review,
  game end and the silent cases do not animate.

---

## D112 — Board Animations Cover Moves, Game End, Undo and Redo, Only When New

**Date:** 2026-12-17

**Status:** Accepted

**Supersedes:** `D111`, recorded the same day and replaced before `M23.8` started.

**Corrected 2026-12-17 after review:** point 4 compares move lists, so a takeback and a
different move arriving in one read animate the new move. Point 5 lets the human's
slide finish before the computer's reply, and plays the glow once after the player's
own Leave.

**Relates to:** `D073`, `D087`, `D092`, `D105`, `D108`, `D109`, `D110`, `M22.12`,
`M23.7`, `M23.8`

### Decision

These are the project owner's rulings for `M23.8` (formerly `F9`), and they replace
`D111`. `M23.8` is TODO, depends on `M23.7`, and starts only after `M23.7` is DONE and
its required CI is green. Its effort stays Medium.

1. **Moves, captures and check.**
   - A move: the piece slides to its square in about 200 ms. Castling slides both the
     king and the rook. A dragged piece does not slide again after it is dropped
     (`M22.12`).
   - A capture: the captured piece fades as the moving piece arrives. In en passant,
     the captured pawn fades on its own square.
   - Promotion: the pawn slides, then the new piece replaces it on arrival.
   - Check: the existing check mark pulses once, then stays as it is today.
2. **Game end**, for every ending that has a game-end cue under `M23.7`, whether or not
   Sound or Haptics is on: checkmate, the automatic draws, resignation, an agreed draw,
   a claimed draw, and Leave ending a started game (`D109`, amended 2026-12-17).
   - A win or a loss: the winning king's square glows once. A draw: both kings' squares
     glow once. No piece tips or moves.
   - The glow takes about one second, in a colour from the current theme that cannot
     be mistaken for the check, selection or last-move marks.
   - If a move ended the game, that move finishes first and the check pulse is
     skipped. The existing check mark still shows as it does today.
   - The result, headline and controls appear at once. They never wait for the glow.
3. **Undo, takeback and Redo animate.**
   - Every piece that changes square slides straight to its final square, all at the
     same time, including when two plies change together.
   - Undo and takeback: a restored piece fades in on its square. A promoted piece
     becomes a pawn again, then slides back. There is no check pulse.
   - Redo: a captured piece fades out, and check pulses once if the restored position
     is check.
4. **Only new events animate,** from the same triggers as `M23.7`'s cues (`D109`,
   amended 2026-12-17). Opening a game, a refresh, reconnecting and returning to the
   app never animate. The last-known and new move lists are compared, not only their
   lengths: when there are new moves after the first point where they differ, even in a
   history of the same length or shorter, the position before the latest new move is
   shown at once and that move animates. A shorter history with no new move is an
   Undo: it animates as in 3, though it stays silent. If the change cannot be told
   clearly, the new board shows at once. The Sound and Haptics switches do not affect
   animation. A cue never waits for its own move's animation; the computer's reply,
   board and cue together, waits for the human's slide to finish.
5. **Interruption.** Newer state, a tap, a drag or leaving the screen ends a running
   animation at once and shows the latest board. The tap or drag still does its normal
   job; it is not swallowed. Repeated Undo or Redo taps do not queue animations. If one
   update brings several new moves, only the latest animates. One exception: in a game
   against the computer, the reply is saved at once, but if the human's slide is still
   running, it finishes before the reply is drawn and its cue played. A tap, a drag,
   Undo or leaving the screen still ends everything at once.
   After the player's own successful Leave, the read that follows counts as that
   command's answer: the game-end glow plays once, and the later hint for the same
   version does not play it again.
6. **The device's setting.** When the device's animations are turned off, every change
   shows at once. This is checked on both the Pixel 7 and the Fire HD 8. No Settings
   switch is added.
7. **Scope.** The same animations apply to all six themes (`D108`) and to online,
   pass-and-play and computer games, including upside-down pieces (`D087`). Review
   does not animate. Screen readers get the new position at once and hear nothing
   extra (`D110`).
8. **Performance.** Every theme is checked on the Fire HD 8 for visible stutter, using
   a release build. If one stutters, the animation is simplified there rather than
   lengthened, and the owner is told what changed.
9. **Presentation only.** Animation never delays, repeats or suppresses a command, and
   canonical state never depends on an animation finishing.
10. **No approval stop.** When the automated and device checks pass, `M23.8` is marked
    DONE. How each animation looks, and interrupting one by a tap, a drag, Undo and an
    opponent's move, are listed as pending owner review and are not claimed as passed.

### Rationale

A slide and a fade make an arriving move and a capture easy to follow. A glow on the
winning king, or on both kings, marks how a game ended without delaying the result.
Animating Undo, takeback and Redo shows what changed, since those are the changes a
player is least likely to expect. Sharing `M23.7`'s triggers means a cue and its
animation always agree, and a board that cannot be animated clearly is better shown at
once than animated wrongly. Ending an animation on newer state or input, without
swallowing that input, keeps the board truthful and responsive. Honouring the
device's setting serves players who turn animations off without another switch.

### Consequences

- `D111` is superseded; nothing was built under it.
- `M23.8` is TODO, depends on `M23.7`, keeps its Medium effort and has no owner-approval
  stop. `D109`'s amended rule that no tester APK goes out until every `M23` task is DONE
  still applies.
- Animation progress is UI state (`docs/ARCHITECTURE.md`, 11.1). It never enters
  `chess-core`, a DTO, the server or either database.
- Tests cover every moment above, castling, en passant, promotion both ways, a dropped
  piece, two plies changing together, game end with and without a final move, the
  silent shorter-history Undo, a takeback and a different move in one read (one ply and
  two), an instant replayed computer reply during the human's slide, the glow after the
  player's own Leave and its silent later hint, an unclear change shown at once,
  interruption by newer state, a tap, a drag and leaving the screen, unqueued repeated
  Undo and Redo, several moves in one update, the device's animations-off setting,
  screen-reader output and Review.

---

## D113 — A Piece Is Picked Up by Moving It, Except Where the Board Scrolls

**Date:** 2026-12-17

**Status:** Accepted

**Amended 2026-12-18 by `D115`:** the target in point 3 is the square under the held
piece's drawn centre, not the square under the finger. The rest of this decision stands.

**Amends:** `M22.12`'s rule that a piece is picked up only by a long press (recorded in
its completion note in `docs/backlog/M22.md`, and in `docs/PRODUCT.md`). Also `D109`'s
amendment of 2026-12-17: `M23.20` counts as an `M23` task (this decision's point 11).

**Relates to:** `D037`, `D041`, `D073`, `D087`, `D109`, `D110`, `D112`, `M21.15`,
`M22.12`, `M23.8`, `M23.20`

### Decision

These are the project owner's rulings for `M23.20`, "Immediate piece dragging". It is
TODO, depends on `M23.8`, and its effort is Medium.

1. **Moving picks a piece up.** A piece is picked up as soon as the finger moves past
   the normal touch slop, with no hold. A press released without moving is still a tap,
   and tap-to-move is unchanged. Holding still without moving no longer picks a piece
   up.
2. **The exception is a board that scrolls.** Where the layout puts the board inside a
   scrolling area (short windows, such as split screen), today's long press stays, so
   a swipe still scrolls. A swipe that does not start on a piece the player may move
   behaves as it does today everywhere.
3. **The held piece.** While held, the piece is drawn larger and slightly above the
   finger, and the legal square it would drop on is highlighted. The square under the
   finger is the target. The held piece may draw outside the board's edge and is never
   clipped. Upside-down pieces (`D087`) rise toward their own player's far side.
4. **An illegal or cancelled drop** slides the piece back to its square and changes
   nothing. It reuses `M23.8`'s animation and follows the device's animation setting
   (`D112`).
5. **Online, a legal drop waits on the server visibly.** The piece stays on its new
   square, slightly faded, and a piece it captures is hidden meanwhile.
   - Accepted: the piece becomes solid without sliding again.
   - Refused: the server's board is shown, and the piece slides back if its old square
     is still right.
   - No answer: the last server board is restored, with the existing outcome-unknown
     message (`GameSync.CommandOutcomeUnknown`, `M21.15`). The move is never resent
     (`D037`).
   - Newer server state always wins.

   This is drawing only. The stored game, its version, the controls and the captured
   rows do not change before the server answers. Screen readers hear the server's board
   (`D110`). Sound and haptics still play on acceptance (`D109`, amended 2026-12-17).
6. **Prompts come first.** The promotion and draw-claim prompts (`D041`) still appear
   before a move is made or sent. While a prompt is open the piece stays on its new
   square; Cancel slides it back.
7. **The Back gesture.** Only the edge squares holding pieces the player can move are
   reserved from Android's Back gesture, within Android's 200 dp limit per side. If they
   would exceed it, the squares nearest the player come first. Back still works from
   the rest of the screen edge.
8. **Legality is unchanged.** The existing drop rules in `BoardInteraction` and
   `OnlineGame` stay. This changes how a drag starts and looks, not which moves are
   legal.
9. **Tests** cover a tap against a drag, a small finger movement during a tap,
   immediate pickup, scrolling in short windows, illegal and cancelled drops,
   promotion, both sides of a face-to-face board, and online drops accepted, refused,
   lost and overtaken by newer state. On the Pixel 7 with gesture navigation, dragging
   inward from the a- and h-files is checked; the owner's Pixel 7 is recorded as using
   3-button navigation, so it is switched to gesture navigation for this check and back
   afterwards (`D109`, amended 2026-12-17, rule 7). `AGENTS.md`'s description of the
   long-press drag is updated when `M23.20` is built.
10. **No approval stop.** When the automated and device checks pass, `M23.20` is marked
    DONE, and how dragging feels is listed as pending owner review.
11. **`M23.20` is an `M23` task like the others.** It counts towards "every `M23` task"
    for the tester-APK rule and the `M20`–`M23` evaluation. The final builds and the
    owner-review checklist come after `M23.20`, as its backlog entry says.

### Rationale

A long press makes every drag wait, and players expect a piece to follow the finger at
once. `M22.12` needed the hold only so a swipe over the board could scroll a short
screen, so it stays exactly where the board scrolls and goes everywhere else. Keeping
the drop rules means only the gesture and its drawing change, never which moves are
legal. Showing an online drop where it landed, faded until the server answers, keeps
the board under the player's finger without pretending the move has been accepted, and
the server's state still decides what the board, the controls and a screen reader say.

### Consequences

- `M23.20` depends on `M23.8`.
- `docs/backlog/M22.md` is an archive and is not edited; this decision is where
  `M22.12`'s long-press rule now stands.
- Drag state, the held piece and an online drop waiting for its answer are UI state
  (`docs/ARCHITECTURE.md`, 11.1). Nothing reaches `chess-core`, a DTO, the server or
  either database before a move is accepted.

---

## D114 — The Sign-In Session Stays Out of Android Backup

**Date:** 2026-12-17

**Status:** Accepted

**Amends:** `D109`'s amendment of 2026-12-17: `M23.19` counts as an `M23` task for the
tester-APK rule.

**Relates to:** `D006`, `D082`, `D084`, `D108`, `D109`, `M23.19`

### Decision

The project owner approved this as a security decision. `M23.19`, "Keep the sign-in
session out of Android backup", is TODO, depends on nothing, and is Small.

1. **The session file is excluded.** `datastore/anonymous_session.preferences_pb`, in
   the `file` domain, is excluded from Auto Backup, cloud backup and device transfer,
   in both `backup_rules.xml` and `data_extraction_rules.xml`.
2. **Tests guard it.** Tests like `LocalGameBackupRulesTest` check both files, and the
   excluded file name is tied in code to the DataStore's name, so renaming the store
   fails a test.
3. **Existing installations stay signed in after the update.** The exclusion changes
   what is backed up, not what is on the device.
4. **On a new phone or after a reinstall,** the anonymous session is not restored, and
   the player claims their username again (`D082`).
5. **An older backup is investigated, not fixed yet.** The task reports whether a
   backup made before this change can still restore the session. If it can, the task
   proposes a fix and does not build it.

### Rationale

The anonymous session is this installation's credential (`D006`). Copying it to another
device through a backup or a transfer moves a credential the player never chose to
move, and it is the only one the prototype has. Local games already stay on their
installation (`D084`), and the settings store does too (`D108`, amended 2026-12-17).
Claiming the username again is how the prototype already brings a player back
(`D082`), so leaving the session out costs a returning player one step.

### Consequences

- No tester APK goes out until `M23.19` is DONE too and the code is merged into `main`
  (`D109`, amended 2026-12-17).
- It changes Android resource files and tests, so its pushed commit waits for required
  CI (`D094`).
- Both backup XML files then exclude three things: the local-game database, the
  settings store (`M23.6`) and the sign-in session.

## D115 — A Dropped Piece Lands Where It Is Drawn

**Date:** 2026-12-18

**Status:** Accepted

**Amends:** `D113`, point 3, for the drop target only: the square under the finger is
replaced by the square under the held piece's drawn centre.

**Relates to:** `D041`, `D087`, `D112`, `D113`, `M22.12`, `M23.20`, `M23.21`

### Decision

These are the project owner's rulings for `M23.21`, "Drop target follows the held piece",
given on 2026-12-18 after `M23.20` was built. `M23.21` is TODO, depends on `M23.20`, and is
Small.

1. **The target is under the piece's drawn centre.** A held piece is drawn centred on a
   lift of three-quarters of a square above the finger, or below it for an upside-down
   piece (`D087`). The square under that centre is the square a drop lands on and the
   square outlined as the target. The finger is no longer the target, so the outline and
   the drop match what the player sees.
2. **Off the board, there is no target.** If the held piece's centre falls outside the
   board, no square is outlined, and a release is an illegal drop: the piece slides back
   and changes nothing (`D113`, point 4).
3. **Letting go over the square it came from is no drop.** A release with the finger still
   over the piece's own square changes nothing, as a cancelled drag does (`D113`). Without
   this rule, letting go where the drag began would move the piece one square forward,
   because a held piece is drawn above its finger.
4. **Unchanged.** The lift, the held piece's size and its popup, the legality of moves, the
   drop rules in `BoardInteraction` and `OnlineGame`, the promotion and draw-claim prompts,
   the online drop waiting for the server, the Back gesture, and what a screen reader
   hears. The lift stays as `M23.20` built it: `D113` calls it "slightly above the finger",
   and this decision does not change that wording or the amount.
5. **A slide back starts where the piece was drawn.** An illegal or cancelled drop slides
   back from the held piece's drawn centre rather than from the finger, so the piece does
   not jump on release.
6. **Only the target changes.** This decision supersedes the target sentence of `D113`,
   point 3, and the matching sentences of `docs/PRODUCT.md` and the `M23.20` entry. The
   rest of `D113` stands.

### Rationale

A held piece is drawn about three-quarters of a square above the finger, but with the
finger as the target the outline and the drop were on the square under the finger. A
White pawn dragged from e2 toward e4 showed on e4 with the finger still over e3, and
released there it landed on e3. Players had to push the finger a square further to make
the move they could see. The player's eye follows the piece, so the piece decides.

### Consequences

- `M23.21` depends on `M23.20`. It is UI state only: nothing reaches `chess-core`, a DTO,
  the server or either database before a move is accepted (`docs/ARCHITECTURE.md`, 11.1).
- The instrumented `PieceDragUiTest` aims the held piece at its destination, not the
  finger, and `M23.21`'s entry lists each assertion it changed.

---

## D116 — Settings Shows a Sample Game in the Chosen Theme

**Date:** 2026-12-19

**Status:** Accepted

**Amends:** `D109`, Appearance's "two-column thumbnail grid on roomy screens and a one-column
card list on narrow phones"; `D108` and `D110`, for the preview only, in the square semantics
they give game boards; `D108`, in which theme is the default (point 7).

**Relates to:** `D073`, `D087`, `D104`, `D108`, `D109`, `D110`, `M23.6`, `M23.22`

### Decision

These are the project owner's rulings for `M23.22`, "Theme preview in Settings", approved on
2026-12-19 with their mockups. The design detail is
`docs/superpowers/specs/2026-12-19-theme-preview-design.md`, which is nonbinding (`D062`).

1. **Appearance shows a sample game** in the current theme, drawn by the game's own board and
   captured-piece rows. Choosing a theme stays one tap, applied at once.
2. **The preview is a picture, not a board.** It takes no tap or drag, runs no animation and
   keeps no squares from the Back gesture. A screen reader hears one description naming the
   theme, and no square or captured row inside it. This is an exemption from the square
   semantics `D108` and `D110` give every game board, which stand for every game board.
3. **Placement.** In portrait the preview takes half the height below the Back row and is
   pinned above the scrolling options and Feedback; in landscape it has the left of two panes.
   The board and the choice of panes are decided at font scale 1.0 (`D110`, rule 6). A portrait
   preview stays pinned only while the whole options grid fits below it at the actual font
   scale, and otherwise the screen scrolls as one page. A landscape window whose board would be
   under 160 dp also scrolls as one page, its board half the height as in portrait but no
   smaller than 160 dp.
4. **The options are compact.** Two columns, one above font scale 1.3, each an outlined card
   holding its picture and name. No radio circle is drawn; the chosen option has a thicker
   `primary` outline and a tint, and keeps its radio semantics.
5. **A theme name may be drawn cut short.** It is one line and never wraps, ending in "…" when
   it does not fit, while the option's semantics carry the whole title.
6. **`M23.22` is an `M23` task** for the tester-APK rule and the `M20`–`M23` evaluation.
7. **Marble & Basalt is the default theme.** The owner ruled this on 2026-12-19, after the
   preview was built, replacing `D108`'s "Classic is the current appearance and the default".
   An installation with no saved choice uses it, existing ones included; a saved choice,
   Classic included, is kept. It also replaces Classic in `D108`'s 2026-12-17 amendment,
   rule 7: it is what the app shows while the saved theme is unread, or when the read fails or
   finds a value this build does not know, and nothing is written then. Classic is unchanged
   and stays first in the list.

### Rationale

A 4×2 corner does not show what a theme looks like in a game: the move marks, the check and the
captured pieces, with all six pieces of each side. Using the game's own drawing means the
preview cannot drift from a game. It is something to look at, so reading 64 squares to a screen
reader before the choices would only be in the way. Six compact options fit beside it in both
orientations.

---

## D117 — The Beta Moves to One Compute Engine VM, with Render as a Suspended Fallback

**Date:** 2026-12-16 (recorded 2026-12-25)

**Status:** Accepted. The owner accepted rule 6 on 2026-12-25, and settles it again after the
`M24.9` rehearsal. The VM was provisioned in the stage role on 2026-12-28 (`M24.8`), and `D032`'s
Render hosting stands until the cutover (`M24.11`) is done.

**Supersedes, from the cutover:** `D032`'s choice of Render Free as the serving host.

**Amends, from the cutover:** `D094`'s consequence that updating `main` deploys the beta; and
`D035`'s rule that the beta `DATABASE_URL` belongs only in Render's environment.

**Relates to:** `D022`, `D032`, `D035`, `D036`, `D062`, `D094`, `D118`, `D119`, `D120`, `M24`,
[`docs/COMPUTE-ENGINE-DEPLOYMENT.md`](COMPUTE-ENGINE-DEPLOYMENT.md) (the nonbinding design)

### Decision

1. **Host.** The Ktor server runs on one Compute Engine `e2-micro` in `us-central1`: Debian 13,
   Debian's OpenJDK 25 runtime, the Gradle distribution under a hardened systemd service, and
   Caddy in front for TLS. No Docker on the VM. The application source does not change.
2. **Supabase stays on Free,** and the beta keeps using `ChessGame Dev` (`D035`). A second,
   separate Free project is used only to validate the VM. It holds no beta data.
3. **Render stays as a suspended fallback,** never a second active server.
4. **Stop first.** Only one process may serve the production database. In cutover, failover and
   failback, the host being retired is stopped and confirmed stopped before the other starts.
   On the VM, stopped means the release timer is disabled and the service is masked, or the VM
   itself is stopped. If a host cannot be confirmed stopped, it is cut off from the database
   first.
5. **A permanent API hostname** on the owner's existing domain. Real domain names, project IDs,
   addresses and contact emails are not committed.
6. **Failover route.** The API hostname never becomes a CNAME to Render.
   - If the VM is up but its application is not, Caddy relays the hostname to Render.
   - If the VM is lost, the hostname's A record moves to Render with the CAA record unchanged,
     but only if a rehearsal has proved that Render then serves a Google certificate.
     Otherwise the VM is rebuilt.
   - The route is settled with the owner after that rehearsal (`M24.9`).
7. **Java 25 is three separate changes.** The VM runtime is OpenJDK 25. Render's Docker runtime
   stage moves to Java 25 as its own tested commit, before the cutover. The Gradle toolchain
   and CI stay on 24 until the owner schedules that.
8. **Approval.** Writing and testing the repository files is normal backlog work.
   Provisioning, validation on the VM, DNS changes, the cutover and later operations each need
   the owner's approval (`M24.8`–`M24.12`).

### Rationale

Render Free sleeps, and a player pays about a minute for the first request after a quiet spell
(`D032`). An always-on `e2-micro` in the free tier removes that for the price of a public
address (`D119`). One small VM running one JVM gains little from containers: systemd supervises
and confines the process, and Debian patches the runtime.

Stop-first exists because `RealtimeHub` is in one process's memory. Two servers on one database
look healthy while players stop receiving each other's moves.

Rule 6 replaces a CNAME failover that cannot work. A CNAME cannot share its name with the CAA
record `D118` requires. Without that record, Render may serve a Let's Encrypt certificate, which
Android before 7.1.1 rejects.

### Alternatives Considered

- **Docker on the VM.** Viable, second choice: one more daemon and patch stream, and 70–120 MiB
  of a 1 GB machine.
- **TLS inside Ktor.** Rejected: needs source changes, puts the key in the application process,
  and drops every socket on renewal.
- **Cloud Run, or testing all three options.** Skipped by the owner.
- **Both hosts active, DNS round-robin or automatic DNS failover.** Rejected: each splits the
  realtime hub.
- **Other failover routes** are compared in the design document, section 7.1. One of them, a
  hostname one level deeper, stays open until an APK uses the hostname.

### Consequences

- After the cutover, updating `main` produces a release for stage. Production changes only
  through an approved run (`D120`).
- The production `DATABASE_URL` lives in Secret Manager. Render's copy is removed before Render
  is suspended, so a resumed service starts health-only, and it is restored only during a
  failover.
- The validation project uses the spare Free project slot `D035` left.
- `D032`'s one-instance rule applies to the VM unchanged.

---

## D118 — The API's Certificates Come Only from Google Trust Services

**Date:** 2026-12-16 (recorded 2026-12-25)

**Status:** Accepted, as a security decision

**Relates to:** `D033`, `D117`, `M17.10`, `M24`,
[`docs/COMPUTE-ENGINE-DEPLOYMENT.md`](COMPUTE-ENGINE-DEPLOYMENT.md) section 4

### Decision

1. **Every certificate for the API and stage hostnames comes from Google Trust Services.**
   Never Let's Encrypt, on any host, a failover included.
2. **Two guards.** Caddy names Google Trust Services as the site's only issuer, and a CAA record
   on each hostname allows only `pki.goog`. The CAA record is never widened or removed to make
   something work.
3. **`minSdk 22` stays.** Hosting is not a reason to drop old devices.
4. **The real certificate is tested.** A publicly trusted certificate from the production
   directory must work on API 22 before any APK depends on it. A staging certificate proves
   nothing about old devices.
5. **Credentials** for the certificate account are supplied as systemd credentials and are never
   in the Caddyfile or in git.

### Rationale

The app supports Android 5.1 and uses the system trust store. Android before 7.1.1 does not
trust Let's Encrypt's root, and the cross-sign that covered it expired on 2024-09-30. Google
Trust Services chains to GlobalSign Root CA, which those devices trust; Render and Supabase
serve that chain today. Caddy defaults to Let's Encrypt, so a default setup would silently lock
out supported devices.

### Alternatives Considered

- **Caddy's global `acme_ca` option alone.** Rejected: it is not documented as removing the
  Let's Encrypt fallback.
- **Raise `minSdk` to 25.** Rejected by the owner.

### Consequences

- The GlobalSign cross-sign expires on 2028-01-28. Old devices will then fail against Supabase
  too. What to do about `minSdk` is a separate product decision, due before that date.
- Render asks for CAA records that also allow Let's Encrypt. This rule refuses that, so a
  certificate from Render under it must be proved in a rehearsal (`D117`, rule 6).

---

## D119 — The Beta May Pay for One Public Address

**Date:** 2026-12-16 (recorded 2026-12-25)

**Status:** Accepted

**Amends:** `D032`'s rule that the beta must remain `$0` a month.

**Relates to:** `D032`, `D035`, `D117`, `M24`

### Decision

1. **The beta may cost about $3.65 a month,** the price of the VM's static public IPv4 address.
   Small usage charges may bring it to about $3.90. Account credits may cover it.
2. **Everything else stays within free tiers:** the `e2-micro`, its 20 GB standard disk,
   storage, secrets and uptime checks, Supabase Free and Render Free.
3. **Anything more needs the owner's approval first,** including `e2-small`, snapshots, a load
   balancer, a paid Supabase or Render plan, or a domain purchase. The owner already has a
   domain, so none is planned.
4. **Budgets are alerts, not limits.** A budget only sends a notification. Spending is
   controlled by what is provisioned and by a monthly review of billing by SKU.

### Rationale

A public IPv4 address is the one part of the design with no free allowance. The owner accepts
that small cost for a server that does not sleep.

### Alternatives Considered

- **Keep the hard `$0` rule.** Rejected by the owner: no always-on public VM fits it.
- **Disable billing automatically at a threshold.** Rejected: it would shut the beta down.

### Consequences

- Unlike Render without a payment method, Google Cloud can bill for a mistake. `D032`'s
  provider-enforced boundary no longer protects the serving host.
- `D032`'s rule stands for Render and Supabase: no payment method on Render, and no automatic
  upgrade on either.
- This clears the recurring-cost stop condition for the amount in rule 1 only. It does not
  authorize provisioning (`D117`, rule 8).

---

## D120 — A Release Never Crosses a Migration by Itself, and Stage Cannot Reach Production

**Date:** 2026-12-16 (recorded 2026-12-25)

**Status:** Accepted

**Relates to:** `D035`, `D077`, `D094`, `D117`, `M24`,
[`docs/COMPUTE-ENGINE-DEPLOYMENT.md`](COMPUTE-ENGINE-DEPLOYMENT.md) section 5

### Decision

1. **Every release records its highest migration,** the archive's checksum and its commit. The
   checksum is verified before anything is unpacked.
2. **Automatic rollback only across equal migrations.** A release that fails its health check is
   rolled back automatically only when the previous release has the same highest migration.
   Otherwise the service stops and the owner is alerted.
3. **Older code is refused.** The VM records the highest migration ever started against each
   role's database, before each start. A release below that mark is refused unless the owner
   overrides it after checking that the migration was additive. After a rebuild or a failover
   the mark is set from the database itself. The same rule governs which commit Render may run.
4. **Healthy means the right build with a database.** The check requires `/health` to name the
   expected commit without `health-only`, and `/health/database` to answer `ok`.
5. **Stage and production are separate** in secrets, database, Supabase project and release
   channel. The VM holds one role at a time, enforced by IAM: in the stage role it cannot read a
   production secret.
6. **Production changes only with the owner's approval of that run.** CI publishes to stage by
   itself. It uses short-lived federated credentials, stores no cloud key, and has no shell on
   the VM.
7. **A host stopped for failover stays stopped.** No deploy, timer or reboot may start it.

### Rationale

Migrations run at server start and only go forward. A release can migrate the database and then
fail, and the previous code may misread the new schema while appearing healthy. Stopping is
better than quietly damaging games.

### Alternatives Considered

- **Always roll back automatically.** Rejected for the reason above.
- **One release channel and one secret.** Rejected: a stage mistake could reach beta data.

### Consequences

- A failed release that added a migration means downtime until the owner acts.
- Additive migrations make manual rollback possible and stay the preferred kind.

---

## D121 — A Game Is Not Read Again for a Version the Screen Has or Is About to Get

**Date:** 2026-12-29

**Status:** Accepted

**Amends:** `D059` rule 1, second sentence only

**Amended 2026-12-30 by `D123`:** where rule 1 reads the game for a newer version, a message that
brings the game is shown instead. Every other rule here stands.

**Relates to:** `D021`, `D022`, `D037`, `D095`, `D109`, `D112`, `M24.9`

### Decision

1. **A `game-updated` for the game on screen leads to a read, unless the screen already has that
   version or a newer one.** The version only decides whether to read. It is never shown or
   stored as game state (`D022`).
2. **While a game command waits for its answer, messages about that game are held,** and only the
   highest version is kept:
   - an answer that brings that version or a newer one drops the message;
   - an older answer, a refusal or a lost answer leads to one read, straight away;
   - with no answer after 1.5 seconds, the game is read once, and the answer is still accepted
     later if it is newer than the screen.

   The 1.5 seconds start with the first message held. Later ones do not restart them.
3. **Always read, as before:** on `connected`, on coming back to the app and when the player asks;
   and for any message about a game that is not drawn, is finished on screen, or is in doubt after a
   failed refresh or a command whose outcome is unknown.
4. **A message without a version always leads to a read.** If a command is waiting, the message is
   held and the game is read once, when the answer arrives or at the limit.
5. **A message that arrives during a reload leads to one more read,** unless that reload brings its
   version.
6. **The player's own game-ending move:** a message held during it is dropped if the answer brings
   its version. Any message that arrives once the game is finished on screen still leads to a read.
7. **Leaving a series is not a game command,** although the app runs both as one job at a time.
   Messages during it lead to a read as before.
8. **An answer or refusal is never drawn on another game's screen.** Its version is still recorded as
   known, so a later message about the player's own move plays no sound.

A command is still never sent again (`D037`).

### Rationale

The server announces an accepted command to both players, and only then answers the player who sent
it. That player's app therefore read a game its answer already contained: one POST and two GETs for a
move both players watch, where one GET is enough. That was a third of the requests a move causes.

Comparing versions alone is not enough, because the message normally arrives before the answer.

**Why 1.5 seconds.** The server sends the message just before the answer, so the gap is normally
short. A shorter limit would add reads just when the server is slow. A longer one would leave an old
board on screen for longer when an answer stalls.

A finished game is always read because its series can end without a new version (`D095`).

### Alternatives Considered

- **The server does not tell the device that sent the command.** Rejected: a player whose answer was
  lost would not be told either.
- **Compare versions without holding messages.** Rejected: it would save only the reads whose message
  arrives after the answer.

### Consequences

- An opponent's move that arrives while the player's own command waits can be shown up to 1.5
  seconds later than before, if that answer stalls.
- A refusal's message may be cleared when a held message's reload brings a newer version. How refusal
  messages are kept and cleared has not changed; the reload can now come after the refusal.
- If the player leaves the game while a message is held, the message is dropped. The dashboard is read
  on the way back to it, and the game when it is opened again.
- Older apps keep reading twice.
- `scripts/load/players.mjs` follows the same rules, so its load is that of this app.

---

## D122 — A Checked Sign-In Is Remembered for Three Minutes

**Date:** 2026-12-30

**Status:** Accepted

**Relates to:** `D004`, `D010`, `D043`, `D080`, `D082`, `D083`, `M24.9`

### Decision

1. **Once a token has passed every check and led to a user who has a username, the server remembers that for
   three minutes.** A request with the same token is then that user, with no signature check and no trip to the
   database.
2. **The three minutes run from the start of the full check.** Use does not extend them, and they never reach past the
   token's own expiry.
3. **Never remembered:** a refused token, and a caller without a username. Only a nameless installation can be
   attached to another user (`D083`), so a claim takes effect on the next request with nothing to clear.
4. **The token is not kept.** An entry is found by the token's SHA-256. At most 5,000 are kept, and whatever was used
   longest ago makes room. All of it is in the server's memory and is gone when it restarts.
5. **`last_seen_at` is written as before,** at most every five minutes for each user (`D010`). A remembered request goes
   to a database thread for that write, and otherwise for its own work only.

### Rationale

Every request of a game repeated the same check: a signature, which was a quarter of a short request's CPU, and
two trips to a database about 28 ms away. A player who is playing sends the same token every few seconds. The owner
chose three minutes, for speed and uninterrupted play among friends.

### Alternatives Considered

- **Remember it until the token expires, up to an hour.** Rejected: it saves hardly more, and what the server no
  longer checks would go unnoticed for much longer.
- **Remember nameless callers too, and clear them on a claim.** Rejected: a claim and a request that cross could leave
  the deleted user remembered.
- **Extend the time with each use.** Rejected: a token in steady use would never be checked again.

### Consequences

- For up to three minutes the server does not notice that a signing key was withdrawn, or that **a user or an
  installation's mapping was deleted directly in the database.** Nothing in the server does either. A request from such a
  user is recognised, and then finds no user, or is refused by a foreign key.
- Signing out has never been known to the server: a token is good until it expires, as before.
- If a username can ever be given up, or a named installation moved to another user, that change has to clear the
  entries here.
- It is to be looked at again with real authentication (`F13`).

---

## D123 — A Chess `game-updated` Message Brings the Opponent the Game

**Date:** 2026-12-30

**Status:** Accepted. For chess, among trusted players. **To be reviewed before any public release.**

**Amends:** `D069` and `D070`, where they say that realtime messages carry no state, and `D121` rule 1

**Relates to:** `D004`, `D021`, `D022`, `D059`, `D109`, `D112`, `D122`, `M24.9`

### Decision

1. **After an accepted game command, the opponent's `game-updated` also carries `game`:** the opponent's own
   `GameView`, built by the same code as their `GET /games/{id}` and with exactly its keys. It goes to that player's
   connections and to nobody else's.
2. **The player who sent the command gets the identity and the version alone,** on every device. The answer to the
   command has the game, and a second device reads it.
3. **Messages about a new or a left series are unchanged.** So is `connected`.
4. **`game` is optional, always.** The server leaves it out rather than make the message wait for the database, which
   happens only while it has not seen a player's name since it started. An app from before this ignores the field, and
   an app that finds none reads the game, as it would have.
5. **The app shows such a game at once, exactly as it shows a read that a message asked for:** same sound, haptics and
   motion, and never an older version over a newer one. It still reads when `D121` always did: the message has no game,
   or one that is not the announced version of the game on screen; the game is not drawn, is finished, or is in doubt;
   the player is leaving the series; or `connected` arrived. While a command waits for its answer, the message is held,
   and only its version is kept.
6. **The socket goes on bringing games after the token it was opened with expires.** It is checked once, when it opens.
   The owner chose this so that play is never interrupted.
7. **HTTPS stays the source of truth** (`D022`). A message can be lost, so whatever reconnects reads.

### Rationale

After `D121` every move still cost a read by the opponent: a request, a trip to the server and back, and its database
work, before the move was seen. The server has just written the game and knows both players, so it can send what that
read would have answered.

### Alternatives Considered

- **Send only the move.** Rejected: the app would have to apply it, and `D004` leaves the position to the server.
- **Send it to the sender's other devices too.** Rejected for now: rare, and it would send every move twice to the
  player who made it.
- **Close the socket when its token expires.** Rejected by the owner: it interrupts play about once an hour.

### Consequences

- **Whoever holds an open socket receives that player's games until it closes,** also after the token expired. Among
  friends that is accepted. A public release has to decide it again, together with `F13`.
- Chess hides nothing from either player, so a view sent to the wrong one would leak little. For a game with hidden
  information it would leak a hand. **The Deck Builder is expected to do the same,** through its own per-viewer
  projection, and its own design has to confirm it. Until then `D069` and `D070` hold for it as written.
- A test compares each player's message with their own `GET`, key for key, for every command.
- `scripts/load/players.mjs` follows the same rules and counts games pushed apart from reads.
