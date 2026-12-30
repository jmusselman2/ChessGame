package com.jmussel.chessgame.app

import android.content.Context
import com.jmussel.chessgame.BuildConfig
import com.jmussel.chessgame.ai.AlphaBetaEngine
import com.jmussel.chessgame.ai.ChessEngine
import com.jmussel.chessgame.api.ChessApiClient
import com.jmussel.chessgame.api.ChessRealtimeClient
import com.jmussel.chessgame.api.ChessServerConfig
import com.jmussel.chessgame.api.RealtimeSource
import com.jmussel.chessgame.api.ServerWakePolicy
import com.jmussel.chessgame.api.webSocketPingInterval
import com.jmussel.chessgame.auth.AnonymousAuthenticator
import com.jmussel.chessgame.auth.DataStoreSessionStore
import com.jmussel.chessgame.auth.SessionStore
import com.jmussel.chessgame.auth.SupabaseAuthClient
import com.jmussel.chessgame.auth.SupabaseConfig
import com.jmussel.chessgame.feedback.AndroidFeedbackOutput
import com.jmussel.chessgame.feedback.FeedbackOutput
import com.jmussel.chessgame.feedback.SilentFeedbackOutput
import com.jmussel.chessgame.local.LocalGameStore
import com.jmussel.chessgame.local.openLocalGameStore
import com.jmussel.chessgame.settings.DataStoreSettingsStore
import com.jmussel.chessgame.settings.InMemorySettingsStore
import com.jmussel.chessgame.settings.SettingsStore
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The longest one HTTP request may take, from sending it to having the whole reply.
 *
 * OkHttp's own timeouts limit only the TCP connect and the gap between two reads, ten
 * seconds each. Nothing limits a DNS lookup, a wait for a connection, or a reply that keeps
 * arriving a few bytes at a time, and without an overall limit one such request can stall
 * forever. `withServerWake` checks its deadline only between attempts, so that one request
 * held startup on "Waking the server…" for minutes on a real device (`M17.8`, `D074`).
 *
 * Three times OkHttp's read timeout, so it never cuts off a request that is still making
 * ordinary progress. It exists for the stalls nothing else catches.
 */
val httpRequestTimeout: Duration = 30.seconds

/**
 * The long-lived objects the screens are built from: one HTTP client, the anonymous
 * session, the connection to the Chess server, and the store for local games.
 *
 * They are made once and handed down, never built inside a composable, because a client
 * created during composition would be created again on every recomposition and never
 * closed. [ChessAppViewModel] owns an instance and closes it when the app's state is
 * discarded; the realtime client added in `M14.12` belongs here too.
 *
 * Both APIs this app talks to are JSON read leniently, so a single [HttpClient] serves
 * both — Supabase auth and the Chess server (`D004`, `D006`).
 */
class ChessAppDependencies(
    val serverConfig: ChessServerConfig,
    val supabaseConfig: SupabaseConfig,
    private val httpClient: HttpClient,
    sessionStore: SessionStore,
    /** Where games whose players are all on this device are kept (`D084`). */
    val localGameStore: LocalGameStore,
    realtime: RealtimeSource? = null,
    wakePolicy: ServerWakePolicy = ServerWakePolicy(),
    /** Where the local-game store's blocking calls run. A test passes its own dispatcher. */
    val localGameDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Chooses the computer's moves (`D086`). Seeded afresh each launch, so games vary; a
     * test passes a deterministic engine.
     */
    val chessEngine: ChessEngine = AlphaBetaEngine(seed = Random.nextLong()),
    /** Where the engine thinks: never the main thread. */
    val engineDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** This installation's own choices, the theme first (`D108`). Tests keep them in memory. */
    val settingsStore: SettingsStore = InMemorySettingsStore(),
    /** Where cues become sound and vibration (`M23.7`). Tests hear nothing unless they listen. */
    val feedbackOutput: FeedbackOutput = SilentFeedbackOutput,
    /** Whether the device's animations are on (`D112`); tests have them off unless they say so. */
    val animationsOn: () -> Boolean = { false },
) : AutoCloseable {
    /** Keeps one anonymous account alive across launches (`D006`). */
    val authenticator: AnonymousAuthenticator =
        AnonymousAuthenticator(
            client = SupabaseAuthClient(supabaseConfig, httpClient),
            store = sessionStore,
        )

    /**
     * The access token to send, asked for per call rather than captured.
     *
     * One provider for everything that authenticates: the HTTP client uses it now and the
     * WebSocket client (`M14.12`) uses the same one, so a token that nears expiry hours
     * into a session is refreshed underneath both without rebuilding anything.
     */
    val accessToken: suspend () -> String = { authenticator.currentSession().accessToken }

    /** The Chess server, which is authoritative for every game (`D004`). */
    val chessApi: ChessApiClient =
        ChessApiClient(
            config = serverConfig,
            httpClient = httpClient,
            accessToken = accessToken,
        )

    /** Restores or creates the session, then asks the server who it belongs to (`M14.6`). */
    val startup: AppStartup = AppStartup(supabaseConfig, authenticator, chessApi, wakePolicy)

    /**
     * Where realtime updates come from.
     *
     * The same client and the same token provider as everything else: a message on this
     * socket is a nudge to reload over HTTPS (`D022`), or brings the game it is about (`D123`).
     * A test supplies its own source, so what the app does with a message is checked without a socket.
     */
    val realtime: RealtimeSource = realtime ?: ChessRealtimeClient(serverConfig, httpClient, accessToken)

    /** Releases the HTTP client and the connections it is holding. */
    override fun close() {
        httpClient.close()
    }

    companion object {
        /**
         * The real dependencies, reading the Supabase and Chess server configuration baked
         * in at build time.
         *
         * Takes the application context, never an `Activity`, so nothing here keeps a
         * destroyed screen alive.
         */
        fun create(context: Context): ChessAppDependencies =
            ChessAppDependencies(
                // Only a debug build may talk to a development server in the clear, which is
                // what its network security configuration permits and no other build's does
                // (`D033`). Passing the same fact here turns a beta built without
                // `-PchessServerUrl` into an immediate, named failure rather than every
                // request failing for an unexplained reason (`M15.4`).
                serverConfig =
                    ChessServerConfig(
                        baseUrl = BuildConfig.CHESS_SERVER_URL,
                        allowCleartext = BuildConfig.DEBUG,
                    ),
                supabaseConfig = SupabaseConfig(url = BuildConfig.SUPABASE_URL, anonKey = BuildConfig.SUPABASE_ANON_KEY),
                httpClient = defaultHttpClient(),
                sessionStore = DataStoreSessionStore(context.applicationContext),
                localGameStore = openLocalGameStore(context),
                settingsStore = DataStoreSettingsStore(context.applicationContext),
                feedbackOutput = AndroidFeedbackOutput(context.applicationContext),
                animationsOn = {
                    android.provider.Settings.Global.getFloat(
                        context.applicationContext.contentResolver,
                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    ) != 0f
                },
            )

        /**
         * One client for both APIs and the socket, lenient about fields it does not know, with
         * an overall limit on every HTTP request ([httpRequestTimeout]).
         *
         * The engine is named rather than resolved from the classpath, because the keepalive
         * below is an OkHttp setting and only OkHttp honours it. Ktor's own
         * `WebSockets { pingIntervalMillis }` does nothing here: `OkHttpWebsocketSession` is
         * already a `DefaultWebSocketSession`, so the plugin hands it back unwrapped and
         * never gives it a pinger, and the engine only ever *reads* the interval off the
         * `OkHttpClient`. The one thing that actually sends a ping and fails a socket whose
         * pong never comes is OkHttp's `pingInterval` (`M16.6`).
         *
         * [pingInterval] is a parameter so a test can choose a period it can afford to wait
         * out, and choose none at all to show what the app did before.
         */
        fun defaultHttpClient(
            pingInterval: Duration = webSocketPingInterval,
            requestTimeout: Duration = httpRequestTimeout,
        ): HttpClient =
            HttpClient(OkHttp) {
                engine {
                    config { pingInterval(pingInterval.inWholeMilliseconds, TimeUnit.MILLISECONDS) }
                }
                installAppPlugins(requestTimeout)
            }
    }
}

/**
 * What every client the app talks through carries, whichever engine is underneath.
 *
 * Kept apart from the engine so a test can put exactly this in front of a `MockEngine`.
 * [requestTimeout] is a parameter for the same reason as the ping interval: a test chooses
 * a limit it can afford to wait out, and [Duration.INFINITE] to show what the app did
 * before it had one.
 */
internal fun HttpClientConfig<*>.installAppPlugins(requestTimeout: Duration) {
    install(ContentNegotiation) { json(ChessApiClient.Json) }
    install(WebSockets)
    // Ktor leaves WebSocket requests out of the request timeout, so the realtime socket,
    // which stays open for as long as the app does, is not cut off by it. Its liveness is
    // the ping interval's job (`M16.6`).
    install(HttpTimeout) { requestTimeoutMillis = requestTimeout.inWholeMilliseconds }
}
