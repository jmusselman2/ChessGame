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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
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
                // No preset has a frame yet. Each one that does draws its strip here.
                else -> Unit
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
