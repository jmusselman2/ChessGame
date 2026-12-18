package com.jmussel.chessgame.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * The app's shell in the current theme: the preset's backdrop edge to edge, the scaffold that
 * keeps content clear of the system bars, and the frame behind [content].
 *
 * Classic's scaffold has its own background, as it always had. A preset's is transparent so its
 * backdrop shows through, and it still gives text the scheme's `onBackground`: a transparent
 * container has no content colour of its own, and text would otherwise fall back to black.
 */
@Composable
fun ThemedShell(content: @Composable () -> Unit) {
    val plain = LocalChessStyle.current.backdrop == null
    ThemeBackground {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (plain) MaterialTheme.colorScheme.background else Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) { innerPadding ->
            ThemeFrameLayer(modifier = Modifier.padding(innerPadding), content = content)
        }
    }
}

/** The test tag on a preset's frame, which nothing reads aloud. */
const val THEME_FRAME_TAG = "themeFrame"

/**
 * A preset's backdrop behind everything, edge to edge, such as Marble & Basalt's cream marble.
 * Classic has none, so its screens look as they always have.
 */
@Composable
fun ThemeBackground(content: @Composable BoxScope.() -> Unit) {
    val backdrop = LocalChessStyle.current.backdrop
    Box(modifier = Modifier.fillMaxSize()) {
        if (backdrop != null) {
            val texture = ImageBitmap.imageResource(backdrop)
            val brush = remember(texture) { ShaderBrush(ImageShader(texture, TileMode.Repeated, TileMode.Repeated)) }
            Canvas(modifier = Modifier.fillMaxSize().clearAndSetSemantics { }) { drawRect(brush) }
        }
        content()
    }
}

/**
 * The parts of the screen the frame must stay out of: things drawn into the side margins, such
 * as a board that uses the whole width on a narrow phone, and its captured-piece rows (`D108`).
 */
class FrameKeepOuts {
    internal val areas = mutableStateMapOf<Any, Rect>()
}

/** Where content reports what the frame must not draw behind, when a frame is drawn at all. */
val LocalFrameKeepOuts = staticCompositionLocalOf<FrameKeepOuts?> { null }

/**
 * Keeps the frame from being drawn behind this element where it reaches into the margins. It
 * changes nothing about the element's size or place, and does nothing where there is no frame.
 */
fun Modifier.frameKeepOut(): Modifier =
    composed {
        val keepOuts = LocalFrameKeepOuts.current ?: return@composed this
        val key = remember { Any() }
        DisposableEffect(keepOuts, key) { onDispose { keepOuts.areas.remove(key) } }
        onGloballyPositioned { keepOuts.areas[key] = it.boundsInRoot() }
    }

/**
 * [content] with the preset's frame drawn behind it, in the 16 dp side margins (`D108`, amended
 * 2026-12-17): never over or under anything that reaches into them, never touchable, never read
 * aloud. Where there is little room, in landscape or at large text, it drops its ornaments.
 */
@Composable
fun ThemeFrameLayer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val frame = LocalChessStyle.current.frame
    if (frame == null) {
        Box(modifier = modifier) { content() }
        return
    }

    val keepOuts = remember { FrameKeepOuts() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val fontScale = LocalDensity.current.fontScale
    Box(modifier = modifier) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag(THEME_FRAME_TAG)
                    .clearAndSetSemantics { }
                    .onGloballyPositioned { origin = it.positionInRoot() },
        ) {
            val blocked = keepOuts.areas.values.map { it.translate(-origin) }
            val roomy = size.height > size.width && fontScale <= LARGE_TEXT
            frameStrips(frame, blocked, roomy)
        }
        CompositionLocalProvider(LocalFrameKeepOuts provides keepOuts) { content() }
    }
}

private const val LARGE_TEXT = 1.3f

/**
 * [frame]'s strip in each side margin, broken wherever [blocked] reaches into it. Its
 * ornaments go only at the foot of the screen, and only when [roomy].
 */
private fun DrawScope.frameStrips(
    frame: ThemeFrame,
    blocked: List<Rect>,
    roomy: Boolean,
) {
    val shaft = 7.dp.toPx()
    val inset = 4.dp.toPx()
    listOf(inset, size.width - inset - shaft).forEach { left ->
        val reach = Rect(left - 4.dp.toPx(), 0f, left + shaft + 4.dp.toPx(), size.height)
        segments(size.height, blocked.filter { it.overlaps(reach) }.map { it.top to it.bottom }).forEach { (top, bottom) ->
            if (bottom - top < MIN_SEGMENT.dp.toPx()) return@forEach
            val ornaments = roomy && bottom >= size.height - 1f
            when (frame) {
                ThemeFrame.MARBLE_COLUMNS -> column(left, shaft, top, bottom, ornaments)
            }
        }
    }
}

private const val MIN_SEGMENT = 36

/** The stretches of 0..[height] that none of [blocked] covers, with a little clearance. */
private fun DrawScope.segments(
    height: Float,
    blocked: List<Pair<Float, Float>>,
): List<Pair<Float, Float>> {
    val gap = 6.dp.toPx()
    val result = mutableListOf<Pair<Float, Float>>()
    var top = 0f
    blocked.sortedBy { it.first }.forEach { (blockTop, blockBottom) ->
        if (blockTop - gap > top) result += top to blockTop - gap
        top = maxOf(top, blockBottom + gap)
    }
    if (top < height) result += top to height
    return result
}

private val GoldShaft =
    listOf(MarbleBasaltColors.GoldDark, MarbleBasaltColors.GoldLight, MarbleBasaltColors.Gold, MarbleBasaltColors.GoldDark)

/** One column from [top] to [bottom]: a fluted shaft, a capital, a base, and laurel when [withLaurel]. */
private fun DrawScope.column(
    left: Float,
    width: Float,
    top: Float,
    bottom: Float,
    withLaurel: Boolean,
) {
    val capital = 9.dp.toPx()
    val wide = 4.dp.toPx()
    drawRect(
        brush = Brush.horizontalGradient(GoldShaft, startX = left, endX = left + width),
        topLeft = Offset(left, top + capital),
        size = Size(width, bottom - top - 2 * capital),
    )
    // Fluting, and the polish down the lit side.
    val flute = MarbleBasaltColors.GoldDark.copy(alpha = 0.6f)
    listOf(0.3f, 0.7f).forEach { at ->
        drawLine(flute, Offset(left + width * at, top + capital), Offset(left + width * at, bottom - capital), strokeWidth = 0.7.dp.toPx())
    }
    drawLine(
        Color.White.copy(alpha = 0.45f),
        Offset(left + width * 0.18f, top + capital),
        Offset(left + width * 0.18f, bottom - capital),
        strokeWidth = 0.8.dp.toPx(),
    )
    // A capital and a base: a moulded block, the capital with a volute either side.
    listOf(top to top + capital, bottom - capital to bottom).forEachIndexed { index, (blockTop, blockBottom) ->
        drawRoundRect(
            brush =
                Brush.verticalGradient(
                    listOf(MarbleBasaltColors.GoldLight, MarbleBasaltColors.Gold, MarbleBasaltColors.GoldDark),
                    blockTop,
                    blockBottom,
                ),
            topLeft = Offset(left - wide / 2, blockTop),
            size = Size(width + wide, blockBottom - blockTop),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
        )
        drawLine(
            MarbleBasaltColors.GoldDark,
            Offset(left - wide / 2, (blockTop + blockBottom) / 2),
            Offset(left + width + wide / 2, (blockTop + blockBottom) / 2),
            strokeWidth = 0.7.dp.toPx(),
        )
        if (index == 0) {
            val radius = 1.6.dp.toPx()
            listOf(left - wide / 2 + radius, left + width + wide / 2 - radius).forEach { x ->
                drawCircle(MarbleBasaltColors.GoldLight, radius, Offset(x, blockBottom - radius))
                drawCircle(MarbleBasaltColors.GoldDark, radius * 0.45f, Offset(x, blockBottom - radius))
            }
        }
    }
    if (withLaurel) laurel(left + width / 2, bottom - capital)
}

private val Leaf = Color(0xFF5E7A44)
private val LeafLight = Color(0xFF8DA66A)

/** A few olive leaves climbing the foot of a column, inside its margin. */
private fun DrawScope.laurel(
    centre: Float,
    foot: Float,
) {
    // Kept within 12 dp of the screen's edge, clear of text that starts at 16 dp.
    val leaf = Size(6.dp.toPx(), 2.6.dp.toPx())
    repeat(LAUREL_LEAVES) { index ->
        val y = foot - (index + 1) * 9.dp.toPx()
        val side = if (index % 2 == 0) -1f else 1f
        val at = Offset(centre + side * 2.6.dp.toPx(), y)
        rotate(degrees = side * -35f, pivot = at) {
            drawOval(
                brush = Brush.verticalGradient(listOf(LeafLight, Leaf), at.y - leaf.height / 2, at.y + leaf.height / 2),
                topLeft = Offset(at.x - leaf.width / 2, at.y - leaf.height / 2),
                size = leaf,
            )
        }
    }
}

private const val LAUREL_LEAVES = 5
