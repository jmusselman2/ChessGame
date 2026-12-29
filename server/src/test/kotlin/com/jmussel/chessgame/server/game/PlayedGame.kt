@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.DrawClaim
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.FriendshipRepository
import com.jmussel.chessgame.server.db.GameRepository
import com.jmussel.chessgame.server.db.GameStateDocument
import com.jmussel.chessgame.server.db.MovesTable
import com.jmussel.chessgame.server.db.StoredGame
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.series.SeriesService
import com.jmussel.chessgame.server.series.seriesService
import com.jmussel.chessgame.server.series.startSeries
import com.jmussel.chessgame.server.user.Username
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** One stored row of a game's history, as it lies in `moves`. */
data class MoveRow(
    val id: Uuid,
    val ply: Int,
    val side: String,
    val move: String,
    val positionBefore: GameStateDocument,
    val createdAt: OffsetDateTime,
)

/**
 * One online game between two friends, played through the real [GameCommandService], for tests
 * about what its commands leave in the database.
 */
class PlayedGame(
    val database: Database,
    name: String = "",
) {
    val users = UserRepository(database)
    val games = GameRepository(database)
    val series: SeriesService = seriesService(database)
    val commands = GameCommandService(database, games, series, users)
    val gameId: Uuid
    val white: Uuid
    val black: Uuid

    init {
        val (first, second) =
            listOf("One", "Two").map { player ->
                users.resolveBySubject("auth-$name$player").id.also { users.claimUsername(it, Username.of("$name$player")) }
            }
        FriendshipRepository(database).add(first, second)
        gameId = assertNotNull(series.startSeries(first, second).currentGameId)
        white = stored().whiteUserId
        black = stored().blackUserId
    }

    /** The game read afresh from the database. */
    fun stored(): StoredGame = assertNotNull(games.load(gameId))

    val version: Long
        get() = stored().version

    fun player(side: Side): Uuid = if (side == Side.WHITE) white else black

    /** The game's rows in `moves`, in ply order. */
    fun rows(): List<MoveRow> =
        transaction(database) {
            MovesTable
                .selectAll()
                .where { MovesTable.gameId eq gameId }
                .orderBy(MovesTable.ply to SortOrder.ASC)
                .map { row ->
                    MoveRow(
                        id = row[MovesTable.id],
                        ply = row[MovesTable.ply],
                        side = row[MovesTable.side],
                        move = row[MovesTable.fromSquare] + row[MovesTable.toSquare],
                        positionBefore = row[MovesTable.positionBefore],
                        createdAt = row[MovesTable.createdAt],
                    )
                }
        }

    /** Whoever is to move plays each of [moves] in turn. */
    fun play(vararg moves: String) =
        moves.forEach { move ->
            val current = stored()
            accepted(commands.makeMove(player(current.game.sideToMove), gameId, current.version, uci(move)))
        }

    fun undo(side: Side): StoredGame = accepted(commands.undoMove(player(side), gameId, version))

    fun redo(side: Side): StoredGame = accepted(commands.redo(player(side), gameId, version))

    fun requestUndo(side: Side): StoredGame = accepted(commands.requestUndo(player(side), gameId, version))

    fun acceptUndo(side: Side): StoredGame = accepted(commands.acceptUndo(player(side), gameId, version))

    fun declineUndo(side: Side): StoredGame = accepted(commands.declineUndo(player(side), gameId, version))

    fun offerDraw(side: Side): StoredGame = accepted(commands.offerDraw(player(side), gameId, version))

    fun acceptDraw(side: Side): StoredGame = accepted(commands.acceptDraw(player(side), gameId, version))

    fun declineDraw(side: Side): StoredGame = accepted(commands.declineDraw(player(side), gameId, version))

    fun resign(side: Side): StoredGame = accepted(commands.resign(player(side), gameId, version))

    fun claimRepetition(side: Side): StoredGame =
        accepted(commands.claimDraw(player(side), gameId, version, DrawClaim.THREEFOLD_REPETITION))

    /**
     * Fails unless the stored history is whole and is this game's own: plies from 1 with no gap,
     * each row the reloaded move and position, and each position what the move before it led to.
     */
    fun assertHistoryIsWhole(context: String = "") {
        val stored = stored()
        val rows = rows()

        assertEquals((1..rows.size).toList(), rows.map { it.ply }, "$context plies in order with no gap")
        assertEquals(stored.game.moves.map { "${it.from.name}${it.to.name}" }, rows.map { it.move }, "$context moves")
        assertEquals(
            stored.game.history.map { GameStateDocument.of(it.positionBefore) },
            rows.map { it.positionBefore },
            "$context positions",
        )
        assertEquals(rows.map { if (it.ply % 2 == 1) "WHITE" else "BLACK" }, rows.map { it.side }, "$context sides")

        val replayed = stored.game.moves.fold(ChessGame.newGame()) { game, move -> ChessRules.applyMove(game, move) }
        assertEquals(replayed.history, stored.game.history, "$context each position follows from the one before")
        assertEquals(replayed.state.board, stored.game.state.board, "$context the board is where the history leads")
        assertEquals(replayed.sideToMove, stored.game.sideToMove, "$context the turn is where the history leads")
    }

    companion object {
        fun accepted(result: CommandResult): StoredGame = assertIs<CommandResult.Applied>(result).game

        fun withGame(block: (PlayedGame) -> Unit) = DatabaseTestSupport.withMigratedDatabase { block(PlayedGame(Databases.connect(it))) }

        fun uci(move: String): Move = Move.of(move.take(2), move.substring(2, 4))
    }
}
