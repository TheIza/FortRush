package org.TheIza.fortrush.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.TheIza.fortrush.R
import kotlin.math.roundToInt

// Rows where the inner sides of panel_dialogo are straight.
private const val PANEL_TOP_END = 292
private const val PANEL_BOTTOM_START = 730

@Composable
internal fun FortRushDialogPanel(
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val frame = ImageBitmap.imageResource(R.drawable.panel_dialogo)
    BoxWithConstraints(modifier.widthIn(max = 480.dp).fillMaxWidth().panelArtwork(frame)) {
        val topInset = maxWidth * (PANEL_TOP_END.toFloat() / frame.width)
        val bottomInset = maxWidth * ((frame.height - PANEL_BOTTOM_START).toFloat() / frame.width)
        val bodyHeight = maxWidth * ((PANEL_BOTTOM_START - PANEL_TOP_END).toFloat() / frame.width)

        ProvideTextStyle(LocalTextStyle.current.copy(textAlign = TextAlign.Center)) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = maxWidth * 0.09f, end = maxWidth * 0.09f, top = topInset, bottom = bottomInset)
                    .heightIn(min = bodyHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
                content = content
            )
        }
    }
}

private fun Modifier.panelArtwork(frame: ImageBitmap): Modifier = drawWithCache {
    val width = size.width.roundToInt()
    val height = size.height.roundToInt()
    if (width <= 0 || height <= 0) return@drawWithCache onDrawBehind {}
    val bottomSourceHeight = frame.height - PANEL_BOTTOM_START
    val scale = width.toFloat() / frame.width
    val capScale = minOf(scale, height.toFloat() / (PANEL_TOP_END + bottomSourceHeight))
    val topHeight = (PANEL_TOP_END * capScale).roundToInt().coerceAtMost(height)
    val bottomHeight = (bottomSourceHeight * capScale).roundToInt().coerceAtMost(height - topHeight)
    val bodyHeight = height - topHeight - bottomHeight
    val topScale = topHeight.toFloat() / PANEL_TOP_END

    // Mask the stray white pixels above the left edge of the shield.
    val glare = Path().apply {
        moveTo(610 * scale, 0f)
        lineTo(899 * scale, 0f)
        lineTo(884 * scale, 5 * topScale)
        lineTo(828 * scale, 25 * topScale)
        lineTo(784 * scale, 40 * topScale)
        lineTo(757 * scale, 47 * topScale)
        lineTo(748 * scale, 57 * topScale)
        lineTo(712 * scale, 62 * topScale)
        lineTo(652 * scale, 69 * topScale)
        lineTo(610 * scale, 78 * topScale)
        close()
    }
    onDrawBehind {
        if (topHeight > 0) {
            clipPath(glare, ClipOp.Difference) {
                drawImage(frame, srcSize = IntSize(frame.width, PANEL_TOP_END), dstSize = IntSize(width, topHeight))
            }
        }
        if (bodyHeight > 0) {
            drawImage(
                frame, srcOffset = IntOffset(0, PANEL_TOP_END),
                srcSize = IntSize(frame.width, PANEL_BOTTOM_START - PANEL_TOP_END),
                dstOffset = IntOffset(0, topHeight), dstSize = IntSize(width, bodyHeight)
            )
        }
        if (bottomHeight > 0) {
            drawImage(
                frame, srcOffset = IntOffset(0, PANEL_BOTTOM_START),
                srcSize = IntSize(frame.width, bottomSourceHeight),
                dstOffset = IntOffset(0, topHeight + bodyHeight), dstSize = IntSize(width, bottomHeight)
            )
        }
    }
}
