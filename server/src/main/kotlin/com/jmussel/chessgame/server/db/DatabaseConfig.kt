package com.jmussel.chessgame.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import com.zaxxer.hikari.SQLExceptionOverride
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.sql.SQLException
import java.time.Duration
import javax.sql.DataSource

/**
 * Where the database is and how to reach it.
 *
 * Read from the environment so nothing about a real deployment is committed. The local
 * development values live in `.env.example`; see `docs/DEVELOPMENT.md`.
 */
data class DatabaseConfig(
    val jdbcUrl: String,
    val username: String,
    val password: String,
    val maximumPoolSize: Int = DEFAULT_POOL_SIZE,
    val timeouts: ConnectionTimeouts = ConnectionTimeouts(),
) {
    companion object {
        /**
         * Connections for requests, and so also the database threads ([DatabaseThreads]).
         *
         * Six, by the owner's decision of 2026-12-30 (`M24.9`). Supabase's session pooler allows 15 in
         * all, and while Render replaces a server two of them run: twice this, or this and
         * [MIGRATION_POOL_SIZE], has to fit.
         */
        const val DEFAULT_POOL_SIZE: Int = 6

        /** Connections Flyway may hold at once while migrating. */
        const val MIGRATION_POOL_SIZE: Int = 3

        /** How long a connection is idle before it is tested, and HikariCP's name for that in milliseconds. */
        private val IDLE_BEFORE_TEST: Duration = Duration.ofSeconds(30)
        private const val IDLE_TEST_PROPERTY = "com.zaxxer.hikari.aliveBypassWindowMs"

        /** The variable holding the development database URL. */
        const val DATABASE_URL: String = "DATABASE_URL"

        /** The variable holding the disposable test database URL. */
        const val TEST_DATABASE_URL: String = "TEST_DATABASE_URL"

        /**
         * Reads a config from a `postgresql://user:password@host:port/database` URL, the
         * form `.env.example` and every hosting provider use.
         *
         * Any query string is carried through onto the JDBC URL, because that is where
         * connection properties live: a managed database is reached with `?sslmode=require`
         * or similar, and dropping it would quietly downgrade the connection (`M15.3`).
         *
         * The user info is percent-decoded, since a generated database password routinely
         * contains characters that have to be escaped in a URL.
         */
        fun fromUrl(url: String): DatabaseConfig {
            val uri = URI(url)
            require(uri.scheme == "postgresql" || uri.scheme == "postgres") {
                "Not a PostgreSQL URL: ${redact(url)}"
            }
            requireNotNull(uri.host) { "PostgreSQL URL has no host: ${redact(url)}" }

            val userInfo = uri.rawUserInfo.orEmpty().split(':', limit = 2)
            val port = if (uri.port == -1) DEFAULT_PORT else uri.port
            val query =
                uri.rawQuery
                    ?.takeIf { it.isNotBlank() }
                    ?.let { "?$it" }
                    .orEmpty()

            return DatabaseConfig(
                jdbcUrl = "jdbc:postgresql://${uri.host}:$port${uri.path}$query",
                username = decode(userInfo.getOrElse(0) { "" }),
                password = decode(userInfo.getOrElse(1) { "" }),
            )
        }

        private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8)

        /** [url] with any user info removed, so a failure message cannot carry a password. */
        private fun redact(url: String): String = url.replace(USER_INFO, "//<credentials>@")

        private val USER_INFO = Regex("//[^/@]*@")

        /** Reads the config from [variable], or returns `null` when it is not set. */
        fun fromEnvironmentOrNull(variable: String = DATABASE_URL): DatabaseConfig? =
            System.getenv(variable)?.takeIf { it.isNotBlank() }?.let(::fromUrl)

        /** Reads the config from [variable], failing when it is not set. */
        fun fromEnvironment(variable: String = DATABASE_URL): DatabaseConfig =
            requireNotNull(fromEnvironmentOrNull(variable)) { "$variable is not set" }

        private const val DEFAULT_PORT = 5432
    }

    /**
     * A pooled [DataSource] for this configuration, whose every connection carries [timeouts].
     * The caller closes it.
     *
     * The timeouts are set on each connection as it opens, not on the database role: the
     * server connects as `postgres`, which is also the Supabase dashboard's role, and a
     * `SET` holds for the whole session through Supabase's session pooler (`D077`).
     */
    fun dataSource(): DataSource {
        testConnectionsOnlyWhenIdle()
        val replaceTheRest = ReplaceTheRest()

        return HikariDataSource(
            baseConfig().also {
                it.maximumPoolSize = maximumPoolSize
                it.connectionInitSql = timeouts.initSql
                it.exceptionOverride = replaceTheRest
            },
        ).also { replaceTheRest.pool = it }
    }

    /**
     * When one connection turns out to be cut, closes every idle one too, so that the next attempt
     * gets a new one.
     *
     * What cuts one, such as the database restarting, usually cuts them all, and they are no longer
     * tested before use ([testConnectionsOnlyWhenIdle]). A transaction is tried three times, which is
     * fewer than the pool has connections, so without this a request could meet a cut one each time
     * and fail. PostgreSQL rolls back a transaction whose connection is cut, unless the cut comes
     * while it commits, when it may have been saved. Either way a command that is tried again checks
     * the game's version again (`D021`), so no move is made twice.
     */
    private class ReplaceTheRest : SQLExceptionOverride {
        @Volatile
        var pool: HikariDataSource? = null

        override fun adjudicate(failure: SQLException): SQLExceptionOverride.Override {
            val state = failure.sqlState.orEmpty()
            if (state.startsWith(CONNECTION_FAILURE) || state in SERVER_GOING_AWAY) pool?.hikariPoolMXBean?.softEvictConnections()

            // HikariCP still decides about the connection that failed, as it does without this.
            return SQLExceptionOverride.Override.CONTINUE_EVICT
        }

        private companion object {
            /** SQL's class of states for a connection that is broken or gone. */
            const val CONNECTION_FAILURE = "08"

            /** PostgreSQL ending the connection itself: by an administrator, in a crash, or while starting. */
            val SERVER_GOING_AWAY = setOf("57P01", "57P02", "57P03")
        }
    }

    /**
     * A small pool for Flyway, with no timeouts. The caller closes it.
     *
     * A migration may rightly run longer, or wait on a lock longer, than any request should,
     * so it gets connections of its own rather than ones from [dataSource] with their
     * timeouts switched off, which would go back into the pool that way (`D077`). Flyway holds
     * more than one connection at a time, so a pool of one would wait on itself.
     */
    fun migrationDataSource(): HikariDataSource = HikariDataSource(baseConfig().also { it.maximumPoolSize = MIGRATION_POOL_SIZE })

    private fun baseConfig(): HikariConfig =
        HikariConfig().also {
            it.jdbcUrl = jdbcUrl
            it.username = username
            it.password = password
            it.isAutoCommit = false
        }

    /**
     * Makes HikariCP hand out a connection without testing it first, unless nobody has used it for
     * [IDLE_BEFORE_TEST]. A test is another trip to the database, and HikariCP makes one after half a
     * second, which between a player's requests is nearly every time (`M24.9`).
     *
     * HikariCP reads this from a system property as each pool is built, and has no other setting for
     * it. One given on the command line is kept.
     */
    private fun testConnectionsOnlyWhenIdle() {
        if (System.getProperty(IDLE_TEST_PROPERTY) == null) {
            System.setProperty(IDLE_TEST_PROPERTY, IDLE_BEFORE_TEST.toMillis().toString())
        }
    }

    /** Never prints the password. */
    override fun toString(): String = "DatabaseConfig(jdbcUrl=$jdbcUrl, username=$username)"
}

/**
 * How long a request's connection may spend on one statement, idle inside a transaction, or
 * waiting for a lock before PostgreSQL gives up on it (`D077`).
 *
 * Without them a request that hangs inside a transaction keeps whatever it locked, a game
 * row taken `FOR UPDATE` included, until the connection dies. Every query the server runs
 * takes about a millisecond (`M17.12`), so each limit only ever ends something that is stuck.
 */
data class ConnectionTimeouts(
    val statement: Duration = Duration.ofSeconds(30),
    val idleInTransaction: Duration = Duration.ofSeconds(60),
    val lock: Duration = Duration.ofSeconds(10),
) {
    /** The `SET`s that apply these to a connection, and the commit that ends their transaction. */
    val initSql: String
        get() =
            "SET statement_timeout = ${statement.toMillis()}; " +
                "SET idle_in_transaction_session_timeout = ${idleInTransaction.toMillis()}; " +
                "SET lock_timeout = ${lock.toMillis()}; " +
                "COMMIT"
}
