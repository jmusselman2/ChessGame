package com.jmussel.chessgame.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.computer.ComputerGameActions
import com.jmussel.chessgame.computer.ComputerGameScreen
import com.jmussel.chessgame.computer.ComputerGameUiState
import com.jmussel.chessgame.computer.ComputerSetup
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.ServerWaiting
import com.jmussel.chessgame.ui.allusers.AllUsersActions
import com.jmussel.chessgame.ui.allusers.AllUsersScreen
import com.jmussel.chessgame.ui.allusers.AllUsersUiState
import com.jmussel.chessgame.ui.board.BoardMotion
import com.jmussel.chessgame.ui.board.LocalGameScreen
import com.jmussel.chessgame.ui.board.LocalGameUiState
import com.jmussel.chessgame.ui.dashboard.DashboardActions
import com.jmussel.chessgame.ui.dashboard.DashboardScreen
import com.jmussel.chessgame.ui.dashboard.DashboardUiState
import com.jmussel.chessgame.ui.friends.FriendsActions
import com.jmussel.chessgame.ui.friends.FriendsScreen
import com.jmussel.chessgame.ui.friends.FriendsUiState
import com.jmussel.chessgame.ui.game.DrawOfferActions
import com.jmussel.chessgame.ui.game.LiveUpdates
import com.jmussel.chessgame.ui.game.OnlineGameScreen
import com.jmussel.chessgame.ui.game.OnlineGameState
import com.jmussel.chessgame.ui.game.UndoRequestActions
import com.jmussel.chessgame.ui.groups.GroupActions
import com.jmussel.chessgame.ui.groups.GroupScreen
import com.jmussel.chessgame.ui.groups.GroupUiState
import com.jmussel.chessgame.ui.groups.GroupsActions
import com.jmussel.chessgame.ui.groups.GroupsScreen
import com.jmussel.chessgame.ui.groups.GroupsUiState
import com.jmussel.chessgame.ui.history.HistoryScreen
import com.jmussel.chessgame.ui.history.HistoryUiState
import com.jmussel.chessgame.ui.localhistory.PastLocalGamesScreen
import com.jmussel.chessgame.ui.localhistory.PastLocalGamesUiState
import com.jmussel.chessgame.ui.onboarding.UsernameClaim
import com.jmussel.chessgame.ui.onboarding.UsernameScreen
import com.jmussel.chessgame.ui.profile.ProfileScreen
import com.jmussel.chessgame.ui.profile.ProfileUiState
import com.jmussel.chessgame.ui.review.GameReview
import com.jmussel.chessgame.ui.review.GameReviewScreen
import com.jmussel.chessgame.ui.review.OnlineReviewState
import com.jmussel.chessgame.ui.settings.FeedbackChoices
import com.jmussel.chessgame.ui.settings.SettingsScreen
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.ThemePreset

/**
 * The whole application: whichever screen [navigation] says, and the way between them.
 *
 * Which screen that is has already been decided by [AppNavigation], so this composable
 * only draws it and reports what the player asked for. Everything a screen needs is passed
 * in from [ChessAppViewModel]; nothing is constructed here.
 */
@Composable
fun ChessApp(
    navigation: AppNavigation,
    modifier: Modifier = Modifier,
    startup: StartupState = StartupState.Loading,
    /** The theme the app is drawn in, which Settings shows as chosen (`M23.6`). */
    theme: ThemePreset = ThemePreset.DEFAULT,
    onChooseTheme: (ThemePreset) -> Unit = {},
    /** The Sound and Haptics switches, and whether this device can vibrate (`M23.7`). */
    feedback: FeedbackChoices = FeedbackChoices(),
    onTurnSound: (Boolean) -> Unit = {},
    onTurnHaptics: (Boolean) -> Unit = {},
    /** The player's own username, once the account has one. */
    username: String? = null,
    /** The player's own user id, which marks them in a group's members. */
    userId: String? = null,
    usernameClaim: UsernameClaim = UsernameClaim.Idle,
    friends: FriendsUiState = FriendsUiState(),
    allUsers: AllUsersUiState = AllUsersUiState(),
    groups: GroupsUiState = GroupsUiState(),
    group: GroupUiState = GroupUiState(),
    profile: ProfileUiState = ProfileUiState(),
    onRetryProfile: () -> Unit = {},
    dashboard: DashboardUiState = DashboardUiState(),
    history: HistoryUiState = HistoryUiState(),
    game: OnlineGameState? = null,
    /** How each kind of board shows its latest newly occurring change (`M23.8`, `D112`). */
    onlineMotion: BoardMotion? = null,
    localMotion: BoardMotion? = null,
    computerMotion: BoardMotion? = null,
    /** The local game on screen, held by the view model so a rotation keeps it (`D073`). */
    localGame: LocalGameUiState = LocalGameUiState(),
    onLocalGameChange: (LocalGameUiState) -> Unit = {},
    onNewLocalGame: () -> Unit = {},
    onReviewLocalGame: () -> Unit = {},
    /** Finished local games, and the one being looked back at (`M21.3`). */
    pastLocalGames: PastLocalGamesUiState = PastLocalGamesUiState(),
    localReview: GameReview? = null,
    onlineReview: OnlineReviewState = OnlineReviewState(),
    onStepOnlineReview: (Int) -> Unit = {},
    onReviewOnlineGame: () -> Unit = {},
    onOpenPastLocalGames: () -> Unit = {},
    onOpenPastLocalGame: (Long) -> Unit = {},
    onStepLocalReview: (Int) -> Unit = {},
    /** The game against the computer (`M21.7`). */
    computerGame: ComputerGameUiState? = null,
    computerSetup: ComputerSetup? = null,
    computerLoading: Boolean = false,
    computerActions: ComputerGameActions = ComputerGameActions(),
    onOpenComputerGame: () -> Unit = {},
    onOpen: (Destination) -> Unit = {},
    onOpenFriends: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onRetryHistory: () -> Unit = {},
    onOpenGame: (String) -> Unit = {},
    onBack: () -> Unit = {},
    onRetryStartup: () -> Unit = {},
    onRetryGame: () -> Unit = {},
    /** The realtime connection, which the online game reports on (`M21.15`). */
    liveUpdates: LiveUpdates = LiveUpdates.Live,
    onReconnectNow: () -> Unit = {},
    onSquareTapped: (Square) -> Unit = {},
    onPieceDropped: (Square, Square) -> Unit = { _, _ -> },
    onChoosePromotion: (PieceType) -> Unit = {},
    onCancelPromotion: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    undoRequests: UndoRequestActions = UndoRequestActions(),
    drawOffers: DrawOfferActions = DrawOfferActions(),
    onClaimDraw: (String) -> Unit = {},
    onAskToResign: () -> Unit = {},
    onResign: () -> Unit = {},
    onCancelResignation: () -> Unit = {},
    onAskToLeaveSeries: () -> Unit = {},
    onLeaveSeries: () -> Unit = {},
    onCancelLeaveSeries: () -> Unit = {},
    onOpenNextGame: () -> Unit = {},
    onFindNextGame: () -> Unit = {},
    onGameDone: () -> Unit = {},
    onClaimUsername: (String) -> Unit = {},
    friendsActions: FriendsActions = FriendsActions(),
    allUsersActions: AllUsersActions = AllUsersActions(),
    groupsActions: GroupsActions = GroupsActions(),
    groupActions: GroupActions = GroupActions(),
    dashboardActions: DashboardActions = DashboardActions(),
) {
    Column(modifier = modifier.fillMaxSize()) {
        ShellChrome(
            navigation = navigation,
            username = username,
            onOpen = onOpen,
            onOpenFriends = onOpenFriends,
            onOpenHistory = onOpenHistory,
            onOpenComputerGame = onOpenComputerGame,
            onBack = onBack,
        )

        when (val destination = navigation.current) {
            Destination.Startup ->
                StartupScreen(
                    state = startup,
                    onRetry = onRetryStartup,
                    onOpenLocalGame = { onOpen(Destination.LocalGame) },
                    onOpenComputerGame = onOpenComputerGame,
                    onOpenPastLocalGames = onOpenPastLocalGames,
                    onOpenSettings = { onOpen(Destination.Settings) },
                )
            Destination.UsernameOnboarding -> UsernameScreen(claim = usernameClaim, onClaim = onClaimUsername)
            Destination.Dashboard ->
                DashboardScreen(
                    entries = dashboard.entries,
                    friends = friends.friends,
                    state = dashboard,
                    onOpenGame = dashboardActions.onOpenGame,
                    onPlayFriend = dashboardActions.onPlayFriend,
                    onRetry = dashboardActions.onRetry,
                    onOpenProfile = dashboardActions.onOpenProfile,
                )
            Destination.Friends -> FriendsScreen(state = friends, actions = friendsActions)
            Destination.AllUsers -> AllUsersScreen(state = allUsers, actions = allUsersActions)
            Destination.Groups -> GroupsScreen(state = groups, actions = groupsActions)
            is Destination.Group -> GroupScreen(state = group, ownUserId = userId, actions = groupActions)
            is Destination.Profile -> ProfileScreen(state = profile, onRetry = onRetryProfile, onBack = onBack)
            Destination.History ->
                HistoryScreen(
                    series = history.series,
                    state = history,
                    onOpenGame = { row -> onOpenGame(row.gameId) },
                    onRetry = onRetryHistory,
                    onOpenPastLocalGames = onOpenPastLocalGames,
                )
            Destination.Settings ->
                SettingsScreen(
                    theme = theme,
                    onChooseTheme = onChooseTheme,
                    feedback = feedback,
                    onTurnSound = onTurnSound,
                    onTurnHaptics = onTurnHaptics,
                )
            Destination.ComputerGame ->
                ComputerGameScreen(
                    state = computerGame,
                    setup = computerSetup,
                    loading = computerLoading,
                    actions = computerActions,
                    onBack = onBack,
                    motion = computerMotion,
                )
            Destination.PastLocalGames ->
                PastLocalGamesScreen(state = pastLocalGames, onOpenGame = { game -> onOpenPastLocalGame(game.id) })
            is Destination.PastLocalGame -> GameReviewScreen(review = localReview, onStep = onStepLocalReview, onBack = onBack)
            is Destination.OnlineReview ->
                GameReviewScreen(
                    review = onlineReview.review,
                    onStep = onStepOnlineReview,
                    onBack = onBack,
                    unavailable = onlineReview.unavailable,
                )
            Destination.LocalGame ->
                LocalGameScreen(
                    state = localGame,
                    onStateChange = onLocalGameChange,
                    onBack = onBack,
                    onNewGame = onNewLocalGame,
                    onReview = onReviewLocalGame,
                    motion = localMotion,
                )
            is Destination.OnlineGame ->
                OnlineGameScreen(
                    state = game ?: OnlineGameState.Loading(destination.gameId),
                    onBack = onBack,
                    onRetry = onRetryGame,
                    liveUpdates = liveUpdates,
                    onReconnectNow = onReconnectNow,
                    onSquareTapped = onSquareTapped,
                    onPieceDropped = onPieceDropped,
                    onChoosePromotion = onChoosePromotion,
                    onCancelPromotion = onCancelPromotion,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    undoRequests = undoRequests,
                    drawOffers = drawOffers,
                    onClaimDraw = onClaimDraw,
                    onAskToResign = onAskToResign,
                    onResign = onResign,
                    onCancelResignation = onCancelResignation,
                    onAskToLeaveSeries = onAskToLeaveSeries,
                    onLeaveSeries = onLeaveSeries,
                    onCancelLeaveSeries = onCancelLeaveSeries,
                    onOpenNextGame = onOpenNextGame,
                    onFindNextGame = onFindNextGame,
                    onDone = onGameDone,
                    onReview = onReviewOnlineGame,
                    motion = onlineMotion,
                )
        }
    }
}

/**
 * The way out of the current screen, and the way to the others.
 *
 * Startup and onboarding have no chrome: there is nowhere to go from either until the
 * player has an account with a username. The game screens have none either: they draw
 * their own Back, so the board can have the whole height (`D073`).
 */
@Composable
private fun ShellChrome(
    navigation: AppNavigation,
    username: String?,
    onOpen: (Destination) -> Unit,
    onOpenFriends: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenComputerGame: () -> Unit,
    onBack: () -> Unit,
) {
    if (!ShellChromeContent.hasChrome(navigation)) return

    // A flow row, so a narrow window moves the player's name to a line of its own rather
    // than squeezing it out (`M21.7` added a fourth entry).
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (navigation.canGoBack) {
            TextButton(onClick = onBack) { Text(text = BACK) }
            return@FlowRow
        }

        TextButton(onClick = onOpenFriends) { Text(text = FRIENDS) }
        TextButton(onClick = onOpenHistory) { Text(text = HISTORY) }
        TextButton(onClick = { onOpen(Destination.LocalGame) }) { Text(text = LOCAL_GAME) }
        TextButton(onClick = onOpenComputerGame) { Text(text = PLAY_THE_COMPUTER) }

        // At the far end, where an account conventionally sits, and the way into Settings
        // (`M23.5`). One line however long the name: a name too long for what is left of
        // the row moves to a line of its own and is cut short there, so it never pushes the
        // navigation aside.
        ShellChromeContent.ownUsername(navigation, username)?.let { name ->
            Spacer(modifier = Modifier.weight(1f))
            TextButton(
                onClick = { onOpen(Destination.Settings) },
                modifier = Modifier.semantics { contentDescription = ShellChromeContent.usernameDescription(name) },
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * What the top row holds, decided without a screen so it can be tested (`M17.3`).
 */
internal object ShellChromeContent {
    /**
     * Whether there is a top row at all.
     *
     * Not on startup or onboarding, and not on a game screen, which has its own Back
     * (`D073`). Review is one: local or online, it draws its own Back in every state.
     */
    fun hasChrome(navigation: AppNavigation): Boolean =
        when (navigation.current) {
            Destination.Startup,
            Destination.UsernameOnboarding,
            Destination.LocalGame,
            Destination.ComputerGame,
            is Destination.PastLocalGame,
            is Destination.OnlineGame,
            is Destination.OnlineReview,
            -> false
            else -> true
        }

    /**
     * The player's own name, on the home row only, or `null` when none is shown.
     *
     * A screen with Back has only Back: the name belongs to the dashboard, where it will
     * also be the way into user settings.
     */
    fun ownUsername(
        navigation: AppNavigation,
        username: String?,
    ): String? = username?.takeIf { hasChrome(navigation) && !navigation.canGoBack && it.isNotBlank() }

    /** What a screen reader says for the name: whose it is, and that it opens Settings. */
    fun usernameDescription(name: String): String = "$name, $SETTINGS"
}

/**
 * Getting a session, and what to do when it does not arrive.
 *
 * The account is invisible (`D006`), so a working startup has nothing to say and shows
 * only that it is working. A failure says what went wrong and offers the retry when trying
 * again could help; a build with no Supabase key gets the explanation without the button,
 * because tapping it would fail identically.
 */
@Composable
private fun StartupScreen(
    state: StartupState,
    onRetry: () -> Unit,
    onOpenLocalGame: () -> Unit,
    onOpenComputerGame: () -> Unit,
    onOpenPastLocalGames: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (state) {
            is StartupState.Failed -> {
                Text(text = SIGN_IN_PROBLEM, style = MaterialTheme.typography.titleSmall)
                Text(text = state.message, style = MaterialTheme.typography.bodyMedium)
                if (state.canRetry) {
                    TextButton(onClick = onRetry) { Text(text = RETRY) }
                }
            }

            // Not a failure, and it must not read as one. The beta's free instance sleeps
            // after about fifteen idle minutes and takes roughly a minute to come back
            // (`M15.2`), so this is the ordinary experience of being the first to open the
            // app in a while. The retry is offered anyway — waiting is the app's job, but
            // deciding to stop waiting is the player's.
            is StartupState.Waking -> {
                Text(text = ServerWaiting.TITLE, style = MaterialTheme.typography.titleSmall)
                Text(text = ServerWaiting.DETAIL, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRetry) { Text(text = RETRY) }
            }

            // Waiting, and the moment between a session arriving and the dashboard
            // replacing this screen, look the same: there is nothing to report.
            else -> Text(text = STARTING, style = MaterialTheme.typography.titleSmall)
        }

        // Games on this phone never wait for the server (`D084`): they are offered for as
        // long as this screen is showing, whether startup is still going or has failed.
        // Online play stays out of reach until startup succeeds.
        if (state !is StartupState.Ready) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = PLAY_ON_THIS_PHONE, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpenLocalGame) { Text(text = LOCAL_GAME) }
            TextButton(onClick = onOpenComputerGame) { Text(text = PLAY_THE_COMPUTER) }
            TextButton(onClick = onOpenPastLocalGames) { Text(text = PAST_LOCAL_GAMES) }

            // This device's own choices need no server either (`M23.5`, `D109`).
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onOpenSettings) { Text(text = SETTINGS) }
        }
    }
}

private const val BACK = "Back"
private const val FRIENDS = "Friends"
private const val HISTORY = "History"
private const val LOCAL_GAME = "Local game"
private const val PLAY_THE_COMPUTER = "Play the computer"
private const val PAST_LOCAL_GAMES = "Past local games"
private const val PLAY_ON_THIS_PHONE = "Games on this phone work without the server:"
private const val STARTING = "Starting…"
private const val SIGN_IN_PROBLEM = "Cannot sign in"
private const val RETRY = "Try again"
private const val SETTINGS = "Settings"

@Preview(showBackground = true)
@Composable
private fun ChessAppPreview() {
    ChessGameTheme {
        ChessApp(navigation = AppNavigation(listOf(Destination.Dashboard)), username = "Taylor")
    }
}
