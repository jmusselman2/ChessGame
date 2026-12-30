@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.server.db.ChangeKind
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.FriendshipRepository
import com.jmussel.chessgame.server.db.GameEventsTable
import com.jmussel.chessgame.server.db.GamesTable
import com.jmussel.chessgame.server.db.MovesTable
import com.jmussel.chessgame.server.db.StaleGameVersionException
import com.jmussel.chessgame.server.db.StoredGame
import com.jmussel.chessgame.server.db.UsersTable
import com.jmussel.chessgame.server.game.PlayedGame.Companion.accepted
import com.jmussel.chessgame.server.game.PlayedGame.Companion.uci
import com.jmussel.chessgame.server.game.PlayedGame.Companion.withGame
import com.jmussel.chessgame.server.series.seriesService
import com.jmussel.chessgame.server.series.startSeries
import com.jmussel.chessgame.server.user.Username
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * An ordinary move writes the game, the move, the audit event and the player's last action in one
 * statement (`M24.9`). It has to leave the rows that one statement for each left, all of them or none.
 *
 * Commands that arrive together are in `SimultaneousCommandsTest` and `LeaveRacesCommandsTest`.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class MoveStatementTest {
    /** A position to move from, and the move. */
    private class Case(
        val name: String,
        val move: Move,
        vararg val before: String,
        val then: (PlayedGame) -> Unit = {},
    )

    private val cases =
        listOf(
            Case("the first move", uci("e2e4")),
            Case("a reply", uci("e7e5"), "e2e4"),
            Case("a capture", uci("e4d5"), "e2e4", "d7d5"),
            Case("a check", uci("d1h5"), "e2e4", "f7f6", "a2a3", "h7h6"),
            Case("castling", uci("e1g1"), "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5"),
            Case("a capture in passing", uci("e5d6"), "e2e4", "a7a6", "e4e5", "d7d5"),
            Case(
                "a promotion",
                Move(Square.parse("a7"), Square.parse("a8"), PieceType.KNIGHT),
                "a2a4",
                "b7b5",
                "a4b5",
                "a7a6",
                "b5a6",
                "b8c6",
                "a6a7",
                "a8b8",
            ),
            Case("a move that clears an undo request", uci("f1c4"), "e2e4", "e7e5", "g1f3", "b8c6") { it.requestUndo(Side.WHITE) },
            Case("a move that clears a draw offer", uci("f1c4"), "e2e4", "e7e5", "g1f3", "b8c6") { it.offerDraw(Side.BLACK) },
            Case("a move that lifts the block on offers", uci("e7e5"), "e2e4") {
                it.offerDraw(Side.WHITE)
                it.declineDraw(Side.BLACK)
            },
            // Redo by hand: the retained move is played, and what is left of the path stays (`D102`).
            Case("the retained move", uci("g1f3"), "e2e4", "e7e5", "g1f3", "b8c6") {
                it.undo(Side.BLACK)
                it.undo(Side.WHITE)
            },
            Case("another move than the retained one", uci("b1c3"), "e2e4", "e7e5", "g1f3", "b8c6") {
                it.undo(Side.BLACK)
                it.undo(Side.WHITE)
            },
        )

    /** Every column of every row a move may touch, as PostgreSQL itself writes it out. */
    private fun PlayedGame.rows(dataSource: DataSource): List<String> =
        listOf(
            "select to_jsonb(g) from games g where g.id = '$gameId'",
            "select to_jsonb(m) from moves m where m.game_id = '$gameId' order by m.ply",
            "select to_jsonb(e) - 'id' from game_events e where e.game_id = '$gameId' order by e.id",
            "select to_jsonb(u) from users u where u.id in ('$white', '$black') order by u.id = '$white'",
            "select to_jsonb(s) from game_series s where s.id = '${stored().seriesId}'",
        ).flatMap { dataSource.strings(it) }

    private fun DataSource.strings(sql: String): List<String> =
        connection.use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rows -> buildList { while (rows.next()) add(rows.getString(1).orEmpty()) } }
            }
        }

    private fun DataSource.execute(sql: String) =
        connection.use { connection ->
            connection.createStatement().use { it.execute(sql) }
            connection.commit()
        }

    /** The same rows for every game played the same way: ids by what they are, and no names or times. */
    private fun PlayedGame.likeAnyOther(rows: List<String>): List<String> {
        val names = mapOf("$gameId" to "game", "$white" to "white", "$black" to "black", "${stored().seriesId}" to "series")
        return rows.map { row ->
            names.entries
                .fold(row) { text, (id, name) -> text.replace(id, name) }
                .replace(TIME, "\"a time\"")
                .replace(ROW_ID, "\"id\": \"a row\"")
                .replace(NAME, "\"\$1\": \"a name\"")
                .replace(TABLE, "\"table_id\": \"a table\"")
                .replace(ROTATION, "\"seat_rotation\": 0")
        }
    }

    @Test
    fun oneStatementLeavesTheRowsThatFourDid() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val database = Databases.connect(dataSource)

            cases.forEachIndexed { index, case ->
                val (one, four) =
                    listOf("A", "B").map { twin ->
                        PlayedGame(database, "$twin$index").also {
                            it.play(*case.before)
                            case.then(it)
                        }
                    }
                assertEquals(four.likeAnyOther(four.rows(dataSource)), one.likeAnyOther(one.rows(dataSource)), "before ${case.name}")

                val mover = one.stored().game.sideToMove
                val answer = accepted(one.commands.makeMove(one.player(mover), one.gameId, one.version, case.move))
                val before = four.stored()
                transaction(database) {
                    four.games.save(
                        stored = before,
                        game = ChessRules.applyMove(before.game, case.move),
                        auditEvent = GameCommandService.MOVE_MADE,
                        actor = four.player(mover),
                        change = ChangeKind.MOVE,
                    )
                    four.users.touchLastActionInTransaction(four.player(mover))
                }

                assertEquals(four.likeAnyOther(four.rows(dataSource)), one.likeAnyOther(one.rows(dataSource)), case.name)
                assertEquals(one.stored(), answer, "${case.name}: the answer is what was stored")
                one.assertHistoryIsWhole("${case.name}:")
            }
        }

    /** One moment for all of it, and nothing said about anything older. */
    @Test
    fun allFourRowsHaveTheTimeOfTheMove() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val game = PlayedGame(Databases.connect(dataSource))
            game.play("e2e4")
            val first = game.rows().single()
            game.play("e7e5")

            val times =
                dataSource.strings(
                    """
                    select t from (
                      select updated_at::text t from games where id = '${game.gameId}'
                      union all select created_at::text from moves where game_id = '${game.gameId}' and ply = 2
                      union all (select created_at::text from game_events where game_id = '${game.gameId}' order by id desc limit 1)
                      union all select last_action_at::text from users where id = '${game.black}') as times
                    """.trimIndent(),
                )
            assertEquals(4, times.size)
            assertEquals(1, times.toSet().size, "$times")
            assertEquals(first, game.rows().first(), "the move before it is untouched")
        }

    /**
     * What the lock normally prevents: the row changed between reading the game and writing it. The
     * command service catches this inside its transaction, which then commits, so here it does too:
     * only then would a part written without the others stay.
     */
    @Test
    fun aMoveMadeFromAnOldVersionWritesNothingAtAll() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val game = PlayedGame(Databases.connect(dataSource))
            game.play("e2e4")
            val old: StoredGame = game.stored()
            game.play("e7e5")
            val before = game.rows(dataSource)

            val stale =
                transaction(game.database) {
                    assertFailsWith<StaleGameVersionException> {
                        game.games.saveMove(old, ChessRules.applyMove(old.game, uci("d7d5")), GameCommandService.MOVE_MADE, game.black)
                    }
                }

            assertEquals(1L to 2L, stale.expectedVersion to stale.actualVersion)
            assertEquals(before, game.rows(dataSource))
            assertIs<CommandResult.StaleVersion>(game.commands.makeMove(game.black, game.gameId, 1, uci("d7d5")))
            assertEquals(before, game.rows(dataSource))
        }

    @Test
    fun aFailureInAnyPartUndoesEveryPart() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val game = PlayedGame(Databases.connect(dataSource))
            game.play("e2e4", "e7e5")
            dataSource.execute(
                "create function refuse() returns trigger language plpgsql as \$\$ begin raise exception 'refused'; end \$\$",
            )
            val before = game.rows(dataSource)

            listOf(
                "before update on games",
                "after update on games",
                "before insert on moves",
                "after insert on moves",
                "before insert on game_events",
                "after insert on game_events",
                "before update of last_action_at on users",
                "after update of last_action_at on users",
            ).forEach { moment ->
                dataSource.execute("create trigger refuse $moment for each row execute function refuse()")

                val failure =
                    assertFailsWith<Exception>(moment) { game.commands.makeMove(game.white, game.gameId, 2, uci("g1f3")) }
                assertTrue("refused" in failure.message.orEmpty(), "$moment: $failure")
                assertEquals(before, game.rows(dataSource), moment)

                dataSource.execute("drop trigger refuse on ${moment.substringAfter(" on ")}")
            }

            game.play("g1f3")
            assertNotEquals(before, game.rows(dataSource))
            assertEquals(3, game.rows().size)
        }

    /**
     * A player's row is also written by their moves in other games and by every sign-in, and the
     * statement waits for whoever has it. PostgreSQL then looks at the row again, joined to the game
     * that the same statement has already changed.
     */
    @Test
    fun aMoveThatWaitsForItsPlayersRowWritesEveryPart() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val game = PlayedGame(Databases.connect(dataSource))
            val pool = Executors.newSingleThreadExecutor()
            try {
                dataSource.connection.use { holder ->
                    holder.createStatement().use { it.execute("update users set last_seen_at = now() where id = '${game.white}'") }
                    val moved = pool.submit(Callable { game.play("e2e4") })
                    while (DatabaseTestSupport.count(dataSource, WAITING) == 0) Thread.sleep(EVERY_MS)
                    holder.commit()
                    moved.get(LIMIT_SECONDS, TimeUnit.SECONDS)
                }
            } finally {
                pool.shutdownNow()
            }

            assertEquals(1, game.version)
            assertEquals(1, game.rows().size)
            assertEquals(listOf(GameCommandService.MOVE_MADE), game.games.auditTrail(game.gameId))
            val white = assertNotNull(game.users.find(game.white))
            assertNotNull(white.lastSeenAt, "the other write stands")
            assertNotNull(white.lastActionAt, "and so does this one")
        }

    /** One person, two devices, two opponents: neither move may wait for ever or go missing. */
    @Test
    fun aPlayerMayMoveInTwoGamesAtOnce() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val database = Databases.connect(dataSource)
            val first = PlayedGame(database, "A")
            val series = seriesService(database)
            val other =
                first.users
                    .resolveBySubject("auth-other")
                    .id
                    .also { first.users.claimUsername(it, Username.of("Other")) }
            FriendshipRepository(database).add(first.white, other)
            val second = assertNotNull(series.startSeries(first.white, other).currentGameId)
            val pool = Executors.newFixedThreadPool(2)
            try {
                repeat(ROUNDS) {
                    val barrier = CyclicBarrier(2)
                    listOf(first.gameId, second)
                        .map { gameId ->
                            pool.submit(
                                Callable {
                                    val stored = assertNotNull(first.games.load(gameId))
                                    val mover = if (stored.game.sideToMove == Side.WHITE) stored.whiteUserId else stored.blackUserId
                                    val move = ChessRules.legalMoves(stored.game.state).first { it.promotion == null }
                                    barrier.await(LIMIT_SECONDS, TimeUnit.SECONDS)
                                    accepted(first.commands.makeMove(mover, gameId, stored.version, move))
                                },
                            )
                        }.forEach { it.get(LIMIT_SECONDS, TimeUnit.SECONDS) }
                }
            } finally {
                pool.shutdownNow()
            }

            listOf(first.gameId, second).forEach { gameId ->
                val stored = assertNotNull(first.games.load(gameId))
                assertEquals(ROUNDS.toLong(), stored.version)
                assertEquals(ROUNDS, stored.game.history.size)
                assertEquals(ROUNDS, first.games.auditTrail(gameId).size)
            }
        }

    /** The tables' own columns keep refusing a missing value in every other statement. */
    @Test
    fun aMoveLeavesTheTablesDefinitionsAsTheyWere() =
        withGame { game ->
            val columns = listOf(GamesTable, MovesTable, GameEventsTable, UsersTable).flatMap { it.columns }
            val before = columns.map { it.columnType.nullable }

            game.play("e2e4")

            assertEquals(before, columns.map { it.columnType.nullable })
            assertFalse(GamesTable.state.columnType.nullable)
        }

    /** Such a move settles the series too, so it keeps the statements it always had. */
    @Test
    fun aMoveThatEndsTheGameIsNotWrittenThisWay() =
        withGame { game ->
            game.play("f2f3", "e7e5", "g2g4")
            val stored = game.stored()

            assertFailsWith<IllegalArgumentException> {
                game.games.saveMove(stored, ChessRules.applyMove(stored.game, uci("d8h4")), GameCommandService.MOVE_MADE, game.black)
            }
            assertEquals(stored, game.stored())

            game.play("d8h4")
            assertEquals(
                List(4) { GameCommandService.MOVE_MADE } + listOf("GameEnded"),
                game.games.auditTrail(game.gameId),
            )
        }

    @Test
    fun onlyTheStoredHistoryAndOneMoveMoreIsWrittenThisWay() =
        withGame { game ->
            game.play("e2e4")
            val stored = game.stored()
            val reply = ChessRules.applyMove(stored.game, uci("e7e5"))

            listOf(stored.game, ChessRules.applyMove(reply, uci("g1f3")), ChessRules.undo(stored.game, Side.WHITE)).forEach { other ->
                assertFailsWith<IllegalStateException> {
                    game.games.saveMove(stored, other, GameCommandService.MOVE_MADE, game.black)
                }
            }
            assertEquals(stored, game.stored())
        }

    private companion object {
        const val ROUNDS = 20
        const val LIMIT_SECONDS = 20L
        const val EVERY_MS = 10L
        const val WAITING =
            "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'"

        val TIME = Regex(""""\d{4}-\d\d-\d\dT[^"]*"""")
        val ROW_ID = Regex(""""id": "[0-9a-f-]{36}"""")
        val NAME = Regex(""""(username|username_normalized)": "[^"]*"""")
        val TABLE = Regex(""""table_id": "[0-9a-f-]{36}"""")

        /** The coin toss for White, which is not the same in both games. */
        val ROTATION = Regex(""""seat_rotation": \{.*?\]\}""")
    }
}
