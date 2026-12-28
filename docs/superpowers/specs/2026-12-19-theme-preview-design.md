# Theme preview in Settings — design

**Status:** approved by the owner on 2026-12-19, after a review and five rounds of
mockups. It is built as `M23.22`. This document is nonbinding design detail (`D062`):
`M23.22`'s acceptance criteria in `docs/backlog/M23.md` and the decision written with the work
(`D116`) bind; where they differ from this file, they win.

**Mockups:** the owner's design canvas, "Theme preview in Settings — mockups"
(<https://claude.ai/artifact/LAUp5MzSNKtBepVn4VHFud>, private to the owner). The pages
"Portrait · balanced" (the last row, *Trimmed picture, no radio circles*) and
"Landscape · compact options" (row *b*) show the chosen design. They use the app's own
theme colours, square textures and piece art. Their side-margin frames are simplified
stand-ins, and they show landscape options with radio circles and four-square corners,
which this design replaces (see *Theme options*).

## Intent

From Settings, the player cannot see what a theme will look like in a real game. Each
option shows a 4×2 corner of its board with four pieces. Add a sample game board that
follows the chosen theme, so themes can be judged without leaving Settings.

## Goals and non-goals

- Show all six piece types of both sides, the board, the move marks and the captured
  pieces, as a game draws them.
- Keep choosing a theme as it is: one tap, applied at once, no Apply button (`M23.6`).
- Fit all six themes on screen beside or below the preview, in both orientations.
- Not included: game buttons, move history, previewing a theme without choosing it, a
  preview of the player's own game, sound or haptics, animation.

## What the owner chose

| Question | Choice |
|---|---|
| How to show the preview | A sample board pinned in Settings (approach A), rather than a full-screen preview, a swipe picker or a big board on every card |
| Portrait board size | The preview takes half the screen below the Back row |
| Landscape arrangement | Captured rows above and below the board on the left; the headings, theme options and Feedback on the right |
| Theme options | Compact, two columns, in both orientations |
| Each option's picture | A window three squares wide onto the 4×2 corner: half a square trimmed from each side, both pieces whole |
| Radio circles | None. The chosen theme is shown by its outline and a tint |
| Long names | One line, never wrapped; a name that does not fit ends in "…" and is read in full |

## Design

### What the preview shows

A captured-pieces row, the board, and the other captured row, drawn by the game's own
`ChessBoard` and `CapturedPiecesRow`, so the squares, pieces, marks and rows cannot
drift from a game's. Both take the app's current theme from `LocalChessStyle` and the
colour scheme, as do the frame and backdrop that `ThemedShell` already draws behind
Settings. The preview arranges them itself; it does not use `GameLayout`.

**The position**, built with `ChessRules` from the moves
e2e4 e7e5 g1f3 d7d6 d2d4 c8g4 d4e5 g4f3 d1f3 d6e5 f1c4 f8b4, that is
`1.e4 e5 2.Nf3 d6 3.d4 Bg4 4.dxe5 Bxf3 5.Qxf3 dxe5 6.Bc4 Bb4+`. `chess-core` writes SAN but
does not read it, so the moves are kept as coordinates. Checked against `chess-core` on
2026-12-19:

- every move is legal;
- all six piece types stand on the board for both sides;
- White captured a pawn and a bishop, and Black a knight and a pawn;
- White is to move and in check;
- the b1 knight's only legal moves are c3 and d2, and both block the check.

The board shows White at the bottom, not face to face. It marks the last move (f8–b4)
with `BoardRendering.lastMoveSquares`, White's king in check with
`BoardRendering.checkedKing`, and the b1 knight selected with its two destinations from
`ChessRules`. The rows come from `CapturedPieces.forGame`, labelled "Black" and "White"
as in pass-and-play. White's row shows "+0.25": a bishop is worth 13 quarter points and
a knight 12 (`D104`). Nothing is typed in.

**It is a picture, not a board.** `onSquareClick` is `null`, there are no drag
destinations and no motion, so it takes no tap, no drag and no animation, and keeps no
squares from the Back gesture. A screen reader hears one description for the whole
preview, which names the theme ("Sample game in Marble & Basalt"), instead of 64 squares
and two captured rows. The 64 square descriptions `D108` and `D110` give every game
board are cleared here on purpose; `D116` records that exemption.

### Layout: portrait

Top to bottom:

1. The Back row, as today.
2. Pinned: "Settings", "Appearance", then the preview, centred, with the captured rows
   at the board's width. A 1 dp line in `outlineVariant` closes the pinned part.
3. Scrolling: the theme options, then "Feedback" and the Sound and Haptics switches.

The preview takes half the height below the Back row. The board is the largest whole
number of dp per square that fits in that half, less the two 40 dp rows and their 4 dp
gaps, and is never wider than the content. With the window sizes below:

| Window, portrait | Board | A game's board |
|---|---|---|
| Stock Pixel 7, 411 × 914 dp | 304 dp | 411 dp |
| Owner's Pixel 7, 485 × 1078 dp | 368 dp (estimated 384) | 485 dp |
| Fire HD 8, 601 × 962 dp | 328 dp | 569 dp |

`M23.22` measured the last two. The owner's Pixel 7 has about 61 dp of status bar, not the
24 dp assumed, which leaves 922 dp below the Back row rather than 958; the Fire's window is
as estimated. At font scale 1.0 all six themes fit below the preview on both devices, with
Feedback beneath.

### Layout: landscape

Below the Back row, two panes inside 16 dp padding, 16 dp apart:

- **Left:** Black's captured row, the board, White's captured row, all at the board's
  width. The board is the largest whole number of dp per square in the height left
  after the Back row, the padding and the two rows.
- **Right:** "Settings", "Appearance", the theme options, then "Feedback" and the
  switches. The right pane scrolls on its own; the left does not move.

| Window, landscape | Board | A game's board |
|---|---|---|
| Owner's Pixel 7, 969 × 451 dp | 280 dp (estimated 288) | 451 dp |
| Stock Pixel 7, 3-button, 866 × 383 dp | 208 dp | 383 dp |
| Fire HD 8, 962 × 529 dp | 360 dp (estimated 384) | 529 dp |

The design took 969 × 457 and 962 × 553 from `docs/DECISIONS.md` (`D073`, `D104`); the
windows Settings is given were measured by `M23.22` as 969 × 451 and 962 × 529 (the Fire's
24 dp status bar comes out of the 553). The 866 dp width of a stock Pixel 7 is still an
estimate. Two panes apply
whenever the window is wider than it is tall, subject to *Large text and small windows*.

### Theme options

The same in both orientations, always two columns, 8 dp apart, in `D108`'s order
(Classic, Neon Hologram, Stained Glass, Illuminated Manuscript, Marble & Basalt,
Clockwork Kingdom), filled row by row.

- **One option** is an outlined card, 12 dp corners, in `surface`, at least 48 dp tall,
  with 8 dp top and bottom and 10 dp side padding. Inside, on one line: the picture,
  8 dp, then the theme's name.
- **The picture** is the existing thumbnail's 4×2 corner seen through a window three
  squares wide: half a square is trimmed from each side, and the two pieces in the middle
  columns stay whole. Its squares are 10 dp in a column under 240 dp wide (30 × 20 dp),
  and 16 dp otherwise (48 × 32 dp). On the three windows above, that is 30 × 20 on the
  portrait phones and 48 × 32 on the Fire and in every landscape window. It is still drawn
  in its own preset's squares and pieces, whatever the app's theme is.
- **The name** is `bodyMedium`, one line, never wrapped. If it does not fit, it ends in
  "…". The option's semantics still name the whole title, so a screen reader reads it in
  full.
- **No radio circle.** The chosen option has a 2 dp outline in `primary` and a tint of
  `primary` at about 16% over its `surface`; the others have a 1 dp outline in
  `outlineVariant`. The outline's width differs as well as its colour. Each option keeps
  its semantics: selectable, `Role.RadioButton`, named by its title alone, in a
  selectable group.

On a stock Pixel 7 in portrait each column is about 185 dp, which leaves about 128 dp for
a name: "Illuminated Manuscript" then shows as "Illuminated Manus…", and the other five
names fit. On the owner's Pixel 7, the Fire HD 8 and in landscape every name fits.

The two-column grid of large thumbnail tiles and the one-column list of large cards are
removed. The 560 dp grid width (`SettingsSections.GRID_WIDTH`) goes with them.

### Large text and small windows

Proposed here and confirmed by `M23.22`'s device checks, following `D110` rule 6:

1. **The board and the panes are decided at font scale 1.0.** Large text never makes the
   board smaller or changes portrait into two panes or back.
2. **Portrait stays pinned while the scrolling part can show the whole options grid** at
   the actual font scale. Otherwise the whole screen scrolls as one page, the preview first
   at the same board size.
3. **Landscape keeps two panes while the board would be at least 160 dp.** Below that, as
   in a short split-screen window, it uses portrait's one-page scroll.
4. **Above font scale 1.3 the options are one column**, so names stay readable rather
   than mostly cut off. At 1.3 and below they are two columns.

These rules live in one pure function, for example
`SettingsLayout.forWindow(width, height, fontScale)`, tested on the JVM at the windows
above, as `GameLayoutSpec.forWindow` is.

### What the preview still does not show

These are known and accepted:

- The preview board is smaller than a game's: in portrait about 70–80% of the game's
  square size on phones and about 58% on the Fire.
- At these sizes some boards draw the small piece pictures. A picture is drawn from its
  64-pixel `_small` version below 72 pixels per square (`ChessBoard`). The Fire HD 8's
  preview squares are 41 dp in portrait, about 55 pixels, and 45 dp in landscape, about 60,
  so they use the small pictures, while
  its game board uses the large ones.
- On a narrow phone a game's board reaches into the side margins and the frame stops at
  its edges (`D108`, amended); the preview stays inside the 16 dp padding, so the frame
  runs beside it.
- No square shows a capture ring: White has no legal capture in the position.
- The face-to-face board of pass-and-play (`D087`) is not shown.

## Testing

- **JVM:** the sample position (every move legal, both sides' six piece types, captures
  by both sides, White in check, the b1 knight's destinations exactly c3 and d2, White's
  "+0.25"), built in `chess-app` and not in `chess-core`. `SettingsLayout.forWindow`: the
  board sizes and the pinned, two-pane and one-page choices at the windows above, at font
  scale 1.0, 1.3 and 2.0, and the column count and picture size of the options.
- **Compose:**
  - the preview is under "Appearance", offers no click action, has one description that
    names the theme, and has no square or captured-row nodes beneath it;
  - all six options are in `D108`'s order, row by row in two columns, at 1.0;
  - the chosen option is selected and the others not, with no radio circle drawn;
  - every option's semantics carry its full title, also when the drawn name is cut short;
  - the options and switches can be reached in portrait, landscape and at large text;
  - the scrolling part shows at least one whole row of options without scrolling where
    the preview is pinned, so "reachable" is not proved by a scroll that shows nothing.
- **Pixel check, API 26 and up** (the Fire HD 8 skips it, as `CapturedPiecesUiTest` does):
  the preview's pixels change when the theme changes.
- **Existing tests that change:**
  - `SettingsUiTest` expects "Feedback" to be visible on opening; it scrolls to it first.
    The order it checks stays required.
  - `ThemeUiTest.aNarrowPhoneGetsAListAndARoomyScreenAGrid` becomes a test of two columns
    at every width and one column above font scale 1.3.
  - `ThemeUiTest.largeTextKeepsEveryThemeNameWholeInBothLayouts` required that no name
    is ever cut short. `D116` replaces that requirement: the test checks instead that
    names never wrap and that each option's semantics carry its full title.
- **Devices:** all six themes on the Pixel 7 and the Fire HD 8, both orientations, at
  font scale 1.0 and 2.0, including that switching themes is not visibly slow on the
  Fire.
- `.\gradlew.bat build` and `git diff --check`.

## Left to the builder

Where the sample position and `SettingsLayout` live, the exact wording of the preview's
description, and the exact tint. As built: both in `chess-app`'s `ui/settings/`, "Sample game
in <theme>", and a 16% `primary` tint. A wide window too short for two panes shows its one
page with a board of at least 160 dp, since half of so short a window would be a speck
(`D116`).

## Documents to update with the work

- `docs/DECISIONS.md`: `D116`, amending `D109`'s "two-column thumbnail grid on roomy
  screens and a one-column card list on narrow phones", recording the preview's
  exemption from the square semantics of `D108` and `D110`, allowing a theme name to be
  cut short with its full title in its semantics, and counting `M23.22` as an `M23` task.
- `docs/PRODUCT.md`: Settings' Appearance section has the preview and the compact
  two-column options.
- `AGENTS.md`: `ui/settings/`.
- `SettingsScreen`'s KDoc.
- `docs/backlog/M23.md` (archived since): `M23.22`'s completion note.
