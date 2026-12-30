@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.user

import com.jmussel.chessgame.server.db.UserRepository
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Records that a user was active, without turning every request into a write.
 *
 * Every authenticated request is meaningful activity — a move, an undo, opening the app
 * (`PRODUCT.md`). Writing `last_seen_at` on each one would be the continuous heartbeat
 * `D010` rules out, so a write happens at most once per [throttle] per user and the rest
 * are dropped. The stored value is therefore accurate to within [throttle], which is all
 * anything needs it for.
 *
 * A window is only spent by a write that actually landed. A dropped request is dropped
 * because the activity behind it is already recorded; if the write failed, nothing was
 * recorded, and throttling the next request would turn one database failure into
 * [throttle] of silently missing activity.
 */
class LastSeenTracker(
    private val users: UserRepository,
    private val throttle: Duration = DEFAULT_THROTTLE,
    private val clock: () -> Instant = Instant::now,
) {
    private val lastWritten = ConcurrentHashMap<Uuid, Instant>()

    /**
     * Notes activity by [userId], writing it through only if the last write was long
     * enough ago. Returns whether it wrote.
     *
     * A failed write gives its window back and is rethrown (`D043`); whether it matters is
     * the caller's decision. The authentication provider logs it and lets the request go on
     * (`D080`).
     */
    fun record(userId: Uuid): Boolean {
        val now = clock()
        val previous = lastWritten[userId]

        if (!isDue(previous, now)) return false

        // Whoever wins this replacement does the write; a concurrent caller sees the new
        // timestamp and skips.
        val won =
            if (previous == null) {
                lastWritten.putIfAbsent(userId, now) == null
            } else {
                lastWritten.replace(userId, previous, now)
            }

        if (!won) return false

        try {
            users.touchLastSeen(userId, now)
        } catch (failure: Throwable) {
            // The claim was a promise to write, and it was not kept. Hand the window back
            // so the next request writes instead of being dropped behind a value that was
            // never stored.
            giveBackTheWindow(userId, claimed = now, previous = previous)
            throw failure
        }

        return true
    }

    /**
     * Whether [record] would try to write now, without touching the database. A caller that is not
     * on a database thread asks this first, and goes to one only for a write.
     */
    fun isDue(userId: Uuid): Boolean = isDue(lastWritten[userId], clock())

    private fun isDue(
        previous: Instant?,
        now: Instant,
    ): Boolean = previous == null || Duration.between(previous, now) >= throttle

    /**
     * Undoes a claim whose write failed, unless a later caller has already taken the window
     * for itself — that caller's claim is the current one and is not ours to reverse.
     */
    private fun giveBackTheWindow(
        userId: Uuid,
        claimed: Instant,
        previous: Instant?,
    ) {
        if (previous == null) {
            lastWritten.remove(userId, claimed)
        } else {
            lastWritten.replace(userId, claimed, previous)
        }
    }

    /** Forgets what has been written, so the next activity writes again. */
    fun reset() = lastWritten.clear()

    companion object {
        /** How long to wait between writes for one user. */
        val DEFAULT_THROTTLE: Duration = Duration.ofMinutes(5)
    }
}
