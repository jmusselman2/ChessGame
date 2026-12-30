package com.jmussel.chessgame.server.db

import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * One round trip to the database: the statements that went out together, in order, before the
 * server waited for an answer to all of them. The driver sends `BEGIN` with the first statement of
 * a transaction, and a batch is one trip however many rows it has.
 */
data class RoundTrip(
    val statements: List<String>,
) {
    val isCommit: Boolean
        get() = statements.any { it.equals("COMMIT", ignoreCase = true) }

    /** HikariCP asking whether a connection that has been idle is still alive. */
    val isConnectionCheck: Boolean
        get() = statements.all { it.isBlank() || it.equals("BEGIN", ignoreCase = true) }

    /** How many times these statements say to [verb] rows of [table], several in one statement included. */
    fun count(
        verb: String,
        table: String,
    ): Int = statements.sumOf { Regex("\\b$verb $table\\b", RegexOption.IGNORE_CASE).findAll(it).count() }
}

/**
 * A proxy in front of the test database that reads PostgreSQL's wire protocol, so a test can count
 * what a request really sends: every statement and every round trip, commits included.
 *
 * It understands only what the server uses against the disposable database: no TLS.
 */
class DatabaseWire(
    target: DatabaseConfig,
) : AutoCloseable {
    private val address = URI(target.jdbcUrl.removePrefix("jdbc:"))
    private val listener = ServerSocket(0, BACKLOG, InetAddress.getLoopbackAddress())
    private val sockets = CopyOnWriteArrayList<Socket>()
    private val finished = CopyOnWriteArrayList<RoundTrip>()

    /**
     * [target], reached through this proxy on one connection, so that nothing opened in the
     * background is counted.
     */
    val config: DatabaseConfig =
        target.copy(
            jdbcUrl = target.jdbcUrl.replace("//${address.authority}/", "//127.0.0.1:${listener.localPort}/"),
            maximumPoolSize = 1,
        )

    init {
        thread(isDaemon = true, name = "database-wire") {
            while (!listener.isClosed) {
                val client = runCatching { listener.accept() }.getOrNull() ?: break
                val server = Socket(address.host, address.port)
                sockets += listOf(client, server)
                listOf(client, server).forEach { it.tcpNoDelay = true }
                Connection(client, server).start()
            }
        }
    }

    /** The round trips [block] makes, without HikariCP's checks of an idle connection. */
    fun roundTripsOf(block: () -> Unit): List<RoundTrip> {
        finished.clear()
        block()
        return finished.filterNot { it.isConnectionCheck }
    }

    /** How many times HikariCP tests a connection before it hands it to [block]. */
    fun connectionChecksOf(block: () -> Unit): Int {
        finished.clear()
        block()
        return finished.takeWhile { it.isConnectionCheck }.size
    }

    override fun close() {
        listener.close()
        sockets.forEach { runCatching { it.close() } }
    }

    private inner class Connection(
        private val client: Socket,
        private val server: Socket,
    ) {
        private val prepared = mutableMapOf<String, String>()
        private val pending = mutableListOf<String>()
        private var started = false

        fun start() {
            thread(isDaemon = true) {
                pump {
                    forwardStartup()
                    forwardMessages(client, server, ::sent)
                }
            }
            thread(isDaemon = true) { pump { forwardMessages(server, client, ::answered) } }
        }

        private fun pump(forward: () -> Unit) {
            try {
                forward()
            } catch (_: java.io.IOException) {
                // The pool closed the connection, or the test ended.
            } finally {
                runCatching { client.close() }
                runCatching { server.close() }
            }
        }

        /** The first message has no type. A TLS request is refused here, as a server without it does. */
        private fun forwardStartup() {
            val input = DataInputStream(client.getInputStream())
            while (true) {
                val length = input.readInt()
                val body = ByteArray(length - Int.SIZE_BYTES).also(input::readFully)
                if (ByteBuffer.wrap(body).int == TLS_REQUEST) {
                    client.getOutputStream().apply { write('N'.code) }.flush()
                    continue
                }
                server
                    .getOutputStream()
                    .apply {
                        write(
                            ByteBuffer
                                .allocate(length)
                                .putInt(length)
                                .put(body)
                                .array(),
                        )
                    }.flush()
                return
            }
        }

        private fun forwardMessages(
            from: Socket,
            to: Socket,
            seen: (Char, ByteArray) -> Unit,
        ) {
            val input = DataInputStream(from.getInputStream().buffered())
            val output: OutputStream = to.getOutputStream().buffered()
            while (true) {
                val type = input.read()
                if (type < 0) return
                val length = input.readInt()
                val body = ByteArray(length - Int.SIZE_BYTES).also(input::readFully)
                // Recorded before it is passed on, so a finished request is a counted one.
                seen(type.toChar(), body)
                output.write(
                    ByteBuffer
                        .allocate(1 + length)
                        .put(type.toByte())
                        .putInt(length)
                        .put(body)
                        .array(),
                )
                if (input.available() == 0) output.flush()
            }
        }

        private fun sent(
            type: Char,
            body: ByteArray,
        ) = synchronized(this) {
            when (type) {
                'P' -> body.strings(2).let { (name, sql) -> prepared[name] = sql }
                'B' -> body.strings(2).let { (_, name) -> pending += prepared.getValue(name) }
                'Q' -> pending += body.strings(1).single()
            }
        }

        /** `ReadyForQuery` ends a round trip. The first one ends the sign-in to the database. */
        private fun answered(
            type: Char,
            @Suppress("UNUSED_PARAMETER") body: ByteArray,
        ): Unit =
            synchronized(this) {
                if (type == 'Z') {
                    if (started) finished += RoundTrip(pending.toList())
                    pending.clear()
                    started = true
                }
            }
    }

    private companion object {
        const val BACKLOG = 10
        const val TLS_REQUEST = 80877103

        /** The first [count] zero-terminated strings of a message. */
        fun ByteArray.strings(count: Int): List<String> {
            var start = 0
            return List(count) {
                val end = (start until size).first { this[it] == 0.toByte() }
                String(this, start, end - start).also { start = end + 1 }
            }
        }
    }
}
