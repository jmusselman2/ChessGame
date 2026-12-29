@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.db

import com.jmussel.chessgame.core.chess.ChessGame
import kotlin.test.assertNotNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Saves [game] over whatever game [id] is now, as a command that read it at [expectedVersion] would.
 *
 * The read takes no lock and the version is the caller's claim, so it is the guarded write in
 * [GameRepository.save] that has to refuse a stale one. Returns the new version.
 */
fun GameRepository.save(
    id: Uuid,
    expectedVersion: Long,
    game: ChessGame,
    auditEvent: String? = null,
): Long = save(assertNotNull(load(id)).copy(version = expectedVersion), game, auditEvent).version
