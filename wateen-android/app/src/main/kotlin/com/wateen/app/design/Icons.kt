package com.wateen.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Apple's symbols may only be used on Apple devices, so Android draws its own in the same shapes, on a 24-unit box.

enum class Icon(val line: String = "", val fill: String = "", val mirrors: Boolean = false) {
    FORWARD("M13.5 3.5 L22 12 L13.5 20.5", mirrors = true),
    BACK("M10.5 3.5 L2 12 L10.5 20.5", mirrors = true),
    PLUS("M12 4 V20 M4 12 H20"),
    CHECK("M4.5 12.5 L10 18.5 L19.5 5.5"),
    ALERT("M12 4 V14 M12 19.4 V19.6"),
    EXPAND("M14.5 4 H20 V9.5 M20 4 L13.6 10.4 M9.5 20 H4 V14.5 M4 20 L10.4 13.6"),
    CLOSE("M5 5 L19 19 M19 5 L5 19"),
    INFO("M12 7.4 V7.6 M12 11 V17.5"),
    PENCIL("M4 20 L5.2 15 L16.6 3.6 Q18 2.4 19.4 3.6 L20.4 4.6 Q21.6 6 20.4 7.4 L9 18.8 Z M14.6 5.6 L18.4 9.4"),
    CLOUD_CHECK("M6.6 18.8 A4.8 4.8 0 0 1 5.9 9.3 A6.2 6.2 0 0 1 17.8 8.6 A5.1 5.1 0 0 1 17.6 18.8 Z M8.8 13.6 L11.2 16 L15.4 11.2"),
    CLOUD_OFF("M6.6 18.8 A4.8 4.8 0 0 1 5.9 9.3 A6.2 6.2 0 0 1 17.8 8.6 A5.1 5.1 0 0 1 17.6 18.8 Z M4 3.5 L20.5 21"),
    WAVES("M8.4 8.4 A5 5 0 0 0 8.4 15.6 M15.6 8.4 A5 5 0 0 1 15.6 15.6 M5.4 5.4 A9.3 9.3 0 0 0 5.4 18.6 M18.6 5.4 A9.3 9.3 0 0 1 18.6 18.6", "M12 10 A2 2 0 1 1 11.99 10 Z"),
    WAVES_RIGHT("M10 7.6 A6 6 0 0 1 10 16.4 M13.4 4.6 A10.4 10.4 0 0 1 13.4 19.4", "M6 9.8 A2.2 2.2 0 1 1 5.99 9.8 Z", mirrors = true),
    SYNC("M4 10.6 A8.2 8.2 0 0 1 18.8 7.4 M20 13.4 A8.2 8.2 0 0 1 5.2 16.6 M19.4 3.4 V7.8 H15 M4.6 20.6 V16.2 H9"),
    WATCH("M7.4 6 H16.6 Q18.4 6 18.4 7.8 V16.2 Q18.4 18 16.6 18 H7.4 Q5.6 18 5.6 16.2 V7.8 Q5.6 6 7.4 6 Z M8 5.6 L8.8 2.4 H15.2 L16 5.6 M8 18.4 L8.8 21.6 H15.2 L16 18.4"),
    MINUS_CIRCLE("M12 3 A9 9 0 1 1 11.99 3 Z M8 12 H16"),
    TRASH("M4 6.4 H20 M9 6.2 V4.4 Q9 3.2 10.2 3.2 H13.8 Q15 3.2 15 4.4 V6.2 M6 6.6 L6.9 19.2 Q7 20.8 8.6 20.8 H15.4 Q17 20.8 17.1 19.2 L18 6.6 M10 10.4 V17 M14 10.4 V17"),
    WARNING(fill = "M10.3 3.6 Q12 1.6 13.7 3.6 L22.4 18.6 Q23.4 21.4 20.6 21.6 H3.4 Q.6 21.4 1.6 18.6 Z"),
    HEART(fill = "M12 21 C6 16.6 2 13 2 8.6 C2 5.4 4.4 3.2 7.2 3.2 C9.2 3.2 11 4.2 12 6 C13 4.2 14.8 3.2 16.8 3.2 C19.6 3.2 22 5.4 22 8.6 C22 13 18 16.6 12 21 Z"),
    DOCUMENT("M6.8 2.8 H13.4 L18.8 8.2 V19.4 Q18.8 21.2 17 21.2 H7 Q5.2 21.2 5.2 19.4 V4.6 Q5.2 2.8 6.8 2.8 Z M13.2 3 V8.4 H18.6"),
    SUN("M12 7.6 A4.4 4.4 0 1 1 11.99 7.6 Z M12 1.8 V4 M12 20 V22.2 M1.8 12 H4 M20 12 H22.2 M4.8 4.8 L6.3 6.3 M17.7 17.7 L19.2 19.2 M4.8 19.2 L6.3 17.7 M17.7 6.3 L19.2 4.8"),
    STOPWATCH("M12 4.6 A8.7 8.7 0 1 1 11.99 4.6 Z M12 1.6 V4.6 M10.6 1.6 H13.4 M18.6 5 L20 6.4 M12 8 V13.2", "M12 11.7 A1.6 1.6 0 1 1 11.99 11.7 Z"),
    MOON(fill = "M9.6 1.6 C5 3 1.8 7.2 1.8 12.1 C1.8 17.8 6.4 22.3 12.2 22.3 C17 22.3 21 19.3 22.3 15 C16 17.4 9 14.6 7.9 8.8 C7.4 6.2 8.1 3.7 9.6 1.6 Z"),
    ARMCHAIR(fill = "M6 8.8 C5.5 5.3 6.3 3.6 9 3.6 H15 C17.7 3.6 18.5 5.3 18 8.8 C16.9 9.5 16.4 10.4 16.4 11.8 V13 H7.6 V11.8 C7.6 10.4 7.1 9.5 6 8.8 Z " +
        "M1.4 12 C1.4 10.6 2.4 9.7 3.8 9.7 C5.2 9.7 6.2 10.6 6.2 12 V14.6 H17.8 V12 C17.8 10.6 18.8 9.7 20.2 9.7 C21.6 9.7 22.6 10.6 22.6 12 V17.4 C22.6 18.7 21.9 19.4 20.6 19.4 H19.8 V20.4 C19.8 21.8 16.8 21.8 16.8 20.4 V19.4 H7.2 V20.4 C7.2 21.8 4.2 21.8 4.2 20.4 V19.4 H3.4 C2.1 19.4 1.4 18.7 1.4 17.4 Z"),
}

@Composable
fun Glyph(icon: Icon, size: Dp, color: Tone = Palette.text2, weight: Dp = 1.5.dp, modifier: Modifier = Modifier) {
    val c = color.now
    val flip = icon.mirrors && LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.size(size).scale(if (flip) -1f else 1f, 1f)) {
        val k = this.size.width / 24
        scale(k, k, Offset.Zero) {
            if (icon.line.isNotEmpty()) drawPath(PathParser().parsePathString(icon.line).toPath(), c, style = Stroke(weight.toPx() / k, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (icon.fill.isNotEmpty()) drawPath(PathParser().parsePathString(icon.fill).toPath(), c, style = Fill)
        }
    }
}

/** The approved mark: a thin ring with the و inside, never mirrored. */
@Composable
fun WateenMark(size: Dp, color: Tone = Palette.text, ring: Boolean = true) {
    val c = color.now
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val box = if (ring) s * 0.62f else s
        if (ring) drawCircle(c, s / 2 - s * 0.06f, style = Stroke(maxOf(1.dp.toPx(), s * 0.045f)))
        translate((s - box) / 2 + if (ring) s * 0.01f else 0f, (s - box) / 2 + if (ring) s * 0.03f else 0f) {
            val u = box / 100
            val p = Path().apply {
                moveTo(71 * u, 38 * u)
                cubicTo(71 * u, 30.27f * u, 64.73f * u, 24 * u, 57 * u, 24 * u)
                cubicTo(49.27f * u, 24 * u, 43 * u, 30.27f * u, 43 * u, 38 * u)
                cubicTo(43 * u, 45.73f * u, 49.27f * u, 52 * u, 57 * u, 52 * u)
                cubicTo(64.73f * u, 52 * u, 71 * u, 45.73f * u, 71 * u, 38 * u)
                cubicTo(71 * u, 66 * u, 55 * u, 82 * u, 29 * u, 84 * u)
            }
            drawPath(p, c, style = Stroke(if (ring) s * 0.068f else s / 10, cap = StrokeCap.Round))
        }
    }
}

/** A path given in fractions of its box. */
private fun DrawScope.shape(d: String, brush: Brush, at: Offset, box: Size) = translate(at.x, at.y) {
    scale(box.width, box.height, Offset.Zero) { drawPath(PathParser().parsePathString(d).toPath(), brush) }
}

/** The streak flame. */
@Composable
fun Flame(size: Dp, lit: Boolean = true) = Canvas(Modifier.size(size * 0.56f, size)) {
    val h = this.size.height
    fun fade(a: Long, b: Long) = Brush.verticalGradient(listOf(hex(a), hex(b)), 0f, 1f)
    shape("M.48 0 C.52 .06 .6 .12 .66 .2 C.72 .27 .74 .33 .71 .38 C.86 .46 1 .58 1 .75 C1 .9 .78 1 .5 1 C.22 1 0 .9 0 .75 C0 .6 .1 .5 .22 .42 C.28 .38 .26 .3 .32 .22 C.38 .14 .44 .08 .48 0 Z",
        if (lit) fade(0xEE8450, 0xE9733C) else fade(0xB9BEC3, 0x6B7076), Offset.Zero, this.size)
    val inner = Size(h * 0.56f * 0.46f, h * 0.45f)
    shape("M.5 0 C.62 .22 1 .42 1 .72 C1 .9 .78 1 .5 1 C.22 1 0 .9 0 .72 C0 .42 .38 .22 .5 0 Z",
        if (lit) fade(0xEFA86E, 0xF3BC84) else fade(0xD5D8DB, 0xA9AEB3), Offset((this.size.width - inner.width) / 2, h * 0.97f - inner.height), inner)
}

/** The band from the side, on a 20 x 26 grid. */
@Composable
fun BandGlyph(modifier: Modifier = Modifier) {
    val c = Palette.text.now
    Canvas(modifier.size(18.dp, 23.dp)) {
        val m = androidx.compose.ui.graphics.Matrix().apply { scale(size.width / 20, size.height / 26) }
        val p = PathParser().parsePathString("M5 1.5 C2 6 1.6 15 3.2 20 C4 23.5 5.5 25 8 25 L16 25 C18 25 19 23.5 19 21 L19 14 M5 1.5 L14.5 1 Q16 1 16.5 2.5 M15.2 2 C13.6 7 13.2 14 13.6 19.5 L14.6 21.5 M3.2 18 L12.5 18").toPath()
        p.transform(m)
        drawPath(p, c, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
