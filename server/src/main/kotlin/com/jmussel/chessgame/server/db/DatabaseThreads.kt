package com.jmussel.chessgame.server.db

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where every database call of a request runs, so that a request waiting for the database holds
 * none of Ktor's request threads (`M24.9`).
 *
 * Ktor has as many of those as there are processors, which is two on the VM. JDBC blocks its
 * thread, so while requests waited there, two of them were enough to stop every other one.
 *
 * There are as many threads here as connections in the pool. Nested transactions share their
 * connection, so a thread needs one at most and none ever waits for the pool. A request over that
 * number waits suspended, holding no thread, and is never refused.
 *
 * Wrap the database calls alone, and reads that follow each other in one block. Checking a token,
 * announcing a change, and building and sending an answer stay outside: an announcement in here
 * would queue behind the requests that are waiting.
 */
class DatabaseThreads(
    private val dispatcher: CoroutineDispatcher,
) {
    /** One thread for each connection [config]'s pool may open. */
    constructor(config: DatabaseConfig) : this(Dispatchers.IO.limitedParallelism(config.maximumPoolSize))

    /**
     * Runs [block] on a database thread and returns its result.
     *
     * [block] cannot suspend, on purpose: Exposed keeps the current transaction on its thread, and
     * a transaction that suspended could go on without it on another.
     */
    suspend operator fun <T> invoke(block: () -> T): T = withContext(dispatcher) { block() }
}
