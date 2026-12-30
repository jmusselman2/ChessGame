package com.jmussel.chessgame.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The `game-updated` messages about a game that wait for the answer to a command sent in it
 * (`D121`).
 *
 * The server tells both players about an accepted command before it answers the one who sent it,
 * so that player hears of a version the answer is about to bring, and reading the game for it
 * would be for nothing. A message is therefore held while a command waits, and only its version is
 * kept, the highest if there are several. The version decides whether to read and is never shown
 * or stored as the game's (`D022`).
 *
 * Touched from the main dispatcher only, like the view model that owns it. [onLimit] is called
 * with the game and the held version when no answer has come within [ANSWER_LIMIT_MILLIS].
 */
internal class HeldGameUpdate(
    private val scope: CoroutineScope,
    private val onLimit: (gameId: String, version: Long) -> Unit,
) {
    private var waitingGameId: String? = null
    private var heldVersion: Long? = null
    private var limit: Job? = null

    /** Whether a command is waiting for its answer, in any game. */
    val commandWaiting: Boolean
        get() = waitingGameId != null

    /** Whether a command in [gameId] is waiting for its answer. */
    fun isWaiting(gameId: String): Boolean = waitingGameId == gameId

    /** A command in [gameId] has been sent. Only one waits at a time. */
    fun commandSent(gameId: String) {
        waitingGameId = gameId
    }

    /** Holds a message announcing [version]. The limit runs from the first one held. */
    fun hold(version: Long) {
        val gameId = waitingGameId ?: return
        heldVersion = maxOf(heldVersion ?: version, version)
        if (limit?.isActive == true) return

        limit =
            scope.launch {
                delay(ANSWER_LIMIT_MILLIS)
                val held = heldVersion ?: return@launch
                heldVersion = null
                onLimit(gameId, held)
            }
    }

    /** The command was answered, refused or lost: returns the version still held, if there is one. */
    fun commandEnded(): Long? {
        limit?.cancel()
        waitingGameId = null
        return heldVersion.also { heldVersion = null }
    }

    companion object {
        /**
         * The version a message without one stands for: higher than any answer or read can bring, so
         * it always leads to a read.
         */
        const val NO_VERSION = Long.MAX_VALUE

        /**
         * How long a held message waits for the command's answer before the game is read anyway.
         *
         * The server sends the message just before the answer, so the gap is normally short. A
         * shorter limit would add reads just when the server is slow; a longer one would leave an old
         * board on screen for longer when an answer stalls.
         */
        private const val ANSWER_LIMIT_MILLIS = 1_500L
    }
}
