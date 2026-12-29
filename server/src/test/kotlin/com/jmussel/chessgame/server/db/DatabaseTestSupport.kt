package com.jmussel.chessgame.server.db

import java.sql.DriverManager
import javax.sql.DataSource
import kotlin.test.assertTrue

/**
 * Integration tests run against the real disposable PostgreSQL from
 * `docs/DEVELOPMENT.md`, because the behaviour worth testing — constraints, transactions,
 * isolation — is PostgreSQL's, not a stand-in's.
 *
 * When `TEST_DATABASE_URL` is not set the database is simply not available on that
 * machine, and these tests report themselves as skipped rather than failing. CI sets the
 * variable, so they always run there.
 *
 * Migrating takes far longer than most tests, so it happens once per test process, into a
 * template database that each [withMigratedDatabase] call copies.
 *
 * Both entry points here destroy what the database held before handing it over, so both go
 * through [DisposableDatabase] first: since `D035` the beta shares the `ChessGame Dev` Supabase
 * project, and a `TEST_DATABASE_URL` pointing there would destroy beta data (`M15.5`).
 */
object DatabaseTestSupport {
    /** The configured test database, or `null` when this machine has none. */
    val config: DatabaseConfig? = DatabaseConfig.fromEnvironmentOrNull(DatabaseConfig.TEST_DATABASE_URL)

    val isAvailable: Boolean
        get() = config != null

    /**
     * The name of a database holding the migrated schema and nothing else, built by the real
     * [Migrations.reset] the first time a test in this process needs it.
     *
     * Built afresh by every process, so it never holds an earlier run's migrations. Its pool is
     * closed before anything copies it, because PostgreSQL will not copy a database in use.
     */
    private val migratedTemplate: String by lazy {
        val config = checkNotNull(config) { "There is no test database to build a template beside" }
        val template = "${config.databaseName}_template"

        recreateDatabase(config, template)
        // Through a connection with no limits, as the server migrates (`D077`).
        config.onDatabase(template).migrationDataSource().use { Migrations.reset(it) }
        template
    }

    /**
     * Runs [block] against a freshly migrated test database, closing the pool afterwards.
     *
     * The database is dropped and copied from [migratedTemplate], so nothing an earlier test
     * did to it can survive.
     *
     * Does nothing when no test database is configured.
     */
    fun withMigratedDatabase(
        timeouts: ConnectionTimeouts = ConnectionTimeouts(),
        block: (DataSource) -> Unit,
    ) {
        val config = config ?: return

        recreateDatabase(config, config.databaseName, template = migratedTemplate)
        withDatabase(timeouts, block)
    }

    /**
     * Runs [block] against an emptied test database with no migrations applied.
     *
     * Does nothing when no test database is configured.
     */
    fun withEmptyDatabase(block: (DataSource) -> Unit) =
        withDatabase { dataSource ->
            clean(dataSource)
            block(dataSource)
        }

    /** Whether [table] exists in the current schema. */
    fun tableExists(
        dataSource: DataSource,
        table: String,
    ): Boolean =
        dataSource.connection.use { connection ->
            connection.prepareStatement("select to_regclass(?) is not null").use { statement ->
                statement.setString(1, table)
                statement.executeQuery().use { rows ->
                    rows.next() && rows.getBoolean(1)
                }
            }
        }

    /** The single number [sql] selects, such as a `count(*)`. */
    fun count(
        dataSource: DataSource,
        sql: String,
    ): Int =
        dataSource.connection.use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rows ->
                    check(rows.next())
                    rows.getInt(1)
                }
            }
        }

    /** Asserts the test database is reachable, so a misconfigured URL is not mistaken for absence. */
    fun assertReachable() =
        withDatabase { dataSource ->
            dataSource.connection.use { connection ->
                assertTrue(connection.isValid(VALIDATION_TIMEOUT_SECONDS))
            }
        }

    private const val VALIDATION_TIMEOUT_SECONDS = 5

    /** The database every PostgreSQL server has, for creating and dropping the others from. */
    private const val MAINTENANCE_DATABASE = "postgres"

    private fun clean(dataSource: DataSource) {
        // Drops the schema outright, so it is guarded exactly like Migrations.reset (M15.5).
        DisposableDatabase.requireDisposable(Migrations.urlOf(dataSource))

        dataSource.connection.use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("drop schema if exists public cascade")
                statement.execute("create schema public")
            }
            connection.commit()
        }
    }

    /**
     * Drops the database [name] on [config]'s server if it exists, and creates it again, as a
     * copy of [template] when one is given.
     *
     * Runs from the `postgres` database, since a database cannot drop itself, and ends any
     * connection an earlier test left open.
     */
    private fun recreateDatabase(
        config: DatabaseConfig,
        name: String,
        template: String? = null,
    ) {
        val admin = config.onDatabase(MAINTENANCE_DATABASE)

        DriverManager.getConnection(admin.jdbcUrl, admin.username, admin.password).use { connection ->
            // Drops a whole database, so it is guarded exactly like Migrations.reset (M15.5).
            DisposableDatabase.requireDisposable(connection.metaData.url.orEmpty())

            connection.createStatement().use { statement ->
                statement.execute("drop database if exists \"$name\" with (force)")
                statement.execute(
                    "create database \"$name\"" + template?.let { " template \"$it\" strategy wal_log" }.orEmpty(),
                )
            }
        }
    }

    /** The database [DatabaseConfig.jdbcUrl] names. */
    private val DatabaseConfig.databaseName: String
        get() = jdbcUrl.substringBefore('?').substringAfterLast('/')

    /** The same server, credentials and connection properties, on the database [name]. */
    private fun DatabaseConfig.onDatabase(name: String): DatabaseConfig {
        val address = jdbcUrl.substringBefore('?')

        return copy(jdbcUrl = address.substringBeforeLast('/') + "/$name" + jdbcUrl.removePrefix(address))
    }

    private fun withDatabase(
        timeouts: ConnectionTimeouts = ConnectionTimeouts(),
        block: (DataSource) -> Unit,
    ) {
        val dataSource = config?.copy(timeouts = timeouts)?.dataSource() ?: return
        try {
            block(dataSource)
        } finally {
            (dataSource as? AutoCloseable)?.close()
        }
    }
}
