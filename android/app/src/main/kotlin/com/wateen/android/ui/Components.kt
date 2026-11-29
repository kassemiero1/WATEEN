package com.wateen.android.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.Digits

/** Text that follows the digit choice (123 / ١٢٣). */
@Composable
fun WText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = W.colors.textPrimary,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    style: TextStyle = TextStyle.Default,
    lineHeight: TextUnit = TextUnit.Unspecified,
    /** False for identifiers (band name, serial), which keep the digits they have. */
    convertDigits: Boolean = true,
) {
    Text(
        if (convertDigits) Digits.display(text, LocalArabicDigits.current) else text,
        modifier = modifier, color = color, fontSize = size, fontWeight = weight, style = style, lineHeight = lineHeight,
    )
}

/**
 * The approved Waw mark (Arabic و in one stroke) in the AI gradient. It is
 * drawn in absolute coordinates, so it never mirrors in right-to-left layouts.
 * [spin] turns it into the AI loading spinner.
 */
@Composable
fun WateenMark(size: Dp, modifier: Modifier = Modifier, spin: Boolean = false) {
    // The spinner's endless animation only exists while it spins, so a still
    // mark never keeps the UI busy.
    if (spin) {
        val turn by rememberInfiniteTransition(label = "waw").animateFloat(
            0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "spin",
        )
        MarkCanvas(size, modifier, turn)
    } else {
        MarkCanvas(size, modifier, 0f)
    }
}

@Composable
private fun MarkCanvas(size: Dp, modifier: Modifier, angle: Float) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 100f
        val brush = Brush.linearGradient(CategoryGradient.ai, start = Offset.Zero, end = Offset(this.size.width, this.size.height))
        rotate(angle) {
            val stroke = Stroke(width = 9 * s, cap = StrokeCap.Round)
            drawCircle(brush, radius = 14 * s, center = Offset(57 * s, 38 * s), style = Stroke(9 * s))
            val tail = Path().apply {
                moveTo(71 * s, 38 * s)
                cubicTo(71 * s, 66 * s, 55 * s, 82 * s, 29 * s, 84 * s)
            }
            drawPath(tail, brush, style = stroke)
        }
    }
}

/** A grouped surface card. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(W.colors.surface).padding(16.dp),
        content = content,
    )
}

/** Soft atmospheric glow behind the top summary (one per screen). */
@Composable
fun AtmosphereGlow(modifier: Modifier = Modifier, colors: List<Color> = TodayGlow) {
    val strength = if (W.colors.dark) 0.30f else 0.16f
    Canvas(modifier) {
        val spots = listOf(Offset(0.25f, 0.45f), Offset(0.78f, 0.35f), Offset(0.55f, 0.75f))
        colors.take(3).forEachIndexed { i, color ->
            val center = Offset(spots[i].x * size.width, spots[i].y * size.height)
            val r = size.width * 0.45f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), Color.Transparent), center, r), r, center)
        }
    }
}
