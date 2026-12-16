package com.jmussel.chessgame.ui.board

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import com.jmussel.chessgame.api.DrawOfferDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.MoveDto
import com.jmussel.chessgame.api.UndoRequestDto
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.api.playedMoves
import com.jmussel.chessgame.computer.ComputerGameActions
import com.jmussel.chessgame.computer.ComputerGameScreen
import com.jmussel.chessgame.computer.ComputerGameUiState
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.core.chess.StandardPosition
import com.jmussel.chessgame.local.ComputerOpponent
import com.jmussel.chessgame.local.StoredLocalGame
import com.jmussel.chessgame.ui.game.AfterGame
import com.jmussel.chessgame.ui.game.OnlineGameScreen
import com.jmussel.chessgame.ui.game.OnlineGameState
import com.jmussel.chessgame.ui.review.GameReviewScreen
import com.jmussel.chessgame.ui.review.GameReviews
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Board accessibility and large text (`M23.3`), drawn on a device: what each square says, which
 * boards offer taps, the order squares are visited in, and every game screen at font scales 1.3
 * and 2.0 in every window. Not run by CI: see `docs/DEVELOPMENT.md`.
 */
class BoardAccessibilityUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var viewport by mutableStateOf(ONE_COLUMN_VIEWPORTS.first())
    private var fontScale by mutableFloatStateOf(1f)
    private var screen by mutableIntStateOf(0)
    private var screens: List<Screen> = emptyList()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    @Test
    fun everySquareSaysItsCoordinateAndOccupantWhicheverWayTheBoardIsDrawn() {
        boards { board ->
            square("e1").assertContentDescriptionEquals("e1, White king")
            square("g8").assertContentDescriptionEquals("g8, Black knight")
            square("d1").assertContentDescriptionEquals("d1, White queen")
            square("e4").assertContentDescriptionEquals("e4")
            Square.ALL.forEach { at ->
                val said = square(at.toString()).fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
                val expected = BoardRendering.descriptionOf(BoardRendering.squares(StandardPosition.BOARD).first { it.square == at })
                assertEquals("$board: $at", listOf(expected), said)
            }
        }
    }

    @Test
    fun noGlyphIsReadOnAnyBoard() {
        val glyphs = PieceType.entries.map { hasText(BoardRendering.glyphFor(it).toString(), substring = true) }
        val anyGlyph = glyphs.reduce { either, next -> either or next }
        val onBoard = hasAnyAncestor(hasTestTag(CHESS_BOARD_TAG))

        boards { board ->
            composeRule.onAllNodes(anyGlyph and onBoard).assertCountEquals(0)
            composeRule.onAllNodes(anyGlyph and onBoard, useUnmergedTree = true).assertCountEquals(0)
            // The glyphs are still drawn: 32 pieces, each found by its tag alone.
            assertEquals(board, 32, composeRule.onAllNodes(hasTestTag(PIECE_GLYPH_TAG), useUnmergedTree = true).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun aSquaresStateFollowsInTheExistingWordsWithSelectedSaidOnce() {
        composeRule.setContent {
            ChessGameTheme {
                ChessBoard(
                    board = StandardPosition.BOARD,
                    side = GameLayoutSpec.MIN_BOARD,
                    selectedSquare = Square.parse("e2"),
                    legalDestinations = setOf(Square.parse("e3"), Square.parse("e4"), Square.parse("d7")),
                    lastMove = setOf(Square.parse("e2"), Square.parse("g1")),
                    checkedKing = Square.parse("e8"),
                    onSquareClick = {},
                )
            }
        }

        val e2 = square("e2").fetchSemanticsNode().config
        assertEquals("last move, selected", e2[SemanticsProperties.StateDescription])
        assertFalse("selected is said by the state description alone", e2.contains(SemanticsProperties.Selected))
        assertEquals("legal move", square("e4").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals("legal capture", square("d7").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals("king in check", square("e8").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals("last move", square("g1").fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertEquals(null, square("a3").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        square("e2").assertContentDescriptionEquals("e2, White pawn")
    }

    @Test
    fun squaresAreVisitedInDrawingOrderAsOneGroupBeforeAnythingElse() {
        boards { board ->
            assertEquals(
                board,
                true,
                composeRule.onNodeWithTag(CHESS_BOARD_TAG).fetchSemanticsNode().config[SemanticsProperties.IsTraversalGroup],
            )

            val visited =
                Square.ALL
                    .map { at -> at to square(at.toString()).fetchSemanticsNode().config[SemanticsProperties.TraversalIndex] }
                    .sortedBy { it.second }
                    .map { it.first }
            val drawn = BoardRendering.squares(StandardPosition.BOARD, if (board == BLACK) Side.BLACK else Side.WHITE).map { it.square }

            assertEquals(board, drawn, visited)
            assertEquals(board, if (board == BLACK) "h1" else "a8", visited.first().toString())
            assertEquals(board, if (board == BLACK) "a8" else "h1", visited.last().toString())
        }
    }

    @Test
    fun onlyABoardThatAcceptsInputOffersTaps() {
        show(gameScreens())

        screens.forEachIndexed { index, shown ->
            composeRule.runOnIdle { screen = index }
            composeRule.waitForIdle()
            val offering = composeRule.onAllNodes(isASquare and hasClickAction()).fetchSemanticsNodes().size
            assertEquals(shown.name, if (shown.acceptsInput) Square.COUNT else 0, offering)
        }
    }

    @Test
    fun largeTextKeepsEveryLocalScreenReadable() = assertReadableAtLargeText(gameScreens().filter { it.name.startsWith("local") })

    @Test
    fun largeTextKeepsEveryOnlineScreenReadable() = assertReadableAtLargeText(gameScreens().filter { it.name.startsWith("online") })

    @Test
    fun largeTextKeepsTheComputerAndReviewScreensReadable() =
        assertReadableAtLargeText(gameScreens().filter { it.name.startsWith("computer") || it.name.startsWith("review") })

    /**
     * At font scales 1.3 and 2.0, in every window: every text, control, prompt, captured row and
     * move-list row can be scrolled wholly into view, no text is cut short, nothing that is read
     * overlaps another or the board, and the board keeps the size `D073` gives it.
     */
    private fun assertReadableAtLargeText(chosen: List<Screen>) {
        show(chosen)

        screens.forEachIndexed { index, shown ->
            ALL_VIEWPORTS.forEach { window ->
                LARGE_FONT_SCALES.forEach { scale ->
                    composeRule.runOnIdle {
                        screen = index
                        viewport = window
                        fontScale = scale
                    }
                    composeRule.waitForIdle()
                    val where = "${shown.name} in $window at font scale $scale"

                    val sideDp = composeRule.sizeOf(CHESS_BOARD_TAG).width / composeRule.pixelsPerDp(window)
                    val spec = if (shown.live) window.liveSpec else window.spec
                    assertEquals("$where: the board's side", spec.boardSide.value, sideDp, 1f)

                    assertNoTextCutShort(where)
                    val count = composeRule.onAllNodes(isRead).fetchSemanticsNodes().size
                    assertTrue("$where: something is read", count > 0)
                    (0 until count).forEach { i ->
                        val node = composeRule.onAllNodes(isRead)[i]
                        val label = describe(node.fetchSemanticsNode())
                        if (hasAnyAncestor(hasScrollAction()).matches(node.fetchSemanticsNode())) node.performScrollTo()
                        node.assertWhollyShown(composeRule, "$where: $label")
                        assertNothingOverlaps("$where, with $label in view")
                    }
                }
            }
        }
    }

    /** Fails if any text on the screen is laid out taller or wider than the room it was given. */
    private fun assertNoTextCutShort(where: String) {
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .forEach { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                layouts.forEach { layout ->
                    val text = layout.layoutInput.text.text
                    // Taller than its room, more lines than it may have, or ended with an ellipsis.
                    // Not `didOverflowWidth`: it compares with the widest the text may be, so it
                    // flags a short word like "Back" laid out in a wide column.
                    val ellipsized = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
                    assertFalse(
                        "$where: \"$text\" is cut short: ${layout.size} in ${layout.layoutInput.constraints}, " +
                            "${layout.lineCount} lines ${layout.multiParagraph.height} tall",
                        layout.didOverflowHeight || layout.multiParagraph.didExceedMaxLines || ellipsized,
                    )
                }
            }
    }

    /** Fails if two things that are read, or one and the board, are drawn over each other where they are in view. */
    private fun assertNothingOverlaps(where: String) {
        val read = composeRule.onAllNodes(isRead).fetchSemanticsNodes()
        val board = composeRule.onNodeWithTag(CHESS_BOARD_TAG).fetchSemanticsNode()
        val shown = (read + board).filter { it.boundsInRoot.width > 1f && it.boundsInRoot.height > 1f }

        shown.forEachIndexed { i, first ->
            shown.drop(i + 1).forEach { second ->
                if (!related(first, second)) {
                    val overlap = first.boundsInRoot.intersect(second.boundsInRoot)
                    assertFalse(
                        "$where: ${describe(first)} ${first.boundsInRoot} overlaps ${describe(second)} ${second.boundsInRoot}",
                        overlap.width > 1f && overlap.height > 1f,
                    )
                }
            }
        }
    }

    private fun related(
        first: SemanticsNode,
        second: SemanticsNode,
    ): Boolean = first.isAncestorOf(second) || second.isAncestorOf(first)

    private fun SemanticsNode.isAncestorOf(other: SemanticsNode): Boolean {
        var parent = other.parent
        while (parent != null) {
            if (parent.id == id) return true
            parent = parent.parent
        }
        return false
    }

    private fun describe(node: SemanticsNode): String =
        node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
            ?: node.config.getOrNull(SemanticsProperties.TestTag)
            ?: "node ${node.id}"

    /** Runs [check] on a starting board drawn with White at the bottom, Black at the bottom, and face to face. */
    private fun boards(check: (String) -> Unit) {
        var drawn by mutableStateOf(WHITE)
        composeRule.setContent {
            ChessGameTheme {
                key(drawn) {
                    ChessBoard(
                        board = StandardPosition.BOARD,
                        side = GameLayoutSpec.MIN_BOARD,
                        orientation = if (drawn == BLACK) Side.BLACK else Side.WHITE,
                        faceToFace = drawn == FACE_TO_FACE,
                        onSquareClick = {},
                    )
                }
            }
        }
        listOf(WHITE, BLACK, FACE_TO_FACE).forEach { board ->
            composeRule.runOnIdle { drawn = board }
            composeRule.waitForIdle()
            check(board)
        }
    }

    private fun square(name: String) = composeRule.onNodeWithTag(squareTag(Square.parse(name)))

    private fun show(chosen: List<Screen>) {
        screens = chosen
        composeRule.setContent {
            ChessGameTheme {
                InViewport(viewport, fontScale) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        key(screen, viewport, fontScale) { screens[screen].content() }
                    }
                }
            }
        }
    }

    /** One game screen in one state, and whether its board takes taps there. */
    private class Screen(
        val name: String,
        val acceptsInput: Boolean,
        /** Whether it shows captured-piece rows, which a live game does and Review does not (`D104`). */
        val live: Boolean = true,
        val content: @Composable () -> Unit,
    )

    private fun gameScreens(): List<Screen> {
        val claimable = claimablePosition()
        val mated = played("f2f3", "e7e5", "g2g4", "d8h4")
        val review = GameReviews.ofLocal(StoredLocalGame(id = 3, computer = null, createdAt = 1, completedAt = 2, game = mated)).at(2)
        val afterE4 = BoardUiState(game = played("e2e4"))

        return listOf(
            Screen("local, claims and undo", acceptsInput = true) {
                LocalGameScreen(state = LocalGameUiState(boardState = claimable), onStateChange = {}, onBack = {})
            },
            Screen("local, promotion prompt", acceptsInput = true) {
                LocalGameScreen(state = LocalGameUiState(boardState = promotionPending()), onStateChange = {}, onBack = {})
            },
            Screen("local, finished", acceptsInput = false) {
                LocalGameScreen(state = LocalGameUiState(boardState = BoardUiState(game = mated)), onStateChange = {}, onBack = {})
            },
            Screen("online, your turn with undo and a claim", acceptsInput = true) {
                OnlineGameScreen(
                    state = OnlineGameState.Ready(online(canUndo = true, claims = listOf("THREEFOLD_REPETITION"))),
                    onBack = {},
                )
            },
            Screen("online, the opponent's turn with both requests", acceptsInput = false) {
                OnlineGameScreen(state = OnlineGameState.Ready(online(yourTurn = false, canUndo = true, requests = true)), onBack = {})
            },
            Screen("online, a command on its way", acceptsInput = false) {
                OnlineGameScreen(state = OnlineGameState.Ready(online(), submitting = true), onBack = {})
            },
            Screen("online, finished with the next game started", acceptsInput = false) {
                OnlineGameScreen(
                    state = OnlineGameState.Ready(online(result = "BLACK_WINS"), after = AfterGame.NextGame(gameId = "game-2")),
                    onBack = {},
                )
            },
            Screen("computer, searching", acceptsInput = false) {
                val state = ComputerGameUiState(id = 1, opponent = ComputerOpponent(Side.WHITE, 2), boardState = afterE4, thinking = true)
                ComputerGameScreen(state = state, setup = null, loading = false, actions = ComputerGameActions(), onBack = {})
            },
            Screen("computer, your turn", acceptsInput = true) {
                val state = ComputerGameUiState(id = 1, opponent = ComputerOpponent(Side.WHITE, 2), boardState = BoardUiState.newGame())
                ComputerGameScreen(state = state, setup = null, loading = false, actions = ComputerGameActions(), onBack = {})
            },
            Screen("review", acceptsInput = false, live = false) {
                GameReviewScreen(review = review, onStep = {}, onBack = {})
            },
        )
    }

    private fun played(vararg moves: String): ChessGame =
        moves.fold(ChessGame.newGame()) { game, text -> ChessRules.applyMove(game, Move.of(text.substring(0, 2), text.substring(2, 4))) }

    private fun online(
        yourTurn: Boolean = true,
        canUndo: Boolean = false,
        claims: List<String> = emptyList(),
        requests: Boolean = false,
        result: String? = null,
    ) = GameViewDto(
        gameId = "game-1",
        seriesId = "series-1",
        opponent = UserSummaryDto(userId = "user-1", username = "Alexandria"),
        version = 4,
        // White to move after 1. Nf3 Nc6: the player is White on their turn and Black otherwise.
        yourSide = if (yourTurn) "WHITE" else "BLACK",
        sideToMove = "WHITE",
        yourTurn = yourTurn && result == null,
        board = listOf("r.bqkbnr", "pppppppp", "..n.....", "........", "........", ".....N..", "PPPPPPPP", "RNBQKB.R"),
        moves = playedMoves("g1f3", "b8c6"),
        moveNumber = 2,
        result = result,
        terminationReason = result?.let { "RESIGNATION" },
        canUndo = canUndo,
        availableDrawClaims = claims,
        undoRequest =
            if (requests) {
                UndoRequestDto(
                    fromYou = false,
                    requesterMove = MoveDto(from = "g1", to = "f3", san = "Nf3"),
                    replyMove = MoveDto(from = "b8", to = "c6", san = "Nc6"),
                )
            } else {
                null
            },
        drawOffer = if (requests) DrawOfferDto(fromYou = false) else null,
    )

    private companion object {
        const val WHITE = "White at the bottom"
        const val BLACK = "Black at the bottom"
        const val FACE_TO_FACE = "face to face"

        val LARGE_FONT_SCALES = listOf(1.3f, 2.0f)

        val isASquare: SemanticsMatcher =
            SemanticsMatcher("is a board square") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("square-") == true
            }

        /** Everything a person reads on a game screen, apart from the board's own squares. */
        val isRead: SemanticsMatcher =
            (
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
            ) and
                isNotASquare and
                !hasAnyAncestor(hasTestTag(CHESS_BOARD_TAG))
    }
}
