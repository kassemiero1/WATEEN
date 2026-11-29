package com.wateen.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr

// MARK: Design system (DesignSystem/*.swift): spacing, type, surfaces,
// buttons, rings, cards. Same sizes and roles as the iPhone app.

object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val s = 10.dp
    val m = 16.dp
    val l = 22.dp
    val xl = 28.dp
    val xxl = 48.dp
    val gutter = 16.dp
}

object Radius {
    val hero = 26.dp
    val card = 22.dp
    val control = 14.dp
}

object MetricSize {
    val hero = 46.sp
    val card = 28.sp
}

/** iOS text styles at the default size. */
object Type {
    val largeTitle = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 41.sp)
    val title = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
    val title2 = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
    val title3 = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp)
    val headline = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 22.sp)
    val callout = TextStyle(fontSize = 16.sp, lineHeight = 21.sp)
    val subheadline = TextStyle(fontSize = 15.sp, lineHeight = 20.sp)
    val subheadlineSemibold = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val footnoteSemibold = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val captionSemibold = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
    val caption2 = TextStyle(fontSize = 11.sp, lineHeight = 13.sp)
    val caption2Bold = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 13.sp)

    /** Big numbers: bold, tight tracking, tabular digits. */
    // No negative tracking with Arabic-Indic digits: Android measures the run with it but draws
    // Arabic script without it, so the last digit wrapped onto a new line.
    fun metric(size: TextUnit) = TextStyle(
        fontSize = size, fontWeight = FontWeight.Bold,
        letterSpacing = if (com.wateen.android.l10n.L10n.arabicDigits) 0.sp else (-0.03f * size.value).sp,
        fontFeatureSettings = "tnum",
    )
}

/** Text that follows the digit choice (123 / ١٢٣). */
@Composable
fun WText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = W.colors.textPrimary,
    size: TextUnit = TextUnit.Unspecified,
    weight: FontWeight? = null,
    style: TextStyle = Type.body,
    lineHeight: TextUnit = TextUnit.Unspecified,
    /** False for identifiers (band name, serial), which keep the digits they have. */
    convertDigits: Boolean = true,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val shown = if (convertDigits) text.displayDigits() else text
    // A single word (a number like ٢٬٠٨٠) never breaks across lines.
    val oneWord = shown.none { it.isWhitespace() } && shown.any { it.isDigit() }
    Text(
        shown,
        modifier = modifier, color = color, fontSize = size, fontWeight = weight, style = style,
        lineHeight = lineHeight, textAlign = align, maxLines = maxLines, softWrap = !oneWord,
        overflow = if (oneWord) TextOverflow.Visible else TextOverflow.Ellipsis,
    )
}

/** Text looked up in the catalog (the iPhone app's Text("...")). */
@Composable
fun T(
    key: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = W.colors.textPrimary,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) = WText(tr(key), modifier, color = color, style = style, align = align, maxLines = maxLines)

// MARK: The Waw mark

/** One continuous stroke, the way و is handwritten (HealthComponents.swift). */
private fun markPath(s: Float, ox: Float = 0f, oy: Float = 0f): Path = Path().apply {
    fun x(v: Float) = ox + v * s
    fun y(v: Float) = oy + v * s
    moveTo(x(71f), y(38f))
    cubicTo(x(71f), y(30.27f), x(64.73f), y(24f), x(57f), y(24f))
    cubicTo(x(49.27f), y(24f), x(43f), y(30.27f), x(43f), y(38f))
    cubicTo(x(43f), y(45.73f), x(49.27f), y(52f), x(57f), y(52f))
    cubicTo(x(64.73f), y(52f), x(71f), y(45.73f), x(71f), y(38f))
    cubicTo(x(71f), y(66f), x(55f), y(82f), x(29f), y(84f))
}

/**
 * The approved Waw mark in the AI gradient. Drawn in absolute coordinates, so it
 * never mirrors in Arabic. [spin] makes it the AI loading spinner.
 */
/** Endless animations (spinners, breathing, pulses). Screen renders turn it off so a frame can settle. */
object Motion { @Volatile var enabled = true }

@Composable
fun WateenMark(size: Dp, modifier: Modifier = Modifier, spin: Boolean = false, tint: Color? = null) {
    if (spin && Motion.enabled) {
        val turn by rememberInfiniteTransition(label = "waw").animateFloat(
            0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "spin",
        )
        MarkCanvas(size, modifier, turn, 1f, tint)
    } else {
        MarkCanvas(size, modifier, 0f, 1f, tint)
    }
}

/** Same as WateenMark, an alias for the iPhone's WateenSpinner. */
@Composable
fun WateenSpinner(size: Dp = 22.dp) = WateenMark(size, spin = true)

@Composable
private fun MarkCanvas(size: Dp, modifier: Modifier, angle: Float, trim: Float, tint: Color?) {
    Canvas(modifier.size(size).semantics { }) {
        val s = this.size.width / 100f
        val brush = if (tint != null) Brush.linearGradient(listOf(tint, tint))
        else Brush.linearGradient(CategoryGradient.ai, start = Offset.Zero, end = Offset(this.size.width, this.size.height))
        rotate(angle) {
            val full = markPath(s)
            val path = if (trim >= 1f) full else Path().also { out ->
                val pm = PathMeasure(); pm.setPath(full, false)
                pm.getSegment(0f, pm.length * trim, out, true)
            }
            drawPath(path, brush, style = Stroke(width = 10 * s, cap = StrokeCap.Round))
        }
    }
}

/** The waw drawing itself, then breathing softly (welcome screen). */
@Composable
fun DrawnMark(size: Dp, animate: Boolean = true, modifier: Modifier = Modifier) {
    val animate = animate && Motion.enabled
    val drawn = remember { Animatable(if (animate) 0f else 1f) }
    val breathe = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        drawn.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        // Then the glow breathes softly.
        breathe.animateTo(1.08f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 2).scale(breathe.value)) {
            drawCircle(
                Brush.radialGradient(listOf(CategoryGradient.ai[1].copy(alpha = 0.45f * drawn.value), Color.Transparent)),
                radius = this.size.width / 2,
            )
        }
        MarkCanvas(size, Modifier, 0f, drawn.value, null)
    }
}

// MARK: Surfaces

/** Opaque card: separates from the page by surface step, no border or shadow. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    padding: Dp = Spacing.m,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (hero) Radius.hero else Radius.card)
    Column(
        modifier.fillMaxWidth().clip(shape).background(W.colors.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Soft atmospheric glow behind the top summary (one per screen). */
@Composable
fun AtmosphereGlow(modifier: Modifier = Modifier, colors: List<Color> = TodayGlow, strength: Float = 1f) {
    val alpha = (if (W.colors.dark) 0.55f else 0.28f) * strength
    Canvas(modifier) {
        val spots = listOf(
            floatArrayOf(0.25f, 0.45f, 0.40f, 0.45f), floatArrayOf(0.78f, 0.35f, 0.38f, 0.40f),
            floatArrayOf(0.55f, 0.75f, 0.30f, 0.30f),
        )
        colors.take(3).forEachIndexed { i, color ->
            val sp = spots[i]
            val center = Offset(sp[0] * size.width, sp[1] * size.height)
            val r = maxOf(sp[2] * size.width, sp[3] * size.height) * 0.9f
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha * 0.8f), color.copy(alpha = 0f)), center, r), r, center)
        }
    }
}

@Composable
fun AtmosphereGlow(style: GlowStyle, modifier: Modifier = Modifier) = AtmosphereGlow(modifier, style.colors, style.strength)

@Composable
fun WDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 0.5.dp, color = W.colors.separator)

// MARK: Buttons (never gradients)

@Composable
private fun pressScale(source: MutableInteractionSource): Float {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "press")
    return s
}

/** Solid ink capsule with an inverted label. At most one per section. */
@Composable
fun PrimaryButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: ImageVector? = null,
    onClick: () -> Unit,
) {
    val c = W.colors
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.scale(pressScale(src)).heightIn(min = 44.dp).clip(CircleShape).background(c.ink.copy(alpha = if (enabled) 1f else 0.4f))
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, tint = c.onInk, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
        WText(label, color = c.onInk, style = Type.subheadlineSemibold, maxLines = 1)
    }
}

/** Neutral capsule (the iPhone's Liquid Glass secondary button). */
@Composable
fun SecondaryButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: ImageVector? = null,
    leadingTint: Color? = null,
    onClick: () -> Unit,
) {
    val c = W.colors
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.scale(pressScale(src)).heightIn(min = 44.dp).glassCapsule()
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = leadingTint ?: c.textPrimary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        }
        WText(label, color = c.textPrimary.copy(alpha = if (enabled) 1f else 0.4f), style = Type.subheadlineSemibold, maxLines = 1)
    }
}

/** Glass-like capsule: a translucent raised fill with a thin top highlight. */
@Composable
fun Modifier.glassCapsule(): Modifier {
    val c = W.colors
    return this.clip(CircleShape)
        .background(if (c.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.70f))
        .border(0.5.dp, if (c.dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f), CircleShape)
}

/** A text button in the brand color (toolbar actions, "Log"). */
@Composable
fun LinkButton(label: String, modifier: Modifier = Modifier, color: Color = W.colors.brand, style: TextStyle = Type.subheadlineSemibold, onClick: () -> Unit) {
    WText(label, modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(4.dp), color = color, style = style)
}

// MARK: Health pieces (HealthComponents.swift)

/** Horizontal progress bar: the gradient fills only the done part. */
@Composable
fun Meter(value: Double, stops: List<Color>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val v by animateFloatAsState(value.coerceIn(0.0, 1.0).toFloat(), spring(dampingRatio = 0.8f), label = "meter")
    val track = W.colors.track
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = maxOf(size.height, size.width * v)
        val left = if (rtl) size.width - w else 0f
        drawRoundRect(Brush.horizontalGradient(if (rtl) stops.reversed() else stops, startX = left, endX = left + w),
            topLeft = Offset(left, 0f), size = Size(w, size.height), cornerRadius = r)
    }
}

/** Category ring. progress == null draws only the track: no fake zeros. */
@Composable
fun GradientRing(
    progress: Double?,
    stops: List<Color>,
    size: Dp = 136.dp,
    lineWidth: Dp = 12.dp,
    center: @Composable () -> Unit,
) {
    val track = W.colors.track
    val anim = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        if (progress != null) anim.animateTo(progress.toFloat().coerceIn(0.001f, 1f), spring(dampingRatio = 0.85f, stiffness = 60f))
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val lw = lineWidth.toPx()
            val inset = lw / 2
            val arcSize = Size(this.size.width - lw, this.size.height - lw)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(lw))
            if (progress != null) {
                rotate(-90f) {
                    drawArc(Brush.sweepGradient(stops + stops[0]), 0f, 360f * anim.value, false, Offset(inset, inset), arcSize,
                        style = Stroke(lw, cap = StrokeCap.Round))
                }
            }
        }
        center()
    }
}

/** Center text for a ring: a value, or a dash when there's no data. */
@Composable
fun RingCenter(value: String?, label: String) {
    val c = W.colors
    val n = value?.length ?: 1
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 16.dp)) {
        WText(value ?: "—", style = Type.metric(if (n > 5) 25.sp else if (n > 3) 36.sp else 46.sp).copy(letterSpacing = if (com.wateen.android.l10n.L10n.arabicDigits) 0.sp else (-1).sp),
            color = if (value == null) c.textTertiary else c.textPrimary, maxLines = 1)
        WText(tr(label), style = Type.captionSemibold, color = c.textSecondary)
    }
}

/** Ring on the left, a headline and key-value rows on the right. */
@Composable
fun RingSummary(
    progress: Double?,
    stops: List<Color>,
    headline: String,
    rows: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    val c = W.colors
    Row(modifier.fillMaxWidth().padding(top = Spacing.m), verticalAlignment = Alignment.CenterVertically) {
        GradientRing(progress, stops) { center() }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WText(tr(headline), style = Type.subheadlineSemibold)
            rows.forEach { (label, value) ->
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    WDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WText(tr(label), style = Type.footnote, color = c.textSecondary, modifier = Modifier.weight(1f))
                        WText(value, style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }
    }
}

enum class ClaimKind(val key: String) { MEASURED("Measured"), ESTIMATE("Estimate"), PATTERN("Pattern") }

/** How much to trust a statement. */
@Composable
fun ClaimChip(kind: ClaimKind) {
    val c = W.colors
    val shape = RoundedCornerShape(6.dp)
    val color = when (kind) { ClaimKind.PATTERN -> c.ai; ClaimKind.ESTIMATE -> c.textSecondary; ClaimKind.MEASURED -> c.textPrimary }
    val m = when (kind) {
        ClaimKind.MEASURED -> Modifier.clip(shape).background(c.raised)
        ClaimKind.ESTIMATE -> Modifier.border(1.dp, c.textTertiary, shape)
        ClaimKind.PATTERN -> Modifier.clip(shape).background(CategoryGradient.ai[1].copy(alpha = 0.16f))
    }
    WText(tr(kind.key), m.padding(horizontal = 6.dp, vertical = 2.dp), color = color, style = Type.caption2Bold)
}

/** Labels a number as measured, estimated or calculated (Components.swift ClaimTag). */
@Composable
fun ClaimTag(key: String) {
    val c = W.colors
    WText(tr(key), Modifier.clip(CircleShape).background(c.raised).padding(horizontal = 7.dp, vertical = 3.dp),
        color = c.textSecondary, style = Type.caption2Bold.copy(fontWeight = FontWeight.SemiBold))
}

/** Wateen's voice: AI-gradient top edge, the waw mark, then content. */
@Composable
fun AICard(title: String = "Wateen noticed", modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = W.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface)
            .drawBehind { drawRect(Brush.horizontalGradient(CategoryGradient.ai), size = Size(size.width, 3.dp.toPx())) }
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WateenMark(18.dp)
            Spacer(Modifier.width(Spacing.xs))
            WText(tr(title), style = Type.footnoteSemibold, color = c.ai)
        }
        content()
    }
}

/** Card title row: a category-colored icon and label. */
@Composable
fun CardTitle(title: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        WText(tr(title), style = Type.footnoteSemibold, color = color)
    }
}

/** A section heading with an optional trailing action. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.Bottom) {
        WText(tr(title), Modifier.weight(1f).semantics { heading() }, style = Type.title3)
        trailing()
    }
}

/** An honest empty state inside a card: what will appear here, and when. */
@Composable
fun PendingNote(text: String, modifier: Modifier = Modifier) {
    val c = W.colors
    Row(modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.SettingsInputAntenna, null, tint = c.textTertiary, modifier = Modifier.size(15.dp).padding(top = 1.dp))
        Spacer(Modifier.width(Spacing.xs))
        WText(tr(text), style = Type.footnote, color = c.textSecondary)
    }
}

/** Small stat tile used in rows of three. */
@Composable
fun StatTile(value: String?, label: String, modifier: Modifier = Modifier) {
    val c = W.colors
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(c.surface).padding(horizontal = 12.dp, vertical = 10.dp)) {
        WText(value ?: "—", style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = if (value == null) c.textTertiary else c.textPrimary, maxLines = 1)
        WText(tr(label), style = Type.caption, color = c.textSecondary)
    }
}

/** Five-dot strength meter for patterns. */
@Composable
fun StrengthDots(value: Int) {
    val c = W.colors
    Row(Modifier.semantics { contentDescription = tr("Strength %lld of 5", value) }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 1..5) Box(Modifier.size(6.dp).clip(CircleShape).background(if (i <= value) c.ai else c.track))
    }
}

/** Value + small unit on one baseline: "62 bpm". */
@Composable
fun ValueLine(value: String?, unit: String?, size: TextUnit = MetricSize.card) {
    val c = W.colors
    Row(verticalAlignment = Alignment.Bottom) {
        WText(value ?: "—", style = Type.metric(size), color = if (value == null) c.textTertiary else c.textPrimary, maxLines = 1)
        if (unit != null) {
            Spacer(Modifier.width(4.dp))
            WText(tr(unit), style = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
}

/** Capsule segmented picker (language, digits). Labels are shown as given. */
@Composable
fun CapsuleChoice(options: List<String>, selected: Int, minWidth: Dp = 96.dp, onSelect: (Int) -> Unit) {
    val c = W.colors
    Row(Modifier.clip(CircleShape).background(c.track).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.widthIn(min = minWidth).heightIn(min = 40.dp).clip(CircleShape).background(if (on) c.ink else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) c.onInk else c.textSecondary, style = Type.subheadlineSemibold,
                    modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

/** iOS-style segmented control (full width). */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = W.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(c.track).padding(2.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (on) (if (c.dark) c.raised else c.surface) else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = c.textPrimary, style = if (on) Type.footnoteSemibold else Type.footnote, maxLines = 1) }
        }
    }
}

/** − value + stepper, the iPhone's Stepper. */
@Composable
fun Stepper(onMinus: () -> Unit, onPlus: () -> Unit, minusEnabled: Boolean = true, plusEnabled: Boolean = true) {
    val c = W.colors
    Row(Modifier.clip(RoundedCornerShape(9.dp)).background(c.track), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 46.dp, height = 32.dp).clickable(enabled = minusEnabled, role = Role.Button, onClick = onMinus),
            contentAlignment = Alignment.Center) {
            Text("−", color = c.textPrimary.copy(alpha = if (minusEnabled) 1f else 0.3f), fontSize = 20.sp)
        }
        Box(Modifier.size(width = 1.dp, height = 18.dp).background(c.separator))
        Box(Modifier.size(width = 46.dp, height = 32.dp).clickable(enabled = plusEnabled, role = Role.Button, onClick = onPlus),
            contentAlignment = Alignment.Center) {
            Text("+", color = c.textPrimary.copy(alpha = if (plusEnabled) 1f else 0.3f), fontSize = 20.sp)
        }
    }
}

/** Ten capsules showing water progress (NutritionView.swift Drops). */
@Composable
fun Drops(filled: Int) {
    val c = W.colors
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 10) {
            Box(Modifier.size(14.dp, 6.dp).clip(CircleShape).then(
                if (i < filled) Modifier.background(Brush.horizontalGradient(CategoryGradient.water)) else Modifier.background(c.track)))
        }
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(title), Modifier.semantics { heading() }, style = Type.largeTitle)
            if (subtitle != null) WText(tr(subtitle), style = Type.footnoteSemibold, color = c.textSecondary)
        }
        trailing()
    }
}

@Composable
fun Centered(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }

@Composable
fun TextCenter(text: String, style: TextStyle, color: Color = W.colors.textPrimary, modifier: Modifier = Modifier) =
    WText(text, modifier.fillMaxWidth(), color = color, style = style, align = TextAlign.Center)

/** The small system spinner; a still ring in screen renders (Motion off). */
@Composable
fun SmallSpinner(color: Color, size: Dp = 18.dp) {
    if (Motion.enabled) androidx.compose.material3.CircularProgressIndicator(Modifier.size(size), color = color, strokeWidth = 2.dp)
    else androidx.compose.material3.CircularProgressIndicator(progress = { 0.7f }, modifier = Modifier.size(size), color = color, strokeWidth = 2.dp, trackColor = Color.Transparent)
}
