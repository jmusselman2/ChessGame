@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.DrawClaim
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.server.api.CommandRejection
import com.jmussel.chessgame.server.api.CompletedGameReviewView
import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.api.RejectionReason
import com.jmussel.chessgame.server.auth.AuthenticatedUser
import com.jmussel.chessgame.server.auth.authenticatedUser
import com.jmussel.chessgame.server.commandLogLine
import com.jmussel.chessgame.server.db.DatabaseThreads
import com.jmussel.chessgame.server.db.GameSurroundings
import com.jmussel.chessgame.server.db.StoredGame
import com.jmussel.chessgame.server.realtime.RealtimeHub
import com.jmussel.chessgame.server.realtime.RealtimeMessage
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** A request to play a move: intent, never a board state (`ARCHITECTURE.md` §7). */
@Serializable
data class MakeMoveRequest(
    val expectedVersion: Long,
    val from: String,
    val to: String,
    val promotion: String? = null,
)

/** A request to take back the caller's latest move (`D016`). */
@Serializable
data class UndoMoveRequest(
    val expectedVersion: Long,
)

/** A request to restore the operation the latest Undo took back (`D092`). */
@Serializable
data class RedoRequest(
    val expectedVersion: Long,
)

/** Sending, accepting or declining an undo request (`D091`). */
@Serializable
data class UndoRequestCommand(
    val expectedVersion: Long,
)

/** What a finished game whose recorded moves cannot be projected answers review with. */
private const val REVIEW_UNAVAILABLE = "Review is not available for this game"

/** A draw offer, or an answer to one, decided at [expectedVersion] (`D097`). */
@Serializable
data class DrawOfferCommand(
    val expectedVersion: Long,
)

/** A request to give up the game. Final once accepted (`D018`). */
@Serializable
data class ResignRequest(
    val expectedVersion: Long,
)

/** A request to claim a draw the position allows (`D019`). */
@Serializable
data class ClaimDrawRequest(
    val expectedVersion: Long,
    val claim: String,
)

/**
 * Reading a game, playing a move in it, taking one back and redoing it, asking for and
 * answering an undo request, claiming a draw, and resigning.
 *
 * The client sends what it wants to happen; [GameCommandService] decides whether it may.
 * Nothing here trusts the request beyond its shape.
 *
 * Routes must sit behind authentication.
 */
fun Route.gameRoutes(
    commands: GameCommandService,
    realtime: RealtimeHub,
    onDatabaseThread: DatabaseThreads,
) {
    val views = GameViews(commands, onDatabaseThread)

    get("/games/{gameId}") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@get

        call.respondTo(onDatabaseThread { commands.load(caller.userId, gameId) }, caller, views)
    }

    // A finished game, ply by ply (`D100`, `M22.10`): participants only, and never a game still
    // being played, whose live board is the only view of it. A move whose recorded context
    // cannot be projected leaves review unavailable, never shown as coordinates.
    get("/games/{gameId}/review") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@get

        when (val result = onDatabaseThread { commands.load(caller.userId, gameId) }) {
            CommandResult.NoSuchGame -> call.respondText("No such game", status = HttpStatusCode.NotFound)
            CommandResult.NotAParticipant -> call.respondText("You are not playing this game", status = HttpStatusCode.Forbidden)
            is CommandResult.Applied ->
                if (!result.game.isComplete) {
                    call.respondText("A game being played has no review", status = HttpStatusCode.Conflict)
                } else {
                    val review = runCatching { CompletedGameReviewView.of(result.game) }
                    review.getOrNull()?.let { call.respond(it) } ?: run {
                        call.application.log.error("Game $gameId cannot be reviewed", review.exceptionOrNull())
                        call.respondText(REVIEW_UNAVAILABLE, status = HttpStatusCode.InternalServerError)
                    }
                }
            else -> call.respondText("No such game", status = HttpStatusCode.NotFound)
        }
    }

    post("/games/{gameId}/moves") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<MakeMoveRequest>()
        val move = request.toMoveOrNull()

        if (move == null) {
            call.respondText("Not a move", status = HttpStatusCode.BadRequest)
            return@post
        }

        call.respondTo(
            onDatabaseThread {
                commands.makeMove(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                    move,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/undo") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<UndoMoveRequest>()

        call.respondTo(
            onDatabaseThread {
                commands.undoMove(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/redo") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<RedoRequest>()

        call.respondTo(
            onDatabaseThread { commands.redo(caller.userId, gameId, request.expectedVersion) }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/undo-request") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<UndoRequestCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.requestUndo(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/undo-request/accept") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<UndoRequestCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.acceptUndo(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/undo-request/decline") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<UndoRequestCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.declineUndo(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/draw-offer") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<DrawOfferCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.offerDraw(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/draw-offer/accept") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<DrawOfferCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.acceptDraw(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/draw-offer/decline") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<DrawOfferCommand>()

        call.respondTo(
            onDatabaseThread {
                commands.declineDraw(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/resignation") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<ResignRequest>()

        call.respondTo(
            onDatabaseThread {
                commands.resign(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }

    post("/games/{gameId}/draw-claims") {
        val caller = call.authenticatedUser()
        val gameId = call.gameId() ?: return@post

        val request = call.receive<ClaimDrawRequest>()
        val claim = DrawClaim.entries.firstOrNull { it.name.equals(request.claim, ignoreCase = true) }

        if (claim == null) {
            call.respondText("Not a draw claim", status = HttpStatusCode.BadRequest)
            return@post
        }

        call.respondTo(
            onDatabaseThread {
                commands.claimDraw(
                    caller.userId,
                    gameId,
                    request.expectedVersion,
                    claim,
                )
            }.also { call.announce(it, caller, realtime) },
            caller,
            views,
        )
    }
}

/**
 * Turns a command result into a response.
 *
 * Every refusal that has a game to show sends the canonical state with it, so a client that
 * got something wrong — a stale version above all — can correct itself from the reply
 * without a second request.
 */
private suspend fun ApplicationCall.respondTo(
    result: CommandResult,
    caller: AuthenticatedUser,
    views: GameViews,
) {
    log(result, caller)

    when (result) {
        is CommandResult.Applied ->
            respond(views.of(result.game, caller, result.surroundings))

        CommandResult.NoSuchGame ->
            respondText("No such game", status = HttpStatusCode.NotFound)

        CommandResult.NotAParticipant ->
            respondText("You are not playing this game", status = HttpStatusCode.Forbidden)

        is CommandResult.GameOver ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.GAME_OVER,
                "This game has finished",
                result.game,
                caller,
                views,
            )

        is CommandResult.NotYourTurn ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.NOT_YOUR_TURN,
                "It is not your move",
                result.game,
                caller,
                views,
            )

        is CommandResult.StaleVersion ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.STALE_VERSION,
                "This game is at version ${result.game.version}",
                result.game,
                caller,
                views,
            )

        is CommandResult.IllegalMove ->
            reject(
                HttpStatusCode.UnprocessableEntity,
                RejectionReason.ILLEGAL_MOVE,
                "${result.move} is not legal here",
                result.game,
                caller,
                views,
            )

        is CommandResult.NoSuchClaim ->
            reject(
                HttpStatusCode.UnprocessableEntity,
                RejectionReason.NO_SUCH_CLAIM,
                "No ${result.claim} draw can be claimed here",
                result.game,
                caller,
                views,
            )

        is CommandResult.NothingToUndo ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.NOTHING_TO_UNDO,
                "You have no move to take back",
                result.game,
                caller,
                views,
            )

        is CommandResult.CannotRequestUndo ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.CANNOT_REQUEST_UNDO,
                "You cannot ask to undo now",
                result.game,
                caller,
                views,
            )

        is CommandResult.NoUndoRequest ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.NO_UNDO_REQUEST,
                "No undo request is waiting for you",
                result.game,
                caller,
                views,
            )

        is CommandResult.NothingToRedo ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.NOTHING_TO_REDO,
                "You have nothing to redo",
                result.game,
                caller,
                views,
            )

        is CommandResult.CannotOfferDraw ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.CANNOT_OFFER_DRAW,
                "You cannot offer a draw now",
                result.game,
                caller,
                views,
            )

        is CommandResult.NoDrawOffer ->
            reject(
                HttpStatusCode.Conflict,
                RejectionReason.NO_DRAW_OFFER,
                "No draw offer is waiting for you",
                result.game,
                caller,
                views,
            )
    }
}

/**
 * Records what the server decided about a command.
 *
 * A refusal is the interesting case and is logged at `INFO`: "this player asked at version
 * 7 and the game was at 8" is a complete account of what went wrong, and none of it is a
 * secret. An accepted command is logged at `DEBUG`, because the write itself is already
 * recorded as an audit event (`D020`) and a busy game would otherwise fill the log.
 */
private fun ApplicationCall.log(
    result: CommandResult,
    caller: AuthenticatedUser,
) {
    val game = result.gameOrNull() ?: return
    val line =
        commandLogLine(
            action = "${request.httpMethod.value} ${request.path()}",
            userId = caller.userId,
            gameId = game.id,
            expectedVersion = game.version,
            outcome = result::class.simpleName.orEmpty(),
        )

    if (result is CommandResult.Applied) {
        application.log.debug(line)
    } else {
        application.log.info(line)
    }
}

/** The game a result is about, or `null` when the server never found one. */
private fun CommandResult.gameOrNull(): StoredGame? =
    when (this) {
        is CommandResult.Applied -> game
        is CommandResult.GameOver -> game
        is CommandResult.NotYourTurn -> game
        is CommandResult.StaleVersion -> game
        is CommandResult.IllegalMove -> game
        is CommandResult.NoSuchClaim -> game
        is CommandResult.NothingToUndo -> game
        is CommandResult.CannotRequestUndo -> game
        is CommandResult.NoUndoRequest -> game
        is CommandResult.NothingToRedo -> game
        is CommandResult.CannotOfferDraw -> game
        is CommandResult.NoDrawOffer -> game
        CommandResult.NoSuchGame, CommandResult.NotAParticipant -> null
    }

private suspend fun ApplicationCall.gameId(): Uuid? {
    val raw = parameters["gameId"].orEmpty()
    val parsed = runCatching { Uuid.parse(raw) }.getOrNull()

    if (parsed == null) {
        respondText("Not a game id", status = HttpStatusCode.BadRequest)
    }
    return parsed
}

private fun MakeMoveRequest.toMoveOrNull(): Move? {
    val fromSquare = Square.parseOrNull(from) ?: return null
    val toSquare = Square.parseOrNull(to) ?: return null
    val promotionPiece =
        promotion?.let { name ->
            PieceType.PROMOTION_CHOICES.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: return null
        }

    return runCatching { Move(fromSquare, toSquare, promotionPiece) }.getOrNull()
}

/** Sends a refusal with the canonical state attached, so the caller can correct itself. */
private suspend fun ApplicationCall.reject(
    status: HttpStatusCode,
    reason: RejectionReason,
    message: String,
    game: StoredGame,
    caller: AuthenticatedUser,
    views: GameViews,
) = respond(
    status,
    CommandRejection(
        reason = reason,
        message = message,
        game = views.of(game, caller),
    ),
)

/**
 * The game as [caller] sees it, opponent and all, and whether its series goes on.
 *
 * A load has read those with the game, and an accepted command knows them from its locks and the
 * remembered usernames. They are read here for a refusal, whose answer has to be current, and when a
 * name is not known yet: once the command is committed and announced, so only its sender waits.
 */
private class GameViews(
    private val commands: GameCommandService,
    private val onDatabaseThread: DatabaseThreads,
) {
    suspend fun of(
        game: StoredGame,
        caller: AuthenticatedUser,
        read: GameSurroundings? = null,
    ): GameView {
        val surroundings = read ?: onDatabaseThread { commands.surroundingsOf(game) }

        return viewFor(caller.userId, game, surroundings)
    }
}

/** [game] as [viewer], one of its players, may see it. */
private fun viewFor(
    viewer: Uuid,
    game: StoredGame,
    surroundings: GameSurroundings,
): GameView {
    val opponentId = game.opponentOf(viewer)
    val opponent = requireNotNull(surroundings.players.find { it.id == opponentId }) { "A game always has two players" }

    return GameView.of(game, viewer, opponent, seriesActive = surroundings.seriesActive)
}

/**
 * Announces [caller]'s accepted command to both players' open connections.
 *
 * The opponent's message brings the game as they may see it, so that they need not ask for it
 * (`D123`). It is left out, and they read the game instead, when that would make them wait: a
 * player's name is not known yet and would have to be read. [caller] is told only that the game
 * changed: the answer to the command has it, and a second device of theirs reads it. A refused
 * command changed nothing, so there is nothing to announce.
 *
 * Delivery is best-effort and deliberately not part of accepting the command — a move is
 * accepted whether or not anyone is listening (`D022`).
 */
private suspend fun ApplicationCall.announce(
    result: CommandResult,
    caller: AuthenticatedUser,
    realtime: RealtimeHub,
) {
    if (result !is CommandResult.Applied) return

    val game = result.game
    val opponent = game.opponentOf(caller.userId)
    val view =
        result.surroundings?.takeIf { realtime.connectionCount(opponent) > 0 }?.let { surroundings ->
            try {
                viewFor(opponent, game, surroundings)
            } catch (failure: Exception) {
                // The command is saved, and the opponent has to hear of it whatever else is wrong.
                application.log.error("Game ${game.id} could not be put in its announcement", failure)
                null
            }
        }

    realtime.publish(
        mapOf(
            caller.userId to RealtimeMessage.gameUpdated(game.id, game.version),
            opponent to RealtimeMessage.gameUpdated(game.id, game.version, view),
        ),
    )
}
