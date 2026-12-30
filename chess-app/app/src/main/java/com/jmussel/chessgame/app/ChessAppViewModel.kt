package com.jmussel.chessgame.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.jmussel.chessgame.api.ChessApiClient
import com.jmussel.chessgame.api.ChessApiException
import com.jmussel.chessgame.api.ChessCommandRefusedException
import com.jmussel.chessgame.api.CurrentUserDto
import com.jmussel.chessgame.api.DashboardEntryDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.GroupSummaryDto
import com.jmussel.chessgame.api.ListedUserDto
import com.jmussel.chessgame.api.RealtimeMessageDto
import com.jmussel.chessgame.api.ServerWakePolicy
import com.jmussel.chessgame.api.ServerWaking
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.api.withServerWake
import com.jmussel.chessgame.computer.ComputerGame
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.feedback.Cue
import com.jmussel.chessgame.feedback.Cues
import com.jmussel.chessgame.local.LocalGameChange
import com.jmussel.chessgame.local.LocalGameSession
import com.jmussel.chessgame.local.StoredLocalGame
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.settings.Appearance
import com.jmussel.chessgame.settings.FeedbackSettings
import com.jmussel.chessgame.ui.allusers.AllUsers
import com.jmussel.chessgame.ui.allusers.AllUsersUiState
import com.jmussel.chessgame.ui.board.BoardMotion
import com.jmussel.chessgame.ui.board.BoardMotions
import com.jmussel.chessgame.ui.board.BoardRendering
import com.jmussel.chessgame.ui.board.BoardUiState
import com.jmussel.chessgame.ui.board.LocalGameUiState
import com.jmussel.chessgame.ui.dashboard.DashboardMessages
import com.jmussel.chessgame.ui.dashboard.DashboardRow
import com.jmussel.chessgame.ui.dashboard.DashboardUiState
import com.jmussel.chessgame.ui.dashboard.FriendRow
import com.jmussel.chessgame.ui.friends.Friends
import com.jmussel.chessgame.ui.friends.FriendsUiState
import com.jmussel.chessgame.ui.game.AfterGame
import com.jmussel.chessgame.ui.game.BoardTap
import com.jmussel.chessgame.ui.game.GameSync
import com.jmussel.chessgame.ui.game.LiveUpdates
import com.jmussel.chessgame.ui.game.OnlineGame
import com.jmussel.chessgame.ui.game.OnlineGameState
import com.jmussel.chessgame.ui.groups.GroupUiState
import com.jmussel.chessgame.ui.groups.Groups
import com.jmussel.chessgame.ui.groups.GroupsUiState
import com.jmussel.chessgame.ui.history.HistoryMessages
import com.jmussel.chessgame.ui.history.HistoryUiState
import com.jmussel.chessgame.ui.localhistory.PastLocalGamesUiState
import com.jmussel.chessgame.ui.onboarding.UsernameClaim
import com.jmussel.chessgame.ui.onboarding.UsernameOnboarding
import com.jmussel.chessgame.ui.profile.ProfileUiState
import com.jmussel.chessgame.ui.review.GameReview
import com.jmussel.chessgame.ui.review.GameReviews
import com.jmussel.chessgame.ui.review.OnlineReviewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow

/**
 * What the application is showing and what it is built from.
 *
 * A `ViewModel` because the answer outlives the `Activity`: rotating the device must not
 * sign in again or drop the HTTP client, and nothing here holds an `Activity` reference,
 * so a recreated screen attaches to the state already there. When the state is finally
 * discarded — the app really is going away — [ChessAppDependencies] is closed with it.
 *
 * After the process itself is recreated there is no state to attach to and the app starts
 * at [Destination.Startup] again, which restores the stored session and lands on the
 * dashboard (`M14.6`).
 */
class ChessAppViewModel(
    private val dependencies: ChessAppDependencies,
    private val wakePolicy: ServerWakePolicy = ServerWakePolicy(),
) : ViewModel() {
    /** Which screen is showing, and what is behind it. */
    var navigation: AppNavigation by mutableStateOf(AppNavigation())
        private set

    /** How far getting a session and an identity has got. */
    var startup: StartupState by mutableStateOf(StartupState.Loading)
        private set

    /**
     * When this model was made, on the monotonic clock: in practice, when the app launched.
     *
     * The launch splash measures its limit from here rather than from an activity, because
     * an activity recreated mid-launch (a device turning as the app opens) is still the
     * same launch, and this model outlives it.
     */
    val createdAtNanos: Long = System.nanoTime()

    /** Who the server says the player is, once startup has asked it. */
    var currentUser: CurrentUserDto? by mutableStateOf(null)
        private set

    /** How far claiming a username has got. */
    var usernameClaim: UsernameClaim by mutableStateOf(UsernameClaim.Idle)
        private set

    /** The home screen: the active series, and what is happening to them. */
    var dashboard: DashboardUiState by mutableStateOf(DashboardUiState())
        private set

    /** The friends screen: who they are, and what is happening on it. */
    var friends: FriendsUiState by mutableStateOf(FriendsUiState())
        private set

    /** The "All users" page, a testing aid (`D071`): who could be added, and what happened. */
    var allUsers: AllUsersUiState by mutableStateOf(AllUsersUiState())
        private set

    /** The groups screen: the groups the player is in, and what is happening on it (`D076`). */
    var groups: GroupsUiState by mutableStateOf(GroupsUiState())
        private set

    /** The group open now: its members and the player's friends, and what is happening on it. */
    var group: GroupUiState by mutableStateOf(GroupUiState())
        private set

    /** The history screen: what has been played, and what is happening to the list of it. */
    var history: HistoryUiState by mutableStateOf(HistoryUiState())
        private set

    /** The game screen: the canonical state as far as it has been read, or `null` before any game has been opened. */
    var game: OnlineGameState? by mutableStateOf(null)
        private set

    /** The realtime connection, which the game screen reports on once it has dropped (`M21.15`). */
    var liveUpdates: LiveUpdates by mutableStateOf(LiveUpdates.Connecting)
        private set

    /** A player's request to stop waiting out the reconnect pause ([reconnectNow]). */
    private val reconnectRequests = Channel<Unit>(Channel.CONFLATED)

    /**
     * The local pass-and-play game on screen.
     *
     * Saved on the device as it is played (`D084`, `M21.2`): opening the local game resumes
     * the unfinished one, and Back, closing the app or losing the process leave it saved.
     * Held here as well so a rotation keeps the screen exactly as it was (`D073`).
     */
    var localGame: LocalGameUiState by mutableStateOf(LocalGameUiState())
        private set

    /** Keeps the saved local game in step with [localGame]. */
    private val localGames = LocalGameSession(dependencies.localGameStore, dependencies.localGameDispatcher)

    /** Reading or starting the local game, while that is under way. */
    private var localGameJob: Job? = null

    /** The stored game [localGame] shows, once it has been read or started. */
    private var localGameId: Long? = null

    /**
     * The game against the computer (`D086`, `M21.6`): its state, the engine's turns,
     * takeback and saving. `M21.7` gives it a screen and an entry.
     */
    val computerGame =
        ComputerGame(
            localGames,
            dependencies.chessEngine,
            viewModelScope,
            dependencies.engineDispatcher,
            // The computer's reply is saved and, until `M23.8` animates the human's move, cued at once.
            onChange = { before, after, human ->
                computerMotion = BoardMotions.between(before, after, redo = LocalGameChange.between(before, after) == LocalGameChange.Redo)
                cue(Cues.local(before, after, Cues.computerEnding(human)))
            },
            // The computer's reply waits for the human's slide to finish (`D112`).
            humanSlideMillis = { if (dependencies.animationsOn()) HUMAN_SLIDE_MILLIS else 0L },
        )

    /**
     * The theme the app is drawn in (`M23.6`, `D108`). Its saved value is read as the model is
     * made, the same moment the splash's limit is timed from, so the splash can wait for it.
     */
    val appearance = Appearance(dependencies.settingsStore, viewModelScope).also { it.load() }

    /** The Sound and Haptics switches (`M23.7`), read with the theme. */
    val feedbackSettings = FeedbackSettings(dependencies.settingsStore, viewModelScope).also { it.load() }

    /** Whether this device can vibrate; without it Settings shows Haptics disabled. */
    val canVibrate: Boolean
        get() = dependencies.feedbackOutput.canVibrate

    /**
     * The highest version of each online game this app has known, on its screen or off it, so a
     * version heard twice, or a move already cued on the game's screen and heard again off it,
     * plays nothing more (`D109`, amended 2026-12-17, rule 4).
     */
    private val knownVersions = mutableMapOf<String, Long>()

    /** How the online board shows its latest newly occurring change (`M23.8`), or `null`. */
    var onlineMotion: BoardMotion? by mutableStateOf(null)
        private set

    /** How the pass-and-play board shows its latest change. */
    var localMotion: BoardMotion? by mutableStateOf(null)
        private set

    /** How the board against the computer shows its latest change. */
    var computerMotion: BoardMotion? by mutableStateOf(null)
        private set

    /** Whether the next read of the open game was prompted by a game-updated hint, so may play a cue. */
    private var audibleReadWanted = false

    /** Finished local games, newest first (`M21.3`). */
    var pastLocalGames: PastLocalGamesUiState by mutableStateOf(PastLocalGamesUiState())
        private set

    /** The finished local game being looked back at, or `null` while it is being read. */
    var localReview: GameReview? by mutableStateOf(null)
        private set

    /** Reading past local games, or one of them, while that is under way. */
    private var pastLocalGamesJob: Job? = null

    /** What the screens are built from. */
    val app: ChessAppDependencies
        get() = dependencies

    /**
     * The startup run in flight, or the last one there was.
     *
     * Internal because only a test has any business waiting on it — the app watches
     * [startup], which says the same thing in the terms a screen needs.
     */
    internal var startupJob: Job? = null
        private set

    /** The claim in flight, if any. Internal for the same reason as [startupJob]. */
    internal var usernameClaimJob: Job? = null
        private set

    /** Whatever the friends screen has asked for, if anything. Internal for the same reason. */
    internal var friendsJob: Job? = null
        private set

    /** Whatever the "All users" page has asked for, if anything. Internal for the same reason. */
    internal var allUsersJob: Job? = null
        private set

    /** Whatever the groups screen has asked for, if anything. Internal for the same reason. */
    internal var groupsJob: Job? = null
        private set

    /** Whatever the open group's screen has asked for, if anything. Internal for the same reason. */
    internal var groupJob: Job? = null
        private set

    /** Whatever the dashboard has asked for, if anything. Internal for the same reason. */
    internal var dashboardJob: Job? = null
        private set

    /** The game load in flight, if any. Internal for the same reason. */
    internal var gameJob: Job? = null
        private set

    /** The history load in flight, if any. Internal for the same reason. */
    internal var historyJob: Job? = null

    /** The move in flight, if any. Internal for the same reason. */
    internal var moveJob: Job? = null
        private set

    /** The realtime connection loop, once it has been started. Internal for the same reason. */
    internal var updatesJob: Job? = null
        private set

    /** Whether the app has left the screen since it was last in front of the player (`M17.10`). */
    private var leftTheScreen = false

    /** Which game [gameJob] is fetching, so a second request for the same one can be recognised. */
    private var loadingGameId: String? = null

    /**
     * Set when a reload was asked for while one was already running, so it happens after it
     * rather than being lost (`M16.1`), unless that one brings this version (`D121`). A reload
     * wanted whatever the running one brings is [HeldGameUpdate.NO_VERSION].
     *
     * Only ever touched from the main dispatcher, like every other field here.
     */
    private var versionWanted: Long? = null

    /** The `game-updated` messages waiting for the answer to a command in their game (`D121`). */
    private val heldUpdate = HeldGameUpdate(viewModelScope, onLimit = ::readHeldUpdate)

    /** Set when a dashboard reload was asked for while one was already running (`M16.1`). */
    private var dashboardReloadWanted = false

    /**
     * Whether the player has left an online game since the dashboard was last read on arrival,
     * so the dashboard may list a game under the wrong turn (`M21.20`, `M23.13`).
     */
    private var dashboardBehindPlay = false

    /**
     * How many dashboard reads have been issued, which is the order they were asked in.
     *
     * Dashboard reads can overlap, because a finished game asks what the series did next
     * without waiting for a reload already in flight ([followSeries]). This is what orders
     * their answers; see [fetchDashboard].
     */
    private var dashboardReadsIssued = 0L

    /** The latest read whose answer reached the screen, so an older one is discarded. */
    private var dashboardReadShown = 0L

    /**
     * Restores or creates the anonymous session, asks the server who it belongs to, and
     * goes wherever that answer says.
     *
     * Safe to call again: a run already under way is left alone and a session already
     * obtained is not obtained twice, so a recreated activity cannot end up with two
     * anonymous accounts. Calling it after a failure is the retry.
     */
    fun start() {
        if (startupJob?.isActive == true || startup is StartupState.Ready) return

        beginStartup()
    }

    /**
     * Starts again because the player asked, which is what the retry button does.
     *
     * Unlike [start] this interrupts a wake in progress. The startup screen offers a retry
     * while the server is being woken, and a button that does nothing is worse than no
     * button — a player who has waited long enough should be able to make something happen.
     *
     * The two are separate on purpose. `MainActivity` calls [start] from `onCreate`, so a
     * recreated activity must not restart a wake that is already running: that would reset
     * the deadline every time and, on a device that recreates the activity repeatedly, never
     * finish. Only a deliberate tap comes through here.
     */
    fun retryStartup() {
        if (startup is StartupState.Ready) return

        // Anything other than a wake is either finished or genuinely in flight; leave it be
        // so a second tap cannot end up creating two anonymous accounts (`D006`).
        if (startupJob?.isActive == true && startup !is StartupState.Waking) return

        startupJob?.cancel()
        beginStartup()
    }

    private fun beginStartup() {
        startupJob =
            viewModelScope.launch {
                startup = StartupState.Loading

                // Reported as it happens rather than at the end: a free instance's cold
                // start takes about a minute (`M15.2`), and a screen that says nothing for
                // that long reads as broken.
                val result = dependencies.startup.run(onWaking = { waking -> startup = waking })
                startup = result

                if (result is StartupState.Ready) {
                    arriveAs(result.user)
                    watchUpdates()
                }
            }
    }

    /**
     * Claims [requested] as this account's username and goes on to the dashboard.
     *
     * Whether the name is allowed is the server's answer (`D007`), so a refusal is shown in
     * the server's own words and the player can try another. A name somebody already has is
     * not refused: this installation becomes that player (`D082`), which is how a player
     * gets back to their account. So who the app is afterwards is asked, not assumed, and a
     * socket opened for the nameless account is opened again for the player it became.
     *
     * An empty box is not sent at all. A claim already in flight is left alone, so a second
     * tap cannot claim twice.
     */
    fun claimUsername(requested: String) {
        if (usernameClaimJob?.isActive == true) return
        if (!UsernameOnboarding.isSendable(requested)) return

        usernameClaimJob =
            viewModelScope.launch {
                usernameClaim = UsernameClaim.Claiming

                try {
                    dependencies.chessApi.claimUsername(UsernameOnboarding.cleaned(requested))
                    val claimedAs = dependencies.chessApi.me()
                    val becameSomeoneElse = claimedAs.userId != currentUser?.userId

                    usernameClaim = UsernameClaim.Idle
                    arriveAs(claimedAs)

                    if (becameSomeoneElse && updatesJob != null) {
                        updatesJob?.cancel()
                        watchUpdates()
                    }
                } catch (refused: ChessApiException) {
                    usernameClaim = UsernameClaim.Rejected(UsernameOnboarding.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    usernameClaim = UsernameClaim.Rejected(UsernameOnboarding.unreachableMessage())
                }
            }
    }

    /**
     * Settles on the screen [user] belongs on.
     *
     * A player with a name goes to the dashboard; one without goes to onboarding, which is
     * the only thing a new account can do. Neither has anything behind it.
     */
    private fun arriveAs(user: CurrentUserDto) {
        currentUser = user

        if (user.username == null) {
            arriveAt(Destination.UsernameOnboarding)
            return
        }

        arriveAt(Destination.Dashboard)
        loadDashboard()
    }

    /**
     * Shows [destination] with nothing behind it, as startup and onboarding hand over.
     *
     * Local games are reachable while startup is still running or has failed (`D084`). A
     * player who went into one from the startup screen is not pulled out of it when startup
     * then succeeds: [destination] goes beneath the screens they opened, so Back leads there.
     */
    private fun arriveAt(destination: Destination) {
        navigation =
            if (navigation.stack.first() == Destination.Startup && navigation.canGoBack) {
                navigation.rebasedOn(destination)
            } else {
                navigation.restartAt(destination)
            }
    }

    /**
     * Opens a server-owned game and loads it.
     *
     * Only the id travels: everything the screen draws — the opponent, the side, the
     * position, the move just played — comes back from the server, so a game opened from a
     * dashboard line and one reached after the process was recreated show the same thing.
     */
    fun openOnlineGame(gameId: String) {
        // Opening a game never animates (`D112`).
        onlineMotion = null
        open(Destination.OnlineGame(gameId))
        // A game seen before is still drawn until it reloads, but what its screen said then
        // was said to that visit (`M23.11`).
        val seenBefore = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == gameId }
        if (seenBefore != null) game = seenBefore.copy(message = null, after = null)
        loadGame(gameId)
    }

    /**
     * Fetches [gameId] as the server has it now.
     *
     * A load already running is never simply dropped, because both reasons for asking again
     * mean the answer on its way is not the one wanted (`M16.1`). Asking for the *same* game
     * again — an update arrived, or the socket reconnected — is remembered and run once the
     * current read finishes, since that read was decided before whatever prompted the second
     * one and may therefore be a move behind. A `game-updated` message names the [version] it is
     * about, and then the read in flight is enough if it brings that version (`D121`). Asking for a
     * *different* game supersedes the read in flight outright: its answer is about a game nobody
     * is looking at any more.
     */
    fun loadGame(
        gameId: String,
        audible: Boolean = false,
        version: Long = HeldGameUpdate.NO_VERSION,
    ) {
        if (gameJob?.isActive == true) {
            if (loadingGameId == gameId) {
                versionWanted = maxOf(versionWanted ?: version, version)
                if (audible) audibleReadWanted = true
                return
            }

            gameJob?.cancel()
        }
        audibleReadWanted = audible

        readingGame(gameId, waking = false)

        loadingGameId = gameId
        gameJob =
            viewModelScope.launch {
                do {
                    versionWanted = null
                    // Only a read a game-updated hint asked for may play a cue (`M23.7`).
                    val audible = audibleReadWanted
                    audibleReadWanted = false
                    readingGame(gameId, waking = false)

                    try {
                        // A reload is a read, so it is safe to repeat while the service wakes.
                        // This is the reconnect path too (`M12.3`): the socket drops when a free
                        // instance is replaced or spins down, and canonical state is reloaded
                        // over HTTPS immediately afterwards — against a server that is, by
                        // definition, only just coming back.
                        val view =
                            waitingForServer(onWaking = { readingGame(gameId, waking = true) }) {
                                dependencies.chessApi.game(gameId)
                            }
                        show(view, refreshLanded = true, audible = audible)
                    } catch (refused: ChessApiException) {
                        val drawn = (game as? OnlineGameState.Ready)?.game?.takeIf { it.gameId == gameId }
                        if (refused.status == OnlineGame.NOT_FOUND && drawn != null) {
                            // A game on screen that no longer exists was deleted when a player left
                            // its series before anyone moved (`D095`). Its board is not kept.
                            game = OnlineGameState.Failed(gameId = gameId, message = OnlineGame.removedGameMessage(drawn), canRetry = false)
                            loadDashboard()
                        } else {
                            readFailed(gameId, OnlineGame.messageFor(refused), canRetry = OnlineGame.canRetry(refused))
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        readFailed(gameId, message = null, canRetry = true)
                    }
                } while (versionWanted?.let { !isOnScreen(gameId, it) } == true)
            }
    }

    /** Whether the board on screen is [gameId]'s, at [version] or a newer one. */
    private fun isOnScreen(
        gameId: String,
        version: Long,
    ): Boolean = (game as? OnlineGameState.Ready)?.game?.let { it.gameId == gameId && it.version >= version } == true

    /**
     * Says that [gameId] is being read, and whether the read is [waking] a server.
     *
     * A different game blanks the screen, so it is never showing the one before it. The game
     * already on screen stays put while it reloads (`M21.15`), which is both less flicker and
     * what lets a reload tell that this game has just ended.
     */
    private fun readingGame(
        gameId: String,
        waking: Boolean,
    ) {
        val showing = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == gameId }

        game = showing?.copy(sync = GameSync.Refreshing(waking)) ?: OnlineGameState.Loading(gameId, waking)
    }

    /**
     * Says that reading [gameId] did not work.
     *
     * A game never drawn has nothing to show but the failure. A game already drawn keeps its
     * board, which is still the last canonical one, and says it may be behind (`M21.15`).
     * [message] is `null` when nothing answered at all.
     */
    private fun readFailed(
        gameId: String,
        message: String?,
        canRetry: Boolean,
    ) {
        val showing = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == gameId }

        game =
            if (showing != null) {
                val failure = GameSync.RefreshFailed(message ?: OnlineGame.refreshUnreachableMessage(), canRetry)
                showing.copy(sync = failure)
            } else {
                OnlineGameState.Failed(gameId = gameId, message = message ?: OnlineGame.unreachableMessage(), canRetry = canRetry)
            }
    }

    /**
     * Which game the screen is on, whether or not it has arrived yet.
     *
     * A game that is still loading, or that failed to load, is being looked at just as much
     * as one already drawn — so anything that asks "is this update about the game in front
     * of the player?" has to ask this and not only the state that has a board in it. Reading
     * it off [OnlineGameState.Ready] alone made a `game-updated` for a game still opening
     * look like news about some other game, and the read already in flight — decided before
     * the move that prompted the message — then landed as the answer (`M14-01`).
     *
     * Only while the game's screen is actually showing, though (`M21.20`). The last game stays
     * in [game] after Back, and treating it as open then made a `game-updated` for it reload a
     * game nobody could see instead of the dashboard the player had returned to.
     */
    private val shownGameId: String?
        get() {
            if (navigation.current !is Destination.OnlineGame) return null

            return latestGameId
        }

    /** The game last opened, which stays in [game] after Back. */
    private val latestGameId: String?
        get() =
            when (val showing = game) {
                is OnlineGameState.Loading -> showing.gameId
                is OnlineGameState.Ready -> showing.game.gameId
                is OnlineGameState.Failed -> showing.gameId
                null -> null
            }

    /** Loads the game showing now again, which is what "try again" does. */
    fun reloadGame() {
        loadGame(shownGameId ?: return)
    }

    /**
     * Keeps a realtime connection open for as long as the app's state lives.
     *
     * `connected` means "you are live, so whatever you have may be out of date", and a
     * `game-updated` names a game to reload over HTTPS (`D022`), or brings it (`D123`). A dropped connection is reconnected after a pause; the loop ends
     * only when the model is cleared.
     *
     * Whether a dropped connection is *noticed* is not decided here. A socket can die
     * without being closed, and then this flow simply never ends — which is why the client
     * pings (`webSocketPingInterval`, `M16.6`). What is decided here is the cost of trying
     * again: a connection that carried a message proves the server is up and earns the
     * short pause, while attempts that never connect back off, so a phone left on a game
     * screen across a fifteen-minute spin-down is not polling a sleeping instance every
     * three seconds for the whole of it (`D032`, `D037`).
     */
    fun watchUpdates() {
        if (updatesJob?.isActive == true) return

        liveUpdates = LiveUpdates.Connecting
        reconnectRequests.tryReceive()

        updatesJob =
            viewModelScope.launch {
                var failures = 0

                while (isActive) {
                    var live = false

                    // A dropped socket ends the flow rather than throwing; either way the
                    // answer is the same: wait a moment and connect again.
                    runCatching {
                        dependencies.realtime.messages().collect { message ->
                            if (!live) liveUpdates = LiveUpdates.Live
                            live = true
                            onRealtimeMessage(message)
                        }
                    }

                    // Cancelled, rather than dropped: a replacement may already be connecting,
                    // and what it reports is the connection's state now.
                    ensureActive()

                    failures = if (live) 0 else failures + 1

                    // The pause is the backoff's, and a player may only cut it short: the next
                    // failure still counts and still lengthens the pause after it (`D042`).
                    liveUpdates = LiveUpdates.Reconnecting(failedAttempts = failures, waiting = true)
                    withTimeoutOrNull(reconnectPauseAfter(failures)) { reconnectRequests.receive() }
                    liveUpdates = LiveUpdates.Reconnecting(failedAttempts = failures, waiting = false)
                }
            }
    }

    /**
     * Opens the realtime connection now instead of at the end of the current pause, which is
     * what "Reconnect now" does (`M21.15`).
     *
     * Only the pause is shortened. The count of failed attempts stays, so the backoff is the
     * same as it would have been (`D042`), and a tap while an attempt is already under way does
     * nothing.
     */
    fun reconnectNow() {
        val reconnecting = liveUpdates as? LiveUpdates.Reconnecting ?: return
        if (!reconnecting.waiting) return

        reconnectRequests.trySend(Unit)
    }

    /**
     * Notes that the player has left the app: Home, another app, or the screen turning off.
     *
     * `MainActivity` does not call this for the stop a rotation causes, which is not the
     * player going anywhere.
     */
    fun onBackground() {
        leftTheScreen = true
    }

    /**
     * Plays [cue], when there is one, the app is in the foreground and either switch is on
     * (`M23.7`). Nothing is ever played later for what arrived in the background: the state it
     * brought is simply known by the time the player is back.
     */
    private fun cue(cue: Cue?) {
        if (cue == null || leftTheScreen) return
        if (!feedbackSettings.sound && !feedbackSettings.haptics) return
        dependencies.feedbackOutput.play(cue, feedbackSettings.sound, feedbackSettings.haptics)
    }

    /**
     * How an online board moves from [known] to [now] (`D112`). The games are replayed through
     * `chess-core` for drawing only, as the move preview already is; the board landed on, and
     * whether and how the game ended, are the server's. A history that does not replay is shown
     * at once.
     */
    private fun onlineMotionFor(
        known: GameViewDto,
        now: GameViewDto,
        redo: Boolean,
    ): BoardMotion? {
        val before = OnlineGame.replayOf(known) ?: return null
        val after = OnlineGame.replayOf(now) ?: return null
        val board = OnlineGame.boardFrom(now.board)
        val ended = now.isOver && !known.isOver
        val kings =
            when (now.result) {
                null -> emptyList()
                "DRAW" -> listOf(Side.WHITE, Side.BLACK)
                "WHITE_WINS" -> listOf(Side.WHITE)
                else -> listOf(Side.BLACK)
            }.mapNotNull { BoardRendering.kingSquare(board, it) }
        return BoardMotions.between(before, after, redo = redo, glowFor = { kings }, endedNow = ended, target = board)
    }

    /** Notes that [game] is known at its version, whether or not it played a cue. */
    private fun know(game: GameViewDto) {
        knownVersions[game.gameId] = maxOf(knownVersions[game.gameId] ?: Long.MIN_VALUE, game.version)
    }

    /**
     * A game-updated hint for a game not on screen (`D109`, amended 2026-12-17, rule 5): the game
     * is read once, with no server or contract change, and compared with its dashboard entry as it
     * was before the refresh the hint also triggers. A game not on the dashboard before is only
     * noted. Nothing is read when both switches are off or the app is in the background, and a
     * read that fails or finds the game gone (`404`) is silent.
     */
    private fun hearOffScreen(
        gameId: String,
        known: DashboardEntryDto?,
    ) {
        if (leftTheScreen || (!feedbackSettings.sound && !feedbackSettings.haptics)) return
        viewModelScope.launch {
            val now =
                try {
                    dependencies.chessApi.game(gameId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failed: Exception) {
                    return@launch
                }
            val heard = knownVersions[gameId]
            if (known != null && (heard == null || now.version > heard)) cue(Cues.fromDashboard(known, now))
            know(now)
        }
    }

    /**
     * Brings the app up to date when the player comes back to it (`M17.10`, `D075`).
     *
     * A socket that looks open when the app returns may have died while it was away. On
     * the Pixel 7 (Android 16) it did, with no close and no process death: an app in the
     * background can lose its network without the socket being told. The ping would notice,
     * but only when the next one falls due (`D042`), and until then the screen shows the
     * position the player left, with "Undo" still offered for a move that has been
     * answered. `M17.10`'s device check measured 35 s of that.
     *
     * So what is on screen is reloaded at once, and the socket is replaced rather than
     * trusted. The reload does not wait for the new socket's greeting, which a sleeping
     * server would delay. It waits through the wake itself (`D037`). The greeting then
     * reloads again, and that costs only a read (`D022`).
     *
     * Nothing happens unless the app really did leave the screen, so a rotation, which
     * starts the activity again, costs nothing. Nothing happens before startup has finished
     * either: startup loads the screen and opens the socket itself.
     */
    fun onForeground() {
        if (!leftTheScreen) return
        leftTheScreen = false

        if (startup !is StartupState.Ready) return

        refreshWhatIsOnScreen()

        updatesJob?.cancel()
        watchUpdates()
    }

    /**
     * How long to wait before opening the socket again, after [failures] attempts in a row
     * that carried nothing.
     *
     * A server that answered resets this, so an ordinary blip costs one short pause. Only
     * a run of attempts that reach nothing at all grows the wait, and it grows to a cap:
     * a sleeping free instance is polled a few times quickly and then about once a minute,
     * which survives a cold start of any length without keeping the radio busy for it
     * (`D037`). It never gives up — unlike a request a player is waiting on, a socket has
     * no deadline to fail against, and the app is no use without it.
     */
    internal fun reconnectPauseAfter(failures: Int): Long {
        if (failures <= 1) return RECONNECT_PAUSE_MILLIS

        val grown = RECONNECT_PAUSE_MILLIS.toDouble() * RECONNECT_BACKOFF.pow(failures - 1)

        return grown.coerceAtMost(RECONNECT_MAX_PAUSE_MILLIS.toDouble()).toLong()
    }

    /**
     * What one realtime message means.
     *
     * `connected` says only that the connection is live, so everything on screen is
     * refreshed from the server; a `game-updated` for the game being looked at reloads it
     * when it may bring something new ([onGameOnScreenUpdated]), and one for any other game
     * refreshes the dashboard and leaves the open game alone. The version it carries only
     * decides whether to read or to show the game that came with it (`D123`): it is a fact about
     * the game, not the game (`D022`), so it is never shown or kept as the game's own.
     */
    internal fun onRealtimeMessage(message: RealtimeMessageDto) {
        when (message.type) {
            RealtimeMessageDto.CONNECTED -> {
                refreshWhatIsOnScreen()
            }

            RealtimeMessageDto.GAME_UPDATED -> {
                if (message.gameId != null && message.gameId == shownGameId) {
                    onGameOnScreenUpdated(message.gameId, message.version ?: HeldGameUpdate.NO_VERSION, message.game)
                } else {
                    // The entry as it was before the refresh this hint triggers (`M23.7`).
                    val known = message.gameId?.let { id -> dashboard.entries.firstOrNull { it.gameId == id } }
                    loadDashboard()
                    message.gameId?.let { hearOffScreen(it, known) }
                }
            }

            else -> Unit
        }
    }

    /**
     * Brings the game on screen up to date after a `game-updated` message announcing [version], unless
     * the screen has that version or is about to (`D121`): with [pushed], the game the message brought
     * (`D123`), or by reading it when there is none. Either way the change is seen and heard alike.
     *
     * The player who has just moved is told of their own move, usually before the answer that
     * brings it, so a message waits for that answer ([HeldGameUpdate]). A game not drawn, already
     * finished (its series can end without a new version), or in doubt after a failed refresh or
     * a lost answer is always read. So is one whose series the player is leaving: that shares
     * [moveJob] but is not a game command, and its answer does not bring the game.
     */
    private fun onGameOnScreenUpdated(
        gameId: String,
        version: Long,
        pushed: GameViewDto?,
    ) {
        val showing = game as? OnlineGameState.Ready
        val inDoubt = showing?.sync is GameSync.RefreshFailed || showing?.sync == GameSync.CommandOutcomeUnknown
        val leaving = moveJob?.isActive == true && !heldUpdate.commandWaiting
        val announced = pushed?.takeIf { it.gameId == gameId && it.version == version }

        when {
            showing == null || showing.game.isOver || inDoubt || leaving -> loadGame(gameId, audible = true)
            heldUpdate.isWaiting(gameId) -> heldUpdate.hold(version)
            isOnScreen(gameId, version) -> Unit
            announced != null -> show(announced, audible = true)
            else -> loadGame(gameId, audible = true, version = version)
        }
    }

    /** Reads [gameId] for a held message that no answer has settled, if the player still has it open. */
    private fun readHeldUpdate(
        gameId: String,
        version: Long,
    ) {
        if (shownGameId == gameId && !isOnScreen(gameId, version)) loadGame(gameId, audible = true, version = version)
    }

    /**
     * Reloads whatever the player can see, which is what a fresh connection calls for.
     *
     * A game that failed to load is reloaded too, not only one already on screen. An
     * interruption is exactly what leaves it failed, and a connection that has just come
     * back is the app's own evidence the server can be reached — so recovering from it
     * should not wait for the player to find the retry button (`M16.1`).
     */
    private fun refreshWhatIsOnScreen() {
        if (currentUser?.username != null) loadDashboard()

        reloadGame()

        // Group changes are not realtime events, so this is how a group screen catches up (`D076`).
        when (navigation.current) {
            Destination.Groups -> loadGroups()
            is Destination.Group -> loadGroup()
            else -> Unit
        }
    }

    /**
     * Handles a tap on the online board.
     *
     * Selecting a piece and raising the promotion prompt happen on screen; a move goes to
     * the server, and the board does not change until the server answers (`D004`).
     */
    fun tapSquare(square: Square) {
        val ready = game as? OnlineGameState.Ready ?: return

        act(OnlineGame.onSquareTapped(ready, square))
    }

    /** Plays, or raises the promotion prompt for, a piece dragged from [from] to [to] (`M22.12`). */
    fun dropPiece(
        from: Square,
        to: Square,
    ) {
        val ready = game as? OnlineGameState.Ready ?: return

        act(OnlineGame.onPieceDropped(ready, from, to))
    }

    /** Sends the pending promotion as the chosen piece. */
    fun choosePromotion(choice: PieceType) {
        val ready = game as? OnlineGameState.Ready ?: return

        act(OnlineGame.choosePromotion(ready, choice))
    }

    /** Backs out of the promotion prompt without playing anything. */
    fun cancelPromotion() {
        val ready = game as? OnlineGameState.Ready ?: return

        game = OnlineGame.cancelPromotion(ready)
    }

    /**
     * Shows what the tap came to, and sends the move if it was one.
     *
     * The command carries the version the move was decided against, which is what makes it
     * unique: a retry of a move already applied arrives stale and is refused with the
     * canonical state attached, so the same move cannot be played twice (`D021`). Whatever
     * the server answers — the new state, or a refusal carrying one — replaces what is on
     * screen.
     */
    private fun act(tap: BoardTap) {
        game = tap.state

        if (tap !is BoardTap.Submit) return

        val move = tap.move

        sendCommand(tap.state.game) { api, decidedAt ->
            api.makeMove(
                gameId = decidedAt.gameId,
                expectedVersion = decidedAt.version,
                from = move.from.toString(),
                to = move.to.toString(),
                promotion = move.promotion?.name,
            )
        }
    }

    /**
     * Takes back the latest move, if the server says this player may.
     *
     * Whether there is anything to take back is the canonical state's answer (`D016`) — the
     * app offers the action only when the game it was sent says so, and the server decides
     * again when it arrives. Nothing is rewritten locally either way: the board becomes
     * whatever came back.
     */
    fun undoMove() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.canUndo || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game) { api, decidedAt ->
            api.undoMove(gameId = decidedAt.gameId, expectedVersion = decidedAt.version)
        }
    }

    /**
     * Restores the latest Undo, if the server says this player may (`D092`). The path is the
     * server's: the board becomes whatever comes back, and an answer that is lost is reported,
     * never sent again (`D037`).
     */
    fun redo() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.canRedo || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game, redo = true) { api, decidedAt ->
            api.redo(gameId = decidedAt.gameId, expectedVersion = decidedAt.version)
        }
    }

    /**
     * Sends an undo request, if the server says this player may (`D091`): asks the opponent to
     * undo this player's move and their reply. The board stays playable while it waits.
     */
    fun requestUndo() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.canRequestUndo || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game) { api, decidedAt ->
            api.requestUndo(gameId = decidedAt.gameId, expectedVersion = decidedAt.version)
        }
    }

    /** Accepts the undo request waiting on this player, in one tap (`D091`). */
    fun acceptUndo() {
        answerUndo { api, decidedAt -> api.acceptUndo(gameId = decidedAt.gameId, expectedVersion = decidedAt.version) }
    }

    /** Declines the undo request waiting on this player, in one tap (`D091`). */
    fun declineUndo() {
        answerUndo { api, decidedAt -> api.declineUndo(gameId = decidedAt.gameId, expectedVersion = decidedAt.version) }
    }

    private fun answerUndo(command: suspend (ChessApiClient, GameViewDto) -> GameViewDto) {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!OnlineGame.mustAnswerUndo(ready.game) || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game, command = command)
    }

    /** Offers the opponent a draw, in one tap, when the server says this player may (`D097`). */
    fun offerDraw() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.canOfferDraw || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game) { api, decidedAt -> api.offerDraw(gameId = decidedAt.gameId, expectedVersion = decidedAt.version) }
    }

    /** Accepts the draw offer waiting on this player: the game ends as a draw by agreement (`D097`). */
    fun acceptDraw() {
        answerDraw { api, decidedAt -> api.acceptDraw(gameId = decidedAt.gameId, expectedVersion = decidedAt.version) }
    }

    /** Declines the draw offer waiting on this player (`D097`). */
    fun declineDraw() {
        answerDraw { api, decidedAt -> api.declineDraw(gameId = decidedAt.gameId, expectedVersion = decidedAt.version) }
    }

    private fun answerDraw(command: suspend (ChessApiClient, GameViewDto) -> GameViewDto) {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!OnlineGame.mustAnswerDraw(ready.game) || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game, command = command)
    }

    /**
     * Claims a draw the canonical state says is available (`D019`).
     *
     * The app offers only the claims the server listed and never decides that a game is
     * drawn: the game becomes whatever the server answers, which is where a claimed draw
     * gets its result and its termination reason.
     */
    fun claimDraw(claim: String) {
        val ready = game as? OnlineGameState.Ready ?: return
        if (claim !in ready.game.availableDrawClaims || ready.submitting) return

        game = ready.copy(selected = null, pendingPromotion = null, submitting = true, message = null)

        sendCommand(ready.game) { api, decidedAt ->
            api.claimDraw(gameId = decidedAt.gameId, expectedVersion = decidedAt.version, claim = claim)
        }
    }

    /** Asks whether the player really means to give the game up (`D018`). */
    fun askToResign() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (ready.game.isOver || ready.submitting) return

        game = ready.copy(confirmingResignation = true, message = null)
    }

    /** Leaves the game as it was. */
    fun cancelResignation() {
        val ready = game as? OnlineGameState.Ready ?: return

        game = ready.copy(confirmingResignation = false)
    }

    /**
     * Gives the game up, once the question has been answered (`D018`).
     *
     * Available whether or not it is this player's move: a player may give up at any point
     * in a game they are losing. The result is the server's, like every other ending.
     */
    fun resign() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (ready.game.isOver || ready.submitting) return

        game =
            ready.copy(
                selected = null,
                pendingPromotion = null,
                confirmingResignation = false,
                submitting = true,
                message = null,
            )

        sendCommand(ready.game) { api, decidedAt ->
            api.resign(gameId = decidedAt.gameId, expectedVersion = decidedAt.version)
        }
    }

    /** Asks whether the player really means to leave the series this game belongs to (`D052`). */
    fun askToLeaveSeries() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.seriesActive || ready.submitting) return

        game = ready.copy(confirmingLeave = true, message = null)
    }

    /** Stays in the series. */
    fun cancelLeaveSeries() {
        val ready = game as? OnlineGameState.Ready ?: return

        game = ready.copy(confirmingLeave = false)
    }

    /**
     * Leaves the series, once the question has been answered (`D052`, `D095`).
     *
     * Leaving ends this game with the series: the server resigns a game a move was played in and
     * deletes one nobody has moved in. Not a game command, so it carries no version, and what it
     * did is read back rather than assumed (`D004`): a game the server deleted (the series it
     * answers with names it no longer) closes its screen, and any other is read again, ended, and
     * says that no game follows it. What the message says the leave did is worded from that read,
     * since the other player may have left first and resigned the game in this player's favour
     * (`M23.10`). Leaving twice is harmless, so a lost answer is simply reported.
     */
    fun leaveSeries() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (!ready.game.seriesActive || ready.submitting || moveJob?.isActive == true) return

        val decidedAt = ready.game
        game = ready.copy(selected = null, pendingPromotion = null, confirmingLeave = false, submitting = true, message = null)

        moveJob =
            viewModelScope.launch {
                val left =
                    try {
                        dependencies.chessApi.leaveSeries(decidedAt.seriesId)
                    } catch (refused: ChessApiException) {
                        showLeaveFailure(decidedAt, refused.explanation.ifBlank { OnlineGame.unreachableMessage() })
                        return@launch
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        showLeaveFailure(decidedAt, OnlineGame.unreachableMessage())
                        return@launch
                    }

                if (left.currentGameId == null && !decidedAt.isOver) {
                    closeRemovedGame(decidedAt)
                    return@launch
                }

                val reloaded =
                    try {
                        waitingForServer { dependencies.chessApi.game(decidedAt.gameId) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        null
                    }

                val current = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == decidedAt.gameId } ?: return@launch
                val newer = reloaded?.takeIf { it.version >= current.game.version } ?: current.game
                // This read is the leave's answer: a started game it ended plays the game-end cue
                // once, and the hint for the same version that follows is silent (`D109`).
                val heard = knownVersions[newer.gameId]
                if (heard == null || newer.version > heard) cue(Cues.online(current.game, newer))
                if (newer.version > current.game.version) onlineMotion = onlineMotionFor(current.game, newer, redo = false)
                know(newer)
                game =
                    current.copy(
                        game = newer,
                        submitting = false,
                        message = OnlineGame.leftSeriesMessage(decidedAt, newer),
                        after = if (newer.isOver) AfterGame.SeriesOver else current.after,
                    )

                loadDashboard()
            }
    }

    /** Leaving was refused or its answer lost: the game stays as it was, with [message]. */
    private fun showLeaveFailure(
        decidedAt: GameViewDto,
        message: String,
    ) {
        val current = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == decidedAt.gameId } ?: return
        game = current.copy(submitting = false, message = message)
    }

    /**
     * The server deleted the game on screen when the player left (`D095`): nobody had moved in it,
     * so there is nothing left to show. Back to the dashboard, which says so once it has been read.
     */
    private suspend fun closeRemovedGame(removed: GameViewDto) {
        if (shownGameId != removed.gameId) return

        back()
        dashboardJob?.join()
        dashboard = dashboard.copy(message = OnlineGame.leftSeriesRemovedMessage(removed))
    }

    /**
     * Runs a **safe, repeatable** read, waiting through a service that is merely asleep.
     *
     * Only reads come through here. A mutating command must not: it carries the version it
     * was decided against, and re-sending it is the server's question to settle through the
     * version guard, not a thing a client loop should do on its own (`D021`). [sendCommand]
     * deliberately does not call this, and `commandsAreNotRetriedBlindly` locks that.
     */
    private suspend fun <T> waitingForServer(
        onWaking: (ServerWaking) -> Unit = {},
        read: suspend () -> T,
    ): T = withServerWake(policy = wakePolicy, onWaking = onWaking, attempt = read)

    /**
     * Sends one command about the game on screen and shows whatever came back.
     *
     * Every command works the same way: it carries the version it was decided against,
     * which is what makes it unique (`D021`), and the screen is replaced by the canonical
     * state — the accepted one, or the one attached to the refusal. A retry whose first
     * reply was lost therefore sees its own effect rather than doing it twice.
     *
     * Exactly one attempt is made. A command is not safe to repeat on the client's own
     * initiative, so a transport failure is reported rather than waited through — unlike a
     * read, which goes through [waitingForServer].
     *
     * `game-updated` messages about the game are held until it ends (`D121`). An answer that brings
     * their version settles them; an older one, a refusal or a lost answer leads to one read.
     */
    private fun sendCommand(
        decidedAt: GameViewDto,
        /** Whether the command is Redo, whose restored pieces all slide together (`D112`). */
        redo: Boolean = false,
        command: suspend (ChessApiClient, GameViewDto) -> GameViewDto,
    ) {
        if (moveJob?.isActive == true) {
            // Another command is still waiting, perhaps in a game the player has since left, and one
            // is sent at a time. This one is not sent, so the board must not wait for its answer.
            (game as? OnlineGameState.Ready)?.let { game = it.copy(submitting = false) }
            return
        }

        val gameId = decidedAt.gameId
        heldUpdate.commandSent(gameId)
        moveJob =
            viewModelScope.launch {
                val answered =
                    try {
                        showAnswer(command(dependencies.chessApi, decidedAt), redo = redo)
                        true
                    } catch (refused: ChessCommandRefusedException) {
                        // A refusal that brings a newer game is an answer too (`M23.7`).
                        val attached = refused.game
                        val message = OnlineGame.messageFor(refused)
                        if (attached != null) showAnswer(attached, message) else showRefusal(decidedAt, message)
                        false
                    } catch (refused: ChessApiException) {
                        showRefusal(decidedAt, OnlineGame.messageFor(refused))
                        false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        outcomeUnknown(decidedAt)
                        false
                    }

                val held = heldUpdate.commandEnded() ?: return@launch
                if (answered) {
                    readHeldUpdate(gameId, held)
                } else if (shownGameId == gameId) {
                    loadGame(gameId, audible = true, version = held)
                }
            }
    }

    /**
     * Shows the game a command's answer brought, unless the player has opened another game since:
     * it is never drawn on that game's screen. Its version is known either way, so a later message
     * about the player's own move plays nothing (`D109`).
     */
    private fun showAnswer(
        view: GameViewDto,
        message: String? = null,
        redo: Boolean = false,
    ) {
        if (latestGameId == view.gameId) show(view, message, audible = true, redo = redo) else know(view)
    }

    /**
     * Says why a command was refused when the refusal brought no game, on the board it was
     * [decidedAt]. That board is not put back once the player has opened another game, or once the
     * game was found deleted.
     */
    private fun showRefusal(
        decidedAt: GameViewDto,
        message: String,
    ) {
        val gone = (game as? OnlineGameState.Failed)?.canRetry == false
        if (latestGameId == decidedAt.gameId && !gone) show(decidedAt, message)
    }

    /**
     * Says that the command decided against [decidedAt] got no answer (`M21.15`).
     *
     * The server may have applied it or never seen it, and nothing here can tell which, so
     * nothing here guesses: the board stays as it is, the command is not sent again (`D037`),
     * and the screen offers to read the game, which settles it.
     */
    private fun outcomeUnknown(decidedAt: GameViewDto) {
        val showing = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == decidedAt.gameId } ?: return

        game = showing.copy(submitting = false, message = null, sync = GameSync.CommandOutcomeUnknown)
    }

    /**
     * Puts the canonical state on screen, and asks what follows when it has just ended.
     *
     * A game that finishes under the player — their own last move, or the opponent's
     * arriving over the socket — is the moment to find out what the series did next
     * (`D014`). A game that was already over when it was opened is not: it is being looked
     * at, not played to its end.
     */
    private fun show(
        view: GameViewDto,
        message: String? = null,
        refreshLanded: Boolean = false,
        audible: Boolean = false,
        redo: Boolean = false,
    ) {
        val showing = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == view.gameId }

        // The same triggers move the board (`M23.8`, `D112`); everything else shows it at once.
        if (audible && showing != null && view.version > showing.game.version) onlineMotion = onlineMotionFor(showing.game, view, redo)

        // A command's answer or a hinted read plays what it brought that the screen did not know
        // (`M23.7`); opening a game, a refresh and reconnecting are silent, though they too make
        // the state known. A version already known plays nothing, so a move heard twice plays once.
        val heard = knownVersions[view.gameId]
        if (audible && showing != null && (heard == null || view.version > heard)) cue(Cues.online(showing.game, view))
        know(view)

        // A refresh still on its way keeps saying so when a command's answer lands first; only
        // the refresh's own answer ends it (`M21.15`). Anything else in doubt is settled by
        // whatever canonical state has just arrived.
        val sync = showing?.sync?.takeIf { it is GameSync.Refreshing && !refreshLanded }

        // A view older than the one on screen is a late answer to a question the screen has
        // already moved past: a command response held up behind the reload that the
        // opponent's next move triggered (`M14-02`). Installing it would take that move back
        // off the board and restore controls worked out for a position that is gone. The
        // version is what orders them, because it is the server's own count of accepted
        // mutations and it only ever goes up (`D021`) — the same ordering the command guard
        // uses. The *message* is kept either way: the player asked for something and is owed
        // the answer, even when the board has moved on since.
        if (showing != null && view.version < showing.game.version) {
            game = showing.copy(submitting = false, message = message ?: showing.message, sync = if (refreshLanded) null else showing.sync)
            return
        }

        // The version on screen is the game on screen, so an answer that brings it back has
        // overtaken nothing the screen says about it (`M23.11`): a realtime reload of the very
        // version a refusal just brought, or a reload on coming back to the app, must not wipe
        // the refusal's message or what `followSeries` found the series did next. Only a
        // command's own answer says something new at an unchanged version.
        val unchanged = showing?.takeIf { view.version == it.game.version }
        val justEnded = view.isOver && showing != null && !showing.game.isOver

        game =
            OnlineGameState.Ready(
                game = view,
                message = message ?: unchanged?.message,
                after = if (justEnded) AfterGame.Looking else unchanged?.after,
                sync = sync,
            )

        if (justEnded) followSeries(view)
    }

    /**
     * Asks the dashboard what the series is at now.
     *
     * The client never creates or confirms a rematch: the server made the next game when it
     * finalized this one (`D014`), so this only reads the answer — a different current game
     * to offer, or a series that has gone, which means there will not be another (`D013`).
     *
     * A game whose series had already ended when it finished has no next game, and says so
     * without asking (`D095`). A dashboard that could not be read says nothing either way, so
     * the screen says the next game could not be found and offers to look again, rather than
     * guessing from an older list that the series is over (`M21.16`).
     */
    private fun followSeries(finished: GameViewDto) {
        if (!finished.seriesActive) {
            val ready = (game as? OnlineGameState.Ready)?.takeIf { it.game.gameId == finished.gameId } ?: return
            game = ready.copy(after = AfterGame.SeriesOver)
            loadDashboard()
            return
        }

        // Deliberately not queued behind a dashboard read already in flight. That read was
        // decided before this game ended, so it cannot know about the rematch, and waiting
        // for it would leave the player on "finding out what happens next" for as long as it
        // takes — which, against a waking instance, is a while. It starts its own read, and
        // the freshness ordering in [fetchDashboard] is what stops the older answer landing
        // on top of this one afterwards and erasing the rematch (`M14-03`).
        dashboardJob =
            beginDashboardLoad { answered ->
                val ready = game as? OnlineGameState.Ready ?: return@beginDashboardLoad
                if (ready.game.gameId != finished.gameId) return@beginDashboardLoad

                val nextGameId =
                    dashboard.entries
                        .firstOrNull { it.seriesId == finished.seriesId }
                        ?.gameId
                        ?.takeIf { it != finished.gameId }

                val after =
                    when {
                        nextGameId != null -> AfterGame.NextGame(nextGameId)
                        answered -> AfterGame.SeriesOver
                        else -> AfterGame.NotFound
                    }
                game = ready.copy(after = after)
            }
    }

    /** Looks again for the game the series moved on to, after a look that could not be made. */
    fun findNextGame() {
        val ready = game as? OnlineGameState.Ready ?: return
        if (ready.after != AfterGame.NotFound) return

        game = ready.copy(after = AfterGame.Looking)
        followSeries(ready.game)
    }

    /**
     * Opens the game the series moved on to, which the server chose (`D015`), in place of the
     * finished one (`D106`).
     *
     * The finished game is not kept behind it: Back from the next game leads to wherever the
     * finished game was opened from, however many games the series has moved on since.
     */
    fun openNextGame() {
        val next = (game as? OnlineGameState.Ready)?.after as? AfterGame.NextGame ?: return

        navigation = navigation.replace(Destination.OnlineGame(next.gameId))
        loadGame(next.gameId)
    }

    /** Goes back to the dashboard, which is where a player goes when a series is over. */
    fun returnToDashboard() {
        restartAt(Destination.Dashboard)
        loadDashboard()
    }

    /**
     * Loads the dashboard and the friends list together.
     *
     * They are one screen — the games waiting on the player, the games waiting on the
     * opponent, and everyone else worth playing — so they arrive together or not at all,
     * and a half-drawn dashboard is never shown.
     */
    fun loadDashboard() {
        if (dashboardJob?.isActive == true) {
            // Same reasoning as [loadGame]: the fetch already running was decided before
            // whatever asked for this one, so dropping it would leave the dashboard a move
            // behind until something else happened to ask again (`M16.1`).
            dashboardReloadWanted = true
            return
        }

        dashboardJob = beginDashboardLoad()
    }

    /**
     * Reads the dashboard until nothing more has been asked for, then runs [andThen].
     *
     * One loop shape for both callers, so a completion refresh cannot end up with a
     * different discipline from an ordinary reload — which is how `M14-03` happened.
     */
    private fun beginDashboardLoad(andThen: suspend (answered: Boolean) -> Unit = {}): Job =
        viewModelScope.launch {
            var answered: Boolean
            do {
                dashboardReloadWanted = false
                answered = fetchDashboard()
            } while (dashboardReloadWanted)

            andThen(answered)
        }

    /**
     * Opens the game on a dashboard line, by the id the server gave it.
     *
     * The app never works out which game that is; it opens the one named in the line it was
     * sent (`D004`).
     */
    fun openGame(row: DashboardRow) {
        openOnlineGame(row.gameId)
    }

    /**
     * "Play with this friend", from the dashboard.
     *
     * Whether the pair already has a series is the server's to say, so the friend with a game
     * under way and the friend without go through the same request: the server opens the
     * pair's one series, or starts it (`D095`). The dashboard is reloaded afterwards either way,
     * because what the server knows may be newer than it.
     */
    fun playFriend(row: FriendRow) {
        if (dashboardJob?.isActive == true) return

        dashboardJob =
            viewModelScope.launch {
                dashboard = dashboard.copy(busy = true)

                try {
                    val gameId = dependencies.chessApi.openSeries(row.username).currentGameId
                    fetchDashboard()

                    if (gameId == null) {
                        dashboard = dashboard.copy(message = "No game with ${row.username} to open yet.")
                    } else {
                        dashboard = dashboard.copy(message = null)
                        openOnlineGame(gameId)
                    }
                } catch (refused: ChessApiException) {
                    dashboard = dashboard.copy(message = DashboardMessages.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    dashboard = dashboard.copy(message = DashboardMessages.unreachableMessage())
                } finally {
                    dashboard = dashboard.copy(busy = false)
                }
            }
    }

    /**
     * The dashboard and the friends list as the server has them now.
     *
     * Reads can overlap — a completion refresh does not wait for an ordinary reload
     * ([followSeries]) — so each one is numbered as it is issued and shown only if nothing
     * asked for later has been shown already. Without that, an older answer finishing last
     * overwrites a newer one, which is what erased a rematch the completion refresh had just
     * found (`M14-03`). A discarded answer changes nothing at all, `loading` included: the
     * newer answer it lost to has already said whether the dashboard is still loading.
     *
     * Returns whether the server answered. An answer that lost to a newer one still counts:
     * what is on screen is then at least as new as it.
     */
    private suspend fun fetchDashboard(): Boolean {
        val read = ++dashboardReadsIssued
        dashboard = dashboard.copy(loading = true)

        try {
            waitingForServer {
                coroutineScope {
                    val entries = async { dependencies.chessApi.dashboard() }
                    val list = async { dependencies.chessApi.friends() }
                    entries.await() to list.await()
                }
            }.let { (loadedEntries, loadedFriends) ->
                if (isFreshestDashboardRead(read)) {
                    dashboard = dashboard.copy(entries = loadedEntries, loading = false, loaded = true, message = null)
                    // The same list the friends screen shows; there is only one of it.
                    friends = friends.copy(friends = loadedFriends, loaded = true)
                }
            }
            return true
        } catch (refused: ChessApiException) {
            if (isFreshestDashboardRead(read)) {
                dashboard = dashboard.copy(loading = false, message = DashboardMessages.messageFor(refused))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (unreachable: Exception) {
            if (isFreshestDashboardRead(read)) {
                dashboard = dashboard.copy(loading = false, message = DashboardMessages.unreachableMessage())
            }
        }
        return false
    }

    /**
     * Whether [read]'s answer is still worth showing, and claims the dashboard if it is.
     *
     * Request order is the only ordering the dashboard has — unlike a game it carries no
     * version — so "issued later" is what counts as newer. Called from the main dispatcher
     * only, like every other field here, so the check and the claim cannot interleave.
     */
    private fun isFreshestDashboardRead(read: Long): Boolean {
        if (read < dashboardReadShown) return false

        dashboardReadShown = read
        return true
    }

    /**
     * Opens the history screen and loads it.
     *
     * Fetched each time it is opened: a game finished on another device belongs here as
     * soon as it is over.
     */
    fun openHistory() {
        open(Destination.History)
        loadHistory()
    }

    /** Fetches the finished games, keeping whatever is on screen until the new list arrives. */
    fun loadHistory() {
        if (historyJob?.isActive == true) return

        historyJob =
            viewModelScope.launch {
                history = history.copy(loading = true)

                history =
                    try {
                        history.copy(series = dependencies.chessApi.history(), loading = false, loaded = true, message = null)
                    } catch (refused: ChessApiException) {
                        history.copy(loading = false, message = HistoryMessages.messageFor(refused))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        history.copy(loading = false, message = HistoryMessages.unreachableMessage())
                    }
            }
    }

    /**
     * Opens the friends screen and loads it.
     *
     * The list is fetched every time it is opened rather than cached, because the other
     * side of a friendship can change it while the app is elsewhere.
     */
    fun openFriends() {
        open(Destination.Friends)
        loadFriends()
    }

    /** Fetches the friends list, keeping whatever is on screen until the new one arrives. */
    fun loadFriends() {
        if (friendsJob?.isActive == true) return

        friendsJob = viewModelScope.launch { fetchFriends() }
    }

    /**
     * Looks [requested] up by exact username, so the player sees who they are about to add.
     *
     * A name that belongs to nobody is the server's answer, in the server's words (`D009`). The
     * player's own name, in any case, is not offered as a friend: the server would refuse it, so
     * the screen says it is them instead (`M23.16`).
     */
    fun findUser(requested: String) {
        if (!Friends.isSendable(requested)) return

        runOnFriends { api ->
            val found = api.lookUpUser(Friends.cleaned(requested))
            friends =
                if (found.userId == currentUser?.userId) {
                    friends.copy(found = null, message = Friends.thatIsYou(found.username))
                } else {
                    friends.copy(found = found, message = null)
                }
        }
    }

    /** Forgets the person a lookup found, without adding them. */
    fun dismissFoundUser() {
        if (friends.found == null) return
        friends = friends.copy(found = null)
    }

    /**
     * Becomes friends with [username], which is mutual immediately (`D009`).
     *
     * Adding yourself, or someone who is already a friend, is refused by the server and
     * reported in its own words. The list is reloaded afterwards rather than guessed at.
     */
    fun addFriend(username: String) {
        if (!Friends.isSendable(username)) return

        runOnFriends { api ->
            befriend(api, username) { added -> friends = friends.copy(found = null, message = "Added $added.") }
        }
    }

    /**
     * The one way a friend is added, from the friends screen or the "All users" page: the
     * add itself, [onAdded] with the name as the server stored it, then the friends list
     * reloaded rather than guessed at.
     */
    private suspend fun befriend(
        api: ChessApiClient,
        username: String,
        onAdded: (String) -> Unit,
    ) {
        onAdded(api.addFriend(Friends.cleaned(username)))
        fetchFriends()
    }

    /**
     * Opens the "All users" page, a testing aid (`D071`), and loads it.
     *
     * Starts from nothing each time, so anyone added on an earlier visit has gone from the
     * list rather than still showing as added.
     */
    fun openAllUsers() {
        allUsersJob?.cancel()
        allUsers = AllUsersUiState()
        open(Destination.AllUsers)
        loadAllUsers()
    }

    /** Fetches everyone the player could add. */
    fun loadAllUsers() {
        if (allUsersJob?.isActive == true) return

        allUsersJob =
            viewModelScope.launch {
                allUsers = allUsers.copy(loading = true, message = null)

                allUsers =
                    try {
                        AllUsersUiState(users = dependencies.chessApi.allUsers(), loaded = true)
                    } catch (refused: ChessApiException) {
                        allUsers.copy(loading = false, message = AllUsers.messageFor(refused))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        allUsers.copy(loading = false, message = AllUsers.unreachableMessage())
                    }
            }
    }

    /**
     * Adds [user] from the "All users" page, through the same add as the friends screen.
     *
     * The page stays open and their row says they were added, so several people can be added
     * in a row. A refusal is the server's, in its own words, like the friends screen's.
     */
    fun addFromAllUsers(user: ListedUserDto) {
        if (allUsersJob?.isActive == true) return

        allUsersJob =
            viewModelScope.launch {
                allUsers = allUsers.copy(adding = user.userId, message = null)

                try {
                    befriend(dependencies.chessApi, user.username) { allUsers = allUsers.copy(added = allUsers.added + user.userId) }
                } catch (refused: ChessApiException) {
                    allUsers = allUsers.copy(message = Friends.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    allUsers = allUsers.copy(message = Friends.unreachableMessage())
                } finally {
                    allUsers = allUsers.copy(adding = null)
                }
            }
    }

    /** Asks whether [friend] really should be removed, and what that will do. */
    fun askToRemoveFriend(friend: UserSummaryDto) {
        friends = friends.copy(removing = friend, message = null)
    }

    /** Leaves the removal unmade. */
    fun cancelRemoveFriend() {
        friends = friends.copy(removing = null)
    }

    /**
     * Removes [friend], after the confirmation has been given.
     *
     * Only the friends list changes (`D053`); the server says so in its own sentence, which
     * is what the player reads. The list is reloaded rather than guessed at.
     */
    fun removeFriend(friend: UserSummaryDto) {
        friends = friends.copy(removing = null)

        runOnFriends { api ->
            friends = friends.copy(message = api.removeFriend(friend.username))
            fetchFriends()
        }
    }

    /**
     * Plays [friend], from the friends screen.
     *
     * The pair's one series opens its game, started now if they had none (`D095`). A series
     * with no game has nothing to open, and says so.
     */
    fun playFriend(friend: UserSummaryDto) {
        runOnFriends { api -> play(api, friend.username) { friends = friends.copy(message = it) } }
    }

    /**
     * Plays [username] from the friends screen or a group: one way to start a game, whoever
     * it is with (`D076`).
     *
     * The pair's one series opens its game, started now if they had none (`D095`), and [report]
     * is told there is nothing to say. A series with no game has nothing to open, and [report]
     * is told so.
     */
    private suspend fun play(
        api: ChessApiClient,
        username: String,
        report: (String?) -> Unit,
    ) {
        val gameId = api.openSeries(username).currentGameId

        if (gameId == null) {
            report("No game with $username to open yet.")
        } else {
            report(null)
            openOnlineGame(gameId)
        }
    }

    /**
     * Opens the groups screen and loads it (`D076`).
     *
     * Fetched every time it is opened: another member can add the player to a group while the
     * app is elsewhere, and nothing is pushed about it.
     */
    fun openGroups() {
        open(Destination.Groups)
        loadGroups()
    }

    /**
     * Fetches the groups the player is in, keeping whatever is on screen until they arrive.
     *
     * What the player was last told is cleared, so a Try again that works stops saying what
     * failed.
     */
    fun loadGroups() {
        if (groupsJob?.isActive == true) return

        groups = groups.copy(message = null)
        groupsJob = viewModelScope.launch { fetchGroups() }
    }

    /**
     * Creates a group called [requested], then opens it.
     *
     * A name the server would refuse is not sent. The list is reloaded as well, so Back finds
     * the new group on it.
     */
    fun createGroup(requested: String) {
        if (!Groups.isCreatable(requested)) return
        if (groupsJob?.isActive == true) return

        groupsJob =
            viewModelScope.launch {
                groups = groups.copy(busy = true, message = null)

                try {
                    val created = dependencies.chessApi.createGroup(Groups.cleanedName(requested))
                    openGroup(created)
                    fetchGroups()
                } catch (refused: ChessApiException) {
                    groups = groups.copy(message = Groups.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    groups = groups.copy(message = Groups.unreachableMessage())
                } finally {
                    groups = groups.copy(busy = false)
                }
            }
    }

    /**
     * Opens [summary]'s group and loads it.
     *
     * Starts from nothing but the summary, so a group opened after another never shows the
     * other's members.
     */
    fun openGroup(summary: GroupSummaryDto) {
        groupJob?.cancel()
        group = GroupUiState(group = summary)
        open(Destination.Group(summary.groupId))
        loadGroup()
    }

    /** Another player's profile, as the server last answered it (`D099`). */
    var profile: ProfileUiState by mutableStateOf(ProfileUiState())
        private set

    /** The profile read in flight, if any. Internal so tests can wait for it. */
    internal var profileJob: Job? = null
        private set

    /**
     * Opens [userId]'s profile, from a friend row or another member's row in a group (`D099`).
     * The server decides whether it may be seen, on every read.
     */
    fun openProfile(
        userId: String,
        username: String,
    ) {
        profileJob?.cancel()
        profile = ProfileUiState(userId = userId, username = username, loading = true)
        open(Destination.Profile(userId))
        loadProfile()
    }

    /** Opens a friend's profile from their dashboard row. */
    fun openProfile(row: FriendRow) = openProfile(row.userId, row.username)

    /** Opens another group member's profile. */
    fun openProfile(member: UserSummaryDto) = openProfile(member.userId, member.username)

    /**
     * Reads the open profile, which is what Try again does. A `404` is the ordinary "no longer
     * related" answer: shown as unavailable with Back, and never retried as a failure (`D099`).
     */
    fun loadProfile() {
        val userId = profile.userId ?: return
        if (profileJob?.isActive == true) return

        profileJob =
            viewModelScope.launch {
                profile = profile.copy(loading = true, message = null)
                profile =
                    try {
                        val read = waitingForServer { dependencies.chessApi.profile(userId) }
                        profile.copy(profile = read, loading = false, unavailable = false)
                    } catch (refused: ChessApiException) {
                        if (refused.status == OnlineGame.NOT_FOUND) {
                            profile.copy(profile = null, loading = false, unavailable = true)
                        } else {
                            profile.copy(loading = false, message = refused.explanation.ifBlank { OnlineGame.unreachableMessage() })
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (unreachable: Exception) {
                        profile.copy(loading = false, message = OnlineGame.unreachableMessage())
                    }
            }
    }

    /** Fetches the open group's members and the player's friends, which is what Try again does. */
    fun loadGroup() {
        val groupId = group.group?.groupId ?: return
        if (groupJob?.isActive == true) return

        groupJob =
            viewModelScope.launch {
                try {
                    fetchGroup(groupId)
                } catch (refused: ChessApiException) {
                    group = group.copy(loading = false, message = Groups.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    group = group.copy(loading = false, message = Groups.unreachableMessage())
                }
            }
    }

    /**
     * Adds [friend] to the open group, which takes effect at once (`D049`).
     *
     * Only the player's own friends are offered; the server decides again. The group is
     * reloaded rather than guessed at, and so is the list, whose count has changed.
     */
    fun addToGroup(friend: UserSummaryDto) {
        runOnGroup { api, groupId ->
            val added = api.addGroupMember(groupId, friend.username)
            fetchGroup(groupId)
            group = group.copy(message = "Added $added.")
            loadGroups()
        }
    }

    /** Plays [member] of the open group, friend or not, exactly as Play from Friends (`D076`). */
    fun playGroupMember(member: UserSummaryDto) {
        runOnGroup { api, _ -> play(api, member.username) { group = group.copy(message = it) } }
    }

    /** Asks whether the player really means to leave the open group, and what that will do. */
    fun askToLeaveGroup() {
        group = group.copy(confirmingLeave = true, message = null)
    }

    /** Stays in the group. */
    fun cancelLeaveGroup() {
        group = group.copy(confirmingLeave = false)
    }

    /**
     * Leaves the open group, once the question has been answered, and goes back to the list.
     *
     * Games with its members carry on (`D049`), and the server's sentence saying so is what the
     * list shows. A group the server no longer has the player in has already been left, so it
     * goes back to the list too.
     */
    fun leaveGroup() {
        group = group.copy(confirmingLeave = false)

        runOnGroup { api, groupId ->
            val said =
                try {
                    api.leaveGroup(groupId)
                } catch (refused: ChessApiException) {
                    if (!Groups.isGone(refused)) throw refused
                    null
                }

            if (navigation.current == Destination.Group(groupId)) back()
            loadGroups()
            groups = groups.copy(message = said)
        }
    }

    /**
     * The groups list as the server has it now.
     *
     * The list is read before the state is copied, so whatever was said while the read was
     * in flight is kept: leaving a group says so while the list it goes back to is loading.
     */
    private suspend fun fetchGroups() {
        groups = groups.copy(loading = true)

        groups =
            try {
                val listed = dependencies.chessApi.groups()
                groups.copy(groups = listed, loading = false, loaded = true)
            } catch (refused: ChessApiException) {
                groups.copy(loading = false, message = Groups.messageFor(refused))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unreachable: Exception) {
                groups.copy(loading = false, message = Groups.unreachableMessage())
            }
    }

    /**
     * [groupId]'s members and the player's friends as the server has them now.
     *
     * The two arrive together, because who can be added is the difference between them. A
     * group the server no longer has the player in is marked unavailable rather than failed:
     * trying again will not bring it back. Any other failure is the caller's to report.
     */
    private suspend fun fetchGroup(groupId: String) {
        group = group.copy(loading = true)

        try {
            val (members, friendList) =
                coroutineScope {
                    val members = async { dependencies.chessApi.groupMembers(groupId) }
                    val friendList = async { dependencies.chessApi.friends() }
                    members.await() to friendList.await()
                }

            group = group.copy(members = members, friends = friendList.map { it.user }, loading = false, loaded = true, unavailable = false)
        } catch (refused: ChessApiException) {
            if (!Groups.isGone(refused)) throw refused
            group = group.copy(loading = false, unavailable = true)
        }
    }

    /**
     * Runs one thing the open group's screen asked for, with nothing else running at the time.
     *
     * The same shape as [runOnFriends]. A group that has gone from under the player says so
     * instead of repeating the server.
     */
    private fun runOnGroup(action: suspend (ChessApiClient, String) -> Unit) {
        val groupId = group.group?.groupId ?: return
        if (groupJob?.isActive == true) return

        groupJob =
            viewModelScope.launch {
                group = group.copy(busy = true, message = null)

                try {
                    action(dependencies.chessApi, groupId)
                } catch (refused: ChessApiException) {
                    group =
                        if (Groups.isGone(refused)) {
                            group.copy(unavailable = true)
                        } else {
                            group.copy(message = Groups.messageFor(refused))
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    group = group.copy(message = Groups.unreachableMessage())
                } finally {
                    group = group.copy(busy = false, loading = false)
                }
            }
    }

    /** The friends list as the server has it now. */
    private suspend fun fetchFriends() {
        friends = friends.copy(loading = true)

        friends =
            try {
                friends.copy(friends = dependencies.chessApi.friends(), loading = false, loaded = true)
            } catch (refused: ChessApiException) {
                friends.copy(loading = false, message = Friends.messageFor(refused))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unreachable: Exception) {
                friends.copy(loading = false, message = Friends.unreachableMessage())
            }
    }

    /**
     * Runs one thing the friends screen asked for, with nothing else running at the time.
     *
     * Every one of them is a single request whose refusal is the server's to explain, so
     * they share the same guard, the same busy flag, and the same two failure messages.
     */
    private fun runOnFriends(action: suspend (ChessApiClient) -> Unit) {
        if (friendsJob?.isActive == true) return

        friendsJob =
            viewModelScope.launch {
                friends = friends.copy(busy = true)

                try {
                    action(dependencies.chessApi)
                } catch (refused: ChessApiException) {
                    friends = friends.copy(message = Friends.messageFor(refused))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreachable: Exception) {
                    friends = friends.copy(message = Friends.unreachableMessage())
                } finally {
                    friends = friends.copy(busy = false)
                }
            }
    }

    /**
     * Shows [destination] in front of the current screen.
     *
     * Opening the local game resumes the unfinished pass-and-play game, or starts one when
     * there is none, whatever the game against the computer is doing (`D090`). Opening it
     * while it is already showing changes nothing.
     */
    fun open(destination: Destination) {
        if (destination == Destination.LocalGame && navigation.current != Destination.LocalGame) {
            showLocalGame { localGames.resume() }
        }
        navigation = navigation.open(destination)
    }

    /**
     * Replaces the local game with [state], which the local game screen worked out, and saves
     * whatever happened to the game itself: a move, a takeback, or its end.
     *
     * If the save fails, the saved game is the canonical one, so the screen goes back to it.
     */
    fun updateLocalGame(state: LocalGameUiState) {
        val before = localGame
        localGame = state
        val id = localGameId
        if (before.loading || id == null) return
        cue(Cues.local(before.boardState.game, state.boardState.game, Cues::passAndPlayEnding))
        val was = before.boardState.game
        val now = state.boardState.game
        if (was != now) localMotion = BoardMotions.between(was, now, redo = LocalGameChange.between(was, now) == LocalGameChange.Redo)
        localGames.save(id, before.boardState.game, state.boardState.game) {
            viewModelScope.launch {
                if (navigation.current == Destination.LocalGame) showLocalGame { localGames.resume() }
            }
        }
    }

    /**
     * Starts a new pass-and-play game in place of the one on screen. The screen has already
     * asked, if the game on screen was unfinished; it is deleted, not kept (`D084`). An
     * unfinished game against the computer is untouched (`D090`).
     */
    fun startNewLocalGame() {
        showLocalGame { localGames.startNew() }
    }

    /**
     * "Play the computer" (`M21.7`): resumes the unfinished game against the computer, or
     * asks for a level, whatever the pass-and-play game is doing (`D090`). Opening it while
     * it is already showing changes nothing.
     */
    fun openComputerGame() {
        if (navigation.current == Destination.ComputerGame) return
        // Opening a game never animates (`D112`).
        computerMotion = null
        computerGame.open()
        open(Destination.ComputerGame)
    }

    /** Opens the list of finished local games and reads it from the device. */
    fun openPastLocalGames() {
        open(Destination.PastLocalGames)
        pastLocalGamesJob?.cancel()
        pastLocalGames = PastLocalGamesUiState(games = pastLocalGames.games, loading = true)
        pastLocalGamesJob =
            viewModelScope.launch { pastLocalGames = PastLocalGamesUiState(games = localGames.completedGames(), loading = false) }
    }

    /** Opens the finished local game [id] read-only, at its final position. */
    fun openPastLocalGame(id: Long) {
        open(Destination.PastLocalGame(id))
        pastLocalGamesJob?.cancel()
        localReview = null
        pastLocalGamesJob =
            viewModelScope.launch {
                // Only a finished game is reviewed; an unfinished one is played, not looked back at.
                localReview = localGames.game(id)?.takeUnless { it.isActive }?.let(GameReviews::ofLocal)
            }
    }

    /** Opens the pass-and-play game on screen in the review, once it has finished (`M21.16`). */
    fun reviewLocalGame() {
        val id = localGameId ?: return
        if (!localGame.boardState.game.isOver) return

        openPastLocalGame(id)
    }

    /** Opens the game against the computer on screen in the review, once it has finished (`M21.16`). */
    fun reviewComputerGame() {
        val finished = computerGame.state?.takeIf { it.game.isOver } ?: return

        openPastLocalGame(finished.id)
    }

    /** Shows the game under review at [ply]. */
    fun stepLocalReview(ply: Int) {
        localReview = localReview?.at(ply)
    }

    /** The finished online game under review, as the server projected it (`D100`). */
    var onlineReview: OnlineReviewState by mutableStateOf(OnlineReviewState())
        private set

    /** The review read in flight, if any. Internal so tests can wait for it. */
    internal var onlineReviewJob: Job? = null
        private set

    /**
     * Opens the finished online game on screen in review (`D100`): from its game-end screen or
     * from History, which opens a finished game on the same screen. A game still being played is
     * never reviewed. If the server cannot project the review, the review says so; the finished
     * game's own screen is untouched behind it.
     */
    fun openOnlineReview() {
        val finished = (game as? OnlineGameState.Ready)?.game?.takeIf { it.isOver } ?: return

        onlineReviewJob?.cancel()
        onlineReview = OnlineReviewState(gameId = finished.gameId)
        open(Destination.OnlineReview(finished.gameId))
        onlineReviewJob =
            viewModelScope.launch {
                onlineReview =
                    try {
                        val read = waitingForServer { dependencies.chessApi.review(finished.gameId) }
                        onlineReview.copy(review = GameReviews.ofOnline(finished, read))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (refused: ChessApiException) {
                        onlineReview.copy(unavailable = OnlineReviewState.UNAVAILABLE)
                    } catch (unreachable: Exception) {
                        onlineReview.copy(unavailable = OnlineGame.unreachableMessage())
                    }
            }
    }

    /** Shows the online game under review at [ply]. */
    fun stepOnlineReview(ply: Int) {
        onlineReview = onlineReview.copy(review = onlineReview.review?.at(ply))
    }

    /** Shows the local game [load] reads or starts, with nothing to tap until it has. */
    private fun showLocalGame(load: suspend () -> StoredLocalGame) {
        localGameJob?.cancel()
        localGameId = null
        localGame = LocalGameUiState(loading = true)
        localMotion = null
        localGameJob =
            viewModelScope.launch {
                val stored = load()
                localGameId = stored.id
                localGame = LocalGameUiState(boardState = BoardUiState(stored.game))
            }
    }

    /**
     * Shows [destination] with nothing behind it.
     *
     * Startup and onboarding hand over this way: neither is somewhere to go back to.
     */
    fun restartAt(destination: Destination) {
        navigation = navigation.restartAt(destination)
    }

    /**
     * Goes back one screen.
     *
     * Returns `false` when there is nothing behind the current screen, which means the
     * back press belongs to the system and the app should close.
     */
    fun back(): Boolean {
        // Back from the computer's New game question or level choice returns to the game.
        if (navigation.current == Destination.ComputerGame && computerGame.keepGame()) return true
        val previous = navigation.back() ?: return false
        // Leaving the local game leaves it saved; opening it again reads it back (`D084`).
        if (navigation.current == Destination.LocalGame) localGameJob?.cancel()
        // Leaving a game against the computer stops it thinking; opening it again resumes it.
        if (navigation.current == Destination.ComputerGame) computerGame.leave()
        if (navigation.current is Destination.OnlineGame) dashboardBehindPlay = true
        navigation = previous
        // The dashboard behind an online game was read before whatever was played in it, so it
        // may list the game under the wrong turn. It is read again rather than patched: whose
        // turn it is stays the server's answer (`D004`, `M21.20`). That holds however the player
        // comes back to it, through Friends, a group or History as much as straight from the
        // game (`M23.13`).
        if (dashboardBehindPlay && navigation.current == Destination.Dashboard) {
            dashboardBehindPlay = false
            loadDashboard()
        }
        return true
    }

    override fun onCleared() {
        dependencies.close()
    }

    companion object {
        /** How long the human's piece slides before the computer's reply is drawn (`D112`). */
        private const val HUMAN_SLIDE_MILLIS = 200L

        /** How long to wait before opening the socket again after it has dropped. */
        private const val RECONNECT_PAUSE_MILLIS = 3_000L

        /** The longest that wait may grow to, however long the server stays unreachable. */
        private const val RECONNECT_MAX_PAUSE_MILLIS = 60_000L

        /** What the wait is multiplied by after each attempt that reaches nothing. */
        private const val RECONNECT_BACKOFF = 2.0

        /**
         * Builds the model, and its dependencies with it, only when there is not one already.
         *
         * [dependencies] is a supplier rather than an instance so that an `Activity`
         * recreated onto an existing model does not create an HTTP client that nothing
         * would ever close.
         */
        fun factory(dependencies: () -> ChessAppDependencies): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = ChessAppViewModel(dependencies()) as T
            }
    }
}
