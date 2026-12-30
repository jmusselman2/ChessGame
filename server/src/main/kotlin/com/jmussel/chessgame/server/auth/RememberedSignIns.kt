package com.jmussel.chessgame.server.auth

import com.jmussel.chessgame.server.BoundedCache
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.HexFormat

/**
 * The sign-ins the server has fully checked in the last three minutes (`D122`), so that the requests
 * of a player who is playing need neither the token's signature checked again nor a trip to the
 * database to know who they are.
 *
 * An entry lasts [LIFETIME] from its check, however often it is used, and never past its token's own
 * expiry. It is found by a hash of the token: the token itself is a credential and is not kept.
 *
 * **Only for a caller who has a username.** An installation without one can be attached to another
 * user at any moment, and its first user is then deleted (`D083`). One with a username stays that
 * user. If that ever changes, whatever changes it has to clear the entry here.
 */
class RememberedSignIns(
    maximumSize: Int = MAXIMUM_SIZE,
    private val clock: () -> Instant = Instant::now,
) {
    private data class SignIn(
        val user: AuthenticatedUser,
        val until: Instant,
    )

    private val signIns = BoundedCache<String, SignIn>(maximumSize)

    /** Now, for the start of a full check that [remember] is told about once it has succeeded. */
    fun now(): Instant = clock()

    /** Who [token] was found to be, or `null` when that has to be checked. */
    fun find(token: String): AuthenticatedUser? {
        val key = keyOf(token)
        val signIn = signIns[key] ?: return null
        if (clock() < signIn.until) return signIn.user

        signIns.remove(key)
        return null
    }

    /** Remembers that [token], which expires at [expiresAt], was found to be [user] by a check begun at [checkedAt]. */
    fun remember(
        token: String,
        user: AuthenticatedUser,
        expiresAt: Instant,
        checkedAt: Instant,
    ) {
        signIns[keyOf(token)] = SignIn(user, until = minOf(checkedAt + LIFETIME, expiresAt))
    }

    companion object {
        /** How long a sign-in is remembered after its check. */
        val LIFETIME: Duration = Duration.ofMinutes(3)

        /** Far more players than the beta has, and at most about two megabytes. */
        private const val MAXIMUM_SIZE = 5_000

        /** The SHA-256 of [token], in hexadecimal. */
        internal fun keyOf(token: String): String =
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.toByteArray()))
    }
}
