# ChessGame — Codebase Guide for Agents

The working map of this repository: what each part owns, how a request moves
through it, the commands that verify it, and the places it breaks. It is written
for any coding agent (Claude Code imports it from `CLAUDE.md`; Codex and others
read it directly) and for a new engineer.

**Status:** descriptive and nonbinding. It was written on 2026-10-01 against
`main` at `27abac0`, and is updated with the code. The rules live in `CLAUDE.md` and the documents it ranks:
`docs/DECISIONS.md` first, then `PRODUCT`, `ARCHITECTURE`, `MVP`, `BACKLOG`,
`DEVELOPMENT`. Where this file and those disagree, they win, and this file is the
one to fix. `docs/DEVELOPMENT.md` stays the authority for commands.

**Agents other than Claude Code:** read `CLAUDE.md` before changing anything. Its
product rules, architecture rules, branch procedure and stop conditions apply to
every agent. Independent evaluation follows `docs/INDEPENDENT-EVALUATION.md` and
`docs/CODEX_EVALUATION_STATE.md`, runs only on `codex-autopilot`, and changes no
production code.

## What exists today

Four Gradle modules (`settings.gradle.kts`):

- `chess-core` — pure Kotlin/JVM chess rules. No I/O and no dependencies outside
  the module.
- `chess-ai` — pure Kotlin/JVM: the computer opponent's `ChessEngine` and the
  project's `AlphaBetaEngine`, with four levels (`D086`, `D088`, `D089`). Depends on
  `chess-core` only; only `chess-app` may use it.
- `server` — Ktor + Exposed on PostgreSQL. Authoritative for every online game.
- `chess-app` — the Android app (Jetpack Compose); source under
  `chess-app/app/src/main/java/com/jmussel/chessgame/`.

Plus `database/migrations/` (Flyway `V1`–`V16`), `Dockerfile` and `render.yaml`
(the beta deploy), `scripts/` (beta verification, art and sounds, and `scripts/load/`, simulated players for the stage VM), `infra/gce/` (the Compute Engine VM's files, `M24`), `evals/` (evaluator reports)
and `docs/`.

Pass-and-play is saved in the SQLDelight local-game store (`M21.1`, `M21.2`).
Games against the computer are played from "Play the computer" (`M21.6`, `M21.7`). `deck-core` and the Deck Builder app
are planned (`F26`), not built; `CLAUDE.md`'s rules about them bind the code that
will be written, and you will not find it yet.

## Architecture

### `chess-core` — the rules

- `core/chess/ChessRules.kt` is the only public entry point: `legalMoves`,
  `isLegal`, `applyMove`, `terminalResult`, `availableDrawClaims`, `claimDraw`,
  `agreeDraw`, `resign`, `undoableSide`, `canUndo`, `undo`, `redo`, `retainedMove`, and
  `san` (standard algebraic notation from the position before a move, `Notation.kt`,
  `M22.6`; display only, never canonical), `capturedPiece` (the piece a `MoveRecord`
  took, from its recorded position) and `materialBalance` (White's live material minus
  Black's in quarter points, `Material`; both display only, `D104`, `M23.1`). The other
  files (`LegalMoves`, `PseudoLegalMoves`, `Attacks`, `Castling`, `EnPassant`,
  `Repetition`, `MoveCountDraws`, `InsufficientMaterial`) are its helpers.
- `GameState` is one immutable position: board, side to move, castling rights,
  en passant target, `DrawRuleState` (halfmove clock plus repetition counts) and
  `result`.
- `ChessGame` is a `GameState` plus history: `MoveRecord(move, positionBefore)`.
  Undo restores `positionBefore`; it never replays moves (`D061`). It also carries a
  `redoPath` of `UndoneOperation`s (records plus `stateAfter`), which Undo adds to and
  `ChessRules.redo` restores from; a resignation or a claim clears it (`D092`), and so does
  any move except the next retained one, which `applyMove` restores from its record and
  consumes alone, keeping the rest (`ChessRules.retainedMove`, `D102`).
- Every action is a query/transition pair (`isLegal`/`applyMove`,
  `canClaimDraw`/`claimDraw`, `canUndo`/`undo`). A transition `require`s its
  query and throws `IllegalArgumentException` when called without it.

### `server` — the authority

Under `server/src/main/kotlin/com/jmussel/chessgame/server/`:

- `Application.kt` wires everything. With `DATABASE_URL` and `SUPABASE_URL` set it
  migrates the database and serves the API; without them it serves `/health`
  alone.
- `auth/` verifies the Supabase JWT (`SupabaseTokenVerifier`, via
  `SUPABASE_JWKS_URL`) and resolves it to a `users.id` through
  `user_auth_subjects`. Everything except `/health` sits behind it.
- `game/` — `GameRoutes` (HTTP) and `GameCommandService` (validate with
  `chess-core`, save, bump the version), including undo requests (`D091`).
- `series/` — `SeriesService` creates series and starts automatic rematches.
- `user/`, `friends/`, `groups/`, `history/`, `dashboard/` — the social and
  listing endpoints. `GET /friends` carries each friend's lifetime chess record against
  the caller (`D096`), counted by `DashboardQueries.chessRecordsFor`; the dashboard's
  FRIENDS rows show it as `W-L-D`. `GET /profiles/{userId}` is the relationship profile
  (`D099`), authorized on every read from current friendship or a shared group, `404`
  otherwise; the app opens it from a friend's name on the dashboard or another member's
  name in a group (`ui/profile/`).
- `realtime/` — `RealtimeHub` (in-memory map of open sockets per user) and
  `/ws`.
- `api/ApiTypes.kt` — the wire DTOs, including the per-viewer `GameViewDto`.
- `db/` — Exposed repositories. `Tables.kt` mirrors the migrations, which are the
  real schema. `GameStateDocument` is the `jsonb` shape a `GameState` is stored
  in. `DatabaseThreads` is where routes and the sign-in run every database call (`M24.9`).

Endpoints: `/health`, `/me`, `/username`, `/users`, `/friends`, `/profiles/{userId}`, `/groups`,
`/series`, `/series/{id}/leave`, `/games/{id}` and its
`review|moves|undo|redo|undo-request|undo-request/accept|undo-request/decline|draw-offer|draw-offer/accept|draw-offer/decline|resignation|draw-claims`,
`/dashboard`, `/history`, `/ws`.

### `chess-app` — the client

- `MainActivity.kt` creates `ChessAppViewModel` and hands its state and callbacks
  to `app/ChessApp.kt`, which picks the screen with a `when` on the current
  `Destination` (`navigation/Destination.kt`, a back stack).
- `app/ChessAppViewModel.kt` (about 2,300 lines) holds nearly all client state:
  navigation, startup, the online game, the local game, friends, groups,
  dashboard, history, and the realtime loop.
- `app/AppStartup.kt` — sign in, wait out a cold server, ask `/me`.
- `auth/` — anonymous Supabase session, in the `anonymous_session` DataStore
  (`SESSION_STORE_NAME`), which backup and device transfer leave out (`D114`, `M23.19`). `api/ChessApiClient.kt` — HTTPS with an
  overall per-request time limit (`D074`). `api/ChessRealtimeClient.kt` — the
  WebSocket.
- `ui/board/` is shared by the local and the online game: `BoardInteraction`
  (what a tap or a dropped piece means), `GameControls` (undo, claims, resign, status, move list in SAN
  from each `MoveRecord`'s recorded position, `M22.7`),
  `ChessBoard`, `BoardRendering`, `GameLayout`. `LocalGameScreen` is
  pass-and-play. `BoardRendering.feedbackFor` decides each square's marks: last
  move, then check, then selection, with destination dots and rings on top. Every
  board passes the checked king, from `chess-core` locally and from the server's
  `inCheck` online (`M21.17`). Every board also draws its coordinates inside the edge
  squares (`BoardRendering.edgeLabels`, `M22.11`), beneath every highlight and mark, and
  out of what a screen reader says. Each square is named in words, its coordinate then its
  occupant ("e4, White pawn"), with its marks as its state description and its glyph kept
  out of the semantics tree; the board is one traversal group visited in drawing order, and
  a board that takes no input passes no `onSquareClick`, so its squares offer no tap
  (`D110`, `M23.3`). A piece is dragged as soon as the finger moves
  (`M22.12`, `D113`, `M23.20`); only where `GameLayout` puts the board in a scrolling area
  (`LocalBoardInScroll`) does a long press stay, so a swipe there still scrolls. `ChessBoard`
  only reports where it was dropped, and `BoardInteraction.onPieceDropped` or
  `OnlineGame.onPieceDropped` treats a legal drop as the two taps it stands for and any other
  as nothing. The held piece is drawn larger, beyond the finger, in an unclipped popup, and a
  drop lands on the square under its drawn centre, not under the finger (`D115`); an
  illegal or cancelled drop slides back; a drop waiting for a prompt (`promptOpen`) or the
  server (`awaitingServer`, faded) is drawn on its new square without touching the game; and
  the edge squares with movable pieces are kept from the Back gesture
  (`backGestureSquares`). Every live game screen passes
  `GameLayout` two captured-piece rows (`CapturedPieces`, `CapturedPiecesRow`, `D104`,
  `M23.1`): the pieces each side captured and the leader's `+N`, from
  `ChessRules.capturedPiece` and `ChessRules.materialBalance` locally and from the
  server's `MoveView.captured` and `whiteMaterialBalanceQuarterPoints` online. They sit
  above and below a one-column board, which `GameLayoutSpec` shrinks to fit them, and in
  the panel beside an unchanged two-pane board. Review shows none. Every game screen,
  Review included, passes `GameLayout` a typed `MoveHistory` (`D105`, `M23.2`):
  `GameControls.moveHistory` from active `MoveRecord`s, `OnlineGame.moveHistoryFor` from
  the server's SAN, and `GameReview.history` up to the reviewed ply, the last move
  current. `MoveHistoryList` draws it in its own bounded scroll below the controls, and
  scrolls a new current move into view. New moves, captures, check, game ends, Undo, takeback and Redo
  animate (`D112`, `M23.8`): `BoardMotion` decides, from two `ChessGame`s, what slides, fades,
  pulses and glows; `ChessBoard` runs a fresh motion while its board is still the target and
  the device's animations are on, and any touch or newer state ends it. The view model keeps
  one motion per kind of game, set on the same triggers as `M23.7`'s cues, and the computer's
  reply waits for the human's slide. Review passes none.
- `ui/game/OnlineGame.kt` and `OnlineGameScreen.kt` — the online game.
- `computer/` — playing the computer (`D086`). `ComputerGame`: the questions before a
  new game (`ComputerSetup`, from the entry or from New game, which keeps the game
  behind them until a level is chosen), one engine search per computer turn, stale
  results discarded, takeback, Play again and saving; `ChessAppViewModel.computerGame`
  owns it, and its `back()` returns from New game's questions to the game.
  `ComputerGameScreen` draws it with the local game's board and prompts.
- `ui/localhistory/` — Past local games: the list.
- `ui/settings/` — Settings (`M23.5`, `D109`): device-local, needing no server. The
  dashboard's username at the right of the top row opens it, and so does the startup
  screen's Settings action in every state short of `Ready`; onboarding and the game
  screens have no way in. Back follows the startup hand-over (`arriveAt`/`rebasedOn`).
  Its sections are Appearance, which offers the themes, then Feedback, the Sound and
  Haptics switches (`FeedbackSettings`, in the same settings store). Appearance shows a
  sample game (`ThemePreviewSample`, built with `ChessRules`) in the current theme, drawn by
  `ChessBoard` and `CapturedPiecesRow` as a picture with one description, and the options
  as compact cards (`M23.22`, `D116`). `SettingsLayout.forWindow` decides, without a screen,
  whether it is pinned, scrolls with the page or has a pane of its own.
- `feedback/` — sound and haptic cues (`M23.7`, `D109` amended 2026-12-17). `Cues` decides,
  without Android, which cue a change deserves by comparing the last-known state with the
  new one: online views (move lists compared, not lengths; nothing at or below a known
  version), a dashboard entry for a game off screen, or two local `ChessGame`s. Precedence is
  game end, check, capture, move, request. `ChessAppViewModel.cue` plays one only in the
  foreground with a switch on, through `FeedbackOutput` (`AndroidFeedbackOutput`: SoundPool at
  media volume, no audio focus, silent in silent or vibrate ringer mode and under Do Not
  Disturb; haptics per cue, only with the system's touch feedback on). Online only a command's
  answer, a hinted read and the read after the player's own Leave can cue; `knownVersions`
  stops a version from playing twice. Pass-and-play cues from `updateLocalGame` and the
  computer from `ComputerGame`'s `onChange`. The sounds come from
  `scripts/sounds/generate_sounds.py`, committed with its output in `res/raw/feedback_*`.
- `settings/` and `ui/theme/` — themes (`M23.6`, `D108`). `ThemePreset` lists the six
  presets, all of which Settings offers. `SettingsStore` is the `settings` DataStore, separate from
  `anonymous_session` and excluded from backup; `Appearance`, which the view model owns,
  reads the saved theme once at launch (the splash waits for it, `LaunchSplash`) and
  saves the player's choice. `ChessGameTheme(preset)` provides the colour scheme and
  `LocalChessStyle`: squares, an optional line round each square, piece art, coordinate
  and mark colours, frame, backdrop and system bars.
  Marble & Basalt is the default (`ThemePreset.DEFAULT`, `D116`). `ChessStyle.CLASSIC`
  holds the board's values from before themes, and Classic still
  draws the font's glyphs. Other presets draw `PieceImage` bitmaps on the board, in the
  captured rows, the promotion choices and a dragged piece. `ThemedShell` (in
  `MainActivity`) draws a preset's backdrop edge to edge, the scaffold (which gives text the
  scheme's `onBackground` even when transparent) and the frame in the side margins;
  content that reaches into a margin marks itself `frameKeepOut()`, as `GameLayout`'s board
  and captured rows do, and the frame stops there. The art comes from
  `scripts/themes/generate_marble_basalt.py` and `generate_presets.py`, committed with
  their output in `res/drawable-nodpi/theme_*`.
- `ui/review/` — the read-only ply-by-ply review every finished game shares (`M22.10`):
  `GameReview`, which `GameReviews.ofLocal` builds from a local game's stored positions
  and `GameReviews.ofOnline` from the server's `GET /games/{id}/review` projection, and
  `GameReviewScreen` (Start, Previous, Next, End). A finished online game offers Review on
  its screen, which is also where History opens it.
- `local/` — the device-authoritative store for local games (`D084`, `D085`).
  `LocalGameStore` over the SQLDelight `LocalGameDatabase` generated from
  `src/main/sqldelight` (`local_games`, `local_moves`; schema version 4: `1.sqm` moved
  stored Hard from level 3 to 4 for `D089`'s four levels, `2.sqm` made the
  unfinished-game index one per kind for `D090`, and `3.sqm` added
  `local_games.redo_path` for `D092`); positions as JSON in
  `LocalStateDocument`; `openLocalGameStore(context)` opens `local_games.db`, which
  the backup rules exclude. `LocalGameSession` keeps the store in step with the game
  on screen, and `LocalGameChange` says what a screen update did to the game.

### Outside the code

- Supabase supplies authentication and the hosted PostgreSQL, nothing else. The
  app never reads or writes game tables directly.
- Render builds `Dockerfile` (server only, `-PserverOnly`) and auto-deploys every
  commit to `main` as the beta. The beta shares the `ChessGame Dev` Supabase
  project (`D035`).
- A move to one Compute Engine VM is under way (`D117`–`D120`, `M24`). The design,
  with its cutover and failover order, is `docs/COMPUTE-ENGINE-DEPLOYMENT.md`, and the steps are
  `infra/gce/RUNBOOK.md`. The VM exists in the stage role, and has run stage releases since 2026-12-28 (`M24.9`):
  until the cutover, Render is the live host. In
  `infra/gce/`: `host/` (units, Caddy and settings as they lie on the VM), `bin/` (`chessgame-deploy`
  and the owner's commands), `ci/` (packaging and publishing), `may-read.sh` (which secret the VM's
  identity can read), `provision.sh` and `bootstrap.sh` (print a plan unless given `--apply`),
  `test/`.
- CI (`.github/workflows/ci.yml`) runs
  `./gradlew :server:test build --continue -x :chess-app:lintVitalAnalyzeRelease` (`build`,
  with the server tests started first and an unused lint analysis left out) with a
  PostgreSQL service, its disk safety turned off, on pushes to `main` and
  `claude-autopilot`, and on pull requests to `main`. It does not run on `codex-autopilot`,
  nor when every changed file is Markdown (`D094`). `infra-check.yml` runs
  `infra/gce/check.sh` on the same branches when `infra/`, a migration or a workflow changes.
  `release-gce.yml` publishes releases for the VM. Releases are on (`GCE_RELEASES_ENABLED` is
  `true`): a push to `main` that passes CI goes to stage by itself, if it is still `main`'s newest
  commit. Production needs a run started by hand, which the owner approves (`D120`).

## Key flows

### Startup and identity

Local games do not wait for any of this: the startup screen offers them throughout
(`M21.4`).

1. `AppStartup.run` restores or creates the anonymous Supabase session, retrying
   while the free Render instance wakes (`withServerWake`).
2. It calls `GET /me` with the bearer token. The server verifies the token and
   maps its subject to a user through `user_auth_subjects`.
3. No username yet means onboarding: `POST /username`. A new name creates the
   user; an existing name attaches this installation to that user with no
   verification (`D082`, prototype-only).

### An online move

1. `OnlineGame.replayOf` replays the server's move list (its coordinates) through
   `chess-core` to preview legal destinations. This is pre-validation only; what the
   player reads is each `MoveView`'s server-made `san` (`D101`, `M22.7`).
2. The app POSTs `/games/{id}/moves` with the move and the `expectedVersion` it
   last saw.
3. `GameRoutes` → `GameCommandService.makeMove`, in one transaction: load the
   game, check participant, turn and version, check `ChessRules.isLegal`, apply,
   `GameRepository.saveMove` everything the move changes in one statement (`MoveStatement.kt`), or `save` the
   difference from the game it loaded, with the audit event, when the move ends the game. Both
   return the game as stored, which is the answer: nothing is read back. Whether the series goes on comes from
   the locks the command held, and the players' names from memory (`GameCommandService.known`); a refusal reads both.
4. Rejections are typed `CommandResult`s: `StaleVersion`, `NotYourTurn`,
   `GameOver`, `NothingToUndo` → 409; `IllegalMove`, `NoSuchClaim` → 422.
   Not a participant → 403.
5. After the commit, `RealtimeHub` announces the new version to both players'
   sockets. The opponent's message also has the game as they may see it (`D123`, `GameRoutes.announce`).

Undo, Redo, undo requests, resignation and draw claims follow the same path through
their own endpoints.

### Redo

Every Undo keeps what it took back as one operation on `ChessGame.redoPath`, and Redo
restores the next one from its recorded states (`D092`, `M21.21`). The server stores
the path in `games.redo_path` (`V13`) and the app in `local_games.redo_path`, each in the
same write as state and history. Pass-and-play's Undo and Redo are `GameControls`
transitions saved through `LocalGameChange`'s `TakeBack` and `Redo`; the computer's are
`ComputerGame.takeBack` and `redo`, which never asks the engine for a recorded reply;
online it is `ChessAppViewModel.redo` → `POST /games/{id}/redo`. Playing the next
recorded move by hand advances the path instead (`D102`, `M22.2`): it is an ordinary
move everywhere (`MoveMade` online, `LocalGameChange.Move` locally), the store keeps what
is left of the path, and the computer restores a retained reply with no search.

### Undo requests

Once the opponent has replied, the player whose move it was may ask them to undo it
and the reply (`D091`, `M21.19`). The request, its last answer and the game's last
accepted change live in the game row's own columns (`V12`, `db/UndoRequests.kt`),
never in `GameState`. `GameRepository.save` writes them with every command, and its
default (nothing pending, no answer) is what clears them on any other change. The
opponent's Undo while a request waits is an accept. A request and an undo that
cross are combined, recognised from `StoredGame.lastChange`, never from the audit
trail. `GameView` projects `canRequestUndo`, `undoRequest` and `undoNote` per viewer,
and `DashboardEntry.pendingRequests` lists the game under YOUR TURN for the player who
must answer, while `yourTurn` keeps meaning "your move".

### Draw offers

Either player may offer a draw on either turn; the other accepts (a draw by
agreement, `TerminationReason.AGREEMENT`, which settles the series) or declines (`D097`,
`M22.3`). The offer lives beside the undo request in the game row (`V15`,
`DrawRecord`), and the two may be pending together. `GameRepository.save` tells a
request-only change from a gameplay one by its `draw` argument: an undo request, a draw
offer or a decline passes the records it keeps and leaves `games.play_version` alone;
anything else clears both requests and moves `play_version` to the new version. An
answer stands when its `expectedVersion` is at or after both `play_version` and the
version its request was made at (`GameCommandService.answers`), so request-only changes
in between do not make it stale. A decline sets `draw_offer_blocked`, which only an
ordinary move clears. `DashboardEntry.pendingRequests` is required and always sent, undo
request first.

### Realtime updates

The socket message carries `gameId` and `version` and, for the opponent of whoever sent an accepted
command, the game itself (`D123`), which the client shows at once if that game's screen is showing. Without it the
client fetches over HTTPS (`D022`): the game if its screen is showing, otherwise the
dashboard. A game that already has the version is not read again, and while a command waits
for its answer its messages are held, for at most 1.5 seconds, and dropped if the answer brings
their version (`D121`, `ChessAppViewModel.onGameOnScreenUpdated`, `HeldGameUpdate`). Back to
the dashboard after leaving an online game reads the dashboard again,
straight from the game or through Friends, a group or History, so the game is listed
under the turn the server now reports (`M21.20`, `M23.13`). The socket is a hint, not a source of truth; a
dropped socket is reconnected and the screen refreshed.

The game screen says what it is doing (`M21.15`). `OnlineGameState.Loading` is a
first load, `waking` once it waits through a cold server. A game already drawn keeps
its board, and `Ready.sync` (`GameSync`) says it is refreshing, waking the server,
failed to refresh, or sent a command whose answer was lost. The view model's
`liveUpdates` reports the socket, and `reconnectNow()` cuts the backoff pause short
without resetting it (`D042`). Every action offered is a read or a reconnect, never
a command sent again (`D037`).

### Game end and rematch

A move or claim that ends a game calls `SeriesService.settleAfter` inside the
same transaction. If the series is still active, the next game is created with
colours swapped (`D015`, `D050`), so no client can see a finished game without
its successor. The series row is locked, so retries and races start one rematch
at most.

A pair has one active chess series (`D095`, `M22.1`). `POST /series` opens it (`200`)
or starts it (`201`); `V14`'s trigger refuses a second, and an old app's
`?another=true` is a `409`. Leave (`SeriesService.leave`) ends the series and its
current game in one transaction: the leaver resigns a game with `games.has_started`
(set by the first accepted move, never cleared by Undo or Redo), and a game without it
is deleted. Every command that can end a game locks the series row before the game
row (`SeriesService.lockGameWithSeries`), the order Leave takes, so the two never
deadlock. The dashboard lists active series only.

On the client, a game that ends on screen reads the dashboard to find that
successor (`ChessAppViewModel.followSeries`, `AfterGame`). Play the next game puts
that successor in place of the finished game on the back stack (`AppNavigation.replace`,
`D106`), so Back leads to where the finished game was opened from. A game whose series
was already left ends as `SeriesOver` without the read. Leaving a game nobody moved
in closes its screen; the other player's screen, finding the game gone (`404`), says it
was removed. A read that fails is
`NotFound`, with Try again, and never taken as an ended series (`M21.16`). Every
board words its ending through `ui/board/GameEndings`, and pass-and-play and the
computer offer Review into `M21.3`'s read-only review.

### A local game (pass-and-play)

Entirely on the device: no network, and the device's own database, never the
server's (`D084`).

1. The top bar's "Local game" calls `ChessAppViewModel.open`, which shows a loading
   state while `LocalGameSession.resume` reads the unfinished pass-and-play game from
   `LocalGameStore`, or starts a new one. An unfinished game against the computer is
   kept beside it, untouched: one unfinished game of each kind (`D090`, `M21.13`).
2. A tap goes `ChessBoard` → `BoardInteraction.onSquareTapped` →
   `ChessRules.applyMove`. A promotion or a draw-entitling move stops first to
   ask the player (`D041`).
3. `LocalGameScreen` passes the new state to `ChessAppViewModel.updateLocalGame`,
   and Compose redraws. `LocalGameChange.between` compares the old and new
   `ChessGame`; a move, a takeback or a result is saved, in order, off the main
   thread. A selection change saves nothing.
4. New game asks first if the game is unfinished, then `startNewLocalGame` deletes
   it and starts another.

The board is drawn face to face and never turns: White at the bottom, Black's
pieces upside down for the player opposite (`D087`). The game survives rotation
(`D073`), Back and process death. Finished games are listed under History → "Past
local games" and reviewed read-only (`ChessAppViewModel.openPastLocalGames`,
`openPastLocalGame`).

## Commands

`docs/DEVELOPMENT.md` is authoritative and has the Windows forms. Any JDK 17 or
newer starts the wrapper; Gradle provisions JDK 25 for its daemon and JDK 24 for
`chess-core` and `server`. The Android SDK must be findable through `ANDROID_HOME`
or a git-ignored `local.properties` (`sdk.dir=...`), or `build` fails with "SDK
location not found".

```bash
./gradlew build                     # the one full gate: ktlint, all tests, Android lint, APKs, server dist
./gradlew build --continue          # report every failure, not the first; CI's own command is in docs/DEVELOPMENT.md
./gradlew check                     # build without packaging
./gradlew ktlintCheck               # formatting; ktlintFormat fixes it (review the diff)
./gradlew :chess-core:test          # rules tests — start here for any rules change
./gradlew :chess-ai:test            # the engine (about a minute)
./gradlew :chess-app:testDebugUnitTest
./gradlew :server:test              # database tests are no-ops without TEST_DATABASE_URL

# server tests against a real database
docker compose up -d --wait postgres-test   # fast, disk safety off, tests only, 127.0.0.1:55433
TEST_DATABASE_URL=postgresql://chessgame:chessgame@127.0.0.1:55433/chessgame_test \
  ./gradlew :server:test --rerun-tasks
docker compose rm --stop --force --volumes postgres-test   # remove it and its data, nothing else

docker compose up -d                # the development database, on localhost:55432

./gradlew :server:run               # http://localhost:8080/health; needs DATABASE_URL and SUPABASE_URL for the API
./gradlew -PserverOnly=true :server:installDist   # what the Docker image runs; no Android SDK
```

`-PserverOnly=true` (or `CHESSGAME_SERVER_ONLY=true`) leaves the Android module
out, for machines without the SDK. A green `./gradlew build` is required
before a backlog task is `DONE`, and `git diff --check` must be clean before every
commit.

## Sharp edges

### Rules and `chess-core`

- **Client and server run different `chess-core` versions.** `main` deploys to
  the server at once; testers' APKs lag. A rule change is a client–server
  contract change. An older app whose replay fails gets `null` from
  `replayOf` and loses its move preview.
- **Stored games are not re-derived.** The server stores `GameState` as JSON and
  a full `positionBefore` per move. Changing `Repetition.keyOf`'s string format
  silently breaks the threefold and fivefold counts of every in-progress game. A
  new `GameState` field needs a defaulted field in `GameStateDocument`. A stored
  `result` is never recomputed.
- **Keep query and transition in step.** The server asks the query first and maps
  "no" to a 409/422. A new `require` in a transition without the matching
  condition in its query becomes a 500 inside a database transaction.
- **`terminalResult`'s order is product behaviour:** checkmate, insufficient
  material, fivefold, 75-move, stalemate. The reason is persisted and shown in
  history.
- **Use the `ChessGame` overloads** for anything that must stay undoable. The
  `GameState` `applyMove` records no history.
- **Do not turn undo into replay** (`D061`), nor Redo: it restores recorded states.
- **`ChessGame` equality includes the Redo path.** An undone game is no longer equal to
  the game before the move; compare `state` and `history` when that is what you mean.
- **`legalMoves` tries every move each time it is called.** To check one move, or whether
  there is any, call `isLegal` or `hasNoLegalMoves`: they look at one piece, and stop at the
  first legal move. Both must agree with the full list, which `LegalityShortcutsTest` checks,
  so never build `legalMoves` from either. A speed-up here speeds up the server, the app and
  the computer's search alike, and must not change an answer.
- **A game load writes the SAN of every move again,** so `Notation` never lists every legal move (`M24.9`).
  `NotationEquivalenceTest` compares it with `FrozenNotation`, a copy of the slower code it replaced. Don't edit
  the copy.
- **Keep `chess-core` free of** Android, Ktor, serialization and database code.
  Wire mapping belongs in a server DTO, as `GameStateDocument` shows.

### Server and database

- **Migrations run on server startup against whatever database it is given**,
  including the beta. Migrations are forward-only and must be safe on live data.
  Never edit an applied `V*` file; add the next one.
- **`Migrations.reset` drops the schema, and server tests drop the whole test database.**
  `DatabaseTestSupport` migrates a `_template` database once per test process with
  `Migrations.reset`, then replaces the test database with a copy of it for each test. Both
  are guarded to loopback hosts (`DisposableDatabase`). Never point `TEST_DATABASE_URL` at
  Supabase.
- **`/health` returns 200 even in health-only mode.** Read the body: a deploy with
  missing environment variables reports healthy while serving nothing.
- **Realtime is in-memory in one process.** A second server instance would miss
  announcements for sockets connected to the other.
- **Optimistic concurrency:** every accepted mutation bumps `version`, and a save
  over a stale version is refused. A new command must go through
  `GameRepository.save` with the game it read under the lock, not around it, and pass its `ChangeKind`
  (`saveMove` is for an ordinary move alone):
  `save` with no `undo` argument clears a pending undo request, which is right for
  every command except the undo-request ones (`D091`).
- **Every statement is a round trip to another region,** about 28 ms from the stage VM. A move makes 6
  and a game load 3 (2 more when the sign-in is not remembered, `D122`), whatever the game's length, and
  `DatabaseTripsTest` counts them on the wire. Don't add one
  to those paths without a reason, and never one per move of a game (`M24.9`), nor one per person in a list
  (`PeopleListTripsTest`).
- **Database calls in a route go inside `onDatabaseThread { }`** (`DatabaseThreads`, `M24.9`), and nothing else
  does. Outside it they hold one of Ktor's request threads, of which the VM has two, while they wait.
  Announce a change outside the block and before any further read. `DatabaseThreadsTest` fails for a call made
  elsewhere, and for a new route until it is added to the test.
- **Identity is claim-by-username** with no verification (`D082`). Don't build
  anything that treats a username as proof of who is asking.

### Client

- **`ChessAppViewModel` is the god object.** Read it before adding state, and
  prefer a focused class it owns over another 100 lines inside it.
- **A command's answer can arrive after the player has opened another game.** Show it through
  `showAnswer` or `showRefusal`, never `show`, which would draw it on that game's screen (`D121`).
- **Local games are reachable before startup succeeds** (`D084`, `M21.4`): the
  startup screen offers them. So startup can finish while the player is in a local
  screen; `arriveAt` then rebases the navigation stack rather than restarting it.
  Anything new that navigates on startup's result must do the same.
- **A computer search's result is applied only if its turn and game are still
  current.** Anything that changes the game on screen outside `ComputerGame`'s own
  paths must go through them (or call `stopSearching`), or a search started earlier
  could still land on it.
- **The local-game store's writes are intent-level and strict.** `recordMove` takes
  the stored game plus exactly one move, `recordResult` a result with no new move,
  `takeBack` a number of plies; anything else, or a finished game, is refused. Its
  calls block: run them off the main thread.
- **One unfinished local game per kind** (`D090`). `activeGame(kind)` reads one kind,
  and `startGame` deletes only its own kind's unfinished game. Code that should affect
  "the" unfinished game must say which kind it means; the database refuses a second
  unfinished game of one kind.
- **Two SQLDelight versions on purpose.** Plugin and runtime 2.4.0 (AGP 9), Android
  driver 2.2.1 (minSdk 22). Don't "align" them; `docs/DEVELOPMENT.md` explains. Keep
  the SQL within Android 5.1's SQLite 3.8, and change the schema only through a new
  `.sqm` migration plus a new `databases/N.db` snapshot.
- **`updateLocalGame` gets a whole screen state, not an intent.** It saves only what
  `LocalGameChange.between` finds changed in the `ChessGame`. A new local action must
  produce a game that is the old one plus a move, minus moves, or with a result; any
  other change to the game throws.
- **Release builds forbid cleartext.** The debug build allows `10.0.2.2` and
  `localhost` only (`D033`). An emulator reaches the local server at
  `http://10.0.2.2:8080`.

### Build, tests and process

- **A green `:server:test` without `TEST_DATABASE_URL` proves nothing.**
  Database tests report *passed* without running, and Gradle may report the task
  `UP-TO-DATE` even after you set the variable. Use `--rerun-tasks`; CI always
  sets the variable.
- **Rules correctness belongs in `chess-core` tests**, not Android tests.
- **View model tests build their `MockEngine` with `mockEngineOn(dispatcher.scheduler)`**
  (`TestMockEngines.kt`, `M21.14`). A plain `MockEngine` answers on worker threads, which
  then dispatch to the test's `Dispatchers.Main`; one landing during `@After`'s
  `resetMain()` fails whichever test is finishing, and only now and then.
- **Branches have owners:**
  - `claude-autopilot` — implementation. The only branch Claude pushes.
  - `codex-autopilot` — the evaluator's checkpoints. The owner brings it up to
    date by hand.
  - `main` — deploys the beta. The owner updates it by hand (`D094`).

  Without the owner's explicit authorization, never push, merge into, rebase or
  force-push `main` or `codex-autopilot` (evaluator checkpoints aside), and never
  force-push any branch. `main` and
  `codex-autopilot` may lag `claude-autopilot`; that is expected. The rules are in
  `CLAUDE.md`.
- **The docs are big and binding.** `docs/DECISIONS.md` is about 9,000 lines, and is
  opened only on demand (`CLAUDE.md`, *Required Reading*).
  The backlog is split (`D093`): `docs/BACKLOG.md` holds the rules, the index and
  the active milestones, including ones whose current tasks are all `DONE` until
  the owner closes them (`D103`). Owner-closed milestones are archived by phase
  under `docs/backlog/` (task `M19.9` is in `docs/backlog/M18-M20.md`).
  Search decisions by number (`D061`) rather than reading top to bottom, and check
  whether a decision has been superseded before relying on it.
