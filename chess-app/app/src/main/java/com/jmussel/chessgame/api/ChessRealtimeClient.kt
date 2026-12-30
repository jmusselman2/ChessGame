package com.jmussel.chessgame.api

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * How often this app pings the server over an open realtime socket.
 *
 * A socket can die without ever being closed: a free instance spins down (`D032`) or an
 * intermediary drops the connection, and no close frame is ever sent. Nothing arrives, but
 * nothing ends either, so a client that only ever *reacts* keeps a position the server has
 * moved past and can go on saying "Your move" when the move is no longer the player's
 * (`M16.6`). Only traffic the client sends itself can find that out.
 *
 * Matched to the server's own `webSocketPingPeriod`, which pings on the same period from
 * the other side (`installRealtimeWebSockets`). The server's pings already wake this
 * device's radio every 30 s, so pinging back on that period costs no extra wake-up, and it
 * bounds staleness at two periods: the ping that goes unanswered is noticed when the next
 * one falls due.
 */
val webSocketPingInterval: Duration = 30.seconds

/**
 * What the server pushes down the realtime connection.
 *
 * A `game-updated` says which game changed and which version it reached. [version] is a fact about
 * the game, not the game. When the opponent changed it, [game] is usually the game itself, as this
 * player's own read would answer (`D123`). Without it the canonical state is fetched over HTTPS
 * (`D022`), which is also all that a server from before it can offer.
 */
@Serializable
data class RealtimeMessageDto(
    val type: String,
    val gameId: String? = null,
    val version: Long? = null,
    val game: GameViewDto? = null,
) {
    companion object {
        /** Sent once when a connection is accepted, so a client knows it is live. */
        const val CONNECTED: String = "connected"

        /** Sent when a game the client plays in has changed. */
        const val GAME_UPDATED: String = "game-updated"

        /**
         * The message in [text], or `null` when it is not one this app can read. A message whose game
         * cannot be read still says that the game changed, so only the game is dropped.
         */
        fun parse(text: String): RealtimeMessageDto? {
            val message = runCatching { ChessApiClient.Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null

            return decoded(message) ?: decoded(JsonObject(message - "game"))
        }

        private fun decoded(message: JsonObject): RealtimeMessageDto? =
            runCatching { ChessApiClient.Json.decodeFromJsonElement(serializer(), message) }.getOrNull()
    }
}

/**
 * Where realtime messages come from.
 *
 * An interface with two implementations and no third planned: the real socket, and a
 * source a test can drive. Without it, testing what the app does with a message would mean
 * standing up a WebSocket server in a unit test.
 */
fun interface RealtimeSource {
    /**
     * Messages from one connection, ending when that connection does.
     *
     * Collecting connects; cancelling the collection closes the connection. The flow
     * completing means the connection dropped, which is the caller's cue to reconnect.
     */
    fun messages(): Flow<RealtimeMessageDto>
}

/**
 * The app's realtime connection to the Chess server.
 *
 * One socket carries updates for every game the player is in. Nothing is decided here: a message
 * says a game changed, with the game when the server could add it (`D123`), and the app reloads
 * that game over HTTPS when it needs to (`D022`). The access token is asked for at connect time through the
 * same provider the HTTP calls use, so a socket opened hours into a session carries a
 * current token (`D006`).
 */
class ChessRealtimeClient(
    private val config: ChessServerConfig,
    private val httpClient: HttpClient,
    private val accessToken: suspend () -> String,
) : RealtimeSource {
    override fun messages(): Flow<RealtimeMessageDto> =
        channelFlow {
            // Asked for before the socket opens, so a connection made hours into a session
            // carries a current token rather than the one the app started with.
            val token = accessToken()

            httpClient.webSocket(
                urlString = config.webSocketUrl(PATH),
                request = { header(HttpHeaders.Authorization, "Bearer $token") },
            ) {
                for (frame in incoming) {
                    val text = (frame as? Frame.Text)?.readText() ?: continue

                    // A frame this app cannot read is not worth dropping the connection for:
                    // a newer server may send message types it has never heard of.
                    RealtimeMessageDto.parse(text)?.let { send(it) }
                }
            }
        }

    private companion object {
        const val PATH = "/ws"
    }
}
