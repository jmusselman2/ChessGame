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
| `M23`     | Chess Experience and Personalization                        | [below]                                     | Active |

The archives, by phase: `M01-M05.md` local chess; `M06-M13.md` the server and online
play; `M14-M17.md` the multiplayer client through the friend beta; `M18-M20.md` the
platform review and generalization; `M21.md` the AI opponent and local games;
`M22.md` play and social improvements.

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
  the branch is still waiting on CI. A commit that changes Markdown files only
  does not wait for its run (`D094`).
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

A single milestone-level task with no sub-tasks (for example `M2.1` inside a
milestone that only has `M2.1`, `M2.2`) is selected the same way.

# M23 — Chess Experience and Personalization

Post-M22 refinements to the in-game chess experience, its accessibility and its
player-facing personalization. On 2026-10-17 the project owner scheduled six
former future-work items here: `F40`, `F11`, `F35`, `F8`, `F42` and `F9`. Those
IDs are retired and are not reused (`D072`). This milestone remains `Active`,
including after all of its currently scheduled tasks are `DONE`, until the owner
explicitly closes and authorizes archiving it (`D103`).

**`M23.4` dropped 2026-10-23** by the project owner. It was "Dead-position detection by
search" (formerly `F11`): ending a game automatically when neither side can ever
checkmate, beyond the insufficient-material cases `D038` already covers. Nothing in
`PRODUCT.md` or `MVP.md` requires it, such positions are rare in casual play, and draw
offers (`D097`), threefold and fifty-move claims, and the automatic fivefold and
seventy-five-move draws already end them. It is not scheduled anywhere, and neither
`M23.4` nor `F11` is reused. If it ever returns, prefer a cheap exact structural rule to
a search: only kings and pawns remain, every pawn is permanently blocked by an enemy
pawn with nothing to capture, and neither king can reach a square from which it could
take an enemy pawn; with its own termination reason rather than "insufficient
material".

**Owner rulings for the remaining `M23` tasks, 2026-12-17** (`D108` and `D109`,
amended and corrected 2026-12-17, `D112`, which superseded `D111`, `D113` and
`D114`). They replace any earlier rulings for these tasks.

- **Order:** `M23.5`'s checkpoint 1, then `M23.6` (pausing after stage (a)), then
  `M23.7`, then `M23.8`, then `M23.19`, then `M23.20`, then `M23.21`, then `M23.22`. The dependencies and the lowest
  task number give this order. Each starts only when the step before it is done (for
  `M23.5`, its checkpoint 1) and its required CI is green.
- **One owner-approval stop:** `M23.6`'s stage (a), the Marble & Basalt pilot. It is a
  stop condition, and while waiting for the owner no other task starts. No other
  remaining task has one. Each stop for the owner, and each approval, rejection or
  arrival of files the task waits for, is added in order with its date to the task's
  entry. Only an answer that clears the latest stop, added after it, lets the task
  resume (Task Selection Order, *Resume first*).
- **Tester APKs:** none from the start of `M23.5` until every `M23` task is DONE,
  `M23.19` included, and the code is merged into `main`. Builds on the owner's own
  devices are allowed. An urgent tester fix is built from the last commit before
  `M23.5`'s checkpoint 1, plus that fix.
- **Device settings, for every `M23` task:** the implementation may change settings on
  the Pixel 7 and the Fire HD 8 when a device check needs it, including ringer mode,
  Do Not Disturb, media volume, touch feedback, animation settings, display size and
  navigation mode. It records each original value first and restores it afterwards,
  even if the check fails or is interrupted, and the completion note confirms that
  every setting was restored.
- **`main` is not held.** It deploys only the server, and the owner moves it by hand
  (`D094`).
- **Independent evaluation:** `M20`–`M23` are evaluated together, in one run after every
  `M23` task is DONE and before the owner closes `M23` (owner, 2026-12-17). `M20`–`M22`
  are not evaluated separately first. It starts after the owner brings
  `codex-autopilot` up to date by hand. Before it starts,
  `docs/INDEPENDENT-EVALUATION.md` and `docs/CODEX_EVALUATION_STATE.md`, which cover
  only `M1`–`M19` today, are updated for it. Minor findings become `TODO` tasks in a
  later milestone. Serious means a crash; lost or corrupted game data; a wrong game
  state or result; a security or privacy problem; a player unable to sign in or
  continue a game; a main feature not working; unreadable text or pieces; or a broken
  screen-reader path.

| Task     | Title                                     | Depends on                    | Former | Status    |
| -------- | ----------------------------------------- | ----------------------------- | ------ | --------- |
| `M23.1`  | Captured pieces beside the board          | `M22.7`, `M22.11`             | —      | `DONE`    |
| `M23.2`  | Move history follows the current position | `M22.7`, `M22.10`, `M23.1`    | —      | `DONE`    |
| `M23.3`  | Board accessibility and large text        | `M22.6`, `M22.7`, `M22.11`    | `F40`  | `DONE`    |
| `M23.5`  | Settings foundation and navigation        | None                          | `F35`  | `DONE`    |
| `M23.6`  | Custom themes                             | `M23.5` foundation checkpoint | `F8`   | `DONE`    |
| `M23.7`  | Optional sound and haptic feedback        | `M23.6`                       | `F42`  | `DONE`    |
| `M23.8`  | Elaborate animations                      | `M23.7`                       | `F9`   | `DONE`    |
| `M23.9`  | Online Review has one Back                | `M22.10`                      | —      | `DONE`    |
| `M23.10` | Leaving says what the leave did           | `M22.1`                       | —      | `DONE`    |
| `M23.11` | Unchanged game keeps what its screen said | `M21.15`                      | —      | `DONE`    |
| `M23.12` | Play next game replaces the finished one  | `M22.1`                       | —      | `DONE`    |
| `M23.13` | The dashboard is current after playing    | `M21.20`                      | —      | `DONE`    |
| `M23.14` | Review's step buttons stay put            | `M22.10`, `M23.2`             | —      | `DONE`    |
| `M23.15` | Every promotion prompt offers Cancel      | `D041`                        | —      | `DONE`    |
| `M23.16` | Finding your own name says it is you      | `D009`                        | —      | `DONE`    |
| `M23.17` | Turn lines name the side as a word        | `D041`                        | —      | `DONE`    |
| `M23.18` | Database health probe and scheduled check | None                          | —      | `DONE`    |
| `M23.19` | Keep the sign-in session out of backup    | None                          | —      | `DONE`    |
| `M23.20` | Immediate piece dragging                  | `M23.8`                       | —      | `DONE`    |
| `M23.21` | Drop target follows the held piece        | `M23.20`                      | —      | `DONE`    |
| `M23.22` | Theme preview in Settings                 | `M23.6`                       | —      | `DONE`    |

### Correction — 2026-12-24: commit references

`M23.5`–`M23.8` and `M23.19`–`M23.22` were built on `claude-autopilot` in 16 commits, and
their notes below cite those. The same work was regrouped by concern on
`decisions-on-main`, so the cited commits are not in this history. The local tag
`archive/claude-autopilot-m23` keeps the originals, up to `6332def`.

| Original  | Work                        | Regrouped as                                          |
| --------- | --------------------------- | ----------------------------------------------------- |
| `b20d95f` | `M23.5` checkpoint 1        | `1f0f62b`, `0744e8e`                                  |
| `5c7a581` | `M23.6` stage (a)           | `a2ef713`, `9d79854`, `bd72333`, `2f33009`, `1f0f62b` |
| `3371dba` | `M23.6` stage (b)           | `a2ef713`, `9d79854`, `9c4a137`, `2f33009`, `1f0f62b` |
| `0f0fc52` | `M23.7`, finishing `M23.5`  | `1989786`, `0744e8e`                                  |
| `0527254` | `M23.8`                     | `c6f5527`                                             |
| `80779a7` | `M23.19`                    | `268cf50`                                             |
| `c281b93` | `M23.20`                    | `a5e1dc4`                                             |
| `5bb318d` | `M23.21`                    | `a5e1dc4`                                             |
| `c040ff0` | `M23.22`, the preview       | `1f0f62b`                                             |
| `6332def` | `M23.22`, the default theme | `2f33009`, `1f0f62b`                                  |

The other six originals (`d8c7f67`, `bcddd99`, `12915e7`, `25e7b1a`, `976f6e9` and
`91f1774`) changed documents only. Their text is in the tasks' entries here and in the
theme-preview spec.

The regrouped files matched `6332def` exactly, except for one compiled Python file that
`3371dba` had added by accident. The CI runs and device checks the notes record were made
on the original commits and remain the evidence for them; this correction changes no
verification claim.

---

## M23.1 — Captured pieces beside the board

**Status:** DONE

**Depends on:** M22.7, M22.11

### Objective

Show a compact, accurate summary of the pieces captured by each side on every live
chess game screen, without unnecessarily reducing the board or changing gameplay.

### Acceptance Criteria

#### Meaning and placement

- Show captured pieces in online, pass-and-play, and computer games, including a
  finished position that remains visible on its normal game screen.
- Completed-game review is outside this task. Do not expand review merely to add
  captured-piece displays.
- Each row shows pieces captured **by** its named player, not pieces missing from
  that player's army. For example, Black's row contains the White pieces Black
  captured.
- Associate each row with its player and colour:
  - online: opponent username or "You", plus White or Black;
  - computer: "Computer (<level>)" or "You", plus White or Black;
  - pass-and-play: White or Black.
- Placement follows board orientation, not the current turn:
  - the side shown at the top of the board owns the upper row;
  - the side shown at the bottom owns the lower row;
  - pass-and-play therefore keeps Black above and White below throughout the game.
- In one-column layouts, place slim display-only rows immediately above and below
  the board.
- In two-pane layouts, preserve the board's existing maximum size on the left. Put
  the two captured-piece rows near the top of the right panel, after game/player
  identification and before interactive controls.

#### Presentation

- Keep each row approximately 36–44 dp tall and the same height whether empty or
  populated.
- Use subtle theme-appropriate background tinting and spacing consistent with the
  existing app.
- Do not use cards, heavy borders, large headings, decorative clutter or styling
  that resembles a control.
- Reuse the exact chess-piece glyph artwork and White/Black piece styling used by
  `ChessBoard`.
- Sort captured pieces as queen, rook, bishop, knight, pawn.
- At wider widths, show repeated individual piece glyphs.
- At narrow widths, consolidate repetitions as a glyph followed by `×2`, `×3`, and
  so on. Nothing may be clipped or scroll horizontally.
- When a player has captured nothing, show no text where the pieces would be: the row
  keeps its player and colour label, its tint and its height, and only its
  accessibility summary says "No captures" (amended 2026-10-18, `D104`; this replaced
  the original criterion to show "No captures").
- Calculate the current position's material balance by summing each side's live
  non-king pieces using queen=9, rook=5, bishop=3.25, knight=3 and pawn=1. This is
  the project owner's chosen scale; the bishop's value is deliberately higher than
  the conventional 3-point simplification. Do not calculate the balance by
  subtracting the two captured-piece totals: promotions make that result wrong.
  Show `+N` only on the leading player's row. Quarter-point advantages are shown
  exactly (for example, `+0.25` or `+1.25`); whole values omit `.00`, and `+0` is
  never shown.
- The rows are non-interactive and expose concise, useful accessibility summaries
  rather than meaningless individual glyph names.
- Captured-piece displays do not obscure board coordinates, pieces, last-move
  highlighting, check indication, legal-move dots or rings, prompts, status,
  controls or move history.
- Preserve the board's maximum practical size. One-column layout calculations
  account for the rows and may use the existing whole-screen scrolling behaviour
  when necessary. Existing two-pane board dimensions remain unchanged.
- Support both light and dark themes with sufficient contrast.

#### Correctness and architecture

- Derive captures from active recorded move history, never by subtracting the
  current board from the standard starting inventory. Inventory subtraction is
  incorrect after promotion.
- Add a pure query through `ChessRules` that identifies the captured piece from a
  `MoveRecord`. It handles ordinary captures, en passant, capture of a promoted
  piece and non-capturing moves without replaying the move or mutating game state.
- Add a separate pure query through `ChessRules` that calculates signed material
  balance from a `GameState` by summing the live non-king pieces. Represent it in
  exact quarter-pawn units—queen=36, rook=20, bishop=13, knight=12 and pawn=4—rather
  than floating point. It handles promoted pieces at their current value and returns
  zero for equal material.
- Local and computer games derive captured pieces from their active `MoveRecord`s.
- Local and computer games derive material balance from their current `GameState`.
- The authoritative server projects exact captured-piece information for online
  games from recorded `MoveRecord`s. Android does not replay online history, parse
  SAN to discover captures or infer captures from the current board.
- The authoritative server also projects the current material balance for online
  games as optional `whiteMaterialBalanceQuarterPoints`: White's live material total
  minus Black's, in quarter-pawn units. Android uses its sign and magnitude only to
  place and format `+N`; it does not calculate online material locally. If an older
  payload omits the field, Android omits `+N` rather than treating the missing value
  as zero.
- Both online players receive identical capture facts. Only player labels and row
  placement change with perspective. They also receive the same material balance.
- Undo removes captures no longer present in active history. Redo and matching
  continuation restore captures from recorded history.
- Do not add database columns or duplicate captured-piece lists or material balance
  in canonical `GameState`. Both are derived.
- In every game mode, each derived captured-piece fact preserves both the captured
  piece's side and type. The additive, typed online projection transmits both, with
  appropriate defaults so existing clients tolerate the server addition.

#### Required implementation verification

When this task is selected for implementation, it requires:

- `chess-core` tests covering ordinary capture, en passant, capture of a promoted
  piece, non-capture, Undo and Redo, plus material balance before promotion, after
  promotion and after the promoted piece is captured, and the exact quarter-point
  difference between a bishop and a knight;
- server projection tests covering both viewer perspectives, promotion, Undo and
  Redo;
- Android model tests for player association, sorting, compact counts, material
  advantage, an empty row's label and summary, and glyph styling;
- Compose tests at representative Pixel 7 portrait, Kindle Fire portrait and
  Pixel-class landscape dimensions;
- Compose coverage for Black orientation, pass-and-play orientation,
  accessibility, existing board feedback, one-column placement and two-pane
  board-size preservation;
- the complete documented `.\gradlew.bat build` gate and `git diff --check`;
- physical verification on the attached Pixel 7 and Kindle when available,
  installing the newly built APK with `adb install -r` and without uninstalling.

### Completion Note — 2026-10-17

**Rules (`chess-core`).** `ChessRules.capturedPiece(record)` reads the captured `Piece`
from the record's own pre-move position: the piece on the destination, or the pawn an
en passant capture took beside it. It neither replays nor mutates. A promoted piece is
captured as what it became. `ChessRules.materialBalance(state)` is White's live non-king
material minus Black's, in exact quarter points, from the new `Material` (36, 20, 13, 12,
4; king 0).

**Server.** `MoveView.captured` is an optional `CapturedPieceView(side, type)`, read
from each recorded move. The game view also carries an optional
`whiteMaterialBalanceQuarterPoints` from the current state. Both are additive: no
column, no migration, and nothing new in `GameState`. Both viewers get identical facts.
Review's moves carry the field too, but review draws nothing new.

**App.**

- `CapturedPieces` builds the two rows:
  - locally, from active `MoveRecord`s and the current `GameState` (`forGame`);
  - online, from the server's projection alone (`OnlineGame.capturedRowsFor`). It never
    replays, parses SAN or reads the board. A missing balance shows no `+N`, and moves
    without `captured` show no captures.
- Labels follow `D104`:
  - online: "Alex · Black" and "You · White";
  - computer: "Computer (Medium) · Black" and "You · White";
  - pass-and-play: "Black" and "White".
- The top row belongs to the side drawn at the top of the board. Pass-and-play keeps
  Black above and White below throughout.
- Pieces are ordered queen, rook, bishop, knight, pawn.
- `+N` is on the leader's row only. Whole values print bare (`+1`, `+9`). Other values
  print two decimals (`+0.25`, `+0.50`, `+9.25`), so `.00` alone is dropped, as the
  criterion reads. `+0` never appears.
- `CapturedPiecesRow` is 40 dp tall whether empty or not. It sits on a
  0.6-alpha `surfaceVariant` tint with 6 dp corners, and has no border or click.
- Glyphs are `BoardRendering.glyphFor` in `PieceStyle.fill`, the board's colours, which
  `ChessBoard` now shares. Off the board each glyph also gets a thin outline in the other
  side's colour. Without it, white pieces vanish on the light theme's tint and black ones
  on the dark theme's.
- Repeats stay individual, slightly overlapped, while they fit. Otherwise they compact to
  a glyph and `×N`. If even that is too wide, they scale down rather than clip.
- The label takes at most 42% of the row and ellipsizes. Each row exposes one summary to
  a screen reader, for example "Alex, White. Captured pawn. Ahead by 1 point."

**Layout.**

- `GameLayout` takes `captures` and a `header` (the online heading, or the computer's
  name and colour).
- In one column, the rows sit 4 dp above and below the board, at its width.
  `GameLayoutSpec.forWindow(..., captureRows = true)` takes their 88 dp from the height
  only. Width-decided boards keep their size: Pixel 7 portrait 411 dp, Fire HD 8 portrait
  569 dp. Height-decided boards shrink by 88 dp. Short windows use the existing
  whole-screen scroll.
- In two panes, the rows follow Back and the header in the panel, before the controls.
  The board size is unchanged for every listed window (`GameLayoutSpecTest`).
- Review passes no rows and is unchanged.

**Two-pane fit (owner's decision, recorded under `D104`).** In short landscape windows
the rows push the panel's last controls below the fold. Measured on the Fire HD 8 with
forced windows:

| Window                            | Height | Overflow, worst panel |
| --------------------------------- | ------ | --------------------- |
| Stock Pixel 7 landscape, 3-button | 383 dp | 6 dp                  |
| Stock Pixel 7 landscape, gesture  | 359 dp | 24 dp                 |
| 640×360 phone                     | 360 dp | 58 dp                 |

The owner's Pixel 7 (969×457), the Fire HD 8 and tablets still show every control. The
owner chose to follow `D104`: the panel scrolls to its last controls in short windows.
Six device tests required every two-pane window to fit without scrolling, and they were
updated to the new rule:

- `GameLayoutUiTest.withTwoPanesEveryControlIsInViewWithoutScrolling…`;
- `OnlineGameLayoutUiTest.aGameInProgressShowsItsControlsWithTwoPanes…`;
- `RedoUiTest`'s two fullest-panel tests;
- `UndoRequestUiTest.jordansPanelAfterAnAnswer…`;
- `DrawOfferUiTest.anUndoRequestAndADrawOffer…`.

The last two failed only on the second run. All six now use `assertPanelShows`, which:

- keeps the strict no-scroll check on `ROOMY_TWO_PANE_VIEWPORTS`;
- requires the shorter windows to scroll the panel to every control;
- requires the board not to move.

Panels that still fit everywhere keep their original strict tests: Alex's undo-request
panel, the computer's Redo panel and the promotion prompt.

**Tests.**

- `chess-core`:
  - `CapturedPieceTest` (10) covers ordinary, piece and en passant captures, a captured
    promoted queen, a capturing promotion, non-captures including castling, no
    mutation, Undo, a two-ply Undo with Redo, and a matching continuation.
  - `MaterialBalanceTest` (6) covers the scale, the start position, bishop against
    knight (±1 quarter point), captures, before and after promotion and after the
    promoted queen is taken, where captured totals would be wrong, and Undo with Redo.
- Server, against PostgreSQL:
  - `CapturedPieceProjectionTest` (5) covers both viewers, promotion (balances 21, 73
    and 37), Undo, Redo and the optional wire shape.
  - `SanProjectionTest`'s expected `Qxf7#` now carries its captured pawn.
- App, JVM:
  - `CapturedPiecesTest` (17) covers player association for all three modes, sorting,
    counted groups, the fit, an empty row, leader-only and exact `+N`, a missing
    balance, promotion, Undo and Redo, summaries and glyph styling.
  - `OnlineCapturedPiecesTest` (7) covers both perspectives, the same facts for both
    players, the server's balance, older payloads and decoding.
  - `GameLayoutSpecTest` (+2) covers unchanged two-pane boards and one-column room for
    the rows.
- Device: `CapturedPiecesUiTest` (10) runs at Pixel 7 portrait and landscape, Fire HD 8
  portrait and the owner's Pixel 7 windows. It covers:
  - pass-and-play on both turns, online as Black and as White, and the computer game;
  - one-column placement and width;
  - two-pane board size, and the rows' order between the heading and the controls;
  - existing square feedback unchanged, with nothing overlapping the board or status;
  - no click action, and one summary per row;
  - 40 dp at font scales 1.0, 1.3 and 2.0;
  - light and dark theme pixels (needs API 26).

**Verification.**

- `.\gradlew.bat build`: green.
- `:server:test` with `TEST_DATABASE_URL`, `--rerun-tasks`: 734 tests, 0 failures.
- `:chess-core:test`: 448 tests, 0 failures.
- Fire HD 8 (API 22): 16 Compose UI classes, 84 tests. One run passed 81. The 3 that
  failed passed after the fix, in a rerun of their six classes (43 tests). The pixel
  theme check skips itself there.
- `ChessGame-Light` emulator (API 36): the same 84 tests, 81 in one run and the
  same 3 passing after the fix in the 43-test rerun. The theme pixel check passes there.
- The device and test APKs were signed with the beta key through AGP's injected-signing
  properties, so `adb install -r` replaced the installed beta in place.
- Physical: the signed release `0.1.7-m23.1` (versionCode 9) was installed with
  `adb install -r` over the Fire HD 8's `0.1.6`, without uninstalling. In portrait
  pass-and-play:
  - Black's row is above the board and White's below, both "No captures" at first;
  - 1…e5 2.dxe5 d6 3.exd6 put two black pawns and `+2` on White's row;
  - 3…Bxd6 put a white pawn on Black's row and made it `+1`;
  - Undo removed that capture (`+2`), and Redo restored it.
- The Pixel 7 was not attached, so it has no physical check; its windows are covered by
  the forced-size device tests.
- Online rows on the beta show captures and `+N` only once the server with this change
  is deployed. An older server's games show empty rows and no `+N`.

### Amendment — 2026-10-18: no "No captures" text

At the project owner's request (`D104`, amended), an empty row no longer draws "No
captures". The completion evidence above, from 2026-10-17, still shows the text; this
amendment supersedes it.

- **Code.** `CapturedPieceGlyphs` draws nothing for an empty row. The label, tint and
  40 dp height are unchanged, so no layout measurement moves. `CapturedRow.summary`
  still ends "No captures." for a screen reader, and `NO_CAPTURES` stays for it alone.
- **Tests.**
  - JVM: `CapturedPiecesTest.anEmptyRowKeepsItsLabelAndSaysNoCapturesOnlyInItsSummary`
    replaces `anEmptyRowSaysNoCaptures`.
  - Device: `CapturedPiecesUiTest.anEmptyRowKeepsItsLabelHeightAndSummaryButShowsNoText`
    covers pass-and-play, online and computer screens in one-column and two-pane windows
    at font scales 1.0, 1.3 and 2.0. It checks there is no "No captures" text node, the
    summary still says it, the row is 40 dp, and the board is the same size.
  - Device: `anEmptyRowIsPlainTintBesideItsLabel` checks the pixels past the label are
    plain tint in both themes. It needs API 26, so the Fire HD 8 skips it. The semantic
    check alone cannot prove the text is gone, because the row hides its children from
    accessibility.
- **Verification.** Only the narrowest checks were run, as asked; the full build gate was
  not run.
  - `CapturedPiecesTest`: 17 of 17 pass.
  - `ktlintCheck` passes, and the device tests compile.
  - `CapturedPiecesUiTest`, `GameLayoutUiTest` and `OnlineGameLayoutUiTest` (25 tests)
    pass on the Fire HD 8 (API 22, pixel checks skipped) and on the Pixel 7 (API 36,
    pixel checks run). Both devices were awake and unlocked throughout.
  - Physical: the signed release `0.1.8-empty-rows` (versionCode 11) was installed with
    `adb install -r`, never uninstalling, over a beta-key debug build (versionCode 10) on
    both devices. The Pixel 7's display settings were not touched.
  - On the Fire HD 8, undoing Black's only capture left Black's row showing just
    "Black", at the same height, with the board where it was. Redo restored it.
  - The online game against the deployed beta server showed both rows and `+0.25`
    (bishop against knight).
  - On the Pixel 7 (dark theme), the pass-and-play, computer and online rows were
    checked. Every game there had captures on both sides, so its empty-row check is the
    pixel test.

---

## M23.2 — Move history follows the current position

**Status:** DONE

**Depends on:** M22.7, M22.10, M23.1

### Objective

Make the move history in Review and every live game clearly identify the move
corresponding to the displayed position, automatically keep that move in sight and
scroll independently from the board, status and available actions.

### Acceptance Criteria

#### Review behavior

- Apply the behavior to both local completed-game review and online completed-game
  review.
- At review ply zero, show no move entries and no current-move highlight.
- At every later review ply, show only the prefix of the game's move history through
  that ply.
- Never display moves that occur after the position currently shown on the board.
  Future moves must also be absent from the accessibility semantics tree.
- If the current ply is White's move, show that numbered row with only White's move
  populated. Do not reveal Black's following move until the review advances to it.
- Highlight exactly the SAN move that produced the displayed position. Highlight the
  individual White or Black move, not an entire paired row when only one move is
  current.
- Start, Previous, Next and End remain the only controls required to change the
  reviewed position. Scrolling or tapping the move list does not seek to another
  position.
- Stepping to another ply automatically scrolls the list enough to show the newly
  highlighted move and its move number.
- Selecting Start clears the list and resets its scroll position appropriately.
- Opening a review at its final position initially shows and highlights the final
  move.

#### Live-game behavior

- Apply the behavior consistently to online, pass-and-play and computer games,
  including a finished position still displayed on its normal game screen.
- The current move in a live game is the last move in active history.
- Highlight that move clearly. A game with no active moves has no highlighted move.
- After an accepted local move, computer move or online move, automatically scroll
  the move list so the newly highlighted move is fully visible.
- An opponent's move received through refresh or realtime receives the same highlight
  and automatic scrolling behavior.
- Undo removes moves no longer in active history, highlights the new final active move
  when one remains and keeps it visible.
- Redo and matching continuation restore the corresponding move, highlight it and
  keep it visible.
- A refresh or unrelated recomposition that does not change the current move must not
  repeatedly force the player back to the end after they manually scroll to earlier
  moves.
- Opening a nonempty live game initially places its current highlighted move in sight.

#### Independent scrolling and fixed actions

- The move list has its own bounded vertical scrolling region in both one-column and
  two-pane layouts.
- Scrolling the move list must not move the board, Back, player/game identification,
  status, current-position wording, captured-piece summary, review navigation or
  gameplay action buttons.
- In a live game, actions such as Undo, Redo, draw actions, Resign, New game and other
  currently applicable controls remain available while the player scrolls anywhere
  in the move history.
- In Review, Start, Previous, Next and End remain available while the player scrolls
  anywhere in the visible history.
- Do not satisfy this requirement by placing the controls and move history in one
  shared scrolling container and merely making the controls reachable after scrolling
  back.
- Preserve `D073`'s practical board-size rules and `M23.1`'s captured-piece placement.
  The move-history change must not shrink the existing two-pane board.
- On an extremely short window or large font scale where all fixed content cannot
  physically fit simultaneously, preserve access without clipping through a
  separately bounded overflow strategy. Scrolling the move history must still never
  change the position of that separate controls region.
- Nothing scrolls horizontally, and long SAN content remains readable without
  obscuring controls.

#### Highlight presentation and accessibility

- Use a clear, theme-appropriate current-move treatment that is easy to distinguish
  in both light and dark themes.
- Do not rely on colour alone. Combine the background or indicator with suitable
  emphasis and accessibility state or description.
- Maintain sufficient contrast and do not make a display-only move look like a
  tappable button.
- Preserve numbered White/Black pairing and SAN from `M22.7`.
- Exactly one move is exposed as current whenever at least one applicable move is
  visible.
- The highlight in Review corresponds to the displayed review ply. The highlight in
  a live game corresponds to the final active ply.
- The move list and highlight remain understandable with TalkBack and large text.

#### Planned state and architecture contract

- Use a shared typed Android presentation model for move-history rows or entries
  rather than trying to infer the current move from rendered strings.
- The model must preserve at least the ply index, move number, side, SAN and whether
  that individual move is current.
- Review derives its visible entries from the existing review projection using only
  the prefix through the selected ply.
- Live local and computer games derive their entries from active `MoveRecord`s.
- Live online games continue using the authoritative SAN move projection already
  supplied by the server.
- Do not replay moves, parse SAN, infer history from the current board or introduce a
  second review engine.
- Do not add database columns, migrations, canonical `GameState` fields or duplicate
  persisted move-list state.
- Do not change the online review or live-game wire contract merely to implement
  Android presentation and scrolling when the existing typed projections contain the
  required facts.
- Scroll position and highlight presentation are UI state, not canonical game state.

#### Required implementation verification

When this task is selected for implementation, it requires:

- model tests for review prefixes at ply zero, White-only half-moves, complete move
  pairs and the final ply;
- model tests proving exactly the correct move is current in Review and in live local,
  computer and online games;
- tests covering move, opponent refresh/realtime move, Undo, Redo and matching
  continuation;
- Compose tests proving move-history scrolling does not move or hide Review controls
  or live-game actions;
- Compose tests proving manual scrolling is retained across unrelated recomposition
  but a genuinely new current move scrolls into view;
- Compose tests for initial display, Start, Previous, Next and End;
- accessibility coverage for current-move semantics, absence of future review moves
  and sufficient non-colour indication;
- representative Pixel 7 portrait and landscape, Kindle Fire portrait and landscape,
  narrow-phone and short-landscape layouts;
- coverage with `M23.1` captured-piece rows present, confirming that fixed content and
  existing two-pane board dimensions are preserved;
- physical verification on the attached Pixel 7 and Kindle when available, installing
  the newly built APK with `adb install -r` and without uninstalling;
- the complete documented `.\gradlew.bat build` gate;
- `git diff --check`.

### Completion Note — 2026-10-21

**Model.** `MoveHistory` (`MoveHistoryRow`, `MoveHistoryEntry`: ply, move number, side,
SAN, current) is the one typed presentation. `GameControls.moveHistory` builds it from
active `MoveRecord`s for pass-and-play and the computer, `OnlineGame.moveHistoryFor` from
the server's `MoveView` SAN, and `GameReview.history` from Review's projected moves
through its ply (`MoveHistory.review`). Nothing replays, parses SAN or reads the board.
Live games make the last active move current. Review shows nothing at ply 0, and a
White move alone until Black's reply is reached. No server, wire, database or SQLDelight
change.

**List.** `MoveHistoryList` draws numbered rows in its own vertical scroll. The current
move is bold, on a rounded `primaryContainer` pill, and its row carries the state
description "Current move: <SAN>". Nothing in the list is clickable. A change of current
move brings its row into view. A recomposition or refresh with the same current move
keeps the player's scroll. The list pads its own top and bottom so the pill is never
clipped. Measured on the Pixel 7, text on the pill is 6.2:1 in light and 6.0:1 in dark.
The pill is 1.5:1 and 2.5:1 against the page, and the move is bold as well.

**Layout (`D105`).** `GameLayout` takes a `MoveHistory` instead of a move-list slot. In
every mode it places the list below a fixed region (`FixedThenHistory`):

- the controls take the height they need;
- a nonempty list keeps one row, 4 dp below them (`oneMoveRowHeight`: line height plus
  the pill's padding, 22 dp online and 30 dp elsewhere at font scale 1.0);
- the controls scroll in their own region only when they and that row cannot both fit;
- an empty list is not drawn.

Board sizes and captured-row placement are unchanged.

**Fixes this run.**

- *Six Fire HD 8 failures.* The first layout reserved 56 dp for the list. That pushed
  Resign and the claim buttons out of view in two-pane panels that had fitted. Probed on
  the Fire HD 8 with forced windows: Alex's undo-request panel ends Resign 401 dp down
  the owner's Pixel 7 panel, which then showed the controls only to 385 dp. The reserve
  became one row and the gap 4 dp. Jordan's answered-request panel then fits the owner's
  Pixel 7 with 2 dp to spare, and every checked panel fits the Fire HD 8 and the tablet.
- *`PieceDragUiTest`'s short-window swipe.* The test's swipe starts on e2, 15 px below the
  forced window. A build of the previous commit, run the same way, scrolled; this one did
  not. The empty list's zero-height scroller sat at the window's edge, and Compose's
  near-miss touch routing gave it the swipe. An empty list is no longer drawn at all,
  which restores the scroll.
- *`GameEndUiTest`'s after-game buttons* sat below the stock Pixel 7 landscape panel's
  controls region. The test now scrolls that region to each button, as the other
  short-window tests do.
- *Found in two-phone play:* when an undo request appeared above the Pixel 7's list, the
  list got shorter but kept its scroll offset, so the current move fell out of view. The
  list now stays at its end when its height changes, if it was showing its end. A list
  the player scrolled back keeps its place. The new device test
  `aListShowingTheCurrentMoveKeepsShowingItWhenRequestsShortenIt` failed on the Fire HD 8
  with the fix disabled and passes with it.

**Owner pre-authorization used (two-pane fit).** Where a window cannot show every
control and a usable list at once, the controls scroll in their own region. This is
recorded under `D105` (2026-10-21). Measured on the Fire HD 8 with forced windows:

- The shorter windows (stock Pixel 7 landscape, 359–383 dp; a 640×360 phone) scroll to
  their last controls. Resign ends 344–399 dp down panels that show 318–350 dp.
- On the owner's Pixel 7, with an undo request and a draw offer both waiting, Resign ends
  487 dp down a 457 dp window. It was never wholly in view there.
- The Undo-plus-two-claims panel, which no device test checks, ends Resign at 442 dp. It
  fitted before `M23.2`; it is now 20 dp into the controls' scroll.

`assertPanelShows` now requires a control in a roomy window to be wholly in view, not
partly. Moved to it:

- `RedoUiTest.theComputerRedoFitsWithTwoPanes`;
- `UndoRequestUiTest.alexsPanelFitsWithTwoPanesWithoutScrollingWhereThereIsRoom`
  (renamed from `…WithoutScrolling`);
- `ActionExplanationUiTest.onlineClaimsNameTheirRuleSayTheyAreNotOffersAndAskNobodyAnything`.

`DrawOfferUiTest.anUndoRequestAndADrawOffer…` no longer counts the owner's Pixel 7 as
roomy. The Pixel 7 (969×457), the Fire HD 8 landscape (962×553) and the tablet keep every
other checked control wholly in view without scrolling.

**Tests.**

- JVM: `MoveHistoryTest` (12), `OnlineMoveHistoryTest` (5) and `ComputerMoveHistoryTest`
  (1). They cover Review prefixes at ply 0, White-only, pairs and the final ply; exactly
  one current move; local, computer and online moves; refresh; Undo, Redo, matching
  continuation and takeback.
- `.\gradlew.bat build`: green. chess-app 818, chess-core 448, chess-ai 20, server 734.
  The server's database tests are no-ops without `TEST_DATABASE_URL`; nothing in the
  server changed.
- Device, `MoveHistoryUiTest` (8). It runs at Pixel 7 and Fire HD 8 portrait and
  landscape, a narrow phone and a short landscape window, at font scales 1.0 and 2.0. It
  covers:
  - Review's prefix, Start, Previous, Next and End, and future moves absent from
    semantics;
  - scrolling the list moving nothing else;
  - a manual scroll kept, and a new current move scrolled into view;
  - the list shortened by requests;
  - one bold current move named to a screen reader, and none in a new game.
- Full instrumented suite on the final code: every class except `LocalGameRotationTest`
  and `EngineTimingDeviceTest`, installed with `adb install -r` and run with
  `am instrument`.
  - Pixel 7 (API 36): 102 of 102.
  - Fire HD 8 (API 22): 102 of 102. Two of them are `CapturedPiecesUiTest`'s API 26
    pixel checks, which skip.
  - Per class, on both: ActionExplanation 5, BoardCoordinates 3, CapturedPieces 12,
    GameEnd 4, GameLayout 9, LocalDrawClaim 3, M5Independent 1, M5LocalAdversarial 2,
    MoveFeedback 6, MoveHistory 8, PieceDrag 7, Redo 8, DrawOffer 5,
    OnlineGameConnection 7, OnlineGameLayout 4, UndoRequest 7, PastLocalGames 2,
    Profile 4, OnlineReview 3, LocalGameStoreDevice 1, Example 1.
  - An earlier run, before the list fix: 101 of 101 on both.
- `EngineTimingDeviceTest` passed on both.
  - Pixel 7: Very Easy 72–256 ms, Easy 523–1501, Medium 328–1104, Hard 3000–3005.
  - Fire HD 8: Very Easy 239–795 ms, Easy 1512–1531, Medium 2014–2035, Hard 3010–3042.
- `LocalGameRotationTest`, run last, passed on both.

**Two-phone play.** Release builds 0.1.10 and 0.1.11 on the beta server, with the Pixel
7 as `test1234` and the Fire HD 8 as `test2345` in their existing series. Every move,
Undo, Redo, request, answer and offer reached the other phone by realtime within about
4 s with no refresh, and the receiver's list highlighted the new move in view. Checked:

- Undo of an unanswered move, and Redo;
- an undo request declined; another accepted; the same move then replayed by hand, a
  matching continuation, with no Redo of the opponent's reply;
- a draw offer declined;
- captures, check, and promotion to a queen (`11. hxg8=Q+`), with captured rows and
  `+13.75` mirrored on both;
- a list scrolled back to move 1 left the board, the captured rows and the buttons on the
  same pixels, and came back on the next incoming move;
- the game ended by Black's resignation, and the rematch started with colours swapped on
  both;
- Review from the end screen and from History on both: Start empties the list; Next
  shows `1. d4` alone, then `2. Nc3` without Black's reply; End highlights `c5`, the last
  move.

Landscape on both: the game and Review survived rotation, every control and the current
move stayed in view, the list scrolled with nothing else moving, and moves played in
landscape round-tripped. Pass-and-play and the computer were checked on both phones in
both orientations: highlight, auto-scroll, captured rows, Undo or takeback, and Redo
restoring the computer's recorded reply without a search. The Pixel 7 was checked in
light and dark mode; the Fire HD 8 has no night mode.

**Device settings.** Rotation, stay-awake and the Pixel 7's night mode were changed under
the owner's pre-authorization. All were restored to their recorded values: Pixel 7
accelerometer rotation 1, user rotation 1, stay-on 0, night yes; Fire HD 8 1, 0, 0.
Display size and density were not touched. Release 0.1.11 (`versionCode` 18) is left
installed on both. `LocalGameRotationTest` replaced both phones' accounts with throwaway
usernames.

**Not verified.** TalkBack on a physical device; the device tests cover the semantics.

**Outside this task, reported only.**

- Online Review shows two Back buttons: `ShellChromeContent.hasChrome` does not exclude
  `Destination.OnlineReview` (since `M22.10`).
- Review's turn line reads "WHITE to move".
- On the Fire HD 8 in portrait, the one-column controls do not all fit below the 569 dp
  board, so a request's Accept and Decline are reached by scrolling the controls region,
  which `D073` allows. The list's one row takes 22 dp of that space; whether Accept was
  in view before `M23.2` was not measured.

---

## M23.3 — Board accessibility and large text

**Status:** DONE

**Depends on:** M22.6, M22.7, M22.11

**Formerly:** `F40`. Source: the project owner's 2026-10-14 usability review.
Value: large text helps anyone who enlarges system text; the rest is cheap
correctness. The owner does not expect players to use screen readers. Effort: small.

**Narrowed 2026-10-23** at the owner's request, after a review of the code at
`42707f3`. Kept: what is valuable (large text) and what is small and cheap (square
descriptions, boards that cannot be played not offering taps, a written focus order).
Dropped: screen-reader-only work — click labels such as "select" or "move here", live
announcements of moves, check and prompts, and a TalkBack check on a device. They are
not scheduled. The implementing change records the spoken format and focus order as one
numbered decision.

### Objective

Every chess board describes its squares correctly, offers taps only where they do
something, and every game screen stays usable at large text sizes, without changing
chess rules, board interaction or the visible feedback.

### Background (state of the code at `42707f3`)

- A square has no `contentDescription`. Its `clickable` merges its children, so a
  screen reader or Select to Speak reads only the piece glyph. `BoardRendering.glyphFor`
  draws both sides with the solid glyphs (♚♛♜♝♞♟), so a white rook reads as "black chess
  rook".
- A square's `stateDescription` already says "last move", "king in check", "selected",
  "legal move" and "legal capture" (`M21.17`), and each treatment has its own shape. It
  also sets `selected`, so "selected" is likely announced twice.
- Every square is `clickable` even where nothing can be played: Review, a finished
  game, the opponent's turn and the computer's search. Switch Access and screen readers
  then offer 64 actions that do nothing. Where `OnlineGame.canPlay` is false, a tap only
  clears a selection, which cannot exist then.
- Squares are visited in drawing order. `M22.11`'s edge labels are drawn in
  `drawBehind` and are already outside the semantics tree.

### Acceptance Criteria

**What a square says**

- Each square's description is its coordinate, then its occupant, if any: "e4, White
  pawn", "g8, Black knight", and "d5" alone for an empty square. Sides and pieces are
  named in words (`BoardRendering.nameFor`, "White"/"Black" as in `M23.17`), never by
  the glyph, and the glyph's own text is not read.
- The square's state follows as its state description, in the existing words. "Selected"
  is announced once.
- The description depends only on the square: Black's orientation and pass-and-play's
  upside-down pieces (`D087`) change nothing that is said. `M22.11`'s edge labels stay
  outside the semantics tree.

**Which boards offer taps**

- A board that accepts input keeps every square as one click action, as now.
- A board that accepts no input exposes no click action on any square: Review, a
  finished game, an online game on the opponent's turn or while a command is on its way,
  and a game against the computer while it searches.
- Tap, `M22.12`'s long-press drag and the swipe that scrolls a short screen behave
  exactly as before.

**Focus order**

- Squares are visited in drawing order: rank by rank from the far side, each rank left
  to right as drawn. That is a8 to h1 with White at the bottom, h1 to a8 with Black at the
  bottom, and White's order in face-to-face pass-and-play. The board is one traversal
  group, so all 64 squares come before the controls, captured rows and move list.

**Large text**

- At font scales 1.3 and 2.0, every control, prompt, captured row and the move list
  remain reachable and readable in one-column, two-pane and short windows, with nothing
  clipped or overlapping. The board keeps `D073`'s sizing and its piece glyphs stay sized
  in dp.

**Verification**

- JVM tests cover each description: an empty square, each side and piece, both
  orientations, face-to-face upside-down pieces, and every state combination.
- Compose tests cover: the descriptions and state descriptions in the semantics tree;
  the glyph's text not being exposed; "selected" once; focus order for White, Black and
  face-to-face; click actions present on an interactive board and absent on each
  non-interactive one; tap, drag and short-window swipe unchanged; and the large-text
  layouts above at font scales 1.3 and 2.0.
- Existing tests that find a piece by its glyph text (for example in `GameLayoutUiTest`)
  are updated to the new semantics, and the completion note says which and why.
- Physical check on the Pixel 7 at font scales 1.3 and 2.0, under a pre-authorization to
  change and restore `font_scale`. The Fire HD 8 ignores `font_scale` set by adb, so the
  Compose tests' forced font scales cover it.
- The documented `.\gradlew.bat build` gate and `git diff --check`.


### Completion Note — 2026-12-16

The spoken format, focus order, which boards offer taps, and the two large-text layout rules
are recorded as `D110`.

**Squares.** `BoardRendering.descriptionOf` names a square by its coordinate and occupant in
words ("e4, White pawn", "d5"). `ChessBoard` sets it as each square's content description, keeps
`M21.17`'s words as the state description, and no longer sets a selected property, so
"selected" is said once. Each glyph is cleared from the semantics tree and carries
`PIECE_GLYPH_TAG` for tests only. The board is one traversal group, and each square's
traversal index is its drawing position.

**Taps.** `onSquareClick` is nullable. The local screen passes none once the game is over,
the computer screen none unless it is the human's turn (so none while it searches or after the
end), the online screen none unless `OnlineGame.canPlay`, and Review none. Long-press drag and
scrolling are unchanged.

**Large text.** The new device test found two problems at font scales 1.3 and 2.0, both fixed
without changing the board's size (`D073`) or a captured row's 40 dp height (`D104`):

- *A captured row's label was cut short* ("Computer (Easy) · Black" at 1.3 in the Pixel 7's
  stock landscape window). It now gets the room its pieces do not need at their most compact
  (`CapturedPieces.labelRoom`), never less than the old 42%, and is drawn smaller only where
  it still does not fit, never below its font-scale-1.0 size (`CapturedPieces.labelSize`,
  measured again at each size because letter spacing does not shrink with it). Only a label
  too long even at 1.0 is ellipsized, as before.
- *A control could be taller than the room below the board* ("Claim draw (threefold
  repetition)" at 2.0 on a 360×640 phone, 202 px tall in a 170 px region). Above font scale 1.0,
  `GameLayoutSpec.forWindow` makes a one-column screen scroll as a whole when the room below the
  board is less than `MIN_CONTROLS_HEIGHT` times the font scale; board side and panes are still
  decided at 1.0.

**Existing tests updated.** Updated because they relied on what `M23.3` changes:

- `GameLayoutUiTest`: `assertIsSelected` became `assertSquareSelected` (the state
  description), and the king's glyph is found by its tag rather than its text.
- `BoardCoordinatesUiTest`: a3 is now described as "a3"; its rank label is still not spoken.
- `M5IndependentUiReevaluationTest`: a finished board now has no square with a click action,
  and a touch on it still changes nothing.
- `PastLocalGamesUiTest`: Review's board has no click action.
- `OnlineGameLayoutUiTest`: the tap-mapping test plays Black on Black's turn, since a board
  offers taps only to the player who may move.

**Verification.**

- JVM: `SquareDescriptionTest` (9) and `LargeTextLayoutTest` (10). The app's unit tests ran
  854, 0 failures.
- `.\gradlew.bat build`: green. `chess-core` 448 tests. The server reported 754, but its
  database tests skipped themselves: Docker's engine could not start on the development machine
  because the Windows hypervisor is not running. This change touches no server code, and CI
  runs those tests against PostgreSQL.
- Device: `BoardAccessibilityUiTest` (8) on the Pixel 7 (API 36), covering:
  - descriptions with White at the bottom, Black at the bottom and face to face;
  - no glyph text on any board;
  - "selected" said once;
  - the focus order;
  - click actions on interactive boards only, across ten screen states;
  - every local, online, computer and Review screen in all 13 windows at font scales 1.3 and
    2.0: everything read scrolls wholly into view, no text is cut short, nothing read overlaps
    another or the board, and the board keeps its `D073` side.
- Full instrumented suite on the final code, every class except `LocalGameRotationTest` and
  `EngineTimingDeviceTest`, installed with `adb install -r` (beta-key signed, versionCode 28)
  and run with `am instrument`: 115 of 115 on the Pixel 7.
- Not run: the Fire HD 8 was not attached. The `ChessGame-Light` emulator would not start
  because x86_64 emulation lacks hardware acceleration on the machine now.
- Physical, on the Pixel 7, under the owner's pre-authorization to change and restore
  `font_scale` (0.85 before and after):
  - the accessibility tree of a live pass-and-play game read "a8, Black rook" … "h1, White
    rook";
  - at font scales 1.3 and 2.0 the board kept its size and pieces, and Back, both captured
    rows, the status and both Resign buttons were in view, the buttons wrapping onto two rows
    at 2.0.
- Stay-awake was set on for the run and restored to off.
- `git diff --check`: clean.

---

## M23.5 — Settings foundation and navigation

**Status:** DONE (with `M23.7`, 2026-12-18)

**Depends on:** None. This is the first checkpoint in the owner-authorized
`M23.5`–`M23.7` implementation group.

**Formerly:** `F35`. Source: `PRODUCT.md`. Value: low–medium as the entry point
for current and future settings. Effort: small for this foundation checkpoint.

### Objective

Create the offline-capable Settings destination, screen and navigation, with the
complete section structure needed by `M23.6` and `M23.7`, without prematurely marking
the Settings task complete.

### Acceptance Criteria

The criteria below describe the completed Settings surface across all three
checkpoints; checkpoint 1 deliberately establishes only their shared foundation.

- The destination and screen title are **Settings**. The screen does not present
  username editing; that remains deferred under `F5` and `D098`.
- Tapping the username at the right-hand end of the dashboard's top row opens
  Settings. A clearly labeled **Settings** action also opens it from the startup
  screen while startup is beginning, waiting for the server, or showing a failure.
- Back returns to the dashboard when Settings was opened there. From the startup
  screen, Back returns to the startup screen while startup is still running or has
  failed. If startup succeeds while Settings is open, Settings stays open and Back
  goes to where startup arrived: the dashboard, or username onboarding for an account
  with no username. This uses the existing `arriveAt`/`rebasedOn` hand-over, with no
  Settings-specific navigation (`D109`, amended 2026-12-17).
- Username onboarding, local-game and computer-game screens receive no Settings entry
  or other navigation change. The only entry points are the dashboard username and the
  startup screen's Settings action.
- A long username remains one line and cannot displace the dashboard navigation.
- The screen has exactly two initial sections, in this order: **Appearance** and
  **Feedback**.
- Appearance reserves the theme selector populated by `M23.6`. It uses a two-column
  thumbnail grid on roomy screens and a one-column card list on narrow phones, in
  this order: Classic, Neon Hologram, Stained Glass, Illuminated Manuscript, Marble &
  Basalt, Clockwork Kingdom. Selecting a theme applies it immediately and rethemes
  Settings itself; there is no Save or Apply button.
- Feedback reserves the separate **Sound** and **Haptics** switches populated by
  `M23.7`.
- Settings is usable without server startup. Its device-local preferences continue
  to apply to startup, pass-and-play and computer games while offline.
- Checkpoint 1 shows the **Appearance** and **Feedback** headings in that order, with
  no "coming soon" text and no disabled controls.
- Checkpoint 1's host-side state/navigation tests and Compose tests cover both entry
  points, every startup state, section order, and Back in all four startup outcomes:
  arrived at the dashboard, arrived at username onboarding, still waiting, and failed.
  A test checks that username onboarding offers no Settings action.
  `M23.6` covers the populated responsive selector and immediate application, and
  `M23.7` covers the populated switches. Each checkpoint includes the documented
  `.\gradlew.bat build` gate and `git diff --check`.
- The foundation is not completion: after its full build passes, its own commit is
  pushed and its required CI is green, `M23.5` remains **IN PROGRESS** while `M23.6`
  and `M23.7` populate its sections.

### Required implementation sequence — checkpoint 1

Implement only the Settings foundation above, pass the full build, and create and push
its own green-CI commit. That commit changes `M23.5` to **IN PROGRESS**, not DONE. The
owner explicitly authorizes this intermediate checkpoint within the tightly related
three-task group. Do not begin `M23.6` before this checkpoint's required CI is green.
`M23.5` is not resumed on its own after this checkpoint. It becomes DONE together with
`M23.7`, when `M23.7`'s checks pass.

`main` is not held: it deploys only the server, and the owner moves it by hand
(`D094`). No APK goes to testers from the start of `M23.5` until every `M23` task is
DONE, `M23.19` included, and the code is merged into `main` (see the `M23`
introduction). Builds on the owner's own devices are allowed. An urgent tester fix is
built from the last commit before checkpoint 1, plus that fix (`D109`, amended
2026-12-17).

### Checkpoint 1 Note — 2026-12-18

Checkpoint 1 only: `M23.5` stays IN PROGRESS and is not resumed on its own. It becomes
DONE with `M23.7`.

**Built.**

- `Destination.Settings` and `ui/settings/SettingsScreen.kt`. The screen is titled
  **Settings** and has the headings **Appearance** and **Feedback**, in that order
  (`SettingsSections.ALL`). All three are marked as headings for a screen reader. There is
  no placeholder text and no control yet, so there is no disabled control either.
- The dashboard's username, at the right-hand end of the top row, is now a text button
  that opens Settings. A screen reader hears "<name>, Settings". It stays one line,
  ellipsized; a name too long for the rest of the row moves to a line of its own, so the
  navigation never moves.
- The startup screen offers **Settings** in every state short of `Ready` (starting,
  waking the server, failed with or without Try again), below the games on this phone.
- Settings has the top row with Back only. Back follows the existing hand-over
  (`ChessAppViewModel.arriveAt`, `AppNavigation.rebasedOn`), with no Settings-specific
  navigation. Username onboarding, the local-game screens and the computer screens are
  unchanged.

**Verification.**

- JVM: six new `ChessAppTest` cases cover Back from Settings opened on the dashboard, and
  opened on the startup screen when startup arrives at the dashboard, arrives at username
  onboarding, is still waiting, is waking the server, or has failed. Two new
  `ShellChromeContentTest` cases cover Settings' top row and the name's spoken label.
  `ChessAppTest` ran 144 and `ShellChromeContentTest` 8, with 0 failures.
- Device: `SettingsUiTest` (5) on the Fire HD 8 (API 22), 5 of 5. It covers the
  dashboard name opening Settings; the startup action while starting, waking, failed
  with Try again and failed without; onboarding offering no Settings; the section order,
  the headings, Back, no "coming soon" and no disabled control; and a long name staying
  one line with all four navigation entries shown. The Pixel 7 was not attached. Before
  the run, the Fire HD 8's installed build (0.1.14-m23-fixes, versionCode 28) and a stale
  test package signed with another key were uninstalled, because a debug build cannot
  replace them; the run uninstalls its own build afterwards. That device's data is
  disposable. No device setting was changed.
- `.\gradlew.bat build`: still running locally when this was committed; the owner asked
  for the commit and push at once. That local run then failed only in `:server:test`: the
  development machine's user environment sets `TEST_DATABASE_URL`, and the Docker
  PostgreSQL it names cannot start while the Windows hypervisor is off, so 655 database
  tests could not connect. No server code changed. CI ran the full build, database tests
  included, on the pushed commit `b20d95f`: run 50246270974, green.
- `git diff --check`: clean.

---

## M23.6 — Custom themes

**Status:** DONE

**Depends on:** the implemented, pushed and green-CI `M23.5` foundation checkpoint.
That checkpoint meets this dependency while `M23.5` is still IN PROGRESS (Task
Selection Order, rule 2). This is the second task in the owner-authorized
`M23.5`–`M23.7` implementation group, delivered in two stages. Only the first ends at
an owner-approval stop.

**Formerly:** `F8`. Source: `PRODUCT.md` (*Deferred Features*). Value: low.
Effort: Large (owner, 2026-12-17); Compose and assets only, with no server work.

### Objective

Let the player choose one complete visual preset for the whole app, led by a
distinct chess-piece design and supported by its board, surfaces and controls,
without changing gameplay or introducing server-owned presentation state.

### Acceptance Criteria

- Settings offers exactly six named, indivisible presets: **Classic** (the default
  and the current appearance), **Neon Hologram**, **Stained Glass**, **Illuminated
  Manuscript**, **Marble & Basalt** and **Clockwork Kingdom**. The player does not
  independently combine a piece set, board or colour palette.
- A preset themes the whole app. Its piece artwork and board appear consistently in
  online, pass-and-play, computer play and Review; its supporting palette, surfaces
  and controls apply to the rest of the app. Changing it never changes navigation,
  layout, wording, rules or canonical game state.
- **Classic is today's app, unchanged:** dynamic colour where the device offers it,
  the system's light or dark mode, the current board and the font-glyph pieces. It has
  no decorative frame. The mockup's navy Classic is not the target.
- **The five new presets each have one fixed look** and ignore the system's dark mode
  and dynamic colour. Each sets its own status-bar and navigation-bar icon contrast
  where the API supports it. Where it does not, including the Fire HD 8's API 22, a
  dark or preset-coloured backing goes behind that bar so its light icons stay
  readable.
- The choice is a device-local preference, restored before the first themed frame is
  drawn, unless the read outlasts the splash limit below. New and existing
  installations use Classic until the player chooses another preset. It never goes to
  the server.
- It is stored in a settings DataStore, separate from `anonymous_session`, which
  `M23.7`'s switches will share. That store is excluded from cloud backup and device
  transfer in both `backup_rules.xml` and `data_extraction_rules.xml`.
- The splash stays up until the saved theme's local read finishes, even if startup has
  already left Loading, but no longer than the existing 3-second splash limit
  (`LaunchSplash.LIMIT_MILLIS`), measured from the same start. If the read has not
  finished by then, or fails, the app shows Classic and applies the saved theme if it
  arrives later. A slow or failed read never overwrites the saved choice. Tests cover a
  successful, a failed and a stalled read.
- Each preset supplies recognisable king, queen, rook, bishop, knight and pawn art
  for both sides, including captured-piece rows, promotion choices and dragged
  pieces. Each set has six shapes. The sides may differ by colour or material, but
  must be easy to tell apart at captured-row size. Piece art also works upside down
  on the face-to-face board (`D087`).
- For the five new presets, `docs/images/M23.6-theme-directions.png` is the target
  for mood, materials and finish, not for exact layout. Vector or bitmap art is
  allowed, including textures and shaded pieces. Every shipped asset is original or
  has a recorded source and a licence that permits distribution.
- Each of the five new presets has a decorative frame, drawn behind content inside the
  existing 16 dp margins and other empty space. A frame never changes any size,
  padding or position, never intercepts a touch, never reaches a screen reader and
  never reduces text readability. Where there is no room, including landscape and
  large text, it is simplified or dropped. Button colours, borders and textures may
  change; button sizes and positions may not.
- On narrower phones, such as a stock Pixel 7 at 411 dp wide, a one-column board drops
  its 16 dp side margins. There the frame stops at the board's top and bottom edges.
  The board is never shrunk to make room for a frame.
- Marble & Basalt uses clearly polished Carrara-white and deep-green marble board
  squares with restrained veining and glare. Stained Glass uses clean lead-bordered
  panes without prominent diagonal X marks across ordinary squares.
- Last-move, check, selection and legal-destination feedback retain the shared
  priority and meaning from `BoardRendering.feedbackFor`. Every mark remains obvious
  over every preset; in Stained Glass, Illuminated Manuscript and Clockwork Kingdom,
  the last move uses a conspicuous golden-yellow fill and inset border on both its
  origin and destination rather than blending into the decoration.
- Every supported theme preserves readable pieces, coordinates, captured-piece
  displays, board feedback, controls and accessibility descriptions. Theme choice
  changes presentation only; decorative names, textures and artwork add no duplicate
  screen-reader speech.
- Host-side tests cover the six choices, Classic default, persistence and restoration.
  Compose tests cover selection, every theme's semantic invariants, representative
  board feedback and long/large-text layout. Physical checks on the Pixel 7 and Fire
  HD 8 cover every preset in portrait and landscape, piece recognition, board marks,
  theme restoration after process death and changing themes with a game in progress.
  Light/dark contrast checks cover both of Classic's modes, and the light and dark
  elements within each fixed preset. Verification includes the documented
  `.\gradlew.bat build` gate and `git diff --check`.
- The implementation reports how much the APK grows and checks memory use on the
  Fire HD 8.
- Selection uses `M23.5`'s responsive Appearance layout, applies immediately and
  rethemes Settings itself with no Save or Apply action. Until stage (b), Settings
  lists only the finished presets, in the order above. All six are required for DONE.

### Design reference and resolved decisions — 2026-10-23

The project owner chose whole-app presets rather than independent board, piece or
colour controls, selected the six presets above, and made Classic the compatibility
default. This resolves the task's former blocking decision and supplies `M23.5`'s
initial setting. On 2026-12-17 the owner made the mockup the target for the five new
presets' mood, materials and finish, but not their exact layout, and ruled that
Classic stays today's app rather than the mockup's navy version (`D108`, amended
2026-12-17). The acceptance criteria and existing decisions remain binding:

![Six whole-app chess theme directions](images/M23.6-theme-directions.png)

### Required implementation sequence — two stages, one owner-approval stop

This replaces the former single checkpoint 2 (`D109`, amended 2026-12-17). Begin only
after checkpoint 1 is pushed and its required CI is green. The stop after stage (a) is
the only owner-approval stop in `M23`. It is a stop condition: stop autonomous work,
report, and wait for the owner.

1. **Stage (a): the theme system, Classic, and Marble & Basalt with its frame.** Pass
   the full build, then commit and push with green required CI, leaving `M23.6` IN
   PROGRESS. Report screenshots from the Pixel 7 and the Fire HD 8, in portrait and
   landscape, showing the board, the captured rows, promotion, a dragged piece, every
   board mark, Settings and the dashboard, plus one portrait screenshot at 411 × 914
   dp. If the mockup's finish cannot be reached, say so. Do not lower the target
   silently. Record the stop and its date under *Owner approvals* below. **Stop until
   the owner approves.** Record the approval and its date there; only an approval
   recorded after the latest stop lets `M23.6` resume with stage (b).

   If the owner rejects the pilot art, record the rejection and its date under *Owner
   approvals* below. The owner will generate replacement art with an image tool. Give
   an exact asset list: each file's name, pixel size, format, transparency and purpose,
   plus a short style description per preset. Giving the list answers the rejection;
   it does not resume the task. Then record the wait for the files as a stop, with its
   date, and wait for them; do not start the other four presets. Record the tool, its
   terms and the date for each such asset. Do not add an asset whose terms do not
   permit distribution. Record the files' arrival and its date under *Owner approvals*.
   When the files arrive, rebuild Marble & Basalt with them, commit and push with green
   required CI, and stop at stage (a) again with the same screenshots, recording that
   stop and its date. The earlier files record does not let `M23.6` resume; only an
   approval recorded after this stop does. Stage (b) uses the owner's files for the
   presets they cover.
2. **Stage (b): Neon Hologram, Stained Glass, Illuminated Manuscript and Clockwork
   Kingdom.** There is no approval stop. When all checks pass, mark `M23.6` DONE, then
   commit and push with green required CI. The completion report includes the same
   screenshots for every preset.

`M23.5` stays IN PROGRESS throughout. `M23.7` does not start until `M23.6` is DONE and
its CI is green.

### Stage (a) Note — 2026-12-18

Stage (a) only: `M23.6` stays IN PROGRESS, and stage (b) waits for the owner's approval
under *Owner approvals*.

**The theme system.**

- `ThemePreset` lists the six presets in `D108`'s order, each with a stable stored id;
  `ThemePreset.AVAILABLE` is what Settings offers until stage (b): Classic and Marble &
  Basalt. An unknown or not-offered stored id reads as nothing, so the app shows Classic.
- `SettingsStore` is a DataStore named `settings`, separate from `anonymous_session`.
  `preferencesStoreFile(SETTINGS_STORE_NAME)` gives the path both backup rule files
  exclude (`datastore/settings.preferences_pb`), so renaming the store fails a test.
- `Appearance`, owned by the view model, reads the saved theme once, as the model is made.
  `LaunchSplash.keepsOnScreen` now also waits for that read, within the same 3-second
  limit from the same start. A failed or late read shows Classic and never writes; a late
  read is applied when it arrives, unless the player chose a theme first. Only the
  player's choice is written.
- `ChessGameTheme(preset)` gives Classic exactly the old colour path (dynamic colour, the
  system's light or dark mode) and the other presets one fixed scheme each, and provides
  `LocalChessStyle`. `ChessStyle.CLASSIC` holds the board's values from before themes,
  and a test pins them; Classic still draws the font's glyphs and has no frame.
- Every piece a preset with pictures shows uses `PieceImage`: on the board, upside down
  on the face-to-face board, in the captured rows, on the promotion buttons (which now
  know the promoting side) and as a dragged piece. Pictures, like glyphs, are cleared from
  the semantics tree. Marks keep `BoardRendering.feedbackFor`'s order and shapes; only
  their colours come from the preset, and a preset may give the destination dot and ring
  a thin edge.
- `ThemeBackground` draws a preset's backdrop edge to edge and `ThemeFrameLayer` its frame
  behind the content, inside the 16 dp side margins, with no semantics and no input.
  Content that reaches into a margin marks itself `frameKeepOut()`; `GameLayout` marks the
  board and its captured rows, so where a one-column board drops its side margins (a stock
  Pixel 7 at 411 dp), or a two-pane board starts at the edge, the frame stops at the
  board's top and bottom edges. The board's size does not change. In landscape and above
  font scale 1.3 the frame drops its laurel.
- System bars: a fixed preset asks for dark bar icons through `enableEdgeToEdge`. Below
  API 23, where edge-to-edge makes both bars translucent grey and dark icons are not
  possible, the translucent flags are cleared and both bars get a deep-green backing.
  Classic calls `enableEdgeToEdge()` as before.
- Settings' Appearance section is a one-column list of cards on narrow phones and a
  two-column grid of tiles from 560 dp. Each option is one radio choice named by its
  title; its thumbnail, a corner of that preset's board with four of its pieces, is not
  read aloud. Choosing applies at once, Settings included, with no Save or Apply.

**Marble & Basalt.** Cream marble surfaces, deep-green stone for filled buttons, gold for
outlines, and a polished-stone board: Carrara-white and deep-green marble squares with
restrained veining and a faint glare, each square showing a different part of its stone.
The pieces are a sculpted Staunton-style set, ivory Carrara for White and polished basalt
for Black, lit from the upper left with a specular highlight, carved collar grooves and a
soft contact shadow. Marks are a gold last-move fill with darker gold corners, a red check
glow, blue selection, and gold destination dots and rings with a dark edge, so each shows
on both stones. The frame is a fluted gold column in each side margin, with a capital
and volutes, a base, and olive leaves at its foot.

All of its art comes from `scripts/themes/generate_marble_basalt.py`, original and drawn
from fixed seeds; the script and its 27 output files are committed together as the art's
recorded provenance, and running it again reproduces them byte for byte. Nothing was
downloaded or generated by an outside tool.

**Against the mockup.** The board, pieces and palette reach the mockup's mood, materials
and finish. Two differences, stated rather than lowered silently:

- The mockup's olive branch spreads across the bottom-right corner, behind the move list.
  A frame may not sit behind text, so the leaves are kept to the foot of each column,
  inside the side margin.
- The mockup's frame and buttons carry engraved gold borders. Here, filled buttons are
  deep green and outlined ones gold-edged through the colour scheme. Ornamental borders on
  individual controls would need per-control drawing, which stage (a) does not add.

**Verification.**

- JVM: `ThemePresetTest` (7, including Classic's board values pinned), `AppearanceTest` (7:
  a new installation, a saved theme, a failed read, a stalled read that arrives later, a
  choice, a choice before a slow read, one read only), `SettingsBackupRulesTest` (4), and
  three new `LaunchSplashTest` cases for the theme read. The app's unit tests ran 883, 0
  failures.
- Device, Fire HD 8 (API 22): the whole instrumented suite ran 129 tests, 3 skipped by
  their own guards and 1 failure, in the new `ThemeUiTest`. The test was wrong, not the
  app: it measured the board in the activity's dp inside a forced window that rescales
  density. It was corrected, and `ThemeUiTest` (7) and `SettingsUiTest` (5) then ran 12 of
  12. Every existing class passed with the theme system in place.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run because the
  development machine's Docker PostgreSQL cannot start (Windows hypervisor off); the
  server's database tests skip themselves then, and CI runs them.
- Art: a second run of the generator reproduced all 27 files byte for byte.
- APK: the release APK grew from 10,053,485 bytes at checkpoint 1 (`b20d95f`) to
  10,374,272 bytes, +320,787 bytes (3.2%), nearly all of it the 271 KB of art.
- Memory, Fire HD 8, a fresh process with a local game on screen: 56.9 MB PSS in Classic,
  67.5 MB in Marble & Basalt (+6.2 MB of GPU textures, +4.5 MB of decoded bitmaps).
- Physical, Fire HD 8, a beta-key build (`0.1.15-m23.6a-test`, versionCode 29, beta
  server) on the owner's own device: portrait and landscape screenshots of the dashboard,
  Settings, the board with captured rows on both sides, last move, check, selection,
  destination dots and capture rings, the promotion prompt and a piece held mid-drag. The
  theme was restored after the process was killed, and changed with a game in progress.
  Then on the Pixel 7 (API 37) with the same build installed over `0.1.14-m23.3-test`,
  keeping its account: the same portrait and landscape set at the owner's display size,
  and one portrait at the stock 411 × 914 dp. There the one-column board uses the whole
  width at its unchanged size and the frame stops at the captured rows above and below
  it. On API 37 the bars use dark icons on cream, with no backing.
- Device settings changed and restored on the Fire HD 8: `accelerometer_rotation` (1) and
  `user_rotation` (0) for landscape, both restored; `stay_on_while_plugged_in` (0), set on
  for the run and restored to 0.
- Device settings changed and restored on the Pixel 7: `user_rotation` (0) for landscape;
  the display density override (356) reset to the stock 420 for the 411 × 914 dp shot;
  `stay_on_while_plugged_in` (0), set on for the run. All three restored and read back;
  `font_scale` (0.85), `accelerometer_rotation` (0) and the 3-button navigation mode were
  not changed.
- Found in the stock 411 dp shot, for stage (b): the laurel at a column's foot comes within
  about 1.5 dp of the move list's first letters. The text stays readable; stage (b) pulls
  the leaves in.
- CI: the stage (a) commit `5c7a581`, run 50256378176, green.
- `git diff --check`: clean.

### Stage (b) and Completion Note — 2026-12-18

Stage (b) followed the owner's approval of the pilot, with no further stop. All six presets
are offered, and `M23.6` is DONE. `M23.5` stays IN PROGRESS until `M23.7`.

**The four presets.** Each has one fixed colour scheme, script-generated art, a backdrop, a
frame and its own system bars:

- *Neon Hologram:* a night-blue backdrop with a faint cyan grid; dark teal squares with a
  glowing cyan line round each; pieces as glowing wireframes, cyan for White and magenta for
  Black; a cyan circuit trace with magenta nodes in each margin. Last move is a pale cyan
  wash, selection amber, destinations white, check red.
- *Stained Glass:* a dark nave; mottled cream and cobalt glass squares, each leaded; pale ice
  and ruby glass pieces set in lead; a strip of coloured panes in lead down each margin.
- *Illuminated Manuscript:* vellum; parchment and pale lapis squares; lapis pieces for White
  and vermilion for Black, ink-outlined and gilded; a gilded vine with lapis and vermilion
  leaves, and a flower at its foot.
- *Clockwork Kingdom:* blued steel; brushed brass and dark walnut squares; brushed brass
  pieces for White, and gunmetal trimmed in brass for Black so they read on the walnut;
  riveted brass rails ending in gears.

In Stained Glass, Illuminated Manuscript and Clockwork Kingdom the last move is a golden-yellow
fill with an inset border on both squares (`D108`). Light presets (Marble & Basalt,
Illuminated Manuscript) ask for dark bar icons and dark ones for light; below API 23 every
fixed preset puts its own dark backing behind both bars.

The art comes from `scripts/themes/generate_presets.py`, which reuses the pilot's piece
shapes and noise; it and its 108 files are committed together as their recorded
provenance, and a second run reproduces them byte for byte. The pilot's 27 files are
unchanged.

**Found and fixed on the devices.**

- *Text on the dark presets was black.* A preset's scaffold is transparent so its backdrop
  shows, and a transparent container has no content colour, so plain text fell back to
  black: unreadable on Neon Hologram, Stained Glass and Clockwork Kingdom (Marble & Basalt,
  being light, hid it). `ThemedShell` now gives the scaffold the scheme's `onBackground`,
  Classic's own default, and `ThemeUiTest.textInTheShellTakesTheSchemesColourInEveryTheme`
  guards it. The shell moved out of `MainActivity` so the tests draw the real one.
- *Promotion choices hid their pieces* where the theme's button colour matched them (cyan on
  cyan, brass on brass, lapis on lapis). Those presets give the promotion buttons a fill the
  pieces stand out on (`ChessStyle.promotionButton`); Marble & Basalt keeps the approved green.
- *Illuminated Manuscript's coordinates* on the pale lapis squares were 2.85:1; they are ink
  now, about 4.8:1.
- *The laurel at a column's foot* is pulled in to within 12 dp of the screen edge, clear of
  text that starts at 16 dp (noted at stage (a)).

**Verification.**

- JVM: `ThemePresetTest` (9: the six presets and their order and ids, Classic's board values,
  every fixed preset's squares, 24 distinct pictures, frame, backdrop and bars, no picture
  shared between presets, the golden last move, the promotion fills) and `ThemeContrastTest`
  (2: every scheme, both of Classic's included, meets WCAG AA 4.5:1 for text on background,
  surface, surface variant, primary, containers and error; each fixed preset's coordinates
  read at 3:1 or better on both squares). The app's unit tests ran 887, 0 failures.
- Device, Fire HD 8: the whole instrumented suite ran 130 tests, 3 skipped by their own
  guards and 1 failure, in `ThemeUiTest`'s grid test, which still assumed Classic and Marble &
  Basalt share a row; with all six offered, Classic's neighbour is Neon Hologram. Corrected,
  `ThemeUiTest` (8) and `SettingsUiTest` (5) ran 13 of 13.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run as before.
- APK: the release APK is 11,304,133 bytes, +1,250,648 bytes (12.4%) over checkpoint 1's
  10,053,485, for all six presets.
- Memory, Fire HD 8, a fresh process with a local game on screen: Classic 58.4 MB PSS; Neon
  Hologram 69.9, Stained Glass 69.6, Illuminated Manuscript 69.6, Marble & Basalt 69.0 and
  Clockwork Kingdom 69.1, about 11 MB more, mostly GPU textures (12.6–13.5 MB against 6.5).
- Physical, with beta-key builds `0.1.16-m23.6b-test` (versionCode 30) on the owner's own
  devices: for each of the four presets, on the Pixel 7 at the owner's display size and the
  Fire HD 8, in portrait and landscape, screenshots of Settings, the dashboard, the board
  with last move, selection, a destination dot and a capture ring, the promotion prompt,
  check with both captured rows, and a piece held mid-drag; and on the Pixel 7 at the stock
  411 × 914 dp, a game with the board using the whole width at its unchanged size and each
  frame stopping at it. Classic was photographed on the Pixel 7 in the system's light and
  dark modes, unchanged and still following dynamic colour. Changing themes with a game in
  progress, and restoring the saved theme after the process restarts, were exercised again.
- Device settings changed and restored: Pixel 7 `user_rotation` (0), density override (356,
  reset to 420 for the stock shots), night mode (`yes`, switched to `no` for Classic's light
  shots) and `stay_on_while_plugged_in` (0); Fire HD 8 `accelerometer_rotation` (1),
  `user_rotation` (0) and `stay_on_while_plugged_in` (0). Each was read back at its original
  value. `font_scale` and the 3-button navigation mode were not changed.
- `git diff --check`: clean.
- CI: the stage (b) commit `3371dba`, run 50285747208, green.

### Owner approvals

Each stop (at stage (a), or waiting for replacement art), each approval or rejection,
and each arrival of files is added here in order, one line each with its date.

- 2026-12-18 — Start: the owner told the autopilot to start `M23.6` at once, before
  checkpoint 1's required CI run (50246270974, for `b20d95f`) had finished. This waives
  only that wait; the stage (a) stop is unchanged.
- 2026-12-18 — Stop (missing prerequisite): stage (a) is committed and pushed with green
  required CI (`5c7a581`, run 50256378176), and its Fire HD 8 screenshots are taken. The
  Pixel 7 is not attached, so its portrait and landscape screenshots and the 411 × 914 dp
  portrait cannot be taken. Waiting for the owner to attach it. When it is attached, the
  Pixel 7 screenshots are taken and the stage (a) approval stop follows.
- 2026-12-18 — Answer: the owner attached the Pixel 7 and asked for its screenshots. This
  clears the missing-prerequisite stop.
- 2026-12-18 — Stop (owner approval, stage (a)): the Marble & Basalt pilot is complete,
  pushed with green CI (`5c7a581`), and reported with screenshots from the Pixel 7 and the
  Fire HD 8, in portrait and landscape, and the 411 × 914 dp portrait. Waiting for the
  owner to approve or reject the pilot art. Stage (b) starts only after an approval
  recorded below.
- 2026-12-18 — Approval: the owner approved the Marble & Basalt pilot. `M23.6` resumes
  with stage (b).

---

## M23.7 — Optional sound and haptic feedback

**Status:** DONE

**Depends on:** `M23.6` DONE, with its CI green (`D109`, amended 2026-12-17). This is
the final task in the owner-authorized `M23.5`–`M23.7` Settings group.

**Formerly:** `F42`. Source: the project owner's 2026-10-14 usability review.
Value: low–medium, principally so a player hears an opponent's move arrive while
the app is open. Effort: Medium-large (owner, 2026-12-17).

### Objective

Populate Settings' Feedback section and provide one optional, platform-respecting
sound and haptic response for each newly occurring player-visible chess event.

### Acceptance Criteria

#### Cues and events

- Five events have cues: an ordinary move, a capture, check, game end, and a request
  arriving (an opponent's undo request or draw offer). Exactly one sound cue and one
  haptic pattern are eligible for one event, with this precedence: **game end → check
  → capture → ordinary move → request**. The action, not the actor, selects the cue:
  an opponent's move has no separate opponent-only cue.
- There are seven sounds: move, capture, check, win, loss, draw and request. Game end
  distinguishes win, loss and draw. In pass-and-play, a decisive result for either
  side uses the win cue; a draw uses the draw cue. Undo requests and draw offers share
  the request sound and one haptic pattern.
- Every game end plays the game-end cue: checkmate, the automatic draws, resignation,
  an agreed draw, a claimed draw, and Leave ending a started game.
- Redo plays the cue of the latest move it restores, once.
- Silent: sending a request or offer; declining or withdrawing one; Undo; takeback;
  an accepted or crossed undo request; Leave deleting an unstarted game; a new game
  starting.

#### Sounds

- The seven sounds are original, generated by a script in the repository. The
  script and its output files are both committed, and that is each sound's recorded
  provenance. No sound is downloaded. The style is short, soft wooden taps, like
  pieces on a board, with brief gentle notes for game end.
- All six visual themes initially share one sound and haptic design. Theme-specific
  sound sets are only a possible future extension and are neither scheduled nor
  implemented here.

#### When a cue plays

- Feedback may occur anywhere in the foreground app, not only on a game screen.
- Online, only two things can play a cue, and only in the foreground: a command's
  answer, including a refusal that brings a newer game; and a read prompted by a
  game-updated hint. Opening a game, startup, returning to the foreground,
  reconnecting, the "connected" message and a manual refresh are silent. Every read
  still updates the last-known state. The player's own move plays on the server's
  acceptance, not on the tap.
- Each such read is compared with the last-known state:
  - When the last-known move list is available, the lists are compared, not only their
    lengths. The moves after the first point where they differ are new, even if the
    history is the same length or shorter. The move cue is for the latest new move.
  - When only a dashboard entry is known, a move cue plays only if the active history
    is longer, and an unclear change is silent.
  - A game-end cue plays only if the game was last known to be unfinished.
  - A request cue plays only if a request of that kind is now waiting on this player
    and was not before.
- Nothing plays for a version at or below the last known one. The server sends hints to
  both players, so the player's own move arrives twice and plays once. If one read
  reveals several changes, one cue plays, by the precedence above.
- Off the game screen, the app reads `GET /games/{id}` for the hinted game, with no
  server or contract change. The last-known version, ply and pending requests come
  from the dashboard entry as it was before the refresh that hint triggers. The entry
  has no ply of its own: it is 2 × (`moveNumber` − 1), plus 1 when Black is to move
  (`sideToMove`). A game not known before is recorded silently. A `404` or a failed
  read is silent. The extra read is skipped when both switches are off.
- The read the app makes right after the player's own successful Leave counts as that
  command's answer: it plays the game-end cue once. The later hint for the same version
  is silent.
- In a game against the computer, the reply is saved at once and, until `M23.8`, its
  cue plays at once, since nothing slides yet. `M23.8` adds the wait, and tests it: if
  the human's move is still sliding, the reply is drawn and its cue played only when
  that slide finishes. A tap, a drag, Undo or leaving the screen still ends everything
  at once.
- A move or request that arrives while the app is in the background is recorded
  silently and never played later. The socket can stay open there, so this is tested
  explicitly.
- Feedback never determines, delays, repeats or suppresses a game action.

#### Switches and the device

- Sound and Haptics have separate, persisted device-local switches, both enabled by
  default. Haptics are all-or-nothing from the player's perspective: there are no
  per-event haptic switches, although the haptic patterns are distinct by event. Both
  switches live in `M23.6`'s settings DataStore, which is excluded from backup and
  device transfer.
- Sound plays at media volume, but not in silent or vibrate ringer mode, and not while
  Do Not Disturb is on. These are checked explicitly, not assumed from media audio
  being muted. Where there is no Do Not Disturb API, ringer mode alone decides. The app
  requests no audio focus and never pauses the player's music.
- The `VIBRATE` permission is approved. Haptics honour the system touch-feedback
  setting on every supported API level. On a device without a vibrator, the Haptics
  switch is shown disabled with a short explanation.

#### Verification

- Host-side tests cover trigger classification, precedence, actor-independence,
  win/loss/draw selection, the silent cases, Redo, the last-known comparison, a
  takeback and a different move arriving in one read (for one ply and for two), the
  dashboard ply, the read after the player's own Leave and its later hint, an instant
  replayed computer reply playing its cue once, a duplicated own move, several changes
  in one read, the off-screen read and its skipping, a `404` or failed read, and
  background arrivals.
- Compose tests cover defaults, the independent switches, persistence, offline
  Settings access, the disabled Haptics switch without a vibrator, and
  foreground/background scope.
- Physical-device acceptance covers every cue and precedence case, defaults,
  switches, persistence, silent and vibrate ringer modes, Do Not Disturb, media
  volume, the system touch-feedback setting, foreground scope with the socket open in
  the background, process restoration, reconnect and refresh, and duplicate
  prevention. Physical haptic checks apply only to devices that can vibrate.
- Device settings follow the `M23` rule in the milestone introduction, which replaces
  this task's former narrower permission.
- Verification includes the documented `.\gradlew.bat build` gate and
  `git diff --check`.

### Required implementation sequence and completion

The project owner resolved every former blocking decision on 2026-10-23 and refined
them on 2026-12-17 (`D109`, amended 2026-12-17). Begin only after `M23.6` is DONE and
its CI is green. There is no owner-approval stop; this replaces the former single
final commit.

When the automated and device checks pass, mark both `M23.7` and `M23.5` DONE, then
commit and push with green required CI. List hearing and feeling each cue as pending
owner review, and do not claim it as passed.

### Completion Note — 2026-12-18

`M23.7` is DONE, and with it `M23.5` (`D109`, amended 2026-12-17): Settings now has its
Appearance themes (`M23.6`) and its Feedback switches.

**Built.**

- *Sounds.* `scripts/sounds/generate_sounds.py` synthesises the seven sounds from fixed
  numbers: soft wooden taps for move, capture, check and request, and brief gentle notes for
  win (rising), loss (falling) and draw (level). It and its seven WAV files (279 KB) are
  committed together as their recorded provenance; a second run reproduces them byte for
  byte. Nothing was downloaded or recorded.
- *Cues.* `feedback/Cues` decides, with no Android, which cue a change deserves, by
  comparing the last-known state with the new one: two online views (the move lists compared,
  not their lengths, so a takeback and a different move in one read play the new move; nothing
  at or below a known version), a dashboard entry and a read (a ply of 2 × (`moveNumber` − 1)
  plus 1 with Black to move; only a longer history plays a move), or two local games. Check and
  capture come from the server's SAN and `captured` online and from `chess-core` locally.
  Precedence is game end, check, capture, move, request; a request plays only when one of its
  kind newly waits on this player.
- *Triggers.* `ChessAppViewModel.cue` plays a cue only in the foreground with a switch on.
  Online, only a command's answer (a refusal bringing a newer game included), a read a
  game-updated hint prompted (`loadGame(audible = true)`) and the read after the player's own
  Leave can play one. `knownVersions` records the highest version known per game, on its screen
  or off it, so the player's own move, heard again as a hint, plays once. Off the game screen
  a hint reads `GET /games/{id}` once and compares it with the entry from before the refresh it
  triggers; no read is made with both switches off or in the background, and a `404` or a
  failed read is silent. Pass-and-play cues from `updateLocalGame`, and the computer from
  `ComputerGame`'s new `onChange`, which its reply goes through at once.
- *Output.* `AndroidFeedbackOutput` plays through a `SoundPool` with game usage, at media
  volume, never requesting audio focus, and not in silent or vibrate ringer mode or under Do
  Not Disturb (ringer mode alone below API 23). Haptics use a distinct pattern per cue, only
  while the system's touch feedback is on; the `VIBRATE` permission is declared.
- *Switches.* `FeedbackSettings` keeps Sound and Haptics, both on by default, in the settings
  store; a failed read leaves them on and writes nothing. Settings' Feedback section shows them
  as two rows; without a vibrator Haptics is disabled and says "This device cannot vibrate."

**Existing tests updated.** `ChessAppTest.anUpdateForAnotherGameLeavesTheOpenGameAlone` and
`TurnSectionsRefreshTest.anUpdateAfterBackRefreshesTheDashboardAndNotTheGameNobodyCanSee`
asserted that a hint for a game off screen never reads it. Rule 5 of `D109`'s amendment now
reads it once when a switch is on, so both tests turn the switches off first and keep their
assertions; the new read is tested in `FeedbackTriggersTest`.

**Verification.**

- JVM: `CuesTest` (18), `FeedbackTriggersTest` (12: opening silent, the own move on acceptance
  and its hint, the opponent's move by hint, a command's game end, refresh, reconnect and
  returning silent, a background arrival never played, the off-screen read and its repeat,
  no read with both switches off, a gone or unknown game silent, the read after the own Leave
  and its hint, Leave deleting an unstarted game, pass-and-play with takeback and new game),
  `ComputerFeedbackTest` (3: the human's move and the reply each, the computer's win as a loss,
  a silent takeback and a recorded reply restored with no search playing once) and
  `FeedbackSettingsTest` (5). The app's unit tests ran 925, 0 failures.
- Device, Fire HD 8: the whole instrumented suite ran 132 tests, 0 failures, 3 skipped by their
  own guards, `FeedbackSettingsUiTest` (2) included.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run as before.
- APK: 11,597,426 bytes, +293,293 over `M23.6`.
- Physical, Pixel 7 (API 37), beta-key build `0.1.17-m23.7-test` (versionCode 31), each cue read
  back from the system: every sound start from the audio service's player events (`SoundPool`,
  usage game), and every vibration, its pattern and whether it played, from the vibrator
  service. Each case below gave exactly one cue, or none where it should be silent:
  - *Pass-and-play:* move, capture and check (Bb5+), each with its own pattern; resignation the
    win; Undo silent; Bxf7+ (a capture with check) check; Qh4# the game end, not check.
  - *Ringer and system settings:* silent ringer, vibrate ringer and Do Not Disturb each
    vibrated without sound; the system's touch feedback off played sound without vibration.
  - *Switches:* both on by default; Sound off vibrated only; both off played nothing; both off
    survived a force-stop and relaunch.
  - *Online,* against the Fire HD 8 as `test2345`: opening the game and the opponent declining a
    draw silent; the opponent's move on the game screen a move; the Pixel's own move once,
    with its hint silent; the opponent's draw offer a request; the opponent's check arriving
    while the Pixel was on the dashboard a check; the opponent's capture with check arriving
    in the background (socket open) silent, and silent again on return; resignation a loss.
  - *Computer:* the human's move and the computer's reply each played at once.
  - *Fire HD 8 (no vibrator):* Haptics shown disabled with its explanation.
- Device settings changed and restored, each read back: Pixel 7 `haptic_feedback_enabled` (0)
  and `haptic_feedback_intensity` (0), raised so vibrations would play; ringer mode (NORMAL),
  set to SILENT and VIBRATE; Do Not Disturb (off), set on; `stay_on_while_plugged_in` (0).
  Fire HD 8 `stay_on_while_plugged_in` (0). Media volume (8), font scale, density, rotation,
  night mode and navigation mode were not changed.
- `git diff --check`: clean.

- CI: the commit `0f0fc52`, run 50296012225, green.

**Pending owner review, not claimed as passed:** hearing each of the seven sounds and feeling
each haptic pattern.

---

## M23.8 — Elaborate animations

**Status:** DONE

**Depends on:** `M23.7`. Start only after `M23.7` is DONE and its required CI is green.
`M23.20` follows it (`D113`).

**Formerly:** `F9`. Source: `PRODUCT.md` (*Deferred Features*). Value: low.
Effort: Medium; Compose only, with no server work.

### Decision

The project owner decided what animates and how on 2026-12-17: `D112`, which
superseded `D111`. That decision replaces this task's former blocking decision.

### Objective

Animate new moves, captures, check, game ends, Undo, takeback and Redo, without
changing chess rules, command semantics, navigation results or authoritative state.

### Acceptance Criteria

#### Moves, captures and check

- **A move:** the piece slides to its square in about 200 ms. Castling slides both
  the king and the rook. A dragged piece does not slide again after it is dropped.
- **A capture:** the captured piece fades as the moving piece arrives. In en passant,
  the captured pawn fades on its own square.
- **Promotion:** the pawn slides, then the new piece replaces it on arrival.
- **Check:** the existing check mark pulses once, then stays as it is today.

#### Game end

- Every ending that has a game-end cue under `M23.7` animates, whether or not Sound or
  Haptics is on: checkmate, the automatic draws, resignation, an agreed draw, a claimed
  draw, and Leave ending a started game.
- A win or a loss: the winning king's square glows once. A draw: both kings' squares
  glow once. No piece tips or moves.
- The glow takes about one second, in a colour from the current theme that cannot be
  mistaken for the check, selection or last-move marks.
- If a move ended the game, that move finishes first and the check pulse is skipped.
  The existing check mark still shows as it does today.
- The result, headline and controls appear at once and never wait for the glow.

#### Undo, takeback and Redo

- Every piece that changes square slides straight to its final square, all at the
  same time, including when two plies change together.
- Undo and takeback: a restored piece fades in on its square. A promoted piece becomes
  a pawn again, then slides back. There is no check pulse.
- Redo: a captured piece fades out, and check pulses once if the restored position is
  check.

#### When an animation runs, and when it stops

- Only new events animate, from the same triggers as `M23.7`'s cues. Opening a game, a
  refresh, reconnecting and returning to the app never animate.
- The last-known and new move lists are compared, not only their lengths. When there
  are new moves after the first point where they differ, even in a history of the same
  length or shorter, the position before the latest new move is shown at once and that
  move animates.
- On those same triggers, a shorter history with no new move is an Undo: it animates
  as above, though it stays silent. If the change cannot be told clearly, the new board
  shows at once.
- The Sound and Haptics switches do not affect animation. A cue never waits for its
  own move's animation; the computer's reply, board and cue together, waits for the
  human's slide to finish.
- Newer state, a tap, a drag or leaving the screen ends a running animation at once
  and shows the latest board. The tap or drag still does its normal job; it is not
  swallowed.
- One exception: in a game against the computer, the reply is saved at once, but if
  the human's slide is still running, the slide finishes before the reply is drawn
  and its cue played. This adds the wait `M23.7` leaves to this task. A tap, a drag,
  Undo or leaving the screen still ends everything at once.
- After the player's own successful Leave, the read that follows counts as that
  command's answer: the game-end glow plays once, and the later hint for the same
  version does not play it again.
- Repeated Undo or Redo taps do not queue animations. If one update brings several new
  moves, only the latest animates.
- When the device's animations are turned off, every change shows at once. This is
  checked on both the Pixel 7 and the Fire HD 8. No Settings switch is added.

#### Scope and correctness

- The same animations apply to all six themes and to online, pass-and-play and
  computer games, including upside-down pieces on the face-to-face board (`D087`).
  Review does not animate.
- Screen readers get the new position at once and hear nothing extra (`D110`).
- Animations are local presentation state only. They do not delay, repeat or
  suppress a command, and canonical state never depends on animation completion.
- Tap, long-press drag, scrolling, prompts, Undo, Redo, refresh and realtime updates
  retain their documented behavior while an animation is running or is interrupted.

#### Verification

- Host-side and Compose tests cover every moment above, castling, en passant,
  promotion both ways, a dropped piece, two plies changing together, game end with and
  without a final move, the silent shorter-history Undo, a takeback and a different
  move in one read (one ply and two), an instant replayed computer reply arriving
  during the human's slide, the glow after the player's own Leave and its silent later
  hint, an unclear change shown at once, interruption by newer state, a tap, a drag
  and leaving the screen, unqueued repeated Undo and Redo, several moves in one
  update, the device's animations-off setting, screen-reader output and Review.
- Every theme is checked on the Fire HD 8 for visible stutter, using a release build.
  If one stutters, simplify the animation there rather than lengthen it, and report
  what changed.
- Verification includes the documented `.\gradlew.bat build` gate and
  `git diff --check`.

### Completion and handover

There is no owner-approval stop. When the automated and device checks pass, mark
`M23.8` DONE. List as pending owner review, and do not claim as passed:

- how each animation looks; and
- interrupting one by a tap, a drag, Undo and an opponent's move.

The Pixel 7 and Fire HD 8 builds and the one `M23` owner-review checklist come after
`M23.20` is DONE instead (`D113`).

### Completion Note — 2026-12-18

`M23.8` is DONE (`D112`). New moves, captures, check, game ends, Undo, takeback and Redo
animate on every board, in all six themes, without changing any rule, command, navigation
result or stored state.

**Built.**

- *The model.* `ui/board/BoardMotion` decides, with no Android, what moves between two
  `ChessGame`s: the slides (castling's rook included, a promoting pawn becoming its piece on
  arrival, an undone promotion a pawn again before it slides back), what fades out (en passant
  on the passed pawn's own square) or in, the check pulse and the end glow. The histories are
  compared from the first ply where they differ: new moves animate only the latest; a shorter
  history with nothing new is an Undo, every piece sliding straight back together; Redo slides
  every restored piece together. A change it cannot follow is `null`, shown at once. A move that
  ends the game finishes first and skips the pulse; an ending with no move glows at once.
- *The board.* `ChessBoard` takes a `motion`. It runs only while it is fresh (two seconds),
  while the board is still its target and while the device's animator duration scale, read as
  each motion starts, is not 0. Slides take 200 ms, the pulse 450 ms and the glow 1 s, in a new
  `BoardMarks.endGlow` colour per theme, distinct from the check, selection and last-move
  marks. Newer state, any touch and leaving the screen end a motion at once, and the touch
  still does its job; a dropped piece does not slide again. A new motion is drawn at its start
  from the first frame that shows the new board, and the animation values are read only while
  laying out and drawing, so its frames redraw without recomposing the squares. The moving
  pieces are drawn in a layer kept out of the semantics tree, so a screen reader hears the new
  position at once and nothing more. Review passes no motion.
- *Triggers.* `ChessAppViewModel` keeps one motion per kind of game: online from the same
  answers and hinted reads that play `M23.7`'s cues (and Redo's answer, which slides), the read
  after the player's own Leave included, and nothing at or below a known version; pass-and-play
  from `updateLocalGame`; the computer from `ComputerGame`'s `onChange`. Opening a game clears
  its motion. The Sound and Haptics switches do not affect it.
- *The computer's wait.* `ComputerGame` saves the reply at once, but while the human's slide is
  still running it draws the reply, and plays its cue, only when the slide ends (an instant,
  recorded reply included). A touch on the board, Undo, Redo, a new game and leaving draw it at
  once first.

**Verification.**

- JVM: `BoardMotionTest` (15: a move, a capture, castling, en passant, promotion both ways, two
  plies taken back together, Redo with its pulse, several new moves, a takeback and a different
  move in one read for one ply and for two, the pulse, a game end with and without a final move,
  a draw's two kings, no change, every motion new), `FeedbackTriggersTest` (16 with 4 new: the
  own move and the opponent's arriving move, opening and a refresh moving nothing; Undo sliding
  back silently and the own Leave's glow with its later hint not glowing again; repeated Undo
  making one motion straight to the latest board; a move list that cannot be replayed showing at
  once) and `ComputerFeedbackTest` (6 with 3 new: a reply ready during the slide saved at once
  and drawn and cued when it ends; an instant recorded reply waiting and cueing once with no
  search; a touch and a takeback ending the wait). The app's unit tests ran 947, 0 failures.
- Device, Fire HD 8: the whole instrumented suite ran 136 tests, 0 failures, 3 skipped by their
  own guards. A first run lost 67 tests to the screen sleeping ("No compose hierarchies found"),
  not to the code, and passed in full with the screen kept on. `BoardMotionUiTest` (6: a motion
  runs and ends with the squares already saying the new position, a tap and a drag ending it
  with the tap still reaching its square, newer state ending it, a new motion drawn at its start
  from the first frame, a board with no motion) ran again after the last change with
  `BoardAccessibilityUiTest` (8), `MoveFeedbackUiTest` (6) and `ThemeUiTest` (8): 28 tests, 0
  failures.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run as before.
- APK: 11,657,769 bytes, +60,343 over `M23.7`.
- CI: the commit `0527254`, run 50411495959, green.
- Physical, Pixel 7, beta-key build `0.1.18-m23.8-test` (versionCode 32), pass-and-play in
  Clockwork Kingdom: a screen recording read frame by frame showed d2–d4 sliding over about
  200 ms. It also showed the moved pawn on its new square for one frame before the slide began;
  that was fixed by drawing a new motion at its start from its first frame, and Nc6 recorded
  again showed no such frame. With the device's animations off, a move drew 3 frames against
  65–76 with them on.
- Physical, Fire HD 8 (API 22), the same beta build, release-signed, one move recorded per theme
  (Re8–a8, Ra1–a7, Rxa7, Rf1–a1, Rxa1+, Nd1): every theme, Classic included, slid at about 30
  frames a second while the screen was being recorded, frames 17–50 ms apart, so no theme
  stutters more than the plain board. The one long frame (130 ms in Stained Glass, 95 ms in
  Marble & Basalt) is the first after the move and did not recur with the device's animations
  off (46 ms), so it is the new position's drawing, not the slide's. The simplification made
  for this check is the one above: animation frames no longer recompose the board. With the
  device's animations off, the Stained Glass queen appeared on d8 in the first frame after the
  move, with nothing in between.
- *Device settings,* each recorded first and read back afterwards. Pixel 7: animator,
  transition and window animation scales 1.0 (the animator scale set to 0 and to 10 for checks
  and back to 1.0), stay awake 0 (on for the checks), display density untouched (override 356).
  Fire HD 8: animator scale unset (set to 0 for checks and deleted again, so unset), the frame
  profiling property `debug.hwui.profile` empty (set for the checks and emptied again), stay
  awake 0 (on for the checks), rotation untouched (0, auto-rotate 1).

**Pending owner review, not claimed as passed:**

- how each animation looks; and
- interrupting one by a tap, a drag, Undo and an opponent's move.

The Pixel 7 and Fire HD 8 builds and the one `M23` owner-review checklist come after `M23.20`
(`D113`).

---

## M23.9 — Online Review has one Back

**Status:** DONE

**Depends on:** M22.10

**Source:** found during `M23.2`'s two-phone verification (2026-10-21) and scheduled by
the project owner on 2026-10-22, who asked for it to be fixed.

### Objective

Show exactly one Back on the online Review screen, as on every other game screen
(`D073`).

### Acceptance Criteria

- Online Review, opened from a finished game's screen or from History, shows one Back:
  its own, in the loading, unavailable and shown states. The app's top row is not drawn
  above it.
- That Back still returns to the screen Review was opened from.
- Every other screen keeps or omits the top row as before.
- A JVM test covers the top-row rule for online Review, and a device test counts one
  Back on online Review drawn inside the app. Verification includes the documented
  `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-22

**Cause.** `ShellChromeContent.hasChrome` leaves out the top row on the game screens
because they draw their own Back (`D073`). `M22.10` added `Destination.OnlineReview`
without adding it to that list, so online Review showed the top row's Back above its
own. Local Review (`PastLocalGame`) was already in the list.

**Fix.** `Destination.OnlineReview` is now one of the screens without the top row.
`GameReviewScreen` draws its own Back in every state, so the screen is never left
without one.

**Tests.**

- `ShellChromeContentTest.theGameScreensHaveNoTopRowBecauseTheyDrawTheirOwnBack` now
  includes online Review.
- New device test `OnlineReviewUiTest.theOnlineReviewInTheAppHasOneBackWhileLoadingAndOnceShown`
  draws the whole `ChessApp` on online Review and counts one Back while loading and once
  the review is shown. With the fix reverted it failed on the Fire HD 8 (two Backs).
- `OnlineReviewUiTest` (4), `PastLocalGamesUiTest` (2), `GameEndUiTest` (4) and
  `OnlineGameConnectionUiTest` (7): 17 of 17 on the Pixel 7 and on the Fire HD 8,
  installed with `adb install -r`.
- `.\gradlew.bat build`: green.

**On the devices.** Release 0.1.12 (`versionCode` 21) was installed on both phones. The
app data was cleared and `test1234` and `test2345` claimed again, because
`M23.2`'s `LocalGameRotationTest` had replaced both accounts. On both, the finished game's
Review from History shows one Back, and it returns to the finished game.

**Left as is.** Review's turn line reads "WHITE to move", as pass-and-play and the
computer game do (`GameControls.statusFor`, pinned by `GameControlsTest`). Changing it
would change every local game screen's wording, so it is not part of this task.

---

## M23.10 — Leaving says what the leave did

**Status:** DONE

**Depends on:** M22.1

**Source:** finding F3 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), scheduled the same day.

### Objective

After Leave series, the online game says what the server's leave actually did to the
game, not what the game looked like when the player tapped (`D095`).

### Background

When both players confirm Leave series about a second apart, the first leave resigns the
started game in the second player's favour, and the second leave is accepted
idempotently (`D095`). The second player's screen then showed "You left the series and
resigned this game." under "You won by resignation": `ChessAppViewModel.leaveSeries`
worded its message from the game as decided at the tap, which was unfinished and
started. Canonical state was right; only the message was wrong. Reproduced twice on the
Pixel 7, confirming on the Fire HD 8 about a second before it.

### Acceptance Criteria

- The message after a leave is worded from the game as read back after it. It says the
  player resigned only when that game ended by the player's own resignation after the
  tap. A game the opponent's resignation ended, a game already over, and a game that
  could not be read back say only that the series was left.
- A game the server deleted still closes its screen and says it was removed.
- Unit tests cover each wording, and a view-model test covers the race: the opponent's
  leave resigned the game before this player's leave was answered. Verification
  includes the documented `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Cause.** `ChessAppViewModel.leaveSeries` worded its message with
`OnlineGame.leftSeriesMessage(decidedAt)`, the game as it was when the player tapped. When
the opponent's leave had already resigned the game in this player's favour, the second leave
(accepted idempotently, `D095`) still said "You left the series and resigned this game."
The line came from `M22.1`.

**Fix.** `leftSeriesMessage(decidedAt, now)` words the message from the game read back after
the leave. It says the player resigned only when a game unfinished at the tap now ends in
that player's resignation (terminated by resignation, and not won by them). A game the
opponent's resignation ended, a game already over, and a game that could not be read back
(the screen keeps the game it had) say "You left the series. No more games with <opponent>
will start." A deleted game's wording moved to its own `leftSeriesRemovedMessage`, unchanged.

**Tests.**

- `OnlineGameTest`: the resigned wording, plus
  `leavingAfterTheOtherPlayerLeftFirstDoesNotSayYouResigned`,
  `aResignationThatWasAlreadyThereIsNotThisLeave`,
  `aGameThatCouldNotBeReadBackClaimsNoResignation` and
  `aGameThatEndedAnotherWayBeforeTheLeaveClaimsNoResignation`.
- `ChessAppTest.leavingJustAfterTheOtherPlayerLeftDoesNotSayYouResigned`: the stub server
  answers the read-back with a game Alex resigned; the screen says "You won by resignation",
  `SeriesOver`, and the plain leave message.
- `.\gradlew.bat build`: green for this commit alone, in a separate worktree, with the server
  tests run against PostgreSQL.

---

## M23.11 — An unchanged game keeps what its screen said

**Status:** DONE

**Depends on:** M21.15

**Source:** findings F1 and F2 of the project owner's adversarial UI test of 2026-10-22
(release 0.1.13-adv, built from `ecb8826`), proposed for fixing the same day.

### Objective

An answer that brings back the version already on the online game's screen leaves the
screen's message and its after-game offer as they were.

### Background

`ChessAppViewModel.show` rebuilt `OnlineGameState.Ready` from every answer at or above
the version on screen, with the answer's own message (none, for a read) and no
after-game state unless the game had just ended. A read at the same version therefore
erased what the screen had just said:

- **F1.** A refused command's message, such as "The game moved on. This is where it is
  now.", was shown for about 125 ms and then wiped by the realtime reload of the version
  the refusal had already brought. Caught on video in 2 of 4 races.
- **F2.** The next-game offer `followSeries` found ("Your next game … has started" and
  Play the next game) was wiped by any later read of the finished game: after a
  both-resign race, a both-leave race, a normal threefold claim, and deterministically by
  pressing Home and returning (`D075`'s reload).

### Acceptance Criteria

- An answer at the version on screen keeps the screen's message unless it brings its own
  (a command's refusal), and always keeps its after-game state. Only a newer version
  replaces them; a game that has just ended still asks what follows (`D014`).
- An older answer still never rolls the board back and still reports its message
  (`M14-02`), and a refresh still settles only its own sync state (`M21.15`).
- Opening a game starts its screen afresh: a message or offer from an earlier visit is
  not shown again.
- View-model tests cover: a refusal followed by a same-version realtime reload keeps the
  message; a next-game offer survives a same-version realtime reload and a return to the
  app. Verification includes the documented `.\gradlew.bat build` gate and
  `git diff --check`.

### Completion Note — 2026-10-22

**Cause.** `ChessAppViewModel.show` built a fresh `OnlineGameState.Ready` from every
answer that was not older than the screen, taking the message from the answer and
setting the after-game state only when the game had just ended. A read has no message
and a finished game read again has not just ended, so a read at the unchanged version
erased both. The code predates `M20.3`'s rename.

**Fix.** `show` now carries the screen's message and after-game state into an answer at
the version already shown. A command's refusal still replaces the message with its own,
a newer version still replaces both, and a game that has just ended still starts
`followSeries`. The older-answer branch (`M14-02`) and the sync handling (`M21.15`) are
unchanged. `openOnlineGame` clears the message and offer of a game seen before, so a new
visit does not repeat what an earlier one was told.

**Tests.** New `UnchangedGameAnswerTest`, against a stateful stub server built with
`mockEngineOn`:

- `aRefusalsMessageSurvivesTheReloadOfTheVersionItBrought` (F1): a `STALE_VERSION`
  refusal, then the realtime reload of the same version, keeps "The game moved on. This is
  where it is now."
- `theNextGameOfferSurvivesAReloadAndComingBackToTheApp` (F2): after a resignation finds
  the next game, a same-version realtime reload and then `onBackground`/`onForeground`
  (`D075`) both keep `AfterGame.NextGame`.
- `aNewerVersionReplacesTheMessage` and
  `openingTheGameAgainDoesNotRepeatWhatAnEarlierVisitWasTold` pin the edges.

With the fix reverted, the F1 and F2 tests fail and the other two pass. Existing
`StaleResponseOrderingTest` (`M14-02`) and `NetworkInterruptionTest` (`M21.15`) pass
unchanged. `.\gradlew.bat build`: green for this commit alone, in a separate worktree, with the
server tests run against PostgreSQL.

---

## M23.12 — Play the next game replaces the finished one

**Status:** DONE

**Depends on:** M22.1

**Source:** finding F8 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), reproduced twice on the Pixel 7 and scheduled the same
day. The behaviour predates `M23`.

### Objective

Back from a game opened with Play the next game leads to the screen the finished game was
opened from, in one press, however many next games were played in a row (`D106`).

### Background

`ChessAppViewModel.openNextGame` opened the next game in front of the finished game's
destination. `back()` then returned to that destination without reading it again, so the
screen kept drawing the next game's state under the finished game's destination: Back
seemed to do nothing, and after a chain of next games the player needed one Back per game
(three, once). Commands from that screen acted on the game drawn, so no wrong canonical
state resulted; the defect was navigation and what the screen claimed.

### Acceptance Criteria

- Play the next game puts the next game in place of the finished game on the back stack
  (`D106`). Every other way into a game still opens it in front of the current screen.
- One Back from the next game shows the screen the finished game was opened from, and
  Back to the dashboard still reads it again (`M21.20`).
- JVM tests cover the stack, including a chain of next games, and view-model tests cover
  what one Back shows after Play the next game. Verification includes the documented
  `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Cause.** `openNextGame` opened the next game with `open`, in front of the finished game's
destination. `back()` then popped to that destination without reading it, so the screen
kept drawing the next game's state under the finished game's destination.

**Fix (`D106`).** `AppNavigation.replace` puts a destination in place of the current one,
and `openNextGame` uses it before reading the next game. Back from the next game is now one
press to wherever the finished game was opened from; Back to the dashboard still reads it
again (`M21.20`). Every other way into a game still uses `open`. `PRODUCT.md` and
`AGENTS.md` say so.

**Tests.**

- `AppNavigationTest`: `theNextGameTakesTheFinishedGamesPlace` and
  `aChainOfNextGamesIsOneBackFromWhereTheFirstWasOpened`.
- `ChessAppTest`: `theNextGameTakesTheFinishedGamesPlaceSoOneBackLeavesIt` (stack, one
  Back, dashboard read again, no game read on the way back) and
  `backFromTheNextGameReturnsToTheScreenTheFinishedGameWasOpenedFrom` (Friends).
- `.\gradlew.bat build`: green for this commit alone, in a separate worktree.

---

## M23.13 — The dashboard is current after playing

**Status:** DONE

**Depends on:** M21.20

**Source:** finding F6 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), reproduced twice on the Fire HD 8 and scheduled by the
owner on 2026-10-23. The behaviour predates `M23`.

### Objective

After playing online, the dashboard lists every game under the turn the server reports
whenever the player arrives back on it, however they got there (`M21.20`).

### Background

`ChessAppViewModel.back` read the dashboard again only when Back went straight from an
online game to the dashboard. Dashboard → Friends → Play → a move → Back → Back reached
the dashboard through Friends, so it was not read again and still listed the game under
YOUR TURN with the old move number, until a realtime event or a return to the app.

### Acceptance Criteria

- Leaving an online game marks the dashboard as possibly behind. Arriving on the dashboard
  by Back while it is marked reads it again, once, from any screen in between: Friends, a
  group, History or another.
- Back to the dashboard from a screen when no online game was left since reads nothing.
- JVM tests cover the Friends path, the no-game path and a later return. Verification
  includes the documented `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Fix.** `back()` sets `dashboardBehindPlay` whenever it leaves an online game and reads
the dashboard when it arrives there while that is set, clearing it. Straight from a game
this is `M21.20`'s read, unchanged; through Friends, a group or History it is the read that
was missing. Other ways onto the dashboard (startup, `returnToDashboard`, coming back to the
app) already read it.

**Tests.** `TurnSectionsRefreshTest`:
`aGameOpenedThroughFriendsIsUnderTheirTurnWhenBackReachesTheDashboard` (fails with the old
condition), `backFromAScreenWithNoGamePlayedDoesNotReadTheDashboardAgain` and
`theDashboardIsReadOnceOnArrivalNotOnEveryLaterReturn`; the six earlier tests pass unchanged.
`.\gradlew.bat build`: green.

---

## M23.14 — Review's step buttons stay put

**Status:** DONE

**Depends on:** M22.10, M23.2

**Source:** finding F7 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), scheduled by the owner on 2026-10-23. The behaviour
predates `M23`.

### Objective

Start, Previous, Next and End stay exactly where they are while the player steps through a
review, in every window and text size (`D073`, `D100`, `D105`).

### Background

Review drew its title, then its status, then the position line, then the step buttons. The
status is the ending's larger headline at the last ply and a one-line turn line elsewhere,
so the button row moved by about 7 dp on the Pixel 7 whenever the review stepped onto or
off the last ply, and by more where the ending wraps. A thumb resting on Previous landed
somewhere else.

### Acceptance Criteria

- The four buttons have the same bounds at ply 0, a middle ply, the ply before the end and
  the end, in one-column, two-pane and short windows, at font scales 1.0 and 2.0.
- Nothing else in Review changes: the same title, status, position line, board and move
  history (`D105`), and the same behaviour of each button.
- A Compose test checks the bounds; it fails with the old order. Verification includes the
  documented `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Fix.** `GameReviewScreen` draws the step buttons straight after the title, which never
changes, and before the status and position lines, whose height does. The row's position
now depends only on what is above it, so it cannot move while stepping.

**Tests.** New device test `ReviewControlsUiTest.theStepButtonsDoNotMoveBetweenTheStartAMiddlePlyAndTheEnd`
at Pixel 7 and Fire HD 8 portrait, a narrow phone, the owner's Pixel 7 and the Fire HD 8 in
landscape, and a short split-screen window, each at font scales 1.0 and 2.0. It passes on the
Fire HD 8, and with the old order it fails there ("Pixel 7 stock portrait (411×914) at 1.0,
ply 0: the step buttons did not move", a 6 px shift in the forced window).
`.\gradlew.bat build`: green.

---

## M23.15 — Every promotion prompt offers Cancel

**Status:** DONE

**Depends on:** D041

**Source:** finding F4 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), scheduled by the owner on 2026-10-23, who chose the online
prompt's Cancel for every screen (`D107`).

### Objective

Pass-and-play and the game against the computer offer the same Cancel in the promotion
question as the online game, so backing out is visible everywhere.

### Background

The online prompt offered Queen, Rook, Bishop, Knight and Cancel. The pass-and-play and
computer prompts offered only the four pieces; the only way out was tapping the board, which
nothing on screen said. `D041` and `PRODUCT.md` did not say which was intended.

### Acceptance Criteria

- Every game screen's promotion question offers Cancel (`D107`). Cancel takes the pawn back
  with nothing played and nothing saved; locally, tapping the board still backs out too.
- One shared prompt serves the three screens.
- Device tests cancel the prompt on each screen. Verification includes the documented
  `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Fix (`D107`).** `PromotionPrompt` in `ui/board/LocalGameScreen.kt` takes `onCancel` and
draws Cancel after the four pieces, with "Promote to" in `bodyMedium` as online had it.
Pass-and-play cancels through `BoardInteraction.cancelPromotion` and `play`; the computer
through `ComputerGameActions.onUpdate`; the online screen now uses the same composable, and
its private copy is gone. A cancelled prompt changes no `ChessGame`, so
`LocalGameChange.between` saves nothing. `PRODUCT.md` says so.

**Tests.** New device test `PromotionCancelUiTest` (3): pass-and-play and the computer cancel
with the game unchanged and the prompt gone, and the online prompt still cancels. They pass
on the Fire HD 8; the old local and computer prompts have no Cancel to tap.
`.\gradlew.bat build`: green.

---

## M23.16 — Finding your own name says it is you

**Status:** DONE

**Depends on:** D009

**Source:** finding F5 of the project owner's adversarial UI test of 2026-10-22 (release
0.1.13-adv, built from `ecb8826`), scheduled by the owner on 2026-10-23.

### Objective

Looking up your own username on the Friends screen says it is you instead of offering an
Add friend that the server will refuse.

### Background

Friends → your own username (any case) → Find showed "Found <you>." with Add friend; tapping
it showed the server's "You cannot add yourself". No harm was done, but the screen offered
something it knew could not work.

### Acceptance Criteria

- A lookup whose answer is the signed-in player shows "<username> is you." and no Add
  friend. Any other lookup is unchanged, and no server change is made.
- A view-model test covers a case-variant of the player's own name. Verification includes
  the documented `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Fix.** `ChessAppViewModel.findUser` compares the server's answer with `currentUser` by user
id, so any spelling or case the server resolves to the player counts. For the player, it sets
no found user and the message `Friends.thatIsYou` ("Jordan is you."), which the Friends screen
already shows where it shows "No such user".

**Tests.** `ChessAppTest.lookingUpYourOwnNameSaysItIsYouAndOffersNoAdd`: the stub server now
answers the player's own name, in any case, with the player's id and spelling, as the real one
does; the lookup of "  jORDAN " leaves nothing to add and says "Jordan is you." Without the
fix the found user is set and the test fails. `.\gradlew.bat build`: green.

---

## M23.17 — Turn lines name the side as a word

**Status:** DONE

**Depends on:** D041

**Source:** noted during `M23.9` and the 2026-10-22 adversarial UI test; scheduled by the
project owner on 2026-10-23, who asked for "White to move" / "Black to move".

### Objective

Pass-and-play, the computer game and Review say "White to move" and "Black to move", not
"WHITE to move" and "BLACK to move".

### Background

`GameControls.statusFor` and `GameReview.status` wrote the `Side` enum's name, so the turn
line read "WHITE to move" and, in check, "BLACK to move — Check". The online game already
says "Your move" or "<opponent> to move", and the captured-piece rows write "White" and
"Black".

### Acceptance Criteria

- The local, computer and Review turn lines read "White to move" / "Black to move", and in
  check "… — Check". Endings and every other line are unchanged.
- `D041`, which quoted the old form, records the change. Tests that pinned the old wording
  are updated to the new one, at the owner's request.
- Verification includes the documented `.\gradlew.bat build` gate and `git diff --check`.

### Completion Note — 2026-10-23

**Fix.** `GameControls.sideName` ("White" / "Black"), which the class already had, is now
public and writes the side in `statusFor` and in `GameReview.status`. `D041` has a dated note.
No document named the old wording otherwise; archived backlog and evaluation reports keep
their history.

**Tests.** The pinned wording changed in `GameControlsTest`, `M5IndependentReevaluationTest`,
`PastLocalGamesTest`, `OnlineGameReviewTest` and the device tests `LocalGameRotationTest`,
`LocalDrawClaimUiTest`, `M5IndependentUiReevaluationTest`, `RedoUiTest` and
`PastLocalGamesUiTest`. `.\gradlew.bat build`: green.

---

## M23.18 — Database health probe and scheduled availability check

**Status:** DONE

**Depends on:** None

### Objective

Repair the verified Hikari connection-initialization defect, add a public
database-backed health endpoint that performs three real lightweight PostgreSQL reads,
and add a low-noise GitHub Actions schedule that first wakes the deployed application
through `/health` and then checks its database path on Monday, Wednesday and Friday. This
creates genuine application-database activity and verifies the deployed JDBC path, but
it does not guarantee that Supabase will never pause a Free-plan project.

### Acceptance Criteria

#### Hikari connection initialization

- The current defect is that Hikari sets global `autoCommit=false` and then executes the
  connection initialization `SET` statements without ending the transaction they start.
  A newly created but unused pooled connection can therefore remain `idle in transaction`
  until PostgreSQL terminates it under `idle_in_transaction_session_timeout`.
- Preserve Hikari's global `autoCommit=false`. Exposed manages explicit transactions, and
  this task does not broadly change that behavior.
- Preserve the current connection-level values: `statement_timeout` 30 seconds,
  `idle_in_transaction_session_timeout` 60 seconds and `lock_timeout` 10 seconds.
- Apply the narrow repair by explicitly completing the initialization transaction after
  the session settings are applied, for example by appending `COMMIT` to the fixed
  initialization SQL.
- Keep the settings connection-local. Do not move them onto the shared Supabase
  `postgres` role or change project-wide PostgreSQL configuration.
- Add a real-PostgreSQL integration test with a deliberately shortened idle timeout. It
  proves that the session settings remain active; an initialized, unused pooled
  connection is not left idle in a transaction; the connection remains usable after a
  wait beyond the shortened timeout; and Hikari has not hidden a terminated physical
  connection by silently replacing it. Comparing `pg_backend_pid()` before and after the
  wait is an acceptable way to prove the same physical connection survived.
- The test must not wait the production 60 seconds. It also verifies that the repair
  leaves global autocommit disabled and the three configured timeout values correct after
  initialization completes.

#### Public database-health API

Add this route:

```text
GET /health/database
```

- The route is public and browser-accessible. It requires no maintenance token,
  Supabase JWT, authentication header, query parameter or request body.
- Register it only in the full database-backed application, after database initialization
  and migrations succeed. Do not register it in `healthModule()`; a health-only server
  returns `404` for this path.
- Leave the existing `GET /health` response and behavior unchanged. Keep Render's
  configured health-check path at `/health`; Render must not call `/health/database`
  continuously.
- Include `Cache-Control: no-store` on every success and failure response.
- Return only generic JSON: `200 OK` with `{"status":"ok"}` when every required check
  succeeds, and `503 Service Unavailable` with `{"status":"unavailable"}` when connection
  acquisition or any required check fails.
- Never return SQL text, exception details, table contents, record identifiers,
  credentials, connection strings or PostgreSQL metadata. Log only safe check names,
  results, timing and failure categories; neither the response nor the probe's logs expose
  credentials or raw database exception details.
- The implementation contains only the fixed, parameterless SQL below. No request value
  may influence SQL.

#### Required database reads

A healthy invocation executes these as three distinct, sequential, top-level SQL
statements:

```sql
SELECT EXISTS (
    SELECT 1
    FROM public.flyway_schema_history
    WHERE success = true
);
```

```sql
SELECT EXISTS (
    SELECT 1
    FROM public.games
);
```

```sql
SELECT EXISTS (
    SELECT 1
    FROM public.game_series
);
```

- Execute all three statements on a healthy invocation, sequentially rather than
  concurrently. Execute each in a short Exposed-managed transaction, completing one
  before starting the next, compatible with the existing `autoCommit=false` pool.
- Do not deliberately create three physical database connections, and do not require
  separate HTTP requests. Hikari may reuse the same pooled physical connection.
- At least one successful Flyway migration must exist. A false result from the Flyway
  query is unhealthy and returns `503`.
- Empty `games` and `game_series` tables are healthy. A false `EXISTS` result from either
  table does not indicate a database failure.
- A missing table, permission failure, connection failure, timeout or SQL exception from
  any required check returns `503`.
- Retrieve and return no game or user data. Do not create or depend on a sample user or
  sample game.
- Perform no insert, update, delete, heartbeat write, timestamp update or other mutation.
  The endpoint has no effect on application records.

#### Supabase and scope boundaries

- The Supabase Data API remains disabled. Do not enable or use it, change its schema
  exposure, change RLS policies or database grants, add a Supabase Edge Function, add a
  PostgreSQL function, or change Supabase Auth behavior.
- Do not add a heartbeat table, database migration, maintenance token or secret.
- Do not modify existing application records, upgrade Supabase or Render to a paid plan,
  or attempt to restore a paused Supabase project automatically.

#### Scheduled availability check

- Add a separate scheduled GitHub Actions workflow, preserving the existing CI workflow,
  and use the existing public ChessGame repository for the initial trial.
- Run once on Monday, Wednesday and Friday at an off-hour minute, using
  `23 6 * * 1,3,5`. Include `workflow_dispatch` for manual verification.
- Each invocation first calls `GET /health` as a wake/liveness phase. Require HTTP `200`,
  allow at least two minutes for a Render cold start, and use bounded retries only after a
  connection failure, timeout or `5xx` response. Do not retry a permanent `4xx` or use this
  phase to claim database availability.
- Only after `/health` succeeds, initiate one probe of `GET /health/database`, not three
  HTTP requests for the three database statements. A separate bounded retry policy may
  repeat that same GET only after a connection failure, timeout or `5xx` response; it must
  not retry a permanent `4xx`, loop without a bound or send redundant successful probes.
- Require final HTTP `200` from `/health/database` and validate that the JSON response
  reports `status: ok`. Keep the two retry budgets independent and make a terminal failure
  name its application-wake or database-health phase, while successful runs stay quiet.
- Set `permissions: {}`. Do not check out or execute repository code when the workflow
  only needs to make the request.
- Commit the public endpoint URL as a non-secret workflow value. Store, require and log no
  secret because the endpoint is intentionally public.
- Send no dummy writes and modify no records. Do not create fake commits or other
  artificial repository activity.
- Make a failed probe obvious in the workflow result while keeping a successful run quiet.
- GitHub may automatically disable scheduled workflows in an inactive public repository
  after 60 days. The owner has chosen GitHub for the initial trial and will re-evaluate the
  scheduler location before or around that point. Do not work around this limitation.

#### Operational limitations

- This endpoint is a legitimate database-health check that also creates genuine database
  activity and verifies the deployed JDBC path.
- Three separate statements may create a stronger activity signal than one compound
  statement, but Supabase does not publish its activity-scoring formula.
- Monday/Wednesday/Friday is a low-noise, evidence-informed cadence, not a guarantee that
  inactivity pausing will not occur. Only a paid Supabase plan guarantees that inactivity
  pausing will not occur.
- The workflow does not automatically restore a project that is already paused.

### Required tests

#### Endpoint and routing

- Prove the public endpoint succeeds without authentication and a healthy request executes
  all three checks.
- Prove failure to acquire a connection or failure of any required statement produces
  `503`, while empty `games` and `game_series` tables still produce `200`.
- Prove absence of a successful Flyway history row produces `503`.
- Prove failure responses expose no SQL or exception details and every success and failure
  response includes `Cache-Control: no-store`.
- Prove `healthModule()` does not expose the route and the existing `/health` behavior is
  unchanged.
- Prove repeated probes do not modify any application rows.

#### Hikari repair

- Add the shortened-idle-timeout real-PostgreSQL integration test specified above,
  including physical-backend identity before and after the wait.
- Prove the connection-level timeout settings remain correct after the initialization
  transaction is completed.
- Prove the repaired behavior retains global `autoCommit=false`.

#### Workflow

- Validate the new workflow's syntax.
- Prove `/health` runs before `/health/database`, and that the database route is not called
  when the wake/liveness phase fails.
- Prove transient connection, timeout or `5xx` failures can recover within each phase's
  own bounded retry budget, while permanent `4xx` responses are not retried.
- Prove a database `200` without `status: ok` fails and a complete two-phase invocation
  succeeds, using deterministic local endpoints rather than production availability.
- Manually dispatch it against the deployed endpoint and confirm it succeeds after a
  Render cold start.
- Confirm an unavailable or non-`200` endpoint fails the workflow.
- Confirm the workflow requires and logs no secret.

### Required implementation verification

#### Local and CI verification

- Run the focused server and real-PostgreSQL database integration tests, including every
  route, failure, no-mutation and Hikari case above.
- Run the complete documented build gate: `./gradlew build --continue` on Unix-like
  systems or `.\gradlew.bat build --continue` on Windows.
- Run `git diff --check`.
- Require a green required GitHub Actions run for the implementation commit. Preserve the
  existing CI workflow; its run and the new availability workflow have distinct purposes.

#### Post-deployment operational verification

After the owner authorizes merging to `main` and the beta deployment completes:

- confirm `/health` remains unchanged and `/health/database` returns `200`;
- wait longer than the production 60-second idle-in-transaction timeout and call
  `/health/database` successfully again;
- verify there are no new PostgreSQL SQLSTATE `25P03` idle-transaction terminations;
- verify Render no longer reports repeated Hikari closed-connection validation warnings;
- verify the probe has not changed application data; and
- manually dispatch the scheduled workflow and confirm it succeeds after a cold start.

Repository policy does not authorize autonomous code to merge to `main`, deploy the beta
or claim production inspection. Keep local task verification and post-deployment evidence
separate. When policy prevents those operational checks, record the required
owner/interactive follow-up explicitly instead of claiming it was performed. Do not mark
`M23.18` DONE until its required green Actions evidence and the authorized operational
verification above are recorded.

### Completion Note — 2026-11-01

**Local verification.** The focused database-health suite ran 20 tests against the
disposable loopback PostgreSQL with no failures or skips. The complete server suite then
ran 748 tests with no failures or skips, and `.\gradlew.bat build --continue` completed
successfully. `actionlint` 1.7.12 accepted the new workflow, and its exact shell block
failed as required for both a connection failure and an HTTP `404`. `git diff --check`
was clean.

**Rollout verification.** The owner explicitly authorized this run to fast-forward `main`
and inspect production. Required CI run `41286407520` was green for implementation commit
`aba0386`; main CI run `41287219367` was also green. Render deployment
`dep-dbjf4ifb9u1s73bla0pg` became live for that exact commit. The existing `/health`
response remained healthy, and `/health/database` returned `200` with `status: ok` before
and 64 seconds after the production idle-in-transaction timeout. Exact application-table
row counts matched the pre-deployment baseline after repeated probes. The post-deployment
Supabase log windows contained no SQLSTATE `25P03` or idle-transaction termination, and
Render contained no matching Hikari closed-connection validation warning. Manual workflow
run `41319199845` passed in 1 minute 7 seconds after a 15-minute no-traffic interval,
verifying the bounded Render cold-start path without a secret or write.

### Follow-up — 2026-11-01: wake before the database probe

At the owner's request, the scheduled workflow now uses two explicit phases. It first
calls `/health` with the full Render cold-start retry budget. Only after that succeeds,
it calls `/health/database` with an independent bounded retry budget and requires the
fixed `{"status":"ok"}` response. Permanent `4xx` responses are not retried, terminal
diagnostics name the failed phase and successful runs remain quiet. Render's own health
check remains `/health`; the endpoint, its three sequential database statements and the
Hikari repair are unchanged.

**Local verification.** Eight deterministic workflow tests execute the exact YAML shell
block against a local stateful HTTP server. They cover phase ordering, a failed wake never
reaching the database route, transient `5xx` recovery in each phase, permanent `4xx`
failures without retries, invalid database status and complete success. `actionlint`
1.7.12 accepted the workflow. The focused workflow, route, database-health and Hikari
suite passed against disposable loopback PostgreSQL, and the complete server suite ran
754 tests with no failures, errors or skips. `.\gradlew.bat build --continue` and
`git diff --check` passed.

**Rollout verification — 2026-11-01.** Consolidated implementation commit `b3242db`
passed required main CI run `41387706256`; its Build and Test job completed successfully
against CI PostgreSQL. Render service `srv-da8qq8afngtc7388b690` deployed that exact
commit as `dep-dbk0u35g1s2s738g3bv0`, live at 2026-11-02 04:21:32 UTC. `/health`
remained `200` with the expected full-application body and build `b3242db`;
`/health/database` returned `200`, `{"status":"ok"}` and `Cache-Control: no-store`, then
did so again 81 seconds later, beyond the production idle-transaction timeout.

After a 15-minute 17-second no-request interval, manual two-phase workflow run
`41390765996` succeeded on `b3242db` in 1 minute 9 seconds. Render directly recorded a
new instance starting, the application taking 41.397 seconds to start, and the final
`/health/database` request returning `200`, so this was a real cold start. Render did
not retain a separate successful `/health` request log; its precedence is therefore
proved by the exact workflow code and deterministic tests, rather than an independent
production request record. The workflow cannot reach its database phase until the
preceding wake/liveness call succeeds, and the successful run logged no secret value.

Exact aggregate counts for all 14 application-owned public tables matched before and
after the direct probes and workflow run. The bounded Supabase PostgreSQL log window
contained no SQLSTATE `25P03`, idle-transaction termination or related termination,
and the corresponding Render window contained no Hikari closed-connection validation
warning or error-level application log. Verification used only public GETs and read-only
aggregate/log inspection: no secret, write, Data API enablement, application-record
mutation or service/database configuration change occurred.

### Correction — 2026-12-17: commit references

The commits this task's notes cite are not on `claude-autopilot`. That branch holds the
task as `68b4267` (the plan) and `1223f94` (the implementation, consolidated with the
2026-11-01 follow-up above).

- `aba0386`, cited as the implementation commit, survives in the Claude checkout but is
  on no branch. It has the same parent (`68b4267`) and author date as `1223f94`. The two
  differ only in the availability workflow, its workflow test and the documentation,
  which in `1223f94` include the follow-up's two-phase wake.
- `b3242db`, cited as the consolidated commit that CI passed and Render deployed, is not
  in that checkout, so it could not be compared with `1223f94`.

The CI run, deployment and workflow-run IDs above remain the recorded evidence. This
correction changes no verification claim.

---

## M23.19 — Keep the sign-in session out of Android backup

**Status:** DONE

**Depends on:** None. By the lowest task number it runs after `M23.8` and before
`M23.20` (see the `M23` introduction).

**Source:** the project owner, 2026-12-17, approved as a security decision (`D114`).
Effort: Small; `chess-app` resources and tests only, with no server work.

### Objective

Stop Android backup and device transfer from copying this installation's anonymous
sign-in session to another device.

### Acceptance Criteria

- `datastore/anonymous_session.preferences_pb`, in the `file` domain, is excluded from
  Auto Backup, cloud backup and device transfer, in both `backup_rules.xml` and
  `data_extraction_rules.xml`. The existing local-game exclusions stay.
- Tests like `LocalGameBackupRulesTest` check both files. The excluded file name is
  tied in code to the DataStore's name (`preferencesDataStore(name =
  "anonymous_session")` in `SessionStore.kt`), so renaming the store fails a test.
- Existing installations stay signed in after the update.
- On a new phone or after a reinstall, the session is not restored, and the player
  claims their username again (`D082`).
- The completion note reports whether a backup made before this change can still
  restore the session. If it can, it proposes a fix, which is not built in this task.
- Verification includes the documented `.\gradlew.bat build` gate and
  `git diff --check`. The change is not Markdown-only, so its pushed commit waits for
  required CI (`D094`).

### Completion Note — 2026-12-18

`M23.19` is DONE (`D114`).

**Built.** `SessionStore.kt` names its DataStore `SESSION_STORE_NAME` ("anonymous_session").
`backup_rules.xml` and both sections of `data_extraction_rules.xml` (`cloud-backup` and
`device-transfer`) now exclude `datastore/anonymous_session.preferences_pb` in the `file`
domain, beside the local-game database and the settings store, which stay excluded.

**Verification.**

- JVM: `SessionBackupRulesTest` (4) builds the excluded path from `SESSION_STORE_NAME` with
  `preferencesStoreFile`, pins it to `datastore/anonymous_session.preferences_pb`, and checks Auto
  Backup, cloud backup and device transfer, so renaming the store fails a test.
  `LocalGameBackupRulesTest` (3) and `SettingsBackupRulesTest` (4) still pass.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run as before.
- CI: the commit `80779a7`, run 50413393976, green.
- Physical, Pixel 7: signed in as `test1234` on `0.1.18-m23.8-test` (versionCode 32), then updated
  in place to `0.1.19-m23.19-test` (versionCode 33): still signed in as `test1234`. The rules change
  what is backed up, not what is on the device. No device setting was changed.
- A new phone or a reinstall restoring the session is not checked on a device: that needs the
  Pixel's backup transport switched, and so its real Google backups touched, which this task does
  not need. With the file excluded, a new backup or transfer does not carry it, so the player
  claims their username again there (`D082`).

**Can a backup made before this change still restore the session?** Yes, in some cases.
Backups made by earlier versions hold the session file, and stay until the backup service
replaces or expires them. Android's restore code (`BackupAgent.isFileEligibleForRestore`, in
AOSP) skips a file that the *installed* app's backup rules exclude, so restoring an old backup
into this version or a later one should leave the session out. That comes from reading the
platform source in part, not from a device test, and the version that added the check was not
established. An old backup can still restore the session when the app installed at restore time
predates this change (an older tester APK, for instance), and possibly on old Android versions
without that check.

*Proposed fix, not built:* make a restored session detectable rather than relying on the rules
alone. Keep a per-installation marker in `Context.noBackupFilesDir`, which Android never backs up,
written when the session is created; at startup, a session found without its marker came from
another installation, so it is discarded and the player claims their username again. Moving the
session store itself into `noBackupFilesDir` does the same with one less file, at the cost of a
one-time move for existing installations.

---

## M23.20 — Immediate piece dragging

**Status:** DONE

**Depends on:** `M23.8`. Start only after `M23.8` is DONE and its required CI is green.
It is the last task in `M23`'s order.

**Source:** the project owner, 2026-12-17 (`D113`, which amends `M22.12`'s long-press
rule). Effort: Medium; Compose only, with no server work.

### Objective

Pick a piece up as soon as the finger moves, except where the board sits in a scrolling
area, and show a held piece and an online drop clearly, without changing which moves
are legal or what the server decides.

### Acceptance Criteria

#### Starting a drag

- A piece is picked up as soon as the finger moves past the normal touch slop, with no
  hold. A press released without moving is still a tap, and tap-to-move is unchanged.
  Holding still without moving no longer picks a piece up.
- Where the layout puts the board inside a scrolling area (short windows, such as split
  screen), today's long press stays, so a swipe still scrolls.
- A swipe that does not start on a piece the player may move behaves as it does today
  everywhere.

#### The held piece

- While held, the piece is drawn larger and slightly above the finger, and the legal
  square it would drop on is highlighted. The square under the finger is the target.
  *(Superseded by `M23.21` and `D115`: the target is the square under the held piece's drawn
  centre.)*
- The held piece may draw outside the board's edge and is never clipped.
- Upside-down pieces (`D087`) rise toward their own player's far side.
- An illegal or cancelled drop slides the piece back to its square and changes
  nothing, using `M23.8`'s animation and following the device's animation setting.

#### Prompts

- The promotion and draw-claim prompts (`D041`) still appear before a move is made or
  sent. While a prompt is open the piece stays on its new square; Cancel slides it back.

#### Online drops

- A legal drop keeps the piece on its new square, slightly faded, while waiting for the
  server. A piece it captures is hidden meanwhile.
- Accepted: the piece becomes solid without sliding again.
- Refused: the server's board is shown, and the piece slides back if its old square is
  still right.
- No answer: the last server board is restored, with the existing outcome-unknown
  message (`GameSync.CommandOutcomeUnknown`). The move is never resent.
- Newer server state always wins.
- This is drawing only. The stored game, its version, the controls and the captured
  rows do not change before the server answers. Screen readers hear the server's board.
  Sound and haptics still play on acceptance.

#### The Back gesture

- Only the edge squares holding pieces the player can move are reserved from Android's
  Back gesture, within Android's 200 dp limit per side. If they would exceed it, the
  squares nearest the player come first. Back still works from the rest of the screen
  edge.

#### Unchanged

- The existing drop rules in `BoardInteraction` and `OnlineGame` stay. This task changes
  how a drag starts and looks, not which moves are legal.

#### Verification

- Tests cover a tap against a drag, a small finger movement during a tap, immediate
  pickup, scrolling in short windows, illegal and cancelled drops, promotion, both sides
  of a face-to-face board, and online drops accepted, refused, lost and overtaken by
  newer state.
- On the Pixel 7 with gesture navigation, dragging inward from the a- and h-files is
  checked. The owner's Pixel 7 is recorded as using 3-button navigation, so it is
  switched to gesture navigation for this check and switched back afterwards, under
  the `M23` device-settings rule.
- `AGENTS.md`'s description of the long-press drag is updated to match.
- Verification includes the documented `.\gradlew.bat build` gate and
  `git diff --check`.

### Completion and handover

There is no owner-approval stop. When the automated and device checks pass, mark
`M23.20` DONE, and list how dragging feels as pending owner review. Do not claim it as
passed.

`M23.20` counts towards "every `M23` task" for the tester-APK rule and the `M20`–`M23`
evaluation. When it is DONE, give the owner a Pixel 7 build, a Fire HD 8 build, and one
checklist of everything in `M23` that is pending owner review (`D113`).

### Completion Note — 2026-12-18

`M23.20` is DONE (`D113`), and with it every task in `M23`'s current order.

**Built.** All in `ChessBoard`, with the three game screens passing two flags.

- *Pickup.* A piece is picked up as soon as the finger moves past the touch slop, with no
  hold; a press let go first is a tap, and holding still picks nothing up. `GameLayout`
  provides `LocalBoardInScroll` in its scrolling arrangement only (`spec.scrolls`, the short
  windows), where the long press stays so that a swipe still scrolls. A swipe that does not
  start on a piece the player may move is unchanged everywhere.
- *The held piece.* Drawn 1.5 times a square and three quarters of a square beyond the finger,
  towards its own player's far side, so an upside-down piece (`D087`) rises downwards. It is in
  a popup, so the board's edge never clips it and nothing beside the board covers it. The legal
  square under the finger is the target, outlined in the theme's selection colour.
  *(Superseded by `M23.21` and `D115`.)*
- *Slide back.* An illegal, cancelled or system-cancelled drop slides back from where it was let
  go, with `M23.8`'s timing, and at once with the device's animations off. Newer state ends it.
- *Prompts and online drops.* A legal drop is remembered with the board it was dropped on. While
  that board is still shown and `promptOpen` (a promotion or draw-claim prompt) or
  `awaitingServer` (`OnlineGameState.Ready.submitting`) holds, the piece is drawn on its new
  square, faded for the server, hiding its old square and whatever it would take (en passant
  included). Once settled, a drop that was not made (Cancel, a refusal, a lost answer) slides back
  if its old square still holds it; an accepted one does not slide again (`M23.8`'s dropped-piece
  rule). This is drawing only: the game, its version, the controls, the captured rows and what a
  screen reader hears are the server's until it answers, and a lost answer keeps
  `GameSync.CommandOutcomeUnknown` and resends nothing.
- *The Back gesture.* `backGestureSquares` picks the squares on the files drawn at the left and
  right that hold a piece that may be dragged, nearest that piece's own player first, as many as
  fit in 200 dp a side; each is excluded with `systemGestureExclusion`. A board that takes no
  input excludes nothing.
- The drop rules in `BoardInteraction` and `OnlineGame` are unchanged.

**Existing test updated.** `PieceDragUiTest.aCancelledDragOrOneLetGoWhereItStartedChangesNothing`
held a piece still past the long press and let it go where it started, expecting no selection.
Under `D113` holding still picks nothing up and a press let go without moving is a tap, which
selects, so its second half now moves away and comes back before letting go; it still expects
nothing to change.

**Verification.**

- JVM: `BackGestureSquaresTest` (5: only edge squares with a movable piece, none when nothing can
  move, the 200 dp limit keeping the player's back rank first, each side counted from its own
  player on a face-to-face board, the edge files following the orientation). The app's unit tests
  ran 956, 0 failures.
- Device, Fire HD 8: the whole instrumented suite ran 147 tests, 0 failures, 3 skipped by their
  own guards. `PieceDragUiTest` (16, 9 new): pickup with no hold and the held piece shown; a press
  moving less than the slop and held past the long press still a tap; a short window still
  picking up by a long press, and its swipe still scrolling; an illegal drop sliding back and
  changing nothing; a promotion prompt keeping the piece on its new square and Cancel sliding it
  back; White's held piece above the finger and Black's below; an online drop waiting faded with
  the game unchanged, then accepted without sliding back; refused and lost, each sliding back;
  newer server state ending the wait. Two runs first lost every test to the Fire's lock screen
  ("No compose hierarchies found"), not to the code; with it dismissed and the screen kept on,
  they passed.
- `.\gradlew.bat build`: green, with `TEST_DATABASE_URL` cleared for the run as before.
- APK: 11,669,153 bytes, +11,384 over `M23.8`.
- Physical, Pixel 7, beta-key build `0.1.20-m23.20-test` (versionCode 34), pass-and-play, with
  gesture navigation: the excluded region read back from the window manager was exactly a1, a2,
  h1 and h2 (White to move), and a7, a8, h7 and h8 after White's move. An inward swipe from the
  empty a3 square at the screen edge went Back, so the gesture was live; the a2 pawn dragged inward
  from the left edge to a4 played 1. a4, and the h7 pawn dragged inward from the right edge to h5
  played 1... h5, each without leaving the game.
- *Device settings,* each recorded first and read back afterwards. Pixel 7: navigation mode 0
  (3-button, the `threebutton` overlay) switched to gesture navigation for the check and back
  to 0 with `threebutton` enabled; stay awake 0, on for the check and back to 0. Fire HD 8: stay
  awake 0, on for the runs and back to 0; its swipe lock screen was dismissed (it has no code).

**Pending owner review, not claimed as passed:** how dragging feels.

- CI: the commit `c281b93`, run 50421700615, green.

### Handover — 2026-12-18

Every task in `M23`'s current order is DONE with green CI. As `D113` asks, the owner has:

- **Builds.** `0.1.21-m23-review` (versionCode 35, beta key, beta server), built from
  `c281b93`, installed on the Pixel 7 (updated in place, still `test1234`) and on the Fire HD 8
  (a fresh install, signed in as `test2345`). The same APK serves both (minSdk 22). Tester
  APKs still wait until the code is merged into `main` (`D109`, amended 2026-12-17).
- **One checklist of everything in `M23` pending owner review:**
  1. *Themes (`M23.6`).* The four stage-(b) presets (Neon Hologram, Stained Glass, Illuminated
     Manuscript, Clockwork Kingdom), which no stop asked the owner about, and against the
     mockup: the large olive branch kept to small laurel at the column feet, and plain or
     gold-edged buttons without engraved gold borders.
  2. *Sound and haptics (`M23.7`).* Hearing each of the seven sounds and feeling each haptic
     pattern.
  3. *Animations (`M23.8`).* How each looks: a move, a capture, castling, en passant,
     promotion, the check pulse, the game-end glow, Undo, takeback and Redo. Interrupting
     one by a tap, a drag, Undo and an opponent's move. On the Fire HD 8 every theme slides at
     about 30 frames a second.
  4. *Dragging (`M23.20`, `M23.21`).* How it feels: picking up with no hold, the held piece's size
     and lift, the target outline under the piece's drawn centre (`M23.21`), sliding back, the
     faded online drop, and the long press kept in
     short windows such as split screen.
  5. *A decision, not a check (`M23.19`).* Whether to schedule the proposed fix for a backup
     made before `M23.19` restoring the sign-in session (a no-backup marker), described in its
     completion note.
- **What follows.** `M23` stays Active until the owner closes it (`D103`). The `M20`–`M23`
  independent evaluation runs once, after the owner brings `codex-autopilot` up to date by
  hand and before `M23` is closed; `docs/INDEPENDENT-EVALUATION.md` and
  `docs/CODEX_EVALUATION_STATE.md` are updated for it first.

---

## M23.21 — Drop target follows the held piece

**Status:** DONE

**Depends on:** `M23.20`.

**Source:** the project owner, 2026-12-18 (`D115`, which amends `D113`'s target rule).
Effort: Small; Compose only, with no server work.

### Objective

A dropped piece lands on the square under the held piece's drawn centre, and that is the
square outlined, so the drop matches what the player sees. `M23.20` drew the piece above the
finger but took the target from the finger, so the outline and the drop were about
three-quarters of a square from the piece.

### Acceptance Criteria

- The drop target and its outline are the square under the held piece's drawn centre: the
  finger plus the lift `M23.20` draws, upward for an upright piece and downward for an
  upside-down one (`D087`). One function, `heldPieceCentre`, gives that centre for drawing,
  the target outline, the release and the slide back.
- A centre off the board has no target and no outline; a release there is an illegal drop,
  and the piece slides back and changes nothing.
- Letting go with the finger over the square the piece came from changes nothing (`D115`).
- Unchanged: `HELD_LIFT`, the held piece's size and popup, legality, `BoardInteraction` and
  `OnlineGame`, the promotion and draw-claim prompts, the online drop waiting for the server,
  the Back gesture, and screen-reader output.
- A slide back starts from where the held piece was drawn, not from the finger.
- Tests: a JVM test of the centre and landing rules, and the instrumented drag tests updated
  and extended for a centre target, an upside-down piece and a centre off the board.
- The documents that describe the finger as the target are updated: `D115` (and `D113`
  amended), `docs/PRODUCT.md`, `AGENTS.md`, the `ChessBoard` KDoc, and this file.

### Completion and handover

No owner-approval stop: the owner's ruling is recorded in `D115`. `M23.21` is DONE when its
automated and device checks pass. Its feel, and the Fire HD 8, are listed for owner review
below.

### Completion Note — 2026-12-18

`M23.21` is DONE (`D115`).

**Built.** In `ChessBoard.kt`. The pickup, the held piece's size and popup, and the lift are
unchanged. The held piece is now drawn by `HeldPiece` at `heldPieceCentre(finger)`; the
pointer handler takes its target and its drop from `landingSquare(finger, origin)`, which is
the square under that centre, `null` off the board, and `null` when the finger is still over
the origin. `squareAt` is the one square lookup. The slide back starts at the held piece's
drawn centre, so it does not jump on release. `DropTargetKey` is a semantic key, for tests
only, set on the outlined square, as `EdgeLabelsKey` already is.

**Changed assertions.** No expected value was changed. In `PieceDragUiTest`, the finger now
aims at `fingerAimedAt(to, upsideDown)` so the drawn centre lands on the destination:
`dragOnBoard` (which gained an `upsideDown` argument), `quickDrag` and
`aPieceIsPickedUpAsSoonAsTheFingerMovesWithNoHold`. The Black drops in
`aLegalDropPlaysTheMoveForEitherPlayerOfAFaceToFaceGame`,
`anIllegalDropReturnsThePieceAndChangesNothing` and
`aShortScreenStillPicksAPieceUpByALongPress` pass `upsideDown = true`, since Black's pieces
are upside down on a face-to-face board (`D087`). Without the aim change those tests would
have dropped one square short.

**New tests.** `DropLandingTest` (JVM, 6): the upright and upside-down centres, a drop
landing under the piece and not the finger, an upside-down drop landing below the finger, a
centre off the board, and the let-go over the origin. `PieceDragUiTest`:
`aDropLandsOnTheSquareUnderThePieceNotUnderTheFinger`,
`anUpsideDownPieceDropsOnTheSquareBelowTheFinger` and
`aPieceLiftedOffTheBoardHasNoTargetAndSlidesBack`. An illegal drop onto a non-legal centre
square is covered by the existing `anIllegalDropReturnsThePieceAndChangesNothing`.

**Verification.**

- `./gradlew :server:test --rerun-tasks` with `TEST_DATABASE_URL` on the project's PostgreSQL 18
  (`docker compose up -d`, port 55432): 754 tests, 0 failures, 0 skipped. The database tests
  ran, not no-op'd.
- `./gradlew build --continue`: BUILD SUCCESSFUL. Its own run was cached (7 s) after the
  `--rerun-tasks` server run above. The counts are: chess-app unit tests 962, 0 failures
  (including `DropLandingTest` 6 and `BackGestureSquaresTest` 5); chess-core 448; chess-ai 20.
  `ktlintCheck` passes.
- `git diff --check`: clean.
- Device, Pixel 7 (Android 17): `PieceDragUiTest`, 19 tests, 0 failures, 0 skipped, including the
  three new ones. This is the automated check only. The run uninstalls the app afterwards, as
  `docs/DEVELOPMENT.md` says, and the Pixel 7 has no ChessGame app installed now.
- Not run on the Fire HD 8 for this task.

**Owner review (pending, not claimed as passed).** How the drop feels on a Pixel 7: a White
pawn dragged up two squares and down again, with the outline on the square under the pawn's
centre; a Black piece on a face-to-face board; and a release over the square the piece came
from, which should change nothing.

---

## M23.22 — Theme preview in Settings

**Status:** DONE

**Depends on:** `M23.6`. It follows `M23.21` in `M23`'s order.

**Source:** the project owner, 2026-12-19: Settings does not show what a theme looks like
in a real game. The owner approved the design after a review and five rounds of mockups.
The design, with its measurements and the mockups' link, is
`docs/superpowers/specs/2026-12-19-theme-preview-design.md`; it is nonbinding detail
(`D062`), and these criteria and `D116` win over it. Effort: Medium; Compose and the
sample position in `chess-app`, with no server work.

**Reopened 2026-12-19** by the project owner after the preview and options were built:
"I want to make marble & basalt the default." The task now includes that. What was built
stays as it is (see *First completion note* below); only *The default theme* and the
documents it names are outstanding.

### Objective

Show a sample game in the chosen theme in Settings, pinned above or beside the theme
options, and make the options compact enough that all six fit beside it in both
orientations. Choosing a theme stays one tap, applied at once, with no Apply button. Make
Marble & Basalt the default theme.

### Acceptance Criteria

#### The preview

- Under "Appearance", a captured-pieces row, the board and the other captured row, drawn
  by `ChessBoard` and `CapturedPiecesRow` in the app's current theme.
- The position is built with `ChessRules` from e2e4 e7e5 g1f3 d7d6 d2d4 c8g4 d4e5 g4f3 d1f3
  d6e5 f1c4 f8b4 (`1.e4 e5 2.Nf3 d6 3.d4 Bg4 4.dxe5 Bxf3 5.Qxf3 dxe5 6.Bc4 Bb4+`), kept as
  coordinates in `chess-app`. White is at the bottom, not face to face. It marks the last
  move with `BoardRendering.lastMoveSquares`, the king in check with
  `BoardRendering.checkedKing`, and the b1 knight selected with its legal destinations, c3
  and d2, from `ChessRules`. The rows come from `CapturedPieces.forGame`, labelled "Black"
  and "White"; White's shows "+0.25". Nothing is typed in.
- The preview takes no tap and no drag (`onSquareClick` is `null`, no drag destinations),
  runs no animation and keeps no squares from the Back gesture.
- A screen reader hears one description for the whole preview, naming the theme, and no
  square or captured row inside it.

#### Layout

- **Portrait:** the Back row; then, pinned, "Settings", "Appearance" and the preview,
  centred with the rows at the board's width, closed by a 1 dp `outlineVariant` line; then,
  scrolling, the theme options and Feedback. The preview takes half the height below the
  Back row; the board is the largest whole number of dp per square that fits, less the
  rows, and no wider than the content. On a stock Pixel 7 (411 × 914 dp) that is 304 dp.
- **Landscape:** two panes below the Back row. Left: Black's row, the board, White's row, at
  the board's width, the board as large as the height allows in whole dp per square. Right,
  scrolling on its own: "Settings", "Appearance", the options and Feedback. On the owner's
  Pixel 7 (969 × 457 dp) the board is 288 dp; on the Fire HD 8 (962 × 553 dp), 384 dp.
- **Large text and small windows:** the board and the choice of panes are decided at font
  scale 1.0 (`D110` rule 6). Portrait stays pinned while the scrolling part can show the
  whole options grid at the actual font scale, and otherwise scrolls as one page with the
  same board. Landscape keeps two panes while the board would be at least 160 dp, and
  otherwise uses portrait's one-page scroll. Above font scale 1.3 the options are one
  column; at 1.3 and below, two.
- These rules are one pure function (such as `SettingsLayout.forWindow`), tested on the JVM.

#### Theme options

- Two columns, 8 dp apart, in `D108`'s order, row by row, in both orientations (one column
  above font scale 1.3). The large grid tiles, the large card list and
  `SettingsSections.GRID_WIDTH` are removed.
- Each option is an outlined card with 12 dp corners in `surface`, at least 48 dp tall:
  the picture, then the name, on one line.
- The picture is the existing 4×2 thumbnail corner seen through a window three squares
  wide, half a square trimmed from each side, both pieces whole, in the option's own
  preset. Its squares are 10 dp in a column under 240 dp wide (30 × 20 dp) and 16 dp
  otherwise (48 × 32 dp).
- The name is `bodyMedium`, one line, never wrapped, ending in "…" if it does not fit. The
  option's semantics carry the whole title.
- No radio circle. The chosen option has a 2 dp `primary` outline and a light `primary`
  tint; the others a 1 dp `outlineVariant` outline. Each option stays selectable with
  `Role.RadioButton`, named by its title alone, in a selectable group.

#### The default theme

- `ThemePreset.DEFAULT` is `MARBLE_BASALT`. An installation with no saved choice uses it,
  whether new or existing: an existing player who never picked a theme changes to it on
  update. A saved choice, Classic included, is kept.
- Until the saved theme is read, and when the read fails, stalls past the splash limit or
  finds a value this build does not know, the app shows Marble & Basalt (replacing Classic in
  `D108`'s 2026-12-17 amendment, rule 7). A slow or failed read still writes nothing.
- Classic itself does not change and stays the first option; `D108`'s order is unchanged.
- Nothing still draws Classic only because a parameter defaults to it in place of the
  app's theme.
- Tests that relied on Classic being the default are updated, and each is named in the
  completion note. They cover a missing, a failed, a stalled and a saved-Classic read.
- Device: on the Pixel 7 and the Fire HD 8, a fresh install opens in Marble & Basalt,
  including the first frame after the splash, and a saved Classic choice survives a
  restart.
- `D116` gains a point amending `D108` (the default, and rule 7's fallback), with a note on
  `D108`'s header. `docs/PRODUCT.md`, the code comments that call Classic the fallback or
  default, and `AGENTS.md` where it says so, are updated.

#### Tests

- JVM: the sample position (the moves legal, both sides' six piece types, captures by both
  sides, White in check, the b1 knight's destinations exactly c3 and d2, "+0.25"), and the
  layout function at the windows above at font scale 1.0, 1.3 and 2.0.
- Compose: the preview's place, its lack of a click action, its one description and its
  empty subtree; the options' order and columns; the chosen option selected with no radio
  circle drawn; every option's full title in its semantics; the options and switches
  reachable in portrait, landscape and at large text; and, where the preview is pinned,
  at least one whole row of options visible without scrolling.
- A pixel check from API 26 that the preview changes with the theme; the Fire HD 8 skips
  it.
- Existing tests whose requirements this task changes are updated, and each change is
  named in the completion note: `SettingsUiTest` scrolls to "Feedback" before checking it;
  `ThemeUiTest.aNarrowPhoneGetsAListAndARoomyScreenAGrid` checks two columns, and one above
  font scale 1.3; `ThemeUiTest.largeTextKeepsEveryThemeNameWholeInBothLayouts` checks that
  names never wrap and that each option's semantics carry its full title, as `D116` allows a
  drawn name to end in "…".
- Device: all six themes on the Pixel 7 and the Fire HD 8, in portrait and landscape, at
  font scale 1.0 and 2.0, including that switching themes is not visibly slow on the Fire.
  The window sizes the design estimates are measured and recorded.
- Verification includes the documented `.\gradlew.bat build` gate and `git diff --check`.

#### Documents

- `D116` in `docs/DECISIONS.md`: it amends `D109`'s Appearance layout ("a two-column
  thumbnail grid on roomy screens and a one-column card list on narrow phones"), records
  that the preview is a picture exempt from the square semantics `D108` and `D110` give
  game boards, allows a theme name to be drawn cut short while its semantics carry the full
  title, and counts `M23.22` as an `M23` task for the tester-APK rule and the `M20`–`M23`
  evaluation.
- `docs/PRODUCT.md`'s Settings section, `AGENTS.md`'s `ui/settings/`, `SettingsScreen`'s
  KDoc, and the design document where the build measures something it estimated.

### Completion and handover

There is no owner-approval stop: the owner approved the design and its mockups on
2026-12-19. `M23.22` is DONE when its automated and device checks pass. How the preview
and the compact options look on the owner's devices is listed as pending owner review,
not claimed as passed.

`M23.22` counts towards "every `M23` task" for the tester-APK rule and the `M20`–`M23`
evaluation (`D116`).

### First completion note — 2026-12-19 (preview and options; reopened the same day)

`M23.22` was marked DONE (`D116`) with the work below, before the default theme was added.

**Built.** In `chess-app`'s `ui/settings/`: `ThemePreviewSample` (the twelve moves replayed
through `ChessRules`, with its marks and captured rows), `SettingsLayout.forWindow` (the
arrangement, board side, columns and picture size), and `SettingsScreen`, which draws the
preview with `ChessBoard` and `CapturedPiecesRow` and the options as compact cards. The large
tiles, the large cards, `RadioButton` and `SettingsSections.GRID_WIDTH` are gone. One point the
criteria did not settle: a wide window too short for two panes scrolls as one page with a board
of half its height but no smaller than 160 dp (`D116`, point 3).

**Changed tests**, each for a requirement this task changed:

- `SettingsUiTest.settingsHasAppearanceThenFeedbackAndNothingUnfinished` scrolls to
  "Feedback" before checking it. The order check is unchanged.
- `ThemeUiTest.aNarrowPhoneGetsAListAndARoomyScreenAGrid` is replaced by
  `theOptionsAreTwoColumnsAtEveryWidthAndOneAboveLargeText`.
- `ThemeUiTest.largeTextKeepsEveryThemeNameWholeInBothLayouts` is replaced by
  `largeTextNeverWrapsAThemeNameAndEveryOptionStillSaysItWhole`: a drawn name may end in "…"
  (`D116`), but never wraps and is read whole.

No other test changed.

**New tests.** JVM: `ThemePreviewSampleTest` (4) and `SettingsLayoutTest` (5).
Instrumented: `ThemePreviewUiTest` (5).

**Verification.**

- `./gradlew build`: BUILD SUCCESSFUL. `git diff --check`: clean.
- Device, Pixel 7 and Fire HD 8: `SettingsUiTest`, `ThemeUiTest`, `ThemePreviewUiTest` and
  `FeedbackSettingsUiTest`, 20 tests on each, 0 failures; the Fire skips the pixel check
  (API 22).
- Device, both: all six themes in portrait and landscape at font scale 1.0 and 2.0, from
  screenshots of a debug build.
- Fire HD 8, switching themes, from a screen recording: each switch, ripple included, settled in
  about 0.3–0.7 s; the second pass through all six showed no pause longer than 40 ms.
- Windows measured (after system bars, Back row included):

  | Device | Window | Board |
  |---|---|---|
  | Pixel 7, portrait | 485 × 970 dp | 368 dp (design estimated 384) |
  | Pixel 7, landscape | 969 × 451 dp | 280 dp (design estimated 288) |
  | Fire HD 8, portrait | 601 × 890 dp | 328 dp (as estimated) |
  | Fire HD 8, landscape | 962 × 529 dp | 360 dp (design estimated 384) |

  The rule is as specified; the two landscape windows and the Pixel's portrait one are shorter
  than assumed.
- Device settings. Changed and restored: Pixel 7 font scale (0.85), rotation (auto on, 0) and
  stay-awake (off); Fire HD 8 font scale (1.0, applied by two reboots, as Android 5 reads it
  only at startup), rotation (auto on, 0) and stay-awake (off). Each was read back after.
  Display size was not touched.
- The test runs removed the `0.1.22-m23-review` build from both devices (a test build will not
  install over a higher version, and the runs uninstall afterwards). Both now have a debug
  build of this change, which points at a local server.

**Owner review (pending, not claimed as passed).** How the preview and the compact options look
on the Pixel 7 and the Fire HD 8, in both orientations and at large text.

### Completion note — 2026-12-19 (the default theme)

`M23.22` is DONE (`D116`, point 7).

**Built.** `ThemePreset.DEFAULT` is `MARBLE_BASALT`, and `ChessGameTheme`'s parameter defaults
to it. `Appearance` already started from the default, so an unread, failed or unknown saved
value shows it too; only comments changed there and in `LaunchSplash`. The system splash
before the first themed frame is unchanged and follows the device's light or dark mode.

**Changed tests**, each because Classic is no longer what an unnamed theme means:

- `ThemePresetTest.classicIsTheDefault` is `marbleAndBasaltIsTheDefault`.
- `AppearanceTest`: a new installation, a failed read and a stalled read expect the default;
  saved and chosen themes use Neon Hologram so they differ from it; `aSavedClassicChoiceIsKept`
  is new.
- `CapturedPiecesUiTest` draws in Classic by name: its light and dark pixel check is of
  Classic's glyphs.
- `GameLayoutUiTest.thePromotionPromptIsWhollyInViewWithTwoPanes` finds each choice by its
  name and its piece by tag, as the default theme draws a picture rather than a glyph.

**Verification.**

- `./gradlew build`: BUILD SUCCESSFUL. `git diff --check`: clean.
- Device, Pixel 7 and Fire HD 8: the whole instrumented suite ran with three failures, all in
  the two files above; after the fixes both files passed on both devices.
- Device, both, signed release `0.1.24-m23-review` (version code 38, beta server): a fresh
  install opens in Marble & Basalt, and a screen recording shows it as the first frame after
  the splash.
- Device, both, debug build: Classic chosen in Settings is still Classic after a force-stop
  and restart. The signed release was then installed again.
- Device settings: only stay-awake was changed, and it was restored to off and read back.

**Owner review (pending, not claimed as passed).** As above for the preview and options, and
now also how the app looks in Marble & Basalt from a fresh install.
