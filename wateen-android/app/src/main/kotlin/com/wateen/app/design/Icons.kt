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
    MINUS("M4 12 H20"),
    MAN(fill = "M12 .3 A2.35 2.35 0 1 1 11.99 .3 Z M9.6 5.7 H14.4 Q17.2 5.7 17.2 8.5 V13.7 Q17.2 14.8 16.2 14.8 Q15.2 14.8 15.2 13.7 V9.4 H14.8 V22.4 Q14.8 23.7 13.55 23.7 Q12.3 23.7 12.3 22.4 V15.2 H11.7 V22.4 Q11.7 23.7 10.45 23.7 Q9.2 23.7 9.2 22.4 V9.4 H8.8 V13.7 Q8.8 14.8 7.8 14.8 Q6.8 14.8 6.8 13.7 V8.5 Q6.8 5.7 9.6 5.7 Z"),
    WOMAN(fill = "M12 .3 A2.35 2.35 0 1 1 11.99 .3 Z M10.3 5.7 H13.7 Q15.7 5.7 16.4 7.7 L18.2 12.9 Q18.5 14 17.6 14.3 Q16.7 14.6 16.3 13.5 L14.9 9.5 H14.6 L17 16.4 Q17.2 17.1 16.5 17.1 H14.9 V22.5 Q14.9 23.7 13.7 23.7 Q12.5 23.7 12.5 22.5 V17.1 H11.5 V22.5 Q11.5 23.7 10.3 23.7 Q9.1 23.7 9.1 22.5 V17.1 H7.5 Q6.8 17.1 7 16.4 L9.4 9.5 H9.1 L7.7 13.5 Q7.3 14.6 6.4 14.3 Q5.5 14 5.8 12.9 L7.6 7.7 Q8.3 5.7 10.3 5.7 Z"),
    CYCLE("M12 2.8 A9.2 9.2 0 1 1 11.99 2.8 Z M12 7.4 A4.6 4.6 0 1 1 11.99 7.4 Z"),
    CUP("M4.4 5.4 H16.8 V9 Q16.8 14.6 12.6 15.6 H8.6 Q4.4 14.6 4.4 9 Z M16.8 7 H18.6 Q21 7 21 9.3 Q21 11.7 18.4 11.7 H16.4 M7.4 15 Q1.8 15.4 1.8 17 Q1.8 19.4 10.6 19.4 Q19.4 19.4 19.4 17 Q19.4 15.4 13.8 15"),
    MOON_STARS("M9.4 5 C5.4 6.2 2.6 9.4 2.6 13.4 C2.6 17.9 6.2 21.4 10.8 21.4 C14.6 21.4 17.6 19.2 18.8 16 C13.4 17.4 8.2 14 8.2 9 C8.2 7.5 8.6 6.1 9.4 5 Z",
        "M14.6 6.2 Q15.2 9.2 18.2 9.8 Q15.2 10.4 14.6 13.4 Q14 10.4 11 9.8 Q14 9.2 14.6 6.2 Z M19.4 1.8 Q19.9 4.1 22.2 4.6 Q19.9 5.1 19.4 7.4 Q18.9 5.1 16.6 4.6 Q18.9 4.1 19.4 1.8 Z"),
    DROP("M12 2.4 C15.8 7.4 18.4 11.2 18.4 14.8 A6.4 6.4 0 0 1 5.6 14.8 C5.6 11.2 8.2 7.4 12 2.4 Z"),
    CHECK("M4.5 12.5 L10 18.5 L19.5 5.5"),
    ALERT("M12 4 V14 M12 19.4 V19.6"),
    EXPAND("M14.5 4 H20 V9.5 M20 4 L13.6 10.4 M9.5 20 H4 V14.5 M4 20 L10.4 13.6"),
    CLOSE("M5 5 L19 19 M19 5 L5 19"),
    INFO("M12 7.4 V7.6 M12 11 V17.5"),
    PENCIL("M4 20 L5.2 15 L16.6 3.6 Q18 2.4 19.4 3.6 L20.4 4.6 Q21.6 6 20.4 7.4 L9 18.8 Z M14.6 5.6 L18.4 9.4"),
    PENCIL_SOLID(fill = "M3 21.4 L4.3 16.9 L15.9 5.3 L18.9 8.3 L7.3 19.9 Z M17 4.2 L18.3 2.9 Q19.3 2.1 20.3 3 L21.3 4 Q22 4.9 21.2 5.8 L19.9 7.1 Z"),
    SUNSET("M1.6 20.4 H22.4 M6.9 17 A5.1 5.1 0 0 1 17.1 17 M2.6 15.8 H4.3 M19.7 15.8 H21.4 M5.3 9.2 L6.6 10.5 M18.7 9.2 L17.4 10.5 M12 2.2 V8.6 M9.4 6.2 L12 8.8 L14.6 6.2"),
    BULB("M9.6 17.2 C9.6 14.6 7.2 13.7 7.2 10.4 A4.8 4.8 0 0 1 16.8 10.4 C16.8 13.7 14.4 14.6 14.4 17.2 Z M9.8 19.6 H14.2 M10.8 21.8 H13.2 M12 .9 V2.5 M4.9 3.6 L6.1 4.8 M19.1 3.6 L17.9 4.8 M1.8 10.6 H3.6 M20.4 10.6 H22.2"),
    PULSE("M1.6 12.6 H5.6 L7.6 8.6 L10.2 21 L13.4 2.6 L16 16.6 L17.6 12.6 H22.4"),
    HEART_LINE("M12 20.6 C6.2 16.4 2.2 13 2.2 8.8 C2.2 5.7 4.5 3.6 7.2 3.6 C9.2 3.6 11 4.6 12 6.4 C13 4.6 14.8 3.6 16.8 3.6 C19.5 3.6 21.8 5.7 21.8 8.8 C21.8 13 17.8 16.4 12 20.6 Z"),
    STEPS(fill = "M6.6 1.8 C9 1.8 10.4 4.4 10.4 7.4 C10.4 9.6 9.6 11 9.2 12.8 L4.6 13.2 C4 11.2 2.6 9.6 2.6 6.8 C2.6 4 4.2 1.8 6.6 1.8 Z M4.9 14.7 L9 14.3 C9.4 16.4 8.8 18 7.2 18.2 C5.6 18.3 4.9 16.8 4.9 14.7 Z " +
        "M17.6 5.8 C20 5.8 21.6 8 21.6 10.8 C21.6 13.6 20.2 15.2 19.6 17.2 L15 16.8 C14.6 15 13.8 13.6 13.8 11.4 C13.8 8.4 15.2 5.8 17.6 5.8 Z M15.2 18.3 L19.3 18.7 C19.3 20.8 18.6 22.3 17 22.2 C15.4 22 14.8 20.4 15.2 18.3 Z"),
    HEART_CARD("M5.4 2.8 H18.6 Q21.2 2.8 21.2 5.4 V18.6 Q21.2 21.2 18.6 21.2 H5.4 Q2.8 21.2 2.8 18.6 V5.4 Q2.8 2.8 5.4 2.8 Z M14.6 9.4 H17.4 M6.6 13.6 H17.4 M6.6 17 H17.4",
        "M9.2 11.4 C7.4 10.1 6.4 9.2 6.4 8 C6.4 7 7.1 6.4 7.9 6.4 C8.5 6.4 8.9 6.7 9.2 7.2 C9.5 6.7 9.9 6.4 10.5 6.4 C11.3 6.4 12 7 12 8 C12 9.2 11 10.1 9.2 11.4 Z"),
    DUMBBELL("M8.6 12 H15.4 M5.2 5.8 H7 Q8.6 5.8 8.6 7.4 V16.6 Q8.6 18.2 7 18.2 H5.2 Q3.6 18.2 3.6 16.6 V7.4 Q3.6 5.8 5.2 5.8 Z M17 5.8 H18.8 Q20.4 5.8 20.4 7.4 V16.6 Q20.4 18.2 18.8 18.2 H17 Q15.4 18.2 15.4 16.6 V7.4 Q15.4 5.8 17 5.8 Z M3.4 8.6 H2.4 Q.8 8.6 .8 10.2 V13.8 Q.8 15.4 2.4 15.4 H3.4 M20.6 8.6 H21.6 Q23.2 8.6 23.2 10.2 V13.8 Q23.2 15.4 21.6 15.4 H20.6"),
    LUNGS("M12 2.6 V10.4 M12 10.4 L8.6 13 M12 10.4 L15.4 13 M9.4 6.4 C9.4 4.4 7.4 4 6 5.8 C3.2 9.4 1.4 14 1.4 18.6 C1.4 21 3 21.6 5 20.8 L8 19.6 Q9.4 19 9.4 17.4 Z M14.6 6.4 C14.6 4.4 16.6 4 18 5.8 C20.8 9.4 22.6 14 22.6 18.6 C22.6 21 21 21.6 19 20.8 L16 19.6 Q14.6 19 14.6 17.4 Z"),
    FLAME_LINE("M10.6 1.8 C16 4.6 19.8 9.6 19.8 14.4 C19.8 19 16.6 22 12 22 C7.4 22 4.2 19 4.2 14.8 C4.2 12.2 5.2 9.8 6.8 8.2 C7.2 9.8 7.8 10.6 8.8 11 C10.8 8.4 11.6 5 10.6 1.8 Z M12 21.6 C9.8 21.6 8.6 20.2 8.6 18.4 C8.6 16.4 10.6 15.2 11.4 12.8 C13.8 14 15.4 16.2 15.4 18.2 C15.4 20.2 14.2 21.6 12 21.6 Z"),
    MOON_SLEEP("M9.6 4.4 C5 5.6 2 9 2 13.2 C2 18 5.8 21.6 10.6 21.6 C14.6 21.6 17.8 19.4 19 16 C13.4 17.6 8 13.8 8.2 8.6 C8.3 7 8.8 5.6 9.6 4.4 Z M13.6 9.4 H17 L13.6 13.4 H17 M17.8 2.4 H22.2 L17.8 7.6 H22.2"),
    UP(fill = "M12 3 L22.4 21 H1.6 Z"),
    DOWN(fill = "M12 21 L22.4 3 H1.6 Z"),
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
    MOON_LINE("M9.6 2.6 C5.4 4 2.6 7.8 2.6 12.2 C2.6 17.4 6.8 21.5 12.1 21.5 C16.3 21.5 19.9 19 21.3 15.4 C15.4 17.2 9.4 14.2 8.5 8.8 C8.1 6.5 8.5 4.4 9.6 2.6 Z"),
    PERSON("M12 10.4 V14 M12 10 L5 7 M12 10 L19 7 M12 14 L8.4 21.6 M12 14 L15.6 21.6", "M12 1.4 A2.5 2.5 0 1 1 11.99 1.4 Z"),
    WALK("M12.4 8.4 L11.4 14 L14.8 17 L15.6 22 M11.4 14 L10.2 17.8 L7.4 21.8 M12.4 8.4 L8.4 10.4 L7.4 14 M12.6 8.6 L14.8 11.6 L18 12.8", "M13.4 1.4 A2.4 2.4 0 1 1 13.39 1.4 Z", mirrors = true),
    RUN("M13.2 7.6 L10.4 13.4 L14.4 16.2 L13 21.8 M10.4 13.4 L8.6 17.2 L3.4 17.6 M13.2 7.6 L8.4 7.4 L5.8 10.8 M13.2 7.8 L15.8 11.4 L19.8 10.8", "M15.6 1.4 A2.4 2.4 0 1 1 15.59 1.4 Z", mirrors = true),
    HIKE("M12 8.4 L11 14 L14 17 L14.8 22 M11 14 L9.8 17.8 L7 21.8 M12.2 8.8 L14.6 12 L18 12.4 M18 9.6 V22 M8.6 8.2 L7 13.4", "M13 1.4 A2.4 2.4 0 1 1 12.99 1.4 Z", mirrors = true),
    ARROW("M3.5 12 H20.5 M13.5 5 L20.5 12 L13.5 19", mirrors = true),
    CLOUD("M6.6 18.8 A4.8 4.8 0 0 1 5.9 9.3 A6.2 6.2 0 0 1 17.8 8.6 A5.1 5.1 0 0 1 17.6 18.8 Z"),
    HOUSE("M2.6 11.4 L12 3.2 L21.4 11.4 M5.2 9.4 V19 Q5.2 20.8 7 20.8 H17 Q18.8 20.8 18.8 19 V9.4 M9.6 20.6 V14.6 H14.4 V20.6"),
    FORK("M6 2.8 V8.4 Q6 11.4 8.4 11.4 Q10.8 11.4 10.8 8.4 V2.8 M8.4 2.8 V21.2 M16 21.2 V2.8 Q19.4 5 19.4 9.8 Q19.4 13 16 13.4"),
    HEART_BOOK("M6 2.8 H18 Q20.6 2.8 20.6 5.4 V18.6 Q20.6 21.2 18 21.2 H6 Q3.4 21.2 3.4 18.6 V5.4 Q3.4 2.8 6 2.8 Z M7 17.4 H17", "M12 14.4 C9.2 12.4 7.6 11 7.6 9.2 C7.6 7.7 8.7 6.7 10 6.7 C10.9 6.7 11.6 7.2 12 7.9 C12.4 7.2 13.1 6.7 14 6.7 C15.3 6.7 16.4 7.7 16.4 9.2 C16.4 11 14.8 12.4 12 14.4 Z"),
    SEAL("M12 1.8 L14.7 4 L18.2 3.8 L19.2 7.1 L22.1 9 L20.8 12.3 L22.1 15.5 L19.2 17.4 L18.2 20.8 L14.7 20.5 L12 22.7 L9.3 20.5 L5.8 20.8 L4.8 17.4 L1.9 15.5 L3.2 12.3 L1.9 9 L4.8 7.1 L5.8 3.8 L9.3 4 Z M8 12.4 L10.9 15.3 L16 9.4"),
    BATTERY_LOW("M4 7.4 H18 Q20 7.4 20 9.4 V14.6 Q20 16.6 18 16.6 H4 Q2 16.6 2 14.6 V9.4 Q2 7.4 4 7.4 Z M22.4 10.6 V13.4 M5.4 10.6 V13.4"),
    SPARKLES(fill = "M9.4 5 Q10.6 11.4 17 12.6 Q10.6 13.8 9.4 20.2 Q8.2 13.8 1.8 12.6 Q8.2 11.4 9.4 5 Z M18.4 2.4 Q19 5.6 22.2 6.2 Q19 6.8 18.4 10 Q17.8 6.8 14.6 6.2 Q17.8 5.6 18.4 2.4 Z"),
    BARS("M2.6 20.6 H21.4 M4.8 12.6 H7 V17.6 H4.8 Z M10.9 4 H13.1 V17.6 H10.9 Z M17 8.6 H19.2 V17.6 H17 Z"),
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

/** The و, on a 100-unit box. */
fun wateenPath(u: Float) = Path().apply {
    moveTo(71 * u, 38 * u)
    cubicTo(71 * u, 30.27f * u, 64.73f * u, 24 * u, 57 * u, 24 * u)
    cubicTo(49.27f * u, 24 * u, 43 * u, 30.27f * u, 43 * u, 38 * u)
    cubicTo(43 * u, 45.73f * u, 49.27f * u, 52 * u, 57 * u, 52 * u)
    cubicTo(64.73f * u, 52 * u, 71 * u, 45.73f * u, 71 * u, 38 * u)
    cubicTo(71 * u, 66 * u, 55 * u, 82 * u, 29 * u, 84 * u)
}

/** The approved mark: a thin ring with the و inside, never mirrored. */
@Composable
fun WateenMark(size: Dp, color: Tone = Palette.text, ring: Boolean = true, gradient: Brush? = null) {
    val c = color.now
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val box = if (ring) s * 0.62f else s
        if (ring) drawCircle(c, s / 2 - s * 0.06f, style = Stroke(maxOf(1.dp.toPx(), s * 0.045f)))
        translate((s - box) / 2 + if (ring) s * 0.01f else 0f, (s - box) / 2 + if (ring) s * 0.03f else 0f) {
            val u = box / 100
            val p = wateenPath(u)
            drawPath(p, gradient ?: androidx.compose.ui.graphics.SolidColor(c), style = Stroke(if (ring) s * 0.068f else s / 10, cap = StrokeCap.Round))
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

private const val bandShape = "M5 1.5 C2 6 1.6 15 3.2 20 C4 23.5 5.5 25 8 25 L16 25 C18 25 19 23.5 19 21 L19 14 M5 1.5 L14.5 1 Q16 1 16.5 2.5 M15.2 2 C13.6 7 13.2 14 13.6 19.5 L14.6 21.5 M3.2 18 L12.5 18"

/** The band from the side, on a 20 x 26 grid. */
@Composable
fun BandGlyph(modifier: Modifier = Modifier) {
    val c = Palette.text.now
    Canvas(modifier.size(18.dp, 23.dp)) {
        val m = androidx.compose.ui.graphics.Matrix().apply { scale(size.width / 20, size.height / 26) }
        val p = PathParser().parsePathString(bandShape).toPath()
        p.transform(m)
        drawPath(p, c, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The band buzzing, zigzags either side: the alarm. */
@Composable
fun BandAlarmGlyph() {
    val c = Palette.text2.now
    Canvas(Modifier.size(30.dp, 24.dp)) {
        val w = size.width * 0.46f
        val m = androidx.compose.ui.graphics.Matrix().apply { translate((size.width - w) / 2, 0f); scale(w / 20, size.height / 26) }
        val p = PathParser().parsePathString(bandShape).toPath().apply { transform(m) }
        fun zigzag(x: Float, out: Float) {
            p.moveTo(x, size.height * 0.25f)
            for (i in 1..4) p.lineTo(x + if (i % 2 == 1) out else 0f, size.height * (0.25f + 0.125f * i))
        }
        val gap = size.width * 0.06f
        val depth = size.width * 0.09f
        zigzag((size.width - w) / 2 - gap, -depth)
        zigzag((size.width + w) / 2 + gap, depth)
        drawPath(p, c, style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
