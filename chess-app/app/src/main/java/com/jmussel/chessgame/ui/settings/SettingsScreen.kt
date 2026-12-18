package com.jmussel.chessgame.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.ui.board.BoardRendering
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
 * Its two sections come in a fixed order, [SettingsSections.ALL]. Appearance offers the
 * themes (`M23.6`, `D108`): choosing one applies it at once, to this screen too, with no Save
 * or Apply. Feedback has the Sound and Haptics switches (`M23.7`, `D109`).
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
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = SettingsSections.TITLE,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )

        SettingsSections.ALL.forEach { section ->
            Text(
                text = section,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            when (section) {
                SettingsSections.APPEARANCE -> ThemeChooser(chosen = theme, onChoose = onChooseTheme)
                SettingsSections.FEEDBACK -> FeedbackSwitches(feedback, onTurnSound, onTurnHaptics)
            }
        }
    }
}

/**
 * The themes, in `D108`'s order: a two-column grid of thumbnails where the screen is roomy,
 * one column of cards on a narrow phone. One is chosen at a time, as with radio buttons.
 */
@Composable
private fun ThemeChooser(
    chosen: ThemePreset,
    onChoose: (ThemePreset) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val grid = maxWidth >= SettingsSections.GRID_WIDTH
        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (grid) {
                ThemePreset.AVAILABLE.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { preset ->
                            ThemeTile(preset, preset == chosen, onChoose, Modifier.weight(1f))
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                ThemePreset.AVAILABLE.forEach { preset -> ThemeCard(preset, preset == chosen, onChoose) }
            }
        }
    }
}

/** One theme on a narrow phone: its thumbnail beside its name. */
@Composable
private fun ThemeCard(
    preset: ThemePreset,
    selected: Boolean,
    onChoose: (ThemePreset) -> Unit,
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().themeOption(preset, selected, onChoose),
        border = optionBorder(selected),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            ThemeThumbnail(preset, Modifier.size(THUMBNAIL_IN_CARD))
            Text(text = preset.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

/** One theme on a roomy screen: its thumbnail above its name. */
@Composable
private fun ThemeTile(
    preset: ThemePreset,
    selected: Boolean,
    onChoose: (ThemePreset) -> Unit,
    modifier: Modifier,
) {
    OutlinedCard(
        modifier = modifier.themeOption(preset, selected, onChoose),
        border = optionBorder(selected),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeThumbnail(preset, Modifier.fillMaxWidth().height(THUMBNAIL_IN_TILE))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadioButton(selected = selected, onClick = null)
                Text(text = preset.title, style = MaterialTheme.typography.bodyLarge)
            }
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
 * squares and pieces whatever the app's theme is. A picture only: nothing in it is read aloud.
 */
@Composable
private fun ThemeThumbnail(
    preset: ThemePreset,
    modifier: Modifier,
) {
    val style = ChessStyle.of(preset)
    val textures =
        (style.squares as? SquarePaint.Textured)?.let {
            ImageBitmap.imageResource(it.light) to ImageBitmap.imageResource(it.dark)
        }
    BoxWithConstraints(modifier = modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val cell = minOf(maxWidth / THUMB_FILES, maxHeight / THUMB_RANKS)
        Box(modifier = Modifier.size(cell * THUMB_FILES, cell * THUMB_RANKS)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val side = size.width / THUMB_FILES
                for (rank in 0 until THUMB_RANKS) {
                    for (file in 0 until THUMB_FILES) {
                        val light = (rank + file) % 2 == 0
                        val at = Offset(file * side, rank * side)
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
                            .padding(start = cell * place.first, top = cell * place.second)
                            .size(cell),
                    contentAlignment = Alignment.Center,
                ) { ThumbnailPiece(piece, style.pieces, cell) }
            }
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
        PieceArt.Glyphs ->
            Text(
                text = BoardRendering.glyphFor(piece.type).toString(),
                color = PieceStyle.fill(piece.side),
                fontSize = with(LocalDensity.current) { (cell * THUMB_GLYPH).toSp() },
                modifier = Modifier.width(cell),
                textAlign = TextAlign.Center,
            )
        is PieceArt.Images -> PieceImage(piece = piece, art = art, size = cell)
    }
}

private const val THUMB_FILES = 4
private const val THUMB_RANKS = 2
private const val THUMB_SAMPLE = 160

/** How much of a thumbnail square a Classic glyph fills, as on the board. */
private const val THUMB_GLYPH = 0.72f
private val THUMBNAIL_IN_CARD = 96.dp

/** A grid tile's thumbnail height: enough to see the pieces, short enough that a landscape screen keeps room below. */
private val THUMBNAIL_IN_TILE = 112.dp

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

    /** From this width the themes are a two-column grid of thumbnails; below it, a list of cards. */
    val GRID_WIDTH: Dp = 560.dp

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
