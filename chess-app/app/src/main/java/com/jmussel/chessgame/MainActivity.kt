package com.jmussel.chessgame

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.jmussel.chessgame.app.ChessApp
import com.jmussel.chessgame.app.ChessAppDependencies
import com.jmussel.chessgame.app.ChessAppViewModel
import com.jmussel.chessgame.app.LaunchSplash
import com.jmussel.chessgame.computer.ComputerGameActions
import com.jmussel.chessgame.ui.allusers.AllUsersActions
import com.jmussel.chessgame.ui.dashboard.DashboardActions
import com.jmussel.chessgame.ui.friends.FriendsActions
import com.jmussel.chessgame.ui.game.DrawOfferActions
import com.jmussel.chessgame.ui.game.UndoRequestActions
import com.jmussel.chessgame.ui.groups.GroupActions
import com.jmussel.chessgame.ui.groups.GroupsActions
import com.jmussel.chessgame.ui.settings.FeedbackChoices
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.LocalChessStyle
import com.jmussel.chessgame.ui.theme.ThemedShell
import android.graphics.Color as AndroidColor

/**
 * The only screen Android knows about; everything inside it is [ChessApp].
 *
 * The activity holds no state of its own. What is showing and what it is built from live
 * in [ChessAppViewModel], which outlives this activity, so a rotation redraws the same app
 * rather than restarting it.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: ChessAppViewModel by viewModels {
        ChessAppViewModel.factory { ChessAppDependencies.create(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before super.onCreate: it swaps the launch theme for Theme.ChessGame.
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Started here rather than from composition, so a recomposition cannot ask for a
        // second session; the model ignores the call when it already has one.
        viewModel.start()

        // Timed from the model, not this activity. A device turning as the app opens
        // recreates the activity mid-launch, and the new one must go on holding the splash;
        // a turn once the app is showing finds startup over, or the limit long past.
        splashScreen.setKeepOnScreenCondition {
            val shownForMillis = (System.nanoTime() - viewModel.createdAtNanos) / NANOS_PER_MILLI
            LaunchSplash.keepsOnScreen(viewModel.startup, viewModel.appearance.settled, shownForMillis)
        }

        setContent {
            val preset = viewModel.appearance.theme
            ChessGameTheme(preset = preset) {
                // Classic follows the system's bars as it always has. A fixed preset says which
                // icons its bars need; where the device cannot darken them, its dark backing keeps
                // the light icons readable (`D108`, amended 2026-12-17).
                val bars = LocalChessStyle.current.bars
                val navigationScrim =
                    MaterialTheme.colorScheme.background
                        .copy(alpha = NAVIGATION_SCRIM_ALPHA)
                        .toArgb()
                LaunchedEffect(bars, navigationScrim) {
                    if (bars == null) {
                        // Puts back the translucent bars API 21 and 22 use, cleared below.
                        enableEdgeToEdge()
                    } else {
                        val backing = bars.backing.toArgb()
                        enableEdgeToEdge(
                            statusBarStyle =
                                if (bars.darkIcons) {
                                    SystemBarStyle.light(scrim = AndroidColor.TRANSPARENT, darkScrim = backing)
                                } else {
                                    SystemBarStyle.dark(scrim = AndroidColor.TRANSPARENT)
                                },
                            navigationBarStyle =
                                if (bars.darkIcons) {
                                    SystemBarStyle.light(scrim = navigationScrim, darkScrim = backing)
                                } else {
                                    SystemBarStyle.dark(scrim = navigationScrim)
                                },
                        )
                        // Below API 23 edge-to-edge makes both bars translucent grey, which no bar
                        // colour shows through, and neither bar can have dark icons. The flags are
                        // cleared there and both bars given the backing; the layout stays behind them.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                            window.clearFlags(TRANSLUCENT_BARS)
                            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                            window.statusBarColor = backing
                            window.navigationBarColor = backing
                        }
                    }
                }

                // A back press the app has nowhere to go with is the system's: the app closes.
                BackHandler { if (!viewModel.back()) finish() }

                val dashboardActions =
                    remember(viewModel) {
                        DashboardActions(
                            onOpenGame = viewModel::openGame,
                            onPlayFriend = viewModel::playFriend,
                            onRetry = viewModel::loadDashboard,
                            onOpenProfile = viewModel::openProfile,
                        )
                    }

                val friendsActions =
                    remember(viewModel) {
                        FriendsActions(
                            onFind = viewModel::findUser,
                            onAdd = viewModel::addFriend,
                            onDismissFound = viewModel::dismissFoundUser,
                            onAskToRemove = viewModel::askToRemoveFriend,
                            onConfirmRemove = viewModel::removeFriend,
                            onCancelRemove = viewModel::cancelRemoveFriend,
                            onPlay = viewModel::playFriend,
                            onRetry = viewModel::loadFriends,
                            onBrowseAllUsers = viewModel::openAllUsers,
                            onOpenGroups = viewModel::openGroups,
                        )
                    }

                val allUsersActions =
                    remember(viewModel) {
                        AllUsersActions(onAdd = viewModel::addFromAllUsers, onRetry = viewModel::loadAllUsers)
                    }

                val groupsActions =
                    remember(viewModel) {
                        GroupsActions(onOpen = viewModel::openGroup, onCreate = viewModel::createGroup, onRetry = viewModel::loadGroups)
                    }

                val groupActions =
                    remember(viewModel) {
                        GroupActions(
                            onPlay = viewModel::playGroupMember,
                            onAdd = viewModel::addToGroup,
                            onAskToLeave = viewModel::askToLeaveGroup,
                            onConfirmLeave = viewModel::leaveGroup,
                            onCancelLeave = viewModel::cancelLeaveGroup,
                            onRetry = viewModel::loadGroup,
                            onOpenProfile = viewModel::openProfile,
                        )
                    }

                val computerActions =
                    remember(viewModel) {
                        ComputerGameActions(
                            onUpdate = viewModel.computerGame::update,
                            onTakeBack = viewModel.computerGame::takeBack,
                            onRedo = viewModel.computerGame::redo,
                            onConfirmNewGame = viewModel.computerGame::confirmNewGame,
                            onChoose = viewModel.computerGame::choose,
                            onPlayAgain = viewModel.computerGame::playAgain,
                            onNewGame = viewModel.computerGame::newGame,
                            onKeepGame = { viewModel.computerGame.keepGame() },
                            onReview = viewModel::reviewComputerGame,
                            onTouch = viewModel.computerGame::interrupt,
                        )
                    }

                ThemedShell {
                    ChessApp(
                        navigation = viewModel.navigation,
                        theme = preset,
                        onlineMotion = viewModel.onlineMotion,
                        localMotion = viewModel.localMotion,
                        computerMotion = viewModel.computerMotion,
                        onChooseTheme = viewModel.appearance::choose,
                        feedback =
                            FeedbackChoices(
                                sound = viewModel.feedbackSettings.sound,
                                haptics = viewModel.feedbackSettings.haptics,
                                canVibrate = viewModel.canVibrate,
                            ),
                        onTurnSound = viewModel.feedbackSettings::turnSound,
                        onTurnHaptics = viewModel.feedbackSettings::turnHaptics,
                        startup = viewModel.startup,
                        username = viewModel.currentUser?.username,
                        userId = viewModel.currentUser?.userId,
                        usernameClaim = viewModel.usernameClaim,
                        friends = viewModel.friends,
                        allUsers = viewModel.allUsers,
                        groups = viewModel.groups,
                        group = viewModel.group,
                        profile = viewModel.profile,
                        onRetryProfile = viewModel::loadProfile,
                        dashboard = viewModel.dashboard,
                        history = viewModel.history,
                        game = viewModel.game,
                        localGame = viewModel.localGame,
                        onLocalGameChange = viewModel::updateLocalGame,
                        onNewLocalGame = viewModel::startNewLocalGame,
                        onReviewLocalGame = viewModel::reviewLocalGame,
                        pastLocalGames = viewModel.pastLocalGames,
                        localReview = viewModel.localReview,
                        onOpenPastLocalGames = viewModel::openPastLocalGames,
                        onOpenPastLocalGame = viewModel::openPastLocalGame,
                        onStepLocalReview = viewModel::stepLocalReview,
                        onlineReview = viewModel.onlineReview,
                        onStepOnlineReview = viewModel::stepOnlineReview,
                        onReviewOnlineGame = viewModel::openOnlineReview,
                        computerGame = viewModel.computerGame.state,
                        computerSetup = viewModel.computerGame.setup,
                        computerLoading = viewModel.computerGame.loading,
                        computerActions = computerActions,
                        onOpenComputerGame = viewModel::openComputerGame,
                        onOpen = viewModel::open,
                        onOpenFriends = viewModel::openFriends,
                        onOpenHistory = viewModel::openHistory,
                        onRetryHistory = viewModel::loadHistory,
                        onOpenGame = viewModel::openOnlineGame,
                        onBack = { if (!viewModel.back()) finish() },
                        onRetryStartup = viewModel::retryStartup,
                        onRetryGame = viewModel::reloadGame,
                        liveUpdates = viewModel.liveUpdates,
                        onReconnectNow = viewModel::reconnectNow,
                        onSquareTapped = viewModel::tapSquare,
                        onPieceDropped = viewModel::dropPiece,
                        onChoosePromotion = viewModel::choosePromotion,
                        onCancelPromotion = viewModel::cancelPromotion,
                        onUndo = viewModel::undoMove,
                        onRedo = viewModel::redo,
                        undoRequests =
                            UndoRequestActions(
                                onAsk = viewModel::requestUndo,
                                onAccept = viewModel::acceptUndo,
                                onDecline = viewModel::declineUndo,
                            ),
                        drawOffers =
                            DrawOfferActions(
                                onOffer = viewModel::offerDraw,
                                onAccept = viewModel::acceptDraw,
                                onDecline = viewModel::declineDraw,
                            ),
                        onClaimDraw = viewModel::claimDraw,
                        onAskToResign = viewModel::askToResign,
                        onResign = viewModel::resign,
                        onCancelResignation = viewModel::cancelResignation,
                        onAskToLeaveSeries = viewModel::askToLeaveSeries,
                        onLeaveSeries = viewModel::leaveSeries,
                        onCancelLeaveSeries = viewModel::cancelLeaveSeries,
                        onOpenNextGame = viewModel::openNextGame,
                        onFindNextGame = viewModel::findNextGame,
                        onGameDone = viewModel::returnToDashboard,
                        onClaimUsername = viewModel::claimUsername,
                        friendsActions = friendsActions,
                        allUsersActions = allUsersActions,
                        groupsActions = groupsActions,
                        groupActions = groupActions,
                        dashboardActions = dashboardActions,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        // A rotation stops this activity only to start the next one; the player has not left.
        if (!isChangingConfigurations) viewModel.onBackground()
    }
}

private const val NANOS_PER_MILLI = 1_000_000L

/** How opaque the navigation bar's backing is behind 3-button navigation, over a fixed preset. */
private const val NAVIGATION_SCRIM_ALPHA = 0.9f

/** The translucent-bar flags edge-to-edge sets below API 23, which no bar colour shows through. */
@Suppress("DEPRECATION")
private const val TRANSLUCENT_BARS =
    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
