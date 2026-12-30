package com.jmussel.chessgame.server.db

import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How many requests may use the database at once: six (`M24.9`), and never more than the pool can serve. */
class PoolSizeTest {
    @Test
    fun aServerOpensSixConnections() {
        val config = DatabaseTestSupport.config ?: return

        (config.dataSource() as HikariDataSource).use { assertEquals(POOL, it.maximumPoolSize) }
    }

    /** One more would wait for the pool on a thread, and one fewer would leave a connection unused. */
    @Test
    fun thereAreAsManyDatabaseThreadsAsConnections() {
        val onDatabaseThread = DatabaseThreads(DatabaseConfig("jdbc:postgresql://localhost/none", "nobody", ""))
        val running = AtomicInteger()
        val most = AtomicInteger()
        val allBusy = CountDownLatch(POOL)

        runBlocking {
            repeat(POOL * 3) {
                launch {
                    onDatabaseThread {
                        most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                        allBusy.countDown()
                        assertTrue(allBusy.await(LIMIT_SECONDS, TimeUnit.SECONDS), "fewer than $POOL ran at once")
                        Thread.sleep(NOTICEABLE_MS)
                        running.decrementAndGet()
                    }
                }
            }
        }

        assertEquals(POOL, most.get())
    }

    private companion object {
        const val POOL = 6
        const val LIMIT_SECONDS = 5L
        const val NOTICEABLE_MS = 20L
    }
}
