@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.db

import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.MoveRecord
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.exposed.v1.core.JoinType
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.vendors.ForUpdateOption
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * A game as the database holds it: the rules state plus the bookkeeping that is not part
 * of chess.
 */
data class StoredGame(
    val id: Uuid,
    val seriesId: Uuid,
    val sequenceNumber: Int,
    /** Who took each seat, in seat order ([ChessSeats]). */
    val participants: List<Participant>,
    val version: Long,
    val game: ChessGame,
    /** When the game was finalized, and `null` while it is still running. */
    val endedAt: OffsetDateTime? = null,
    /** The pending undo request and the last answer (`D091`). */
    val undo: UndoRecord = UndoRecord(),
    /** The last accepted change, or `null` before the first or for one made before `V12`. */
    val lastChange: LastChange? = null,
    /**
     * Whether an ordinary move has ever been accepted in this game (`D095`). Undo and Redo never
     * clear it, so a game whose moves were all undone has still started.
     */
    val hasStarted: Boolean = false,
    /** The pending draw offer and whether a decline blocks a new one (`D097`). */
    val draw: DrawRecord = DrawRecord(),
    /**
     * The version the last gameplay change produced: a move, Undo, Redo, accepted request, claim,
     * resignation or agreed draw. Request-only changes leave it, so an answer sent from any
     * version from here on still answers this position (`D097`).
     */
    val playVersion: Long = 0,
) {
    val whiteUserId: Uuid
        get() = requireNotNull(participants[ChessSeats.WHITE].userId) { "Chess is played by people" }

    val blackUserId: Uuid
        get() = requireNotNull(participants[ChessSeats.BLACK].userId) { "Chess is played by people" }

    val isComplete: Boolean
        get() = game.isOver

    /** The other player in this game. */
    fun opponentOf(userId: Uuid): Uuid = if (userId == whiteUserId) blackUserId else whiteUserId
}

/** What a player is shown beside a game: who plays it, and whether its series goes on. */
data class GameSurroundings(
    /** The people in the game. Only who they are and what they are called is always filled in. */
    val players: List<StoredUser>,
    val seriesActive: Boolean,
)

/** A game and its [surroundings], read together. */
data class GameInSurroundings(
    val game: StoredGame,
    val surroundings: GameSurroundings,
)

/** A game locked for a command, and whether its series goes on. */
data class LockedGame(
    val game: StoredGame,
    val seriesActive: Boolean,
)

/** One recorded audit event (`ARCHITECTURE.md` §9). */
data class StoredGameEvent(
    val type: String,
    val payload: JsonObject,
    /** The player whose request caused the event, or `null` when no player did (`D078`). */
    val actorId: Uuid? = null,
    /** The series the event belongs to, or `null` for one that belongs to none. */
    val seriesId: Uuid? = null,
)

/** One `game_events` row as the repositories read it back. */
internal fun toStoredGameEvent(row: ResultRow): StoredGameEvent =
    StoredGameEvent(
        type = row[GameEventsTable.type],
        payload = row[GameEventsTable.payload],
        actorId = row[GameEventsTable.actorId],
        seriesId = row[GameEventsTable.seriesId],
    )

/** Raised when a game has moved on since the caller read it (`D021`). */
class StaleGameVersionException(
    val gameId: Uuid,
    val expectedVersion: Long,
    val actualVersion: Long,
) : RuntimeException("Game $gameId is at version $actualVersion, not $expectedVersion")

/**
 * Reading and writing canonical game state.
 *
 * Every call runs in one transaction, so a game and its move history are always saved or
 * discarded together — a half-written game is never visible to another request. The
 * version guard implements `D021`: a write only lands on the version the caller read.
 */
class GameRepository(
    private val database: Database,
) {
    /**
     * Inserts [game] as game [sequenceNumber] of [seriesId], seating [participants] in that
     * order, and returns its id. The row and its seats are one transaction.
     */
    fun create(
        seriesId: Uuid,
        sequenceNumber: Int,
        participants: List<Participant>,
        game: ChessGame,
    ): Uuid =
        transaction(database) {
            val id = Uuid.random()
            val now = Instant.now().atOffset(ZoneOffset.UTC)

            GamesTable.insert { row ->
                row[GamesTable.id] = id
                row[GamesTable.seriesId] = seriesId
                row[GamesTable.sequenceNumber] = sequenceNumber
                row[GamesTable.status] = statusOf(game)
                row[GamesTable.version] = 0
                row[GamesTable.sideToMove] = game.sideToMove.name
                row[GamesTable.state] = GameStateDocument.of(game.state)
                row[GamesTable.result] = game.result?.outcome?.name
                row[GamesTable.terminationReason] = game.result?.reason?.name
                row[GamesTable.createdAt] = now
                row[GamesTable.updatedAt] = now
                row[GamesTable.endedAt] = if (game.isOver) now else null
                row[GamesTable.redoPath] = game.redoPath.map(UndoneOperationDocument::of)
                row[GamesTable.hasStarted] = game.history.isNotEmpty() || game.redoPath.isNotEmpty()
                row[GamesTable.drawOfferedBy] = null
                row[GamesTable.drawOfferBlocked] = false
                row[GamesTable.playVersion] = 0
            }

            participants.forEachIndexed { seat, participant ->
                GameParticipantsTable.insert { row ->
                    row[GameParticipantsTable.gameId] = id
                    row[GameParticipantsTable.seatIndex] = seat
                    row[GameParticipantsTable.kind] = participant.kind.name
                    row[GameParticipantsTable.userId] = participant.userId
                    row[GameParticipantsTable.nonUserParticipantId] = participant.ref.takeIf { participant.userId == null }
                }
            }

            insertHistory(id, game.history, firstPly = 1)
            id
        }

    /** Inserts [game] seating these users in this order: every chess game. */
    @JvmName("createForUsers")
    fun create(
        seriesId: Uuid,
        sequenceNumber: Int,
        users: List<Uuid>,
        game: ChessGame,
    ): Uuid = create(seriesId, sequenceNumber, users.map(Participant::user), game)

    /**
     * The game with [id], or `null` when there is none.
     *
     * A game lives across two tables — the row and its move history — and READ COMMITTED
     * gives every statement its own snapshot, while a competing [save] commits both
     * together. Reading them one after the other can therefore take the row from before
     * that commit and the history from after it, and return a [StoredGame] that no
     * committed state ever matched: the old version and the old position, carrying the
     * move that has just been played (`M10-01`). `GET /games/{gameId}` is this read, and
     * `M10.2` promises a stale client can refresh from it — so a hybrid is exactly what it
     * must never answer with.
     *
     * So the read checks itself instead of taking a lock. Every accepted mutation
     * increments the version (`D021`), and versions only ever go up. The statement that reads
     * the history reads the version again with it, in one snapshot: the same version as the row
     * means the pair belongs together, and another means a [save] landed in between, so the read
     * is simply taken again — against the state that save left, so a refresh returns the newer
     * coherent state rather than the older one.
     *
     * Only a read that loses that race [COHERENT_READ_ATTEMPTS] times in a row locks the row and
     * reads under the lock, which cannot be torn because a save has to wait for it. That
     * needs a commit inside every attempt, so ordinary display reads take no lock at all
     * and the fallback is what makes the loop terminate rather than something it is
     * expected to reach.
     */
    fun load(id: Uuid): StoredGame? = loadInSurroundings(id)?.game

    /** [load], with who plays the game and whether its series goes on, in the same round trips. */
    fun loadInSurroundings(id: Uuid): GameInSurroundings? {
        repeat(COHERENT_READ_ATTEMPTS) {
            when (val attempt = transaction(database) { readIfCoherent(id) }) {
                is ReadAttempt.Settled -> return attempt.found
                ReadAttempt.Torn -> Unit
            }
        }

        return transaction(database) {
            loadForUpdate(id)?.let {
                val attempt = readIfCoherent(id)
                check(attempt is ReadAttempt.Settled) { "Game $id changed while its row was locked" }
                attempt.found
            }
        }
    }

    /** Who plays [game] and whether its series goes on, now, for an answer that has the game already. */
    fun surroundingsOf(game: StoredGame): GameSurroundings =
        transaction(database) {
            val rows =
                GameSeriesTable
                    .join(UsersTable, JoinType.INNER, additionalConstraint = { UsersTable.id inList game.participants.userIds })
                    .select(UsersTable.columns + GameSeriesTable.status)
                    .where { GameSeriesTable.id eq game.seriesId }
                    .toList()

            GameSurroundings(
                players = rows.map(::toStoredUser),
                seriesActive = rows.firstOrNull()?.get(GameSeriesTable.status) == ACTIVE_SERIES,
            )
        }

    /**
     * The game with [id], with its row locked until the surrounding transaction ends.
     *
     * What a mutating command must read from. A game is stored across two tables — the row
     * and its move history — and READ COMMITTED gives every statement its own snapshot,
     * while a competing `save` commits both together. An unlocked read interleaved with
     * that commit can therefore take the row from before it and the history from after it,
     * producing a [StoredGame] whose `version` is the old one — so it passes the version
     * check — carrying the winner's moves. The command then decides from a position that
     * never existed and refuses on a *rule* (`NothingToUndo`, `IllegalMove`) rather than on
     * its version, which is the contract `D021` actually makes (`M16.7`).
     *
     * The lock makes the loser wait rather than read something torn: it sees the winner's
     * committed version, and the version check refuses it properly. Reads that only display
     * a game keep using [load] and take no lock.
     */
    fun loadForUpdate(id: Uuid): StoredGame? =
        transaction(database) {
            GamesTable
                .selectAll()
                .where { GamesTable.id eq id }
                .forUpdate(ForUpdateOption.ForUpdate)
                .singleOrNull()
                ?.let { row -> storedGameOf(row, participantsOfGames(listOf(id))[id].orEmpty(), readHistory(id)) }
        }

    /**
     * [loadForUpdate], and whether the game's series goes on, in the same statement. It locks the
     * game's row and not the series', for a command that cannot end the game.
     *
     * The status can be trusted **for a game that is still running, and only then**. While this
     * waits for the row, a Leave may commit, and PostgreSQL then reads the row again but not the
     * series, whose old status would still say active. That Leave also finished or deleted the game
     * (`D095`), so the command is refused, and a refusal reads the series again ([surroundingsOf]).
     * Once this holds the row, no Leave can finish until the command has.
     */
    fun loadForUpdateInSeries(id: Uuid): LockedGame? =
        transaction(database) {
            GamesTable
                .join(GameSeriesTable, JoinType.INNER, onColumn = GamesTable.seriesId, otherColumn = GameSeriesTable.id)
                .select(GamesTable.columns + GameSeriesTable.status)
                .where { GamesTable.id eq id }
                .forUpdate(ForUpdateOption.PostgreSQL.ForUpdate(null, GamesTable))
                .singleOrNull()
                ?.let { row ->
                    LockedGame(
                        game = storedGameOf(row, participantsOfGames(listOf(id))[id].orEmpty(), readHistory(id)),
                        seriesActive = row[GameSeriesTable.status] == ACTIVE_SERIES,
                    )
                }
        }

    /**
     * Deletes [id], with its seats, moves and audit events, for a game left before any move was
     * accepted (`D095`). The series must no longer point at it.
     */
    fun delete(id: Uuid) {
        transaction(database) {
            GamesTable.deleteWhere { GamesTable.id eq id }
        }
    }

    /** What one unlocked [load] attempt came to. */
    private sealed interface ReadAttempt {
        /** The row and its history belong to the same committed state — including "no game". */
        data class Settled(
            val found: GameInSurroundings?,
        ) : ReadAttempt

        /** A save committed while the two were being read, so they may not belong together. */
        data object Torn : ReadAttempt
    }

    /**
     * One unlocked read in two statements, reported as [ReadAttempt.Torn] when it cannot vouch for
     * itself. Must be called inside a transaction.
     *
     * The first reads the row with everything written beside it that cannot tear: the seats, which
     * never change, and the players and the series, which the version says nothing about. The
     * second reads the history together with the version it belongs to. That is the whole check: it
     * is the same counter the guarded write moves ([save]).
     */
    private fun readIfCoherent(id: Uuid): ReadAttempt {
        val seats =
            GamesTable
                .join(GameSeriesTable, JoinType.INNER, onColumn = GamesTable.seriesId, otherColumn = GameSeriesTable.id)
                .join(GameParticipantsTable, JoinType.LEFT, onColumn = GamesTable.id, otherColumn = GameParticipantsTable.gameId)
                .join(UsersTable, JoinType.LEFT, onColumn = GameParticipantsTable.userId, otherColumn = UsersTable.id)
                .select(GamesTable.columns + GameSeriesTable.status + GameParticipantsTable.columns + UsersTable.columns)
                .where { GamesTable.id eq id }
                .orderBy(GameParticipantsTable.seatIndex to SortOrder.ASC)
                .toList()
        val row = seats.firstOrNull() ?: return ReadAttempt.Settled(null)

        val moves =
            MovesTable
                .join(GamesTable, JoinType.RIGHT, onColumn = MovesTable.gameId, otherColumn = GamesTable.id)
                .select(MovesTable.columns + GamesTable.version)
                .where { GamesTable.id eq id }
                .orderBy(MovesTable.ply to SortOrder.ASC)
                .toList()
        if (moves.firstOrNull()?.get(GamesTable.version) != row[GamesTable.version]) return ReadAttempt.Torn

        return ReadAttempt.Settled(
            GameInSurroundings(
                game =
                    storedGameOf(
                        row,
                        participants = seats.filter { it.getOrNull(GameParticipantsTable.gameId) != null }.map(::toParticipant),
                        // A game with no moves still has its one row, with no move in it.
                        history = moves.filter { it.getOrNull(MovesTable.id) != null }.map(::toMoveRecord),
                    ),
                surroundings =
                    GameSurroundings(
                        players = seats.filter { it.getOrNull(UsersTable.id) != null }.map(::toStoredUser),
                        seriesActive = row[GameSeriesTable.status] == ACTIVE_SERIES,
                    ),
            ),
        )
    }

    /** The row, and the seats and history stored beside it, as one game. */
    private fun storedGameOf(
        row: ResultRow,
        participants: List<Participant>,
        history: List<MoveRecord>,
    ): StoredGame =
        StoredGame(
            id = row[GamesTable.id],
            seriesId = row[GamesTable.seriesId],
            sequenceNumber = row[GamesTable.sequenceNumber],
            participants = participants,
            version = row[GamesTable.version],
            game =
                ChessGame(
                    state = row[GamesTable.state].toGameState(),
                    history = history,
                    redoPath = row[GamesTable.redoPath].map(UndoneOperationDocument::toUndoneOperation),
                ),
            endedAt = row[GamesTable.endedAt],
            undo = undoRecordOf(row),
            lastChange = lastChangeOf(row),
            hasStarted = row[GamesTable.hasStarted],
            draw =
                DrawRecord(
                    offeredBy = row[GamesTable.drawOfferedBy],
                    blocked = row[GamesTable.drawOfferBlocked],
                    offeredAt = row[GamesTable.drawOfferedVersion],
                ),
            playVersion = row[GamesTable.playVersion],
        )

    private fun undoRecordOf(row: ResultRow): UndoRecord =
        UndoRecord(
            pendingFrom = row[GamesTable.undoRequestedBy],
            pendingSince = row[GamesTable.undoRequestedVersion],
            answer =
                row[GamesTable.undoAnswer]?.let { kind ->
                    UndoAnswer(
                        kind = UndoAnswerKind.valueOf(kind),
                        requester = requireNotNull(row[GamesTable.undoAnswerRequester]),
                        requesterMove = parseStoredMove(requireNotNull(row[GamesTable.undoAnswerRequesterMove])),
                        replyMove = parseStoredMove(requireNotNull(row[GamesTable.undoAnswerReplyMove])),
                    )
                },
        )

    private fun lastChangeOf(row: ResultRow): LastChange? =
        row[GamesTable.lastChangeKind]?.let { kind ->
            LastChange(
                kind = ChangeKind.valueOf(kind),
                actor = requireNotNull(row[GamesTable.lastChangeActor]),
                appliedTo = requireNotNull(row[GamesTable.lastChangeVersion]),
                undoneMove = row[GamesTable.lastChangeMove]?.let(::parseStoredMove),
            )
        }

    /**
     * Turns [stored] into [game], moving the version on by one, and returns it as it is now stored:
     * what a fresh [load] would return, without reading it back.
     *
     * [stored] is the game as the command read it, under the row's lock ([loadForUpdate]). If the
     * row no longer has its version, another command got there first and this one is stale. The
     * whole write — game row, move history, audit event — is one transaction.
     *
     * The guarded `update ... where version = stored.version` is what actually settles a
     * race, not the read before it: two commands can both read the same version, and only
     * the one whose update matches a row may go on to change the history (`D021`).
     *
     * Only the moves that differ between the two histories are written ([changeHistory]).
     *
     * A write that ends the game also finalizes it, in the same transaction: the result,
     * the termination reason, `ended_at`, and one `GameEnded` audit event are committed
     * with the move that caused them, or none of them are. Finalization happens exactly
     * once because only one write can move the row off the version it was read at, and
     * only the write that finds a running game and leaves a finished one finalizes it.
     *
     * Both events name [actor], the player whose command this write is, and the game's
     * series (`D078`).
     *
     * [undo] replaces the game's undo request and last answer (`D091`). Its default, nothing
     * pending and no answer, is what every command but the undo-request ones writes, which is
     * how any other accepted change clears them in its own transaction. [change] is recorded
     * as the game's [LastChange], applied to [stored]'s version; without one, none is kept.
     * [crossing] marks the audit event as completing a request and an undo that crossed, and
     * [auditDetail] adds fields of the command's own to its audit event's payload.
     *
     * The game's Redo path (`D092`) is written with its state and history, in the same
     * statement, so a committed game never has a path that disagrees with its position.
     *
     * A [ChangeKind.MOVE] marks the game started (`D095`), in the same statement; nothing
     * unmarks it.
     *
     * [draw] says whether this is a request-only change (`D097`). With one — an undo request or
     * its decline, a draw offer or its decline — [draw] and [undo] are written as given and
     * the game's [StoredGame.playVersion] stays. Without one the write is a gameplay change:
     * the pending draw offer goes with the pending undo request, the version becomes the play
     * version, and an ordinary move lifts a decline's block on new offers.
     */
    fun save(
        stored: StoredGame,
        game: ChessGame,
        auditEvent: String? = null,
        actor: Uuid? = null,
        change: ChangeKind? = null,
        undo: UndoRecord = UndoRecord(),
        undoneMove: Move? = null,
        crossing: Boolean = false,
        auditDetail: JsonObject? = null,
        draw: DrawRecord? = null,
    ): StoredGame =
        transaction(database) {
            val id = stored.id
            val now = storedNow()
            val saved = next(stored, game, now, actor, change, undo, undoneMove, draw)

            // A game that was already finished keeps the moment it ended; this write is
            // what ends it only if it found the game still running.
            val finalizing = game.isOver && stored.endedAt == null

            val updated =
                GamesTable.update({ (GamesTable.id eq id) and (GamesTable.version eq stored.version) }) { row ->
                    gameValues(saved, now).writeTo(row)
                }

            if (updated == 0) {
                // Another command committed between the read and the update, so this one
                // never held the version it claimed and must not touch the history.
                throw StaleGameVersionException(id, stored.version, currentVersion(id))
            }

            changeHistory(id, from = stored.game.history, to = game.history)

            auditEvent?.let { type ->
                recordEvent(
                    id,
                    stored.seriesId,
                    actor,
                    type,
                    now,
                    buildJsonObject {
                        put("version", saved.version)
                        if (crossing) put("crossing", true)
                        auditDetail?.forEach { (key, value) -> put(key, value) }
                    },
                )
            }

            if (finalizing) {
                recordEvent(
                    gameId = id,
                    seriesId = stored.seriesId,
                    actor = actor,
                    type = GAME_ENDED,
                    at = now,
                    payload =
                        buildJsonObject {
                            put("version", saved.version)
                            put("result", game.result?.outcome?.name)
                            put("terminationReason", game.result?.reason?.name)
                        },
                )
            }

            saved
        }

    /**
     * [save] for the ordinary move that made [game] from [stored] and did not end it, which is nearly
     * every command there is. It leaves the same rows as [save] with [ChangeKind.MOVE] and a record of
     * [actor]'s action beside it, but in one statement ([writeMove]), and so in one trip to the
     * database instead of four (`M24.9`).
     *
     * If the game has moved on from [stored], nothing at all is written.
     */
    fun saveMove(
        stored: StoredGame,
        game: ChessGame,
        auditEvent: String,
        actor: Uuid,
    ): StoredGame =
        transaction(database) {
            require(!game.isOver) { "A move that ends the game also settles it" }
            val before = stored.game.history
            check(game.history.size == before.size + 1 && game.history.subList(0, before.size) == before) {
                "The new history of game ${stored.id} is not its stored one and a move"
            }

            val now = storedNow()
            val saved = next(stored, game, now, actor, ChangeKind.MOVE)
            val written =
                writeMove(
                    gameId = stored.id,
                    expectedVersion = stored.version,
                    game = gameValues(saved, now),
                    move = moveValues(stored.id, ply = game.history.size, game.history.last(), now),
                    event =
                        eventValues(
                            stored.id,
                            stored.seriesId,
                            actor,
                            auditEvent,
                            buildJsonObject { put("version", saved.version) },
                            now,
                        ),
                    actor = actor,
                    actedAt = now,
                )
            if (!written) throw StaleGameVersionException(stored.id, stored.version, currentVersion(stored.id))

            saved
        }

    /** [stored] once [change] has turned it into [game], as it will be stored. See [save]. */
    private fun next(
        stored: StoredGame,
        game: ChessGame,
        now: OffsetDateTime,
        actor: Uuid?,
        change: ChangeKind?,
        undo: UndoRecord = UndoRecord(),
        undoneMove: Move? = null,
        draw: DrawRecord? = null,
    ): StoredGame {
        require(undo.pendingFrom == null || !game.isOver) { "A finished game has no undo request pending" }
        require(game.redoPath.isEmpty() || !game.isOver) { "A finished game offers no Redo" }
        require(draw?.offeredBy == null || !game.isOver) { "A finished game has no draw offer pending" }
        val version = stored.version + 1

        return stored.copy(
            version = version,
            game = game,
            endedAt = if (game.isOver) stored.endedAt ?: now else null,
            undo = undo,
            lastChange = change?.let { LastChange(it, requireNotNull(actor) { "A change has an actor" }, stored.version, undoneMove) },
            hasStarted = stored.hasStarted || change == ChangeKind.MOVE,
            draw = draw ?: DrawRecord(blocked = stored.draw.blocked && change != ChangeKind.MOVE),
            // Without a draw record this is a gameplay change, and not only a request.
            playVersion = if (draw != null) stored.playVersion else version,
        )
    }

    /** What a save writes to [saved]'s own row. */
    private fun gameValues(
        saved: StoredGame,
        now: OffsetDateTime,
    ): RowValues =
        RowValues {
            val game = saved.game
            val undo = saved.undo
            val lastChange = saved.lastChange

            this[GamesTable.status] = statusOf(game)
            this[GamesTable.version] = saved.version
            this[GamesTable.sideToMove] = game.sideToMove.name
            this[GamesTable.state] = GameStateDocument.of(game.state)
            this[GamesTable.result] = game.result?.outcome?.name
            this[GamesTable.terminationReason] = game.result?.reason?.name
            this[GamesTable.updatedAt] = now
            this[GamesTable.endedAt] = saved.endedAt
            this[GamesTable.undoRequestedBy] = undo.pendingFrom
            this[GamesTable.undoAnswer] = undo.answer?.kind?.name
            this[GamesTable.undoAnswerRequester] = undo.answer?.requester
            this[GamesTable.undoAnswerRequesterMove] = undo.answer?.requesterMove?.let(::storedMove)
            this[GamesTable.undoAnswerReplyMove] = undo.answer?.replyMove?.let(::storedMove)
            this[GamesTable.lastChangeKind] = lastChange?.kind?.name
            this[GamesTable.lastChangeActor] = lastChange?.actor
            this[GamesTable.lastChangeVersion] = lastChange?.appliedTo
            this[GamesTable.lastChangeMove] = lastChange?.undoneMove?.let(::storedMove)
            this[GamesTable.redoPath] = game.redoPath.map(UndoneOperationDocument::of)
            this[GamesTable.hasStarted] = saved.hasStarted
            this[GamesTable.drawOfferedBy] = saved.draw.offeredBy
            this[GamesTable.drawOfferedVersion] = saved.draw.offeredAt
            this[GamesTable.undoRequestedVersion] = undo.pendingSince
            this[GamesTable.drawOfferBlocked] = saved.draw.blocked
            this[GamesTable.playVersion] = saved.playVersion
        }

    /** The row of the move [record], played as [ply]. */
    private fun moveValues(
        gameId: Uuid,
        ply: Int,
        record: MoveRecord,
        now: OffsetDateTime,
    ): RowValues =
        RowValues {
            this[MovesTable.id] = Uuid.random()
            this[MovesTable.gameId] = gameId
            this[MovesTable.ply] = ply
            this[MovesTable.side] = record.positionBefore.sideToMove.name
            this[MovesTable.fromSquare] = record.move.from.name
            this[MovesTable.toSquare] = record.move.to.name
            this[MovesTable.promotion] = record.move.promotion?.name
            this[MovesTable.positionBefore] = GameStateDocument.of(record.positionBefore)
            this[MovesTable.createdAt] = now
        }

    /** The row of one audit event. Append-only: nothing ever updates or deletes these rows. */
    private fun eventValues(
        gameId: Uuid,
        seriesId: Uuid,
        actor: Uuid?,
        type: String,
        payload: JsonObject,
        at: OffsetDateTime,
    ): RowValues =
        RowValues {
            this[GameEventsTable.gameId] = gameId
            this[GameEventsTable.seriesId] = seriesId
            this[GameEventsTable.actorId] = actor
            this[GameEventsTable.type] = type
            this[GameEventsTable.payload] = payload
            this[GameEventsTable.createdAt] = at
        }

    /** Every game of [seriesId], in the order they were played. */
    fun inSeries(seriesId: Uuid): List<StoredGame> =
        transaction(database) {
            GamesTable
                .selectAll()
                .where { GamesTable.seriesId eq seriesId }
                .orderBy(GamesTable.sequenceNumber to SortOrder.ASC)
                .map { row -> row[GamesTable.id] }
                .mapNotNull(::load)
        }

    /** The audit event types recorded against [gameId], oldest first. */
    fun auditTrail(gameId: Uuid): List<String> = auditEvents(gameId).map { it.type }

    /** The audit events recorded against [gameId], oldest first. */
    fun auditEvents(gameId: Uuid): List<StoredGameEvent> =
        transaction(database) {
            GameEventsTable
                .selectAll()
                .where { GameEventsTable.gameId eq gameId }
                .orderBy(GameEventsTable.id to SortOrder.ASC)
                .map(::toStoredGameEvent)
        }

    /** Appends one audit event. */
    private fun recordEvent(
        gameId: Uuid,
        seriesId: Uuid,
        actor: Uuid?,
        type: String,
        at: OffsetDateTime,
        payload: JsonObject,
    ) {
        GameEventsTable.insert { row -> eventValues(gameId, seriesId, actor, type, payload, at).writeTo(row) }
    }

    /** The version the row holds right now, for reporting a lost race. */
    private fun currentVersion(id: Uuid): Long =
        GamesTable
            .selectAll()
            .where { GamesTable.id eq id }
            .singleOrNull()
            ?.get(GamesTable.version)
            ?: -1L

    private fun statusOf(game: ChessGame): String = if (game.isOver) COMPLETE_GAME else IN_PROGRESS_GAME

    companion object {
        /** The `games.status` of a game that has not finished. */
        const val IN_PROGRESS_GAME: String = "IN_PROGRESS"

        /** The `games.status` of a game that has finished, however it ended. */
        const val COMPLETE_GAME: String = "COMPLETE"

        /**
         * The audit event a finalized game records, once, whatever ended it (`D020`).
         *
         * Its payload carries the result and the termination reason, so the audit trail
         * answers "how did this game end" without reading the game row it describes.
         */
        const val GAME_ENDED: String = "GameEnded"

        /**
         * How many times an unlocked [load] re-reads before it stops racing and waits.
         *
         * Each attempt is only discarded when a save commits inside it, so losing three in
         * a row means the game is being written to continuously. Waiting for the row then
         * costs less than retrying, and it is what stops the loop being unbounded.
         */
        private const val COHERENT_READ_ATTEMPTS: Int = 3
    }

    /**
     * Makes the rows of [gameId] say [to] where they say [from], writing only the difference: new
     * moves are inserted, undone ones deleted, and a row that stays is not touched, so it keeps its
     * id and the time it was played at. Requests, claims and resignations change no move and write
     * nothing here.
     *
     * Every command plays moves after the stored history or takes them off its end. Anything else
     * was not made from the stored game, so it fails, and the transaction with it.
     */
    private fun changeHistory(
        gameId: Uuid,
        from: List<MoveRecord>,
        to: List<MoveRecord>,
    ) {
        val kept = minOf(from.size, to.size)
        check(from.subList(0, kept) == to.subList(0, kept)) { "The new history of game $gameId does not follow from its stored one" }

        if (to.size < from.size) MovesTable.deleteWhere { (MovesTable.gameId eq gameId) and (MovesTable.ply greater kept) }
        if (to.size > from.size) insertHistory(gameId, to.subList(kept, to.size), firstPly = kept + 1)
    }

    /** Inserts [records] as the plies from [firstPly] on, in one batch rather than a round trip each. */
    private fun insertHistory(
        gameId: Uuid,
        records: List<MoveRecord>,
        firstPly: Int,
    ) {
        if (records.isEmpty()) return
        val now = storedNow()

        MovesTable.batchInsert(records.withIndex(), shouldReturnGeneratedValues = false) { (index, record) ->
            moveValues(gameId, firstPly + index, record, now).writeTo(this)
        }
    }

    private fun readHistory(gameId: Uuid): List<MoveRecord> =
        MovesTable
            .selectAll()
            .where { MovesTable.gameId eq gameId }
            .orderBy(MovesTable.ply to SortOrder.ASC)
            .map(::toMoveRecord)

    private fun toMoveRecord(row: ResultRow): MoveRecord =
        MoveRecord(
            move =
                Move(
                    from = Square.parse(row[MovesTable.fromSquare]),
                    to = Square.parse(row[MovesTable.toSquare]),
                    promotion = row[MovesTable.promotion]?.let { PieceType.valueOf(it) },
                ),
            positionBefore = row[MovesTable.positionBefore].toGameState(),
        )

    /** Now, to the microsecond PostgreSQL keeps, so a time just written equals the same time read. */
    private fun storedNow(): OffsetDateTime = Instant.now().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC)

    /** Reads the side stored against a ply, for tests and debugging. */
    fun storedSideAt(
        gameId: Uuid,
        ply: Int,
    ): Side? =
        transaction(database) {
            MovesTable
                .selectAll()
                .where { (MovesTable.gameId eq gameId) and (MovesTable.ply eq ply) }
                .singleOrNull()
                ?.let { Side.valueOf(it[MovesTable.side]) }
        }
}
