package com.wateen.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.wateen.android.R

// Atmosphere color system (approved 27 Nov 2026), the same tokens as
// Wateen/DesignSystem/ColorTokens.swift. A neutral foundation with one color
// family per health category. Views never use raw hex values.

@Immutable
data class WateenColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val separator: Color,
    val track: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val ink: Color,
    val onInk: Color,
    val brand: Color,
    val recovery: Color,
    val sleep: Color,
    val hrv: Color,
    val heartRate: Color,
    val activity: Color,
    val nutrition: Color,
    val ai: Color,
    val water: Color,
    val caution: Color,
    val alert: Color,
    val dark: Boolean,
) {
    val strain: Color get() = activity
    val caffeine: Color get() = nutrition
}

private fun c(hex: Long, alpha: Float = 1f) = Color(0xFF000000 or hex).copy(alpha = alpha)

val LightColors = WateenColors(
    background = c(0xF6F4F0), surface = c(0xFFFFFF), raised = c(0xF0EDE8),
    separator = c(0x17171A, 0.08f), track = c(0x17171A, 0.07f),
    textPrimary = c(0x17171A), textSecondary = c(0x5F5E66), textTertiary = c(0x8C8A93),
    ink = c(0x17171A), onInk = c(0xFFFFFF), brand = c(0x5A45D6),
    recovery = c(0x0B7F86), sleep = c(0xC2414F), hrv = c(0x5A45D6), heartRate = c(0xB9531A),
    activity = c(0x1F62D6), nutrition = c(0x8C6400), ai = c(0x5A45D6), water = c(0x0A7AAF),
    caution = c(0xA86F00), alert = c(0xC8373D), dark = false,
)

val DarkColors = WateenColors(
    background = c(0x0F1012), surface = c(0x1A1B1F), raised = c(0x24252A),
    separator = c(0xF4F1EC, 0.07f), track = c(0xF4F1EC, 0.09f),
    textPrimary = c(0xF4F1EC), textSecondary = c(0xA9A7AE), textTertiary = c(0x85838B),
    ink = c(0xF4F1EC), onInk = c(0x0F1012), brand = c(0xB4A2FF),
    recovery = c(0x5FE0CF), sleep = c(0xFF9C8A), hrv = c(0xB4A2FF), heartRate = c(0xFFB066),
    activity = c(0x7DBBFF), nutrition = c(0xFFD36B), ai = c(0xB4A2FF), water = c(0x7FD4F5),
    caution = c(0xE8B04A), alert = c(0xFF6B6E), dark = true,
)

/** Three-stop category gradients, soft to deep. Same in light and dark. */
object CategoryGradient {
    val recovery = listOf(c(0x9BF0D4), c(0x3CCFC4), c(0x1F9AAE))
    val sleep = listOf(c(0xFFC59E), c(0xFF8C7A), c(0xF06292))
    val hrv = listOf(c(0xC9B8FF), c(0x9278FF), c(0x5B4BDB))
    val heartRate = listOf(c(0xFFD27A), c(0xFF9A4D), c(0xFF6A5C))
    val activity = listOf(c(0x9EDCFF), c(0x4AA8FF), c(0x2F6BFF))
    val nutrition = listOf(c(0xFFE9A0), c(0xFFCB57), c(0xE9A23B))
    val ai = listOf(c(0xA98BFF), c(0x7C7CFF), c(0x4A9BFF))
    val water = listOf(c(0xB5ECFF), c(0x4FC3F7))
    val strain get() = activity
    val caffeine get() = nutrition
}

/** Sleep stages, from the sleep gradient. */
object StageColor {
    val deep get() = CategoryGradient.sleep[2]
    val rem get() = CategoryGradient.sleep[1]
    val light get() = CategoryGradient.sleep[0]
}

/** Heart-rate zones 1-5, light gold to red. */
val ZoneColors = listOf(c(0xFFE2A3), c(0xFFD27A), c(0xFF9A4D), c(0xFF7A55), c(0xFF5A5A))

/** Each screen's single glow, at the top. Lab has none. */
enum class GlowStyle(val colors: List<Color>, val strength: Float = 1f) {
    TODAY(listOf(c(0x3CCFC4), c(0x9278FF), c(0xFF8C7A))),
    SLEEP(listOf(c(0xFF8C7A), c(0x9278FF), c(0xF06292))),
    STRAIN(listOf(c(0x4AA8FF), c(0x3CCFC4))),
    NUTRITION(listOf(c(0xFFCB57), c(0xFF9A4D))),
    COACH(listOf(c(0xA98BFF), c(0x4A9BFF)), 0.7f),
}

/** The Today glow: recovery, AI violet, sleep coral. */
val TodayGlow = GlowStyle.TODAY.colors

val LocalWateen = staticCompositionLocalOf { LightColors }
/** True when numbers should show as ١٢٣. */
val LocalArabicDigits = staticCompositionLocalOf { false }

val ElMessiri = FontFamily(Font(R.font.el_messiri_bold))

@Composable
fun WateenTheme(appearance: String, arabicDigits: Boolean, content: @Composable () -> Unit) {
    val dark = when (appearance) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(primary = colors.brand, background = colors.background, surface = colors.surface)
    else lightColorScheme(primary = colors.brand, background = colors.background, surface = colors.surface)
    CompositionLocalProvider(LocalWateen provides colors, LocalArabicDigits provides arabicDigits) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object W {
    val colors: WateenColors @Composable get() = LocalWateen.current
}
