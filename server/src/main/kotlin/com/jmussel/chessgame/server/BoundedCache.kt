package com.jmussel.chessgame.server

/**
 * At most [maximumSize] values, kept in memory by key. Once it is full, whatever was used longest
 * ago makes room. Any thread may use it.
 *
 * What it holds never leaves this process and never goes out of date by itself: whoever keeps
 * something here says why that is safe.
 */
class BoundedCache<K : Any, V : Any>(
    private val maximumSize: Int,
) {
    private val entries =
        object : LinkedHashMap<K, V>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: Map.Entry<K, V>): Boolean = size > maximumSize
        }

    operator fun get(key: K): V? = synchronized(entries) { entries[key] }

    operator fun set(
        key: K,
        value: V,
    ) {
        synchronized(entries) { entries[key] = value }
    }

    fun remove(key: K) {
        synchronized(entries) { entries.remove(key) }
    }

    private companion object {
        const val INITIAL_CAPACITY = 16
        const val LOAD_FACTOR = 0.75f
    }
}
