# Pre-moves and Automatic Draws

**Status:** the owner's decisions of 2026-12-29, recorded before the work is scheduled. Nothing here is built. Until a numbered decision in `docs/DECISIONS.md` adopts them, the current rules stay in force. This document is on its own branch and changes no other file, so that it cannot conflict with other work.

## Decided by the owner

### Automatic draws
- Threefold repetition ends the game automatically as a draw.
- The fifty-move rule also ends the game automatically as a draw.
- Neither is to be implemented yet.

Today both must be claimed by the player to move, and the game ends by itself only at five repetitions or seventy-five moves (`D019`). Chess.com's help pages say it ends games automatically at three repetitions and at fifty moves.

### Pre-moves
- A player can queue a move during the opponent's turn. It plays automatically if it is still legal after the opponent's move.
- The server handles pre-moves entirely, so that they are fast and the player can close the app after queueing.
- Losing some ability to undo is an acceptable trade-off.
- When two moves arrive at once, the screen animates them one after the other, not together.

## Recommended design, not yet approved

### Automatic draws
- Remove the claim button and the prompts that offer a claim.
- Checkmate takes precedence when the same move also completes the fifty moves.
- The draw is final: it cannot be undone, and an active series starts its next game as usual.
- The change applies to online games, pass-and-play and games against the computer.
- A game in progress that is already past a limit ends on its next move, if the condition still applies. Saved games are not rewritten.
- Finished games keep their recorded results, including claimed draws.
- Older app versions show the old rule until they are updated. Online, the server decides the result.

### Pre-moves
In the examples, Alex queues a move and Jordan is the opponent.

1. When Jordan moves, the server locks the game and saves Jordan's move as the next version.
2. If the game is over, it discards the pre-move.
3. If the pre-move is not legal in the actual new position, it discards it and waits for Alex.
4. Otherwise it plays the pre-move as the version after that, in the same transaction. Both moves are saved, or neither is.
5. It announces the final version once. Its answer to Jordan already contains both moves.

- **Secrecy:** Jordan must never learn that a move is queued. Queueing must not raise the game's version, which would reveal it and could make Jordan's move out of date.
- **One queued move per game** at first, with no chains. A promotion piece is chosen when queueing.
- **Clearing:** an undo, a redo, a result or leaving the series clears it. A draw offer or an undo request alone does not.
- **Close timing:** if Jordan's move is saved just before Alex's queue request arrives, the server plays Alex's move at once if it is legal.
- **Cancelling** takes the same lock, so a move is either cancelled or played, never both.
- **Undo:** Jordan can no longer take back a move that a pre-move has answered, but can send an undo request. Alex can undo the pre-move until Jordan replies, unless it ended the game.
- **Audit:** it is recorded as Alex's move, marked as a pre-move.
- **Other devices:** queueing does not change the version, so Alex's other devices need a separate private message.

Pre-moves need a database migration, an app update and a numbered decision, partly because `D070` identifies what a player sees by the game's version.

## Related: the reload after a player's own move
Not approved here. Its details are in the `M24.9` entry of the backlog.

- After a move, the app loads the game again, although the server's answer already contains it. The recommended fix is in the app: hold the "game-updated" message until the answer arrives, and reload only if the answer is older, refused, lost or slow.
- Automatic draws do not affect it.
- Server-side pre-moves work with it, because Jordan's answer contains both moves. An exception for messages more than one version ahead was considered and dropped, because it would cause a needless reload here.

## Suggested order
1. Finish `M24`, including the reload fix if CPU use still needs it.
2. Make the draws automatic.
3. Build pre-moves, which then have fewer special cases.

## When this work is scheduled
- Record numbered decisions. They replace the claim rules in `D019` and `D041`, and cover how pre-moves fit `D016`, `D069`, `D070` and `D091`. Check for other decisions about draw claims.
- Update the product rules in `CLAUDE.md` and the documents it lists.
- Then mark this document as adopted, naming those decisions.
