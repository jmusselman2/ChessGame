@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.db

import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.IColumnType
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.statements.StatementType
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.JdbcTransaction
import java.time.OffsetDateTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The values of one row, apart from the statement that writes them, so that a move's own statement
 * ([writeMove]) and the statements of every other command cannot come to write different things.
 */
internal class RowValues(
    build: RowValues.() -> Unit,
) {
    private val values = linkedMapOf<Column<*>, Any?>()

    init {
        build()
    }

    operator fun <T> set(
        column: Column<T>,
        value: T,
    ) {
        values[column] = value
    }

    val columns: List<Column<*>>
        get() = values.keys.toList()

    /** Each value with its column's type, in the order of [columns]. */
    val arguments: List<Pair<IColumnType<*>, Any?>>
        get() = values.map { (column, value) -> argument(column, value) }

    @Suppress("UNCHECKED_CAST")
    fun writeTo(row: UpdateBuilder<*>) = values.forEach { (column, value) -> row[column as Column<Any?>] = value }
}

/**
 * Writes everything an ordinary move changes, in one statement and so one trip to the database
 * (`M24.9`): the game's row if it still has [expectedVersion], and only then the move, the audit
 * event and the time of [actor]'s last action. Returns whether the game still had that version; when
 * it did not, nothing at all was written.
 *
 * The three other parts read from the row the first one changed, so they do nothing without it. A
 * failure in any part fails the statement, and the transaction with it. Must be called inside the
 * transaction that locked the game: it takes no lock that the four statements it replaces did not.
 */
internal fun JdbcTransaction.writeMove(
    gameId: Uuid,
    expectedVersion: Long,
    game: RowValues,
    move: RowValues,
    event: RowValues,
    actor: Uuid,
    actedAt: OffsetDateTime,
): Boolean {
    fun markersOf(row: RowValues): List<String> = row.arguments.map { (type, value) -> type.markerFor(value) }

    fun insertInto(
        table: Table,
        row: RowValues,
    ): String =
        "INSERT INTO ${identity(table)} (${row.columns.joinToString { identity(it) }}) " +
            "SELECT ${markersOf(row).joinToString()} FROM changed"

    val assignments = game.columns.zip(markersOf(game)).joinToString { (column, marker) -> "${identity(column)} = $marker" }
    val sql =
        """
        WITH changed AS (
        UPDATE ${identity(GamesTable)} SET $assignments
        WHERE ${identity(GamesTable.id)} = ? AND ${identity(GamesTable.version)} = ? RETURNING ${identity(GamesTable.id)}
        ), added_move AS (
        ${insertInto(MovesTable, move)}
        ), added_event AS (
        ${insertInto(GameEventsTable, event)}
        ), acted AS (
        UPDATE ${identity(UsersTable)} SET ${identity(UsersTable.lastActionAt)} = ?
        FROM changed WHERE ${identity(UsersTable)}.${identity(UsersTable.id)} = ?
        ) SELECT count(*) FROM changed
        """.trimIndent()

    val arguments =
        game.arguments +
            listOf(argument(GamesTable.id, gameId), argument(GamesTable.version, expectedVersion)) +
            move.arguments +
            event.arguments +
            listOf(argument(UsersTable.lastActionAt, actedAt), argument(UsersTable.id, actor))

    return exec(sql, arguments, StatementType.SELECT) { rows -> rows.next() && rows.getInt(1) == 1 } == true
}

private fun argument(
    column: Column<*>,
    value: Any?,
): Pair<IColumnType<*>, Any?> = OwnType(column.columnType) to value

/**
 * A column's type, for one statement. Exposed marks every type it is given for a statement as nullable,
 * and a column's own is shared with every other statement, which would then no longer be refused a
 * missing value.
 */
private class OwnType<T : Any>(
    type: IColumnType<T>,
) : IColumnType<T> by type {
    override var nullable: Boolean = type.nullable
}

/** The `?` for [value], with the cast its type needs. */
@Suppress("UNCHECKED_CAST")
private fun IColumnType<*>.markerFor(value: Any?): String = (this as IColumnType<Any>).parameterMarker(value)
