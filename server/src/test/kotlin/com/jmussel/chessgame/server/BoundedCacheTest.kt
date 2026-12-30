package com.jmussel.chessgame.server

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoundedCacheTest {
    @Test
    fun itForgetsWhatWasUsedLongestAgoOnceItIsFull() {
        val cache = BoundedCache<String, Int>(maximumSize = 2)
        cache["a"] = 1
        cache["b"] = 2
        assertEquals(1, cache["a"])

        cache["c"] = 3

        assertNull(cache["b"], "used before a was")
        assertEquals(listOf(1, 3), listOf(cache["a"], cache["c"]))
    }

    @Test
    fun aNewValueReplacesTheOldOneAndARemovedOneIsGone() {
        val cache = BoundedCache<String, Int>(maximumSize = 2)
        cache["a"] = 1
        cache["a"] = 2
        assertEquals(2, cache["a"])

        cache.remove("a")

        assertNull(cache["a"])
    }

    /** Reading also reorders the entries, so unguarded use from two threads could break the map. */
    @Test
    fun threadsMayUseItTogether() {
        val cache = BoundedCache<Int, Int>(maximumSize = 50)
        val threads = Executors.newFixedThreadPool(THREADS)
        try {
            threads
                .invokeAll(
                    List(THREADS) { offset ->
                        Callable {
                            repeat(ROUNDS) { round ->
                                val key = (round + offset) % 100
                                cache[key] = key
                                val found = cache[(round * 7 + offset) % 100]
                                check(found == null || found == (round * 7 + offset) % 100)
                            }
                        }
                    },
                ).forEach { it.get(LIMIT_SECONDS, TimeUnit.SECONDS) }
        } finally {
            threads.shutdownNow()
        }

        assertEquals(50, (0 until 100).count { cache[it] != null })
    }

    private companion object {
        const val THREADS = 4
        const val ROUNDS = 20_000
        const val LIMIT_SECONDS = 30L
    }
}
