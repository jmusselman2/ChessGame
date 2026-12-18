package com.jmussel.chessgame.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.ui.board.BoardRendering
import com.jmussel.chessgame.ui.board.CapturedPieces
import com.jmussel.chessgame.ui.board.CapturedPiecesRow
import com.jmussel.chessgame.ui.board.ChessBoard
import com.jmussel.chessgame.ui.board.PieceImage
import com.jmussel.chessgame.ui.board.PieceStyle
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.ChessStyle
import com.jmussel.chessgame.ui.theme.PieceArt
import com.jmussel.chessgame.ui.theme.SquarePaint
import com.jmussel.chessgame.ui.theme.ThemePreset
import kotlin.math.roundToInt

/**
 * This device's own choices (`M23.5`, `D109`).
 *
 * Everything here belongs to the installation, not the account or a game, so the screen
 * needs no server and works while startup is still waiting or has failed. It offers no
 * username editing: that waits for real authentication (`D098`).
 *
 * Its two sections come in a fixed order, [SettingsSections.ALL]. Appearance shows a sample
 * game in the chosen theme (`M23.22`, `D116`) and offers the themes (`M23.6`, `D108`): choosing
 * one applies it at once, to this screen and its preview, with no Save or Apply. Feedback has
 * the Sound and Haptics switches (`M23.7`, `D109`).
 *
 * [SettingsLayout] decides from the window whether the preview is pinned above the options,
 * scrolls with them, or sits in a pane of its own beside them.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    theme: ThemePreset = ThemePreset.DEFAULT,
    onChooseTheme: (ThemePreset) -> Unit = {},
    feedback: FeedbackChoices = FeedbackChoices(),
    onTurnSound: (Boolean) -> Unit = {},
    onTurnHaptics: (Boolean) -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // What is given here is what the Back row above leaves of the window.
        val layout = SettingsLayout.forWindow(maxWidth, maxHeight + SettingsLayout.BACK_ROW, LocalDensity.current.fontScale)
        val headings: @Composable () -> Unit = {
            Heading(SettingsSections.TITLE, MaterialTheme.typography.titleSmall)
            Heading(SettingsSections.APPEARANCE, MaterialTheme.typography.titleMedium)
        }
        val preview: @Composable () -> Unit = { ThemePreview(theme, layout.boardSide) }
        val settings: @Composable () -> Unit = {
            ThemeChooser(theme, onChooseTheme, layout.columns, layout.thumbnailSquare)
            Heading(SettingsSections.FEEDBACK, MaterialTheme.typography.titleMedium)
            FeedbackSwitches(feedback, onTurnSound, onTurnHaptics)
        }
        val spaced = Arrangement.spacedBy(SettingsLayout.SPACING)
        val padding = SettingsLayout.PADDING

        when (layout.arrangement) {
            SettingsArrangement.PINNED ->
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = padding, end = padding, top = padding),
                        verticalArrangement = spaced,
                    ) {
                        headings()
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { preview() }
                    }
                    Spacer(modifier = Modifier.height(SettingsLayout.SPACING))
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag(SettingsSections.SCROLLING_TAG)
                                .verticalScroll(rememberScrollState())
                                .padding(start = padding, end = padding, top = SettingsLayout.SPACING, bottom = padding),
                        verticalArrangement = spaced,
                    ) { settings() }
                }

            SettingsArrangement.PAGE ->
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
                    verticalArrangement = spaced,
                ) {
                    headings()
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { preview() }
                    settings()
                }

            SettingsArrangement.TWO_PANES ->
                Row(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    horizontalArrangement = Arrangement.spacedBy(padding),
                ) {
                    preview()
                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag(SettingsSections.SCROLLING_TAG)
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = spaced,
                    ) {
                        headings()
                        settings()
                    }
                }
        }
    }
}

@Composable
private fun Heading(
    text: String,
    style: TextStyle,
) {
    Text(text = text, modifier = Modifier.semantics { heading() }, style = style)
}

/**
 * The sample game in the app's current theme, drawn by the game's own board and captured rows
 * ([ThemePreviewSample]).
 *
 * A picture, not a board (`D116`): it takes no tap or drag, runs no animation, and a screen
 * reader hears one description naming [theme] instead of its squares and rows.
 */
@Composable
private fun ThemePreview(
    theme: ThemePreset,
    side: Dp,
) {
    Column(
        modifier =
            Modifier
                .testTag(SettingsSections.PREVIEW_TAG)
                .clearAndSetSemantics { contentDescription = SettingsSections.previewDescription(theme) }
                .width(side),
        verticalArrangement = Arrangement.spacedBy(CapturedPieces.ROW_GAP),
    ) {
        CapturedPiecesRow(row = ThemePreviewSample.captures.top, modifier = Modifier.fillMaxWidth())
        ChessBoard(
            board = ThemePreviewSample.game.state.board,
            side = side,
            selectedSquare = ThemePreviewSample.selected,
            legalDestinations = ThemePreviewSample.destinations,
            lastMove = ThemePreviewSample.lastMove,
            checkedKing = ThemePreviewSample.checkedKing,
            onSquareClick = null,
        )
        CapturedPiecesRow(row = ThemePreviewSample.captures.bottom, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * The themes, in `D108`'s order, row by row in [columns]. One is chosen at a time, as with
 * radio buttons.
 */
@Composable
private fun ThemeChooser(
    chosen: ThemePreset,
    onChoose: (ThemePreset) -> Unit,
    columns: Int,
    square: Dp,
) {
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(SettingsLayout.OPTION_GAP),
    ) {
        ThemePreset.AVAILABLE.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(SettingsLayout.OPTION_GAP)) {
                row.forEach { preset ->
                    ThemeOption(preset, preset == chosen, onChoose, square, Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** One theme: its picture and then its name, on one line. The chosen one is outlined and tinted. */
@Composable
private fun ThemeOption(
    preset: ThemePreset,
    selected: Boolean,
    onChoose: (ThemePreset) -> Unit,
    square: Dp,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        modifier = modifier.themeOption(preset, selected, onChoose),
        shape = RoundedCornerShape(12.dp),
        colors =
            CardDefaults.outlinedCardColors(
                containerColor =
                    if (selected) colors.primary.copy(alpha = CHOSEN_TINT).compositeOver(colors.surface) else colors.surface,
            ),
        border = optionBorder(selected),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SettingsLayout.OPTION_MIN_HEIGHT)
                    .padding(horizontal = 10.dp, vertical = SettingsLayout.OPTION_VERTICAL_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemeThumbnail(preset, square)
            Text(
                text = preset.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** A theme option is one radio choice, named by its title and nothing else. */
private fun Modifier.themeOption(
    preset: ThemePreset,
    selected: Boolean,
    onChoose: (ThemePreset) -> Unit,
): Modifier =
    testTag(SettingsSections.themeTag(preset))
        .selectable(selected = selected, role = Role.RadioButton, onClick = { onChoose(preset) })

@Composable
private fun optionBorder(selected: Boolean): BorderStroke =
    if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

/**
 * A corner of [preset]'s board with a piece of each side on it, drawn in that preset's own
 * squares and pieces whatever the app's theme is: four squares by two, seen through a window
 * three squares wide, so half a square is trimmed from each side and both pieces stay whole.
 * A picture only: nothing in it is read aloud.
 */
@Composable
private fun ThemeThumbnail(
    preset: ThemePreset,
    cell: Dp,
) {
    val style = ChessStyle.of(preset)
    val textures =
        (style.squares as? SquarePaint.Textured)?.let {
            ImageBitmap.imageResource(it.light) to ImageBitmap.imageResource(it.dark)
        }
    Box(
        modifier =
            Modifier
                .testTag(SettingsSections.pictureTag(preset))
                .clearAndSetSemantics { }
                .size(cell * THUMB_WINDOW, cell * THUMB_RANKS)
                .clipToBounds(),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.width / THUMB_WINDOW
            for (rank in 0 until THUMB_RANKS) {
                for (file in 0 until THUMB_FILES) {
                    val light = (rank + file) % 2 == 0
                    val at = Offset((file - THUMB_TRIM) * side, rank * side)
                    val squareSize = Size(side, side)
                    when (val paint = style.squares) {
                        is SquarePaint.Plain -> drawRect(if (light) paint.light else paint.dark, at, squareSize)
                        is SquarePaint.Textured -> {
                            val texture = textures?.let { if (light) it.first else it.second }
                            if (texture == null) {
                                drawRect(if (light) paint.lightTone else paint.darkTone, at, squareSize)
                            } else {
                                val sample = minOf(THUMB_SAMPLE, texture.width, texture.height)
                                drawImage(
                                    image = texture,
                                    srcOffset =
                                        IntOffset(
                                            (file * 71) % (texture.width - sample + 1),
                                            (rank * 83) % (texture.height - sample + 1),
                                        ),
                                    srcSize = IntSize(sample, sample),
                                    dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
                                    dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                                    filterQuality = FilterQuality.High,
                                )
                            }
                        }
                    }
                }
            }
        }
        THUMB_PIECES.forEach { (place, piece) ->
            Box(
                modifier =
                    Modifier
                        .padding(start = cell * (place.first - THUMB_TRIM), top = cell * place.second)
                        .size(cell),
                contentAlignment = Alignment.Center,
            ) { ThumbnailPiece(piece, style.pieces, cell) }
        }
    }
}

@Composable
private fun ThumbnailPiece(
    piece: Piece,
    art: PieceArt,
    cell: Dp,
) {
    when (art) {
        PieceArt.Glyphs -> {
            val fontSize = with(LocalDensity.current) { (cell * THUMB_GLYPH).toSp() }
            Text(
                text = BoardRendering.glyphFor(piece.type).toString(),
                color = PieceStyle.fill(piece.side),
                fontSize = fontSize,
                lineHeight = fontSize,
                modifier = Modifier.width(cell),
                textAlign = TextAlign.Center,
            )
        }
        is PieceArt.Images -> PieceImage(piece = piece, art = art, size = cell)
    }
}

private const val THUMB_FILES = 4
private const val THUMB_RANKS = 2
private const val THUMB_SAMPLE = 160

/** The width of the picture's window in squares, and what it trims from each side. */
private const val THUMB_WINDOW = 3
private const val THUMB_TRIM = 0.5f

/** How strong the `primary` tint over the chosen option is. */
private const val CHOSEN_TINT = 0.16f

/** How much of a thumbnail square a Classic glyph fills, as on the board. */
private const val THUMB_GLYPH = 0.72f

/** Where the thumbnail's pieces stand, by (file, rank) from its top-left corner. */
private val THUMB_PIECES =
    listOf(
        (1 to 0) to Piece(Side.BLACK, PieceType.QUEEN),
        (2 to 0) to Piece(Side.BLACK, PieceType.KNIGHT),
        (1 to 1) to Piece(Side.WHITE, PieceType.KING),
        (2 to 1) to Piece(Side.WHITE, PieceType.BISHOP),
    )

/** The Sound and Haptics switches as Settings shows them (`M23.7`). */
data class FeedbackChoices(
    val sound: Boolean = true,
    val haptics: Boolean = true,
    /** Without a vibrator, Haptics is shown disabled with a short explanation. */
    val canVibrate: Boolean = true,
)

/** Two separate switches, Sound and Haptics, each a whole row to tap. */
@Composable
private fun FeedbackSwitches(
    choices: FeedbackChoices,
    onTurnSound: (Boolean) -> Unit,
    onTurnHaptics: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SwitchRow(SettingsSections.SOUND, null, choices.sound, enabled = true, onTurn = onTurnSound)
        SwitchRow(
            SettingsSections.HAPTICS,
            SettingsSections.NO_VIBRATOR.takeUnless { choices.canVibrate },
            choices.haptics && choices.canVibrate,
            enabled = choices.canVibrate,
            onTurn = onTurnHaptics,
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    explanation: String?,
    checked: Boolean,
    enabled: Boolean,
    onTurn: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(SettingsSections.switchTag(label))
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onTurn)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            explanation?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** What Settings is called and the sections it has, in order, decided without a screen. */
object SettingsSections {
    const val TITLE = "Settings"
    const val APPEARANCE = "Appearance"
    const val FEEDBACK = "Feedback"

    /** The sections, top to bottom (`D109`). */
    val ALL: List<String> = listOf(APPEARANCE, FEEDBACK)

    const val SOUND = "Sound"
    const val HAPTICS = "Haptics"
    const val NO_VIBRATOR = "This device cannot vibrate."

    /** The test tag on the switch row called [label]. */
    fun switchTag(label: String): String = "switch-$label"

    /** The test tag on the sample game. */
    const val PREVIEW_TAG = "themePreview"

    /** The test tag on the part of Settings that scrolls while the preview stays put. */
    const val SCROLLING_TAG = "settingsScrolling"

    /** What a screen reader says for the whole sample game. */
    fun previewDescription(preset: ThemePreset): String = "Sample game in ${preset.title}"

    /** The test tag on [preset]'s picture inside its option. */
    fun pictureTag(preset: ThemePreset): String = "themePicture-${preset.id}"

    /** The test tag on [preset]'s option. */
    fun themeTag(preset: ThemePreset): String = "theme-${preset.id}"
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ChessGameTheme {
        SettingsScreen()
    }
}
