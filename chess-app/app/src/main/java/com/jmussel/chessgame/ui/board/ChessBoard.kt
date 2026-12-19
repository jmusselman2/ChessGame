package com.jmussel.chessgame.ui.board

import android.content.Context
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.jmussel.chessgame.core.chess.Board
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.core.chess.StandardPosition
import com.jmussel.chessgame.ui.theme.BoardMarks
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.ChessStyle
import com.jmussel.chessgame.ui.theme.LocalChessStyle
import com.jmussel.chessgame.ui.theme.PieceArt
import com.jmussel.chessgame.ui.theme.SquarePaint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.graphics.Path as ComposePath

/** How much of a square's width a piece glyph fills. */
private const val GLYPH_SCALE = 0.72f

/** How much of a square a piece picture fills: the picture already has its own margin. */
private const val IMAGE_SCALE = 1f

/** Below this many pixels a piece picture is drawn from its small version. */
private const val SMALL_IMAGE_PIXELS = 72f

/** The part of a square texture one square shows, in the texture's pixels. */
private const val TEXTURE_SAMPLE = 160

/** The width of the edge round a destination mark, where the board has one. */
private val DESTINATION_EDGE = 1.dp

/** The turn, in degrees, that stands a piece on its head. */
private const val UPSIDE_DOWN = 180f

/** Marker sizes, as fractions of a square. */
private const val DOT_SCALE = 0.28f
private const val CAPTURE_RING_SCALE = 0.86f
private const val CAPTURE_RING_WIDTH = 0.07f
private const val LAST_MOVE_CORNER = 0.24f
private const val LABEL_SCALE = 0.2f
private const val LABEL_INSET = 0.04f
private const val SELECTED_OUTLINE_WIDTH = 0.08f
private const val LAST_MOVE_BORDER = 0.07f
private const val DROP_TARGET_WIDTH = 0.1f

/**
 * How a piece of each side is coloured, on the board and wherever a piece is shown beside it,
 * as in the captured-piece rows (`M23.1`). Every piece is the same solid glyph
 * ([BoardRendering.glyphFor]); its [fill] tells the sides apart.
 */
object PieceStyle {
    val WHITE: Color = Color(0xFFFFFFFF)
    val BLACK: Color = Color(0xFF2B2B2B)

    /** The colour a piece of [side] is filled with. */
    fun fill(side: Side): Color = if (side == Side.WHITE) WHITE else BLACK

    /**
     * The outline a piece of [side] gets off the board, where no square sits behind it: the other
     * side's colour, so white pieces read on a light background and black ones on a dark one.
     */
    fun outline(side: Side): Color = fill(side.opposite)
}

/** The test tag on the whole board. */
const val CHESS_BOARD_TAG = "chessBoard"

/** The test tag on a piece's glyph, inside its square's node and read by nothing that speaks. */
const val PIECE_GLYPH_TAG = "pieceGlyph"

/** The test tag on the layer a running motion draws its moving pieces in, which nothing reads. */
const val BOARD_MOTION_TAG = "boardMotion"

/** The test tag on one square of the board, e.g. `square-e4`. */
fun squareTag(square: Square): String = "square-$square"

/**
 * Draws [board] as a square eight-by-eight grid, [side] wide and tall.
 *
 * The caller decides the side (`GameLayoutSpec`, `D073`); the board never sizes itself from
 * the space around it, and nothing it draws reaches outside that square.
 *
 * Everything shown comes from `chess-core` through [BoardRendering]; this composable holds
 * no chess rules of its own. The board is drawn with [orientation]'s own side at the
 * bottom, and on a [faceToFace] board the other side's pieces are drawn upside down, for a
 * player sitting across from the device (`D087`). Tapping any square calls [onSquareClick] —
 * deciding what a tap means belongs to [BoardInteraction]. A board that accepts no input — Review,
 * a finished game, the opponent's turn, a command on its way, the computer's search — passes no
 * [onSquareClick], and then no square offers a tap at all (`M23.3`).
 *
 * Every playable board marks the same things the same way (`M21.17`): [lastMove], the
 * [checkedKing], the [selectedSquare], and the [legalDestinations] as dots and capture
 * rings above them. [BoardRendering.feedbackFor] decides which apply and in what order;
 * each has its own shape as well as its colour, and each square says what it shows to a
 * screen reader.
 *
 * To a screen reader each square is its coordinate and occupant in words
 * ([BoardRendering.descriptionOf]), then what it shows as its state; the glyph itself is never
 * read. The board is one traversal group, visited in drawing order before anything beside it
 * (`M23.3`).
 *
 * A piece may also be dragged (`M22.12`, `D113`): picked up as soon as the finger moves past the
 * touch slop, then dropped. Where the board sits in a scrolling area ([LocalBoardInScroll]) a
 * long press picks it up instead, so an ordinary swipe still scrolls. [dragDestinations] says
 * where the piece on a square may go, or `null` where no drag may start, and [onPieceDrop] is
 * told where it was dropped; both belong to [BoardInteraction] or `OnlineGame`, as a tap's
 * meaning does. While a piece is held it is drawn larger and beyond the finger, towards its own
 * player's far side, in a popup the board's edge never clips; its square is selected, its
 * destinations marked and the legal square under its drawn centre outlined. A drop lands on the
 * square under that centre, not under the finger (`D115`). None of that reaches the
 * game until it is dropped. An illegal or cancelled drop slides back. A legal drop that waits
 * for a prompt ([promptOpen]) stays on its new square, and one waiting for the server
 * ([awaitingServer]) stays there faded; once settled, a drop that was not made slides back if
 * its old square is still right. The edge squares holding pieces that can move are kept from
 * Android's Back gesture.
 *
 * A [motion] shows a newly occurring change (`M23.8`, `D112`): pieces slide and fade, then the
 * check mark pulses once and a game's end glows. It runs only while [board] is still its
 * target, so newer state ends it, and any touch on the board or leaving the screen ends it at
 * once without swallowing the touch. A piece just dropped does not slide again. With the
 * device's animations off nothing moves. Screen readers hear [board] throughout.
 */
@Composable
fun ChessBoard(
    board: Board,
    side: Dp,
    modifier: Modifier = Modifier,
    selectedSquare: Square? = null,
    legalDestinations: Set<Square> = emptySet(),
    lastMove: Set<Square> = emptySet(),
    /** The king in check, from `chess-core` or the server's `inCheck`, never worked out here. */
    checkedKing: Square? = null,
    orientation: Side = Side.WHITE,
    faceToFace: Boolean = false,
    onSquareClick: ((Square) -> Unit)? = null,
    dragDestinations: (Square) -> Set<Square>? = { null },
    onPieceDrop: (from: Square, to: Square) -> Unit = { _, _ -> },
    motion: BoardMotion? = null,
    /** Told of any touch on the board, whatever it turns out to be. */
    onTouch: () -> Unit = {},
    /** A promotion or draw-claim prompt is open (`D041`): a piece just dropped stays on its new square. */
    promptOpen: Boolean = false,
    /** A command is on its way to the server: a piece just dropped waits on its new square, faded. */
    awaitingServer: Boolean = false,
) {
    val cellSize = side / Square.FILES
    val inScroll = LocalBoardInScroll.current
    val currentInScroll by rememberUpdatedState(inScroll)
    val currentTouch by rememberUpdatedState(onTouch)
    val context = LocalContext.current
    var running by remember { mutableStateOf<BoardMotion?>(null) }
    val slide = remember { Animatable(1f) }
    val pulse = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }
    var lastDrop by remember { mutableStateOf<Pair<Square, Square>?>(null) }
    // The motion the effect below has taken up. Until it has, a new motion is drawn at its start,
    // so the frame that first shows the new board never shows a moving piece already arrived.
    var takenUp by remember { mutableStateOf<Long?>(null) }

    // The device's setting is read as each motion starts, so changing it applies at once.
    fun wanted(): BoardMotion? {
        val wanted = motion?.takeIf { animationsOn(context) && it.target == board && it.isFresh() } ?: return null
        // A dropped piece is already where it was dropped, so it does not slide there again.
        return lastDrop?.let { (from, to) -> wanted.copy(slides = wanted.slides.filterNot { it.from == from && it.to == to }) }
            ?: wanted
    }
    LaunchedEffect(motion?.id) {
        takenUp = motion?.id
        val shown = wanted()
        if (shown == null) {
            running = null
            return@LaunchedEffect
        }
        lastDrop = null
        running = shown
        slide.snapTo(0f)
        pulse.snapTo(0f)
        glow.snapTo(0f)
        if (shown.slides.isEmpty() && shown.fadeIn.isEmpty() && shown.fadeOut.isEmpty()) {
            slide.snapTo(1f)
        } else {
            slide.animateTo(1f, tween(SLIDE_MILLIS, easing = FastOutSlowInEasing))
        }
        coroutineScope {
            if (shown.checkPulse != null) launch { pulse.animateTo(1f, tween(PULSE_MILLIS)) }
            if (shown.glow.isNotEmpty()) launch { glow.animateTo(1f, tween(GLOW_MILLIS)) }
        }
        running = null
    }
    // Newer state ends a motion at once: it is drawn only while the board is still its target.
    val starting = if (motion != null && motion.id != takenUp) wanted() else null
    val active = starting ?: running?.takeIf { it.target == board }
    // Animation values are read only while laying out and drawing, never while composing, so a
    // frame of a running motion redraws the board without recomposing its squares.
    val slideDone by remember { derivedStateOf { slide.value >= 1f } }
    val progress: () -> Float = if (starting != null) ({ 0f }) else ({ slide.value })
    val sliding = active?.takeIf { starting != null || !slideDone }
    val style = LocalChessStyle.current
    val textures = rememberSquareTextures(style.squares)
    var drag by remember { mutableStateOf<PieceDrag?>(null) }
    // A legal drop not yet on the board: waiting for a prompt or for the server (`D113`).
    var held by remember { mutableStateOf<HeldDrop?>(null) }
    // A piece sliding back to its square after an illegal, cancelled or refused drop.
    var returning by remember { mutableStateOf<ReturningPiece?>(null) }
    val back = remember { Animatable(1f) }
    val currentBoard by rememberUpdatedState(board)
    val currentOrientation by rememberUpdatedState(orientation)
    val currentFaceToFace by rememberUpdatedState(faceToFace)
    val currentDestinations by rememberUpdatedState(dragDestinations)
    val currentDrop by rememberUpdatedState(onPieceDrop)
    val shownSelection = drag?.from ?: selectedSquare
    val shownDestinations = drag?.destinations ?: legalDestinations

    // A drop waiting on a prompt or the server, while the board is still the one it was dropped on.
    val waiting = held?.takeIf { it.boardAtDrop == board && (promptOpen || awaitingServer) }
    LaunchedEffect(held, board, promptOpen, awaitingServer) {
        val drop = held ?: return@LaunchedEffect
        if (drop.boardAtDrop == board && (promptOpen || awaitingServer)) return@LaunchedEffect
        held = null
        // Settled: a move that was made leaves its square empty. One that was not (a cancelled
        // prompt, a refusal, a lost answer) slides back if its old square is still right.
        if (board.pieceAt(drop.from) == drop.piece) {
            returning = ReturningPiece(drop.piece, drop.from, startCentre = null, startSquare = drop.to)
        }
    }
    LaunchedEffect(returning) {
        val piece = returning ?: return@LaunchedEffect
        if (!animationsOn(context)) {
            returning = null
            return@LaunchedEffect
        }
        back.snapTo(0f)
        back.animateTo(1f, tween(SLIDE_MILLIS, easing = FastOutSlowInEasing))
        if (returning === piece) returning = null
    }
    // Newer state ends a piece's slide back at once.
    val shownReturning = returning?.takeIf { board.pieceAt(it.home) == it.piece }

    // The edge squares holding pieces the player can move are kept from the Back gesture,
    // within Android's 200 dp a side, the squares nearest the player first (`D113`).
    val keptFromBack =
        if (onSquareClick == null) {
            emptySet()
        } else {
            remember(board, orientation, dragDestinations, cellSize) {
                backGestureSquares(board, orientation, cellSize) { dragDestinations(it) != null }
            }
        }

    // A piece is a picture of a piece, so it is sized with the square rather than with the
    // system font size: `toSp` undoes the font scale, non-linear scaling included.
    val glyphSize = with(LocalDensity.current) { (cellSize * GLYPH_SCALE).toSp() }
    // The coordinates are small text inside the edge squares, sized with the square too.
    val labelSize = with(LocalDensity.current) { (cellSize * LABEL_SCALE).toSp() }
    val labels = rememberTextMeasurer()

    Box(
        modifier =
            modifier
                .size(side)
                .clipToBounds()
                .testTag(CHESS_BOARD_TAG)
                // All 64 squares are visited before the controls, captured rows and move list.
                .semantics { isTraversalGroup = true }
                .pointerInput(Unit) {
                    fun cellPx(): Float = size.width.toFloat() / Square.FILES

                    awaitEachGesture {
                        // Watched before the squares see it, so a drag once started can be kept
                        // from them; until then nothing is consumed and a tap or a scroll goes on.
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        // Any touch ends a motion at once and still does its own job (`D112`).
                        running = null
                        currentTouch()
                        val from = squareAt(down.position, cellPx(), currentOrientation) ?: return@awaitEachGesture
                        val piece = currentBoard.pieceAt(from) ?: return@awaitEachGesture
                        val destinations = currentDestinations(from) ?: return@awaitEachGesture
                        val upsideDown = BoardRendering.isUpsideDown(piece, currentOrientation, currentFaceToFace)

                        // Where a release lands: the square under the held piece's drawn centre, not the finger (`D115`).
                        fun landingAt(finger: Offset): Square? = landingSquare(finger, from, cellPx(), currentOrientation, upsideDown)

                        var at = down.position
                        if (currentInScroll) {
                            // Inside a scrolling layout a swipe scrolls (`M22.12`): only a press held
                            // still for a long press picks the piece up. Lifted, moved away or taken
                            // by something else before then, it is not a drag.
                            val endedEarly =
                                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    do {
                                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                                    } while (
                                        change != null &&
                                        change.pressed &&
                                        !change.isConsumed &&
                                        (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                                    )
                                }
                            if (endedEarly != null) return@awaitEachGesture
                        } else {
                            // Elsewhere the piece is picked up as soon as the finger moves past the
                            // touch slop, with no hold (`D113`). Lifted first, it was a tap, and
                            // holding still picks nothing up.
                            var change: PointerInputChange?
                            do {
                                change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                            } while (
                                change != null &&
                                change.pressed &&
                                !change.isConsumed &&
                                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                            )
                            if (change == null || !change.pressed || change.isConsumed) return@awaitEachGesture
                            change.consume()
                            at = change.position
                        }

                        var dropped: Square? = null
                        var cancelledOrLost = false
                        drag = PieceDrag(from, piece, destinations, at, landingAt(at)?.takeIf { it in destinations })
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                // A pointer the system cancels arrives already consumed: no drop.
                                val cancelled = change.isConsumed
                                event.changes.forEach { it.consume() }
                                at = change.position
                                if (!change.pressed) {
                                    if (cancelled) cancelledOrLost = true else dropped = landingAt(change.position)
                                    break
                                }
                                drag =
                                    drag?.copy(at = change.position, target = landingAt(change.position)?.takeIf { it in destinations })
                            }
                        } catch (interrupted: CancellationException) {
                            cancelledOrLost = true
                            throw interrupted
                        } finally {
                            drag = null
                            // An illegal or cancelled drop slides back from where the held piece was let go,
                            // and changes nothing (`D113`).
                            val target = dropped?.takeIf { it != from && it in destinations }
                            if (target == null) {
                                returning =
                                    ReturningPiece(piece, from, startCentre = heldPieceCentre(at, cellPx(), upsideDown), startSquare = null)
                            }
                        }
                        if (cancelledOrLost) return@awaitEachGesture
                        dropped?.takeIf { it != from }?.let {
                            lastDrop = from to it
                            if (it in destinations) held = HeldDrop(from, it, piece, currentBoard)
                            currentDrop(from, it)
                        }
                    }
                },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BoardRendering.rows(board, orientation).forEachIndexed { rowIndex, row ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                ) {
                    row.forEachIndexed { columnIndex, square ->
                        SquareCell(
                            square = square,
                            cellSize = cellSize,
                            glyphSize = glyphSize,
                            style = style,
                            textures = textures,
                            edgeLabels = BoardRendering.edgeLabels(rowIndex, columnIndex, orientation),
                            labelStyle =
                                TextStyle(
                                    fontSize = labelSize,
                                    color = if (square.isLight) style.labelOnLight else style.labelOnDark,
                                ),
                            labels = labels,
                            feedback = BoardRendering.feedbackFor(square, shownSelection, shownDestinations, lastMove, checkedKing),
                            isUpsideDown = square.piece?.let { BoardRendering.isUpsideDown(it, orientation, faceToFace) } == true,
                            // The held piece is drawn under the finger instead, a moving one by the
                            // motion, a waiting drop on its new square, and one sliding back on its way.
                            isLifted =
                                drag?.from == square.square ||
                                    (sliding != null && square.square in sliding.heldSquares) ||
                                    (waiting != null && square.square in waiting.hides) ||
                                    shownReturning?.home == square.square,
                            isDropTarget = drag?.let { held -> held.target == square.square } == true,
                            pulse = if (starting == null && active?.checkPulse == square.square) ({ pulse.value }) else null,
                            glow = if (starting == null && active != null && square.square in active.glow) ({ glow.value }) else null,
                            focusOrder = rowIndex * Square.FILES + columnIndex,
                            onClick = onSquareClick?.let { click -> { click(square.square) } },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .then(if (square.square in keptFromBack) Modifier.systemGestureExclusion() else Modifier),
                        )
                    }
                }
            }
        }

        sliding?.let { shown ->
            MotionLayer(shown, progress, cellSize, glyphSize, style.pieces, orientation, faceToFace)
        }

        waiting?.let { drop ->
            // On its new square, faded while the server decides (`D113`).
            PlacedPiece(
                piece = drop.piece,
                at = { centreOnBoard(drop.to, orientation, (cellSize * Square.FILES).toPx()) },
                cellSize = cellSize,
                glyphSize = glyphSize,
                art = style.pieces,
                isUpsideDown = BoardRendering.isUpsideDown(drop.piece, orientation, faceToFace),
                alpha = if (awaitingServer && !promptOpen) WAITING_ALPHA else 1f,
                tag = HELD_DROP_TAG,
            )
        }

        shownReturning?.let { piece ->
            PlacedPiece(
                piece = piece.piece,
                at = {
                    val boardSide = (cellSize * Square.FILES).toPx()
                    val start = piece.startCentre ?: centreOnBoard(piece.startSquare!!, orientation, boardSide)
                    val end = centreOnBoard(piece.home, orientation, boardSide)
                    start + (end - start) * back.value
                },
                cellSize = cellSize,
                glyphSize = glyphSize,
                art = style.pieces,
                isUpsideDown = BoardRendering.isUpsideDown(piece.piece, orientation, faceToFace),
                tag = RETURNING_PIECE_TAG,
            )
        }

        drag?.let { held ->
            HeldPiece(held, cellSize, glyphSize, style.pieces, BoardRendering.isUpsideDown(held.piece, orientation, faceToFace))
        }
    }
}

/** A piece being dragged: where it came from, where it may go, and where the finger is. */
private data class PieceDrag(
    val from: Square,
    val piece: Piece,
    val destinations: Set<Square>,
    val at: Offset,
    /** The legal square under the held piece's drawn centre, which a drop would land on, if any (`D115`). */
    val target: Square? = null,
)

/** A legal drop not yet on the board, and the board it was dropped on. */
private data class HeldDrop(
    val from: Square,
    val to: Square,
    val piece: Piece,
    val boardAtDrop: Board,
) {
    /** The squares whose own pieces it hides: where it came from, and what it would take. */
    val hides: Set<Square>
        get() = setOfNotNull(from, to, passedPawn())

    /** The pawn an en passant capture would take, which is not on [to]. */
    private fun passedPawn(): Square? {
        if (piece.type != PieceType.PAWN || from.file == to.file || boardAtDrop.pieceAt(to) != null) return null
        return Square.of(to.file, from.rank)
    }
}

/** A piece sliding back to [home], from a point on the board or from a square's centre. */
private class ReturningPiece(
    val piece: Piece,
    val home: Square,
    val startCentre: Offset?,
    val startSquare: Square?,
)

/** The test tags on a drop waiting on its new square, a piece sliding back, and a held piece. */
const val HELD_DROP_TAG = "heldDrop"
const val RETURNING_PIECE_TAG = "returningPiece"
const val HELD_PIECE_TAG = "heldPiece"

/** How opaque a drop waiting for the server is drawn. */
private const val WAITING_ALPHA = 0.5f

/** How much larger than a square a held piece is drawn, and how far above the finger it rises. */
private const val HELD_SCALE = 1.5f
private const val HELD_LIFT = 0.75f

/** Android's limit on the Back gesture area an app may reserve on each side. */
private val BACK_GESTURE_LIMIT = 200.dp

/**
 * Where a held piece is drawn centred, given the finger at [finger] on a board whose squares are
 * [cell] wide (`D115`): the finger lifted by [HELD_LIFT] of a square towards the piece's own far
 * side. The drawing and the drop both use this one function, so they cannot disagree.
 */
internal fun heldPieceCentre(
    finger: Offset,
    cell: Float,
    isUpsideDown: Boolean,
): Offset {
    val lift = cell * HELD_LIFT * (if (isUpsideDown) 1f else -1f)
    return Offset(finger.x, finger.y + lift)
}

/** The square a point on a board [cell] wide falls in, or `null` off the board. */
internal fun squareAt(
    point: Offset,
    cell: Float,
    orientation: Side,
): Square? = BoardRendering.squareDrawnAt(floor(point.y / cell).toInt(), floor(point.x / cell).toInt(), orientation)

/**
 * Where a held piece lands if let go with the finger at [finger] (`D115`): the square under its
 * drawn centre, or `null` when that centre is off the board. Letting go with the finger still on
 * the square it was picked up from is no drop at all, as a cancelled drag is (`D113`).
 */
internal fun landingSquare(
    finger: Offset,
    origin: Square,
    cell: Float,
    orientation: Side,
    isUpsideDown: Boolean,
): Square? {
    if (squareAt(finger, cell, orientation) == origin) return null
    return squareAt(heldPieceCentre(finger, cell, isUpsideDown), cell, orientation)
}

/**
 * Tells a board whether it sits inside a scrolling area, where a long press stays the way to
 * pick a piece up so that a swipe still scrolls (`D113`). [GameLayout] provides it.
 */
val LocalBoardInScroll = staticCompositionLocalOf { false }

/**
 * The edge squares to keep from Android's Back gesture: on the left and right files as drawn,
 * those holding a piece that [canMove], nearest that piece's own player first, as many as fit in
 * [BACK_GESTURE_LIMIT] a side.
 */
internal fun backGestureSquares(
    board: Board,
    orientation: Side,
    cellSize: Dp,
    canMove: (Square) -> Boolean,
): Set<Square> {
    val fit = (BACK_GESTURE_LIMIT.value / cellSize.value).toInt()
    val rows = BoardRendering.rows(board, orientation)
    return listOf(0, Square.FILES - 1)
        .flatMap { column ->
            rows
                .mapIndexedNotNull { rowIndex, row ->
                    val square = row[column]
                    val piece = square.piece ?: return@mapIndexedNotNull null
                    if (!canMove(square.square)) return@mapIndexedNotNull null
                    // Rows from the piece's own player: the bottom for the side drawn there.
                    val fromPlayer = if (piece.side == orientation) Square.RANKS - 1 - rowIndex else rowIndex
                    square.square to fromPlayer
                }.sortedBy { it.second }
                .take(fit)
                .map { it.first }
        }.toSet()
}

/** A piece drawn centred on a point of the board, given in pixels and read only as it lays out. */
@Composable
private fun PlacedPiece(
    piece: Piece,
    at: androidx.compose.ui.unit.Density.() -> Offset,
    cellSize: Dp,
    glyphSize: TextUnit,
    art: PieceArt,
    isUpsideDown: Boolean,
    tag: String,
    alpha: Float = 1f,
) {
    Box(
        modifier =
            Modifier
                .offset {
                    val centre = at()
                    val half = (cellSize / 2).toPx()
                    IntOffset((centre.x - half).roundToInt(), (centre.y - half).roundToInt())
                }.size(cellSize)
                .graphicsLayer { this.alpha = alpha }
                .clearAndSetSemantics { this[SemanticsProperties.TestTag] = tag },
        contentAlignment = Alignment.Center,
    ) {
        PieceArtwork(piece = piece, art = art, glyphSize = glyphSize, cellSize = cellSize, isUpsideDown = isUpsideDown)
    }
}

/**
 * The piece under the finger: larger than a square and lifted towards its own player's far side,
 * so the finger never hides it (`D113`). Drawn centred on [heldPieceCentre], which is also where a
 * drop lands (`D115`). It is drawn in a popup, so it is never clipped by the board's edge or
 * covered by anything beside the board.
 */
@Composable
private fun HeldPiece(
    held: PieceDrag,
    cellSize: Dp,
    glyphSize: TextUnit,
    art: PieceArt,
    isUpsideDown: Boolean,
) {
    val density = LocalDensity.current
    val size = cellSize * HELD_SCALE
    val offset =
        with(density) {
            val half = size.toPx() / 2
            val centre = heldPieceCentre(held.at, cellSize.toPx(), isUpsideDown)
            IntOffset((centre.x - half).roundToInt(), (centre.y - half).roundToInt())
        }
    Popup(
        alignment = Alignment.TopStart,
        offset = offset,
        properties = PopupProperties(focusable = false, clippingEnabled = false),
    ) {
        Box(
            modifier = Modifier.size(size).clearAndSetSemantics { this[SemanticsProperties.TestTag] = HELD_PIECE_TAG },
            contentAlignment = Alignment.Center,
        ) {
            PieceArtwork(
                piece = held.piece,
                art = art,
                glyphSize = glyphSize * HELD_SCALE,
                cellSize = size,
                isUpsideDown = isUpsideDown,
            )
        }
    }
}

@Composable
private fun SquareCell(
    square: BoardSquare,
    cellSize: Dp,
    glyphSize: TextUnit,
    style: ChessStyle,
    textures: SquareTextures?,
    edgeLabels: EdgeLabels,
    labelStyle: TextStyle,
    labels: TextMeasurer,
    feedback: SquareFeedback,
    isUpsideDown: Boolean,
    isLifted: Boolean,
    focusOrder: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The legal square under a held piece's drawn centre, outlined while it is held (`D113`, `D115`). */
    isDropTarget: Boolean = false,
    /** How far through its one pulse the check mark is, read as it draws; `null` when it is not pulsing. */
    pulse: (() -> Float)? = null,
    /** How far through its one glow a game-end king's square is, read as it draws; `null` when it is not glowing. */
    glow: (() -> Float)? = null,
) {
    Box(
        modifier =
            modifier
                .testTag(squareTag(square.square))
                .semantics(mergeDescendants = true) {
                    contentDescription = BoardRendering.descriptionOf(square)
                    // "selected" is said here alone, not also as a selected property, so it is
                    // announced once (`M23.3`).
                    feedback.description?.let { stateDescription = it }
                    traversalIndex = focusOrder.toFloat()
                    // For tests only: a custom key no screen reader reads.
                    if (!edgeLabels.isEmpty) this[EdgeLabelsKey] = edgeLabels
                    if (isDropTarget) this[DropTargetKey] = true
                }.drawBehind {
                    paintSquare(square, style.squares, textures)
                    style.squareBorder?.let { border -> insetBorder(border.color, size.minDimension * border.widthShare) }
                }.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .drawBehind {
                    // The coordinates first, so every highlight is drawn over them and the
                    // destination marks after them; none of those is ever hidden (`M22.11`).
                    coordinates(edgeLabels, labels, labelStyle)
                    feedback.highlights.forEach { highlight(it, style.marks) }
                    pulse?.invoke()?.takeIf { it > 0f }?.let { checkPulse(it, style.marks.check) }
                    glow?.invoke()?.takeIf { it > 0f }?.let { endGlow(it, style.marks.endGlow) }
                    if (isDropTarget) insetBorder(style.marks.selectedOutline, size.minDimension * DROP_TARGET_WIDTH)
                },
        contentAlignment = Alignment.Center,
    ) {
        square.piece?.takeUnless { isLifted }?.let { piece ->
            PieceArtwork(piece = piece, art = style.pieces, glyphSize = glyphSize, cellSize = cellSize, isUpsideDown = isUpsideDown)
        }

        // Drawn after the piece and the square treatments, so neither hides it: a dot marks an
        // empty destination, and a ring around the piece marks a capture.
        when (feedback.destination) {
            DestinationMark.MOVE ->
                Box(
                    modifier =
                        Modifier
                            .size(cellSize * DOT_SCALE)
                            .then(style.marks.destinationEdge?.let { Modifier.border(DESTINATION_EDGE, it, CircleShape) } ?: Modifier)
                            .background(style.marks.destination, CircleShape),
                )

            DestinationMark.CAPTURE ->
                Box(
                    modifier =
                        Modifier
                            .size(cellSize * CAPTURE_RING_SCALE)
                            .then(style.marks.destinationEdge?.let { Modifier.border(DESTINATION_EDGE, it, CircleShape) } ?: Modifier)
                            .border(cellSize * CAPTURE_RING_WIDTH, style.marks.destination, CircleShape),
                )

            null -> Unit
        }
    }
}

/**
 * One piece as [art] draws it, upside down for the player across a face-to-face board
 * (`D087`). A picture, like a glyph, is never read: its square names the piece (`M23.3`).
 */
@Composable
private fun PieceArtwork(
    piece: Piece,
    art: PieceArt,
    glyphSize: TextUnit,
    cellSize: Dp,
    isUpsideDown: Boolean,
) {
    when (art) {
        PieceArt.Glyphs -> PieceGlyph(piece, glyphSize, isUpsideDown)
        is PieceArt.Images -> PieceImage(piece, art, cellSize * IMAGE_SCALE, isUpsideDown)
    }
}

/**
 * One piece's picture, [size] square, kept out of the semantics tree like a glyph and turned
 * about its middle when upside down. The picture is lit and shadowed as it stands, so upside
 * down it is lit as the player across sees it.
 */
@Composable
fun PieceImage(
    piece: Piece,
    art: PieceArt.Images,
    size: Dp,
    isUpsideDown: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val small = with(LocalDensity.current) { size.toPx() } < SMALL_IMAGE_PIXELS
    Image(
        bitmap = ImageBitmap.imageResource(art.image(piece, small)),
        contentDescription = null,
        filterQuality = FilterQuality.High,
        modifier =
            modifier
                .size(size)
                .clearAndSetSemantics { this[SemanticsProperties.TestTag] = PIECE_GLYPH_TAG }
                .then(if (isUpsideDown) Modifier.graphicsLayer { rotationZ = UPSIDE_DOWN } else Modifier),
    )
}

/** The two square textures, decoded once for the board, or `null` for flat colours. */
private class SquareTextures(
    val light: ImageBitmap,
    val dark: ImageBitmap,
)

@Composable
private fun rememberSquareTextures(paint: SquarePaint): SquareTextures? {
    if (paint !is SquarePaint.Textured) return null
    val light = ImageBitmap.imageResource(paint.light)
    val dark = ImageBitmap.imageResource(paint.dark)
    return remember(light, dark) { SquareTextures(light, dark) }
}

/** A line [width] wide just inside this square's edge. */
private fun DrawScope.insetBorder(
    color: Color,
    width: Float,
) {
    drawRect(
        color = color,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        style = Stroke(width = width),
    )
}

/**
 * Fills one square: its flat colour, or a part of its stone's texture chosen by where the square
 * is on the board, so the stone does not visibly repeat from square to square.
 */
private fun DrawScope.paintSquare(
    square: BoardSquare,
    paint: SquarePaint,
    textures: SquareTextures?,
) {
    when (paint) {
        is SquarePaint.Plain -> drawRect(if (square.isLight) paint.light else paint.dark)
        is SquarePaint.Textured -> {
            val texture = textures?.let { if (square.isLight) it.light else it.dark }
            if (texture == null) {
                drawRect(if (square.isLight) paint.lightTone else paint.darkTone)
                return
            }
            val sample = minOf(TEXTURE_SAMPLE, texture.width, texture.height)
            val file = square.square.file
            val rank = square.square.rank
            drawImage(
                image = texture,
                srcOffset =
                    IntOffset(
                        (file * 53 + rank * 97) % (texture.width - sample + 1),
                        (rank * 61 + file * 29) % (texture.height - sample + 1),
                    ),
                srcSize = IntSize(sample, sample),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.High,
            )
        }
    }
}

/**
 * One piece's glyph, upside down for the player across a face-to-face board (`D087`).
 *
 * The glyph is a picture, not text to read: its square already names the piece in words
 * (`M23.3`), and the glyph is the same for both sides, so it is kept out of the semantics tree.
 */
@Composable
private fun PieceGlyph(
    piece: Piece,
    glyphSize: TextUnit,
    isUpsideDown: Boolean,
) {
    // Kept for every piece, not only upside-down ones: a capture can turn the same glyph
    // over without laying the text out again.
    var turnAbout by remember { mutableStateOf(TransformOrigin.Center) }
    Text(
        text = BoardRendering.glyphFor(piece.type).toString(),
        color = PieceStyle.fill(piece.side),
        fontSize = glyphSize,
        textAlign = TextAlign.Center,
        onTextLayout = { layout -> turnAbout = inkCentre(layout) },
        modifier =
            Modifier
                .clearAndSetSemantics { this[SemanticsProperties.TestTag] = PIECE_GLYPH_TAG }
                .then(
                    if (isUpsideDown) {
                        Modifier.graphicsLayer {
                            rotationZ = UPSIDE_DOWN
                            transformOrigin = turnAbout
                        }
                    } else {
                        Modifier
                    },
                ),
    )
}

/** The rank number in the top-left corner and the file letter in the bottom-right, never turned. */
private fun DrawScope.coordinates(
    edgeLabels: EdgeLabels,
    labels: TextMeasurer,
    style: TextStyle,
) {
    val inset = size.minDimension * LABEL_INSET
    edgeLabels.rank?.let { rank -> drawText(labels.measure(rank, style), topLeft = Offset(inset, inset)) }
    edgeLabels.file?.let { file ->
        val layout = labels.measure(file, style)
        drawText(layout, topLeft = Offset(size.width - layout.size.width - inset, size.height - layout.size.height - inset))
    }
}

/** The coordinates an edge square carries, exposed to tests and to nothing that speaks. */
val EdgeLabelsKey = SemanticsPropertyKey<EdgeLabels>("EdgeLabels")

/** For tests only: set on the square a held piece would drop on, while its outline is drawn (`D115`). */
val DropTargetKey = SemanticsPropertyKey<Boolean>("DropTarget")

/**
 * Draws one square treatment (`M21.17`). Each has a shape of its own, so they can be told
 * apart without their colours: corner triangles for the last move, a glow for a check, an
 * outline for the selected square.
 */
private fun DrawScope.highlight(
    highlight: SquareHighlight,
    marks: BoardMarks,
) {
    when (highlight) {
        SquareHighlight.LAST_MOVE -> {
            drawRect(marks.lastMoveFill)
            val corner = size.minDimension * LAST_MOVE_CORNER
            listOf(
                Offset(0f, 0f) to Offset(1f, 1f),
                Offset(size.width, 0f) to Offset(-1f, 1f),
                Offset(0f, size.height) to Offset(1f, -1f),
                Offset(size.width, size.height) to Offset(-1f, -1f),
            ).forEach { (at, inwards) ->
                val triangle =
                    ComposePath().apply {
                        moveTo(at.x, at.y)
                        lineTo(at.x + inwards.x * corner, at.y)
                        lineTo(at.x, at.y + inwards.y * corner)
                        close()
                    }
                drawPath(triangle, marks.lastMoveCorner)
            }
            // Where the board's decoration could swallow the fill, both squares also get an
            // inset border (`D108`).
            marks.lastMoveBorder?.let { insetBorder(it, size.minDimension * LAST_MOVE_BORDER) }
        }

        SquareHighlight.CHECK ->
            drawCircle(
                brush = Brush.radialGradient(listOf(marks.check, Color.Transparent), center = center, radius = size.minDimension / 2),
                radius = size.minDimension / 2,
            )

        SquareHighlight.SELECTED -> {
            drawRect(marks.selectedFill)
            val width = size.minDimension * SELECTED_OUTLINE_WIDTH
            drawRect(
                color = marks.selectedOutline,
                topLeft = Offset(width / 2, width / 2),
                size = Size(size.width - width, size.height - width),
                style = Stroke(width = width),
            )
        }
    }
}

/**
 * The point an upside-down glyph turns about: half-way across its text box, and level with
 * the middle of its drawn outline.
 *
 * A glyph's outline does not sit in the middle of its text box, so turning it about the box
 * put it up to 5% of a square higher or lower than the same glyph upright (measured on a
 * Pixel 7, `M21.8`). Turning it about the outline's middle leaves the outline at the height
 * an upright glyph's would have. Across, the outline was already within 1% of the middle.
 */
private fun inkCentre(layout: TextLayoutResult): TransformOrigin {
    val input = layout.layoutInput
    val text = input.text.text
    val height = layout.size.height
    if (text.isEmpty() || height == 0) return TransformOrigin.Center

    val paint = Paint()
    paint.textSize = with(input.density) { input.style.fontSize.toPx() }
    paint.typeface = Typeface.DEFAULT
    val outline = Path()
    paint.getTextPath(text, 0, text.length, 0f, 0f, outline)
    val ink = RectF()
    outline.computeBounds(ink, true)
    if (ink.isEmpty) return TransformOrigin.Center

    return TransformOrigin(0.5f, (layout.firstBaseline + ink.centerY()) / height)
}

/**
 * One piece a pawn may become, as a button showing that piece.
 *
 * The piece is drawn as large as the button allows and, like a piece on the board, in dp,
 * so it is recognisable at a glance and the font scale does not change it. Four of these
 * fit side by side in the narrowest two-pane panel (`D073`). The size is fixed rather than a
 * minimum because a Material button's own minimum is 58 dp, and four of those do not fit.
 */
@Composable
fun PromotionChoice(
    type: PieceType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The side promoting, whose piece a preset with pictures shows. */
    side: Side = Side.WHITE,
) {
    val glyphSize = with(LocalDensity.current) { PROMOTION_GLYPH.toSp() }
    val style = LocalChessStyle.current
    val art = style.pieces

    // Named for a screen reader, which would otherwise have only a chess glyph to read (`M21.17`).
    val name = BoardRendering.nameFor(type)
    Button(
        onClick = onClick,
        modifier = modifier.size(PROMOTION_BUTTON).semantics { contentDescription = name },
        contentPadding = PaddingValues(0.dp),
        colors = style.promotionButton?.let { ButtonDefaults.buttonColors(containerColor = it) } ?: ButtonDefaults.buttonColors(),
    ) {
        when (art) {
            PieceArt.Glyphs -> Text(text = BoardRendering.glyphFor(type).toString(), fontSize = glyphSize, lineHeight = glyphSize)
            is PieceArt.Images -> PieceImage(piece = Piece(side, type), art = art, size = PROMOTION_IMAGE)
        }
    }
}

/** A promotion button's side, and the piece drawn on it. */
private val PROMOTION_BUTTON = 52.dp
private val PROMOTION_GLYPH = 32.dp
private val PROMOTION_IMAGE = 44.dp

@Preview(showBackground = true)
@Composable
private fun ChessBoardPreview() {
    ChessGameTheme {
        ChessBoard(board = StandardPosition.BOARD, side = 384.dp)
    }
}

/** How long a piece takes to slide to its square, and the check pulse and end glow after it (`D112`). */
private const val SLIDE_MILLIS = 200
private const val PULSE_MILLIS = 450
private const val GLOW_MILLIS = 1000

/** The check mark swelling and settling once, over [progress] from 0 to 1. */
private fun DrawScope.checkPulse(
    progress: Float,
    colour: Color,
) {
    val swell = sin(PI.toFloat() * progress)
    drawCircle(
        brush =
            Brush.radialGradient(
                listOf(colour.copy(alpha = colour.alpha * swell), Color.Transparent),
                center = center,
                radius =
                    size.minDimension * 0.75f,
            ),
        radius = size.minDimension * 0.75f,
    )
}

/** A king's square glowing once at a game's end, over [progress] from 0 to 1. */
private fun DrawScope.endGlow(
    progress: Float,
    colour: Color,
) {
    val rise = sin(PI.toFloat() * progress)
    drawRect(colour.copy(alpha = colour.alpha * rise * 0.55f))
    drawCircle(
        brush =
            Brush.radialGradient(
                listOf(colour.copy(alpha = colour.alpha * rise), Color.Transparent),
                center = center,
                radius =
                    size.minDimension * 0.6f,
            ),
        radius = size.minDimension * 0.6f,
    )
}

/**
 * The pieces a motion moves, drawn above the squares: sliding ones between their squares, taken
 * ones fading out, restored ones fading in. Nothing here takes a touch or says anything.
 */
@Composable
private fun MotionLayer(
    motion: BoardMotion,
    /** How far the motion has run, from 0 to 1, read only as the layer lays out and draws. */
    progress: () -> Float,
    cellSize: Dp,
    glyphSize: TextUnit,
    art: PieceArt,
    orientation: Side,
    faceToFace: Boolean,
) {
    Box(modifier = Modifier.fillMaxSize().clearAndSetSemantics { this[SemanticsProperties.TestTag] = BOARD_MOTION_TAG }) {
        @Composable
        fun pieceAt(
            piece: Piece,
            from: Pair<Int, Int>,
            to: Pair<Int, Int>,
            alpha: (Float) -> Float,
        ) {
            Box(
                modifier =
                    Modifier
                        .offset {
                            val done = progress()
                            val cell = cellSize.toPx()
                            IntOffset(
                                ((from.second + (to.second - from.second) * done) * cell).roundToInt(),
                                ((from.first + (to.first - from.first) * done) * cell).roundToInt(),
                            )
                        }.size(cellSize)
                        .graphicsLayer { this.alpha = alpha(progress()) },
                contentAlignment = Alignment.Center,
            ) {
                PieceArtwork(piece, art, glyphSize, cellSize, BoardRendering.isUpsideDown(piece, orientation, faceToFace))
            }
        }
        motion.fadeOut.forEach { (square, piece) ->
            val at = drawnAt(square, orientation)
            pieceAt(piece, at, at) { done -> 1f - done }
        }
        motion.fadeIn.forEach { (square, piece) ->
            val at = drawnAt(square, orientation)
            pieceAt(piece, at, at) { done -> done }
        }
        motion.slides.forEach { slide ->
            pieceAt(slide.piece, drawnAt(slide.from, orientation), drawnAt(slide.to, orientation)) { 1f }
        }
    }
}

/** The centre of [square] on a board [boardSide] pixels wide, with [orientation] at the bottom. */
private fun centreOnBoard(
    square: Square,
    orientation: Side,
    boardSide: Float,
): Offset {
    val (row, column) = drawnAt(square, orientation)
    val cell = boardSide / Square.FILES
    return Offset((column + 0.5f) * cell, (row + 0.5f) * cell)
}

/** Where [square] is drawn, as (row, column) from the top left, with [orientation] at the bottom. */
private fun drawnAt(
    square: Square,
    orientation: Side,
): Pair<Int, Int> {
    val row = if (orientation == Side.WHITE) Square.RANKS - 1 - square.rank else square.rank
    val column = if (orientation == Side.WHITE) square.file else Square.FILES - 1 - square.file
    return row to column
}

/**
 * Whether the device's animations are on: with the animator duration scale at 0 every change
 * shows at once (`D112`).
 */
private fun animationsOn(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
