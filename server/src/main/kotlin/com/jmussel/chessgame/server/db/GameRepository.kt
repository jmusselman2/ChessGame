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
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.greater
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
            val now = Instant.now().atOffset(java.time.ZoneOffset.UTC)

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
     * increments the version (`D021`), and versions only ever go up, so re-reading the
     * version after the history settles it: unchanged means nothing committed between the
     * two statements and the pair belongs together; changed means a [save] landed in
     * between, and the read is simply taken again — against the state that save left, so a
     * refresh returns the newer coherent state rather than the older one.
     *
     * Only a read that loses that race [COHERENT_READ_ATTEMPTS] times in a row falls back
     * to [loadForUpdate], which cannot be torn because a save has to wait for it. That
     * needs a commit inside every attempt, so ordinary display reads take no lock at all
     * and the fallback is what makes the loop terminate rather than something it is
     * expected to reach.
     */
    fun load(id: Uuid): StoredGame? {
        repeat(COHERENT_READ_ATTEMPTS) {
            when (val attempt = readIfCoherent(id)) {
                is ReadAttempt.Settled -> return attempt.game
                ReadAttempt.Torn -> Unit
            }
        }

        return loadForUpdate(id)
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
                ?.let(::storedGameOf)
        }

    /**
     * The series [id] belongs to, or `null` when there is no such game. A game never changes
     * series, so this needs no lock: it is how a command finds the series row to lock before the
     * game's (`D095`).
     */
    fun seriesIdOf(id: Uuid): Uuid? =
        transaction(database) {
            GamesTable
                .select(GamesTable.seriesId)
                .where { GamesTable.id eq id }
                .singleOrNull()
                ?.get(GamesTable.seriesId)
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
            val game: StoredGame?,
        ) : ReadAttempt

        /** A save committed while the two were being read, so they may not belong together. */
        data object Torn : ReadAttempt
    }

    /**
     * One unlocked read, reported as [ReadAttempt.Torn] when it cannot vouch for itself.
     *
     * The version is re-read *after* the history, which is the whole check: it is the same
     * counter the guarded write moves ([save]), so a value that has not changed since the
     * row was read means no accepted mutation committed in between.
     */
    private fun readIfCoherent(id: Uuid): ReadAttempt =
        transaction(database) {
            val row =
                GamesTable
                    .selectAll()
                    .where { GamesTable.id eq id }
                    .singleOrNull()
                    ?: return@transaction ReadAttempt.Settled(null)

            val game = storedGameOf(row)

            if (currentVersion(id) != game.version) ReadAttempt.Torn else ReadAttempt.Settled(game)
        }

    /**
     * The row, and the seats and history stored beside it, as one game.
     *
     * The seats are written once, with the row, and never change, so reading them cannot tear
     * the way the history can.
     */
    private fun storedGameOf(row: ResultRow): StoredGame =
        StoredGame(
            id = row[GamesTable.id],
            seriesId = row[GamesTable.seriesId],
            sequenceNumber = row[GamesTable.sequenceNumber],
            participants = participantsOfGames(listOf(row[GamesTable.id]))[row[GamesTable.id]].orEmpty(),
            version = row[GamesTable.version],
            game =
                ChessGame(
                    state = row[GamesTable.state].toGameState(),
                    history = readHistory(row[GamesTable.id]),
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
     * Turns [stored] into [game], moving the version on by one.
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
    ): Long =
        transaction(database) {
            val id = stored.id
            val expectedVersion = stored.version
            val current =
                GamesTable
                    .selectAll()
                    .where { GamesTable.id eq id }
                    .singleOrNull()
                    ?: throw NoSuchElementException("No game $id")

            val actualVersion = current[GamesTable.version]
            if (actualVersion != expectedVersion) {
                throw StaleGameVersionException(id, expectedVersion, actualVersion)
            }

            val nextVersion = expectedVersion + 1
            val now = Instant.now().atOffset(java.time.ZoneOffset.UTC)
            val lastChange = change?.let { LastChange(it, requireNotNull(actor) { "A change has an actor" }, expectedVersion, undoneMove) }
            require(undo.pendingFrom == null || !game.isOver) { "A finished game has no undo request pending" }
            require(game.redoPath.isEmpty() || !game.isOver) { "A finished game offers no Redo" }
            require(draw?.offeredBy == null || !game.isOver) { "A finished game has no draw offer pending" }
            val requestOnly = draw != null
            val written =
                draw ?: DrawRecord(blocked = current[GamesTable.drawOfferBlocked] && change != ChangeKind.MOVE)

            // A game that was already finished keeps the moment it ended; this write is
            // what ends it only if it found the game still running.
            val previouslyEndedAt = current[GamesTable.endedAt]
            val finalizing = game.isOver && previouslyEndedAt == null

            val updated =
                GamesTable.update({ (GamesTable.id eq id) and (GamesTable.version eq expectedVersion) }) { row ->
                    row[GamesTable.status] = statusOf(game)
                    row[GamesTable.version] = nextVersion
                    row[GamesTable.sideToMove] = game.sideToMove.name
                    row[GamesTable.state] = GameStateDocument.of(game.state)
                    row[GamesTable.result] = game.result?.outcome?.name
                    row[GamesTable.terminationReason] = game.result?.reason?.name
                    row[GamesTable.updatedAt] = now
                    row[GamesTable.endedAt] = if (game.isOver) previouslyEndedAt ?: now else null
                    row[GamesTable.undoRequestedBy] = undo.pendingFrom
                    row[GamesTable.undoAnswer] = undo.answer?.kind?.name
                    row[GamesTable.undoAnswerRequester] = undo.answer?.requester
                    row[GamesTable.undoAnswerRequesterMove] = undo.answer?.requesterMove?.let(::storedMove)
                    row[GamesTable.undoAnswerReplyMove] = undo.answer?.replyMove?.let(::storedMove)
                    row[GamesTable.lastChangeKind] = lastChange?.kind?.name
                    row[GamesTable.lastChangeActor] = lastChange?.actor
                    row[GamesTable.lastChangeVersion] = lastChange?.appliedTo
                    row[GamesTable.lastChangeMove] = lastChange?.undoneMove?.let(::storedMove)
                    row[GamesTable.redoPath] = game.redoPath.map(UndoneOperationDocument::of)
                    row[GamesTable.hasStarted] = current[GamesTable.hasStarted] || change == ChangeKind.MOVE
                    row[GamesTable.drawOfferedBy] = written.offeredBy
                    row[GamesTable.drawOfferedVersion] = written.offeredAt
                    row[GamesTable.undoRequestedVersion] = undo.pendingSince
                    row[GamesTable.drawOfferBlocked] = written.blocked
                    row[GamesTable.playVersion] = if (requestOnly) current[GamesTable.playVersion] else nextVersion
                }

            if (updated == 0) {
                // Another command committed between the read and the update, so this one
                // never held the version it claimed and must not touch the history.
                throw StaleGameVersionException(id, expectedVersion, currentVersion(id))
            }

            changeHistory(id, from = stored.game.history, to = game.history)

            val seriesId = current[GamesTable.seriesId]

            auditEvent?.let { type ->
                recordEvent(
                    id,
                    seriesId,
                    actor,
                    type,
                    now,
                    buildJsonObject {
                        put("version", nextVersion)
                        if (crossing) put("crossing", true)
                        auditDetail?.forEach { (key, value) -> put(key, value) }
                    },
                )
            }

            if (finalizing) {
                recordEvent(
                    gameId = id,
                    seriesId = seriesId,
                    actor = actor,
                    type = GAME_ENDED,
                    at = now,
                    payload =
                        buildJsonObject {
                            put("version", nextVersion)
                            put("result", game.result?.outcome?.name)
                            put("terminationReason", game.result?.reason?.name)
                        },
                )
            }

            nextVersion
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

    /** Appends one audit event. Append-only: nothing ever updates or deletes these rows. */
    private fun recordEvent(
        gameId: Uuid,
        seriesId: Uuid,
        actor: Uuid?,
        type: String,
        at: OffsetDateTime,
        payload: JsonObject,
    ) {
        GameEventsTable.insert { row ->
            row[GameEventsTable.gameId] = gameId
            row[GameEventsTable.seriesId] = seriesId
            row[GameEventsTable.actorId] = actor
            row[GameEventsTable.type] = type
            row[GameEventsTable.payload] = payload
            row[GameEventsTable.createdAt] = at
        }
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
        val now = Instant.now().atOffset(java.time.ZoneOffset.UTC)

        MovesTable.batchInsert(records.withIndex(), shouldReturnGeneratedValues = false) { (index, record) ->
            this[MovesTable.id] = Uuid.random()
            this[MovesTable.gameId] = gameId
            this[MovesTable.ply] = firstPly + index
            this[MovesTable.side] = record.positionBefore.sideToMove.name
            this[MovesTable.fromSquare] = record.move.from.name
            this[MovesTable.toSquare] = record.move.to.name
            this[MovesTable.promotion] = record.move.promotion?.name
            this[MovesTable.positionBefore] = GameStateDocument.of(record.positionBefore)
            this[MovesTable.createdAt] = now
        }
    }

    private fun readHistory(gameId: Uuid): List<MoveRecord> =
        MovesTable
            .selectAll()
            .where { MovesTable.gameId eq gameId }
            .orderBy(MovesTable.ply to SortOrder.ASC)
            .map { row ->
                MoveRecord(
                    move =
                        Move(
                            from = Square.parse(row[MovesTable.fromSquare]),
                            to = Square.parse(row[MovesTable.toSquare]),
                            promotion = row[MovesTable.promotion]?.let { PieceType.valueOf(it) },
                        ),
                    positionBefore = row[MovesTable.positionBefore].toGameState(),
                )
            }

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
