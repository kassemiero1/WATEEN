package com.wateen.android.ui.onboarding

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.wateen.android.R
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.WhoopBle
import com.wateen.android.l10n.tr
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.DarkColors
import com.wateen.android.ui.LocalWateen
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.health.rememberBluetoothAsk
import kotlinx.coroutines.delay

// MARK: - Pair your band (PairingFlow.swift)
//
// Five pages on an always-dark stage, like Apple's product setup cards. Each
// page has a looping clip over its own matched gradient so the clip edge
// disappears, and the next button's ring fills before it can be tapped.

private class PairPage(
    val title: String, val body: String, val button: String, val link: String?,
    val media: Int, val video: Boolean, val top: Float, val height: Float,
    val stops: List<Pair<Long, Float>>, val fadeTop: Boolean,
)

private val pages = listOf(
    PairPage("Unbox your band", "Have the sensor, the strap and the charger ready. The charger wakes the sensor up the first time.",
        "Get started", null, R.drawable.pairing_unbox, false, 129f, 456f,
        listOf(0x283036L to 0f, 0x1F282DL to 129f, 0x1E2326L to 175f, 0x14171CL to 357f, 0x13171AL to 585f), true),
    PairPage("Put it on", "Slide the band on so it feels snug but comfortable. Adjust it by opening the clasp and pulling the loose end.",
        "Next", "Need help?", R.raw.pairing_puton, true, 98f, 456f,
        listOf(0x283036L to 0f, 0x1E242AL to 98f, 0x1A2026L to 144f, 0x161A1EL to 235f, 0x13171BL to 372f, 0x12161AL to 554f), true),
    PairPage("Wake it up", "Slide the charger onto the sensor to wake it and start pairing.",
        "Next", null, R.raw.pairing_wake, true, 49f, 505f,
        listOf(0x262C32L to 0f, 0x21272DL to 49f, 0x1E242AL to 99f, 0x191D21L to 200f, 0x13171BL to 352f, 0x12161AL to 553f), true),
    PairPage("Check for pairing mode", "A blinking blue light on the side of the sensor means it is ready to pair with Wateen.",
        "Start pairing", "Not seeing the blue light?", R.raw.pairing_pairing, true, 49f, 505f,
        listOf(0x262D33L to 0f, 0x22282EL to 49f, 0x1E242AL to 99f, 0x171D21L to 200f, 0x13171BL to 352f, 0x12161AL to 553f), true),
    PairPage("Select your band", "If more than one band shows up, match the serial number on the side of your sensor.",
        "Pair", null, R.raw.pairing_select, true, 196f, 358f,
        listOf(0x283036L to 0f, 0x21252BL to 196f, 0x1B2127L to 231f, 0x171D21L to 303f, 0x13171BL to 410f, 0x101114L to 554f), false),
)

private fun hex(v: Long) = Color(0xFF000000 or v)
private val Link = hex(0x6FB4FF)
private val Blue = hex(0x4AA8FF)

private enum class Help { FIT, LIGHT }

@Composable
fun PairingFlow(onBack: () -> Unit, onSkip: () -> Unit, onFinish: () -> Unit, initialPage: Int = 0, motion: Boolean = true) {
    // Always dark, whatever the app's appearance.
    CompositionLocalProvider(LocalWateen provides DarkColors) { PairingStage(onBack, onSkip, onFinish, initialPage, motion) }
}

@Composable
private fun PairingStage(onBack: () -> Unit, onSkip: () -> Unit, onFinish: () -> Unit, initialPage: Int, motion: Boolean) {
    val band = BandHub.ble
    var page by remember { mutableIntStateOf(initialPage) }
    var forward by remember { mutableStateOf(true) }
    val fill = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }
    var help by remember { mutableStateOf<Help?>(null) }
    var chosen by remember { mutableStateOf<String?>(null) }
    val askBluetooth = rememberBluetoothAsk { band.startScanning() }
    val last = pages.size - 1

    // The ring fills over 2.4 s, then the button can be tapped.
    LaunchedEffect(page) {
        ready = false
        fill.snapTo(0f)
        if (!motion) { fill.snapTo(1f); ready = true; return@LaunchedEffect }
        delay(400)
        fill.animateTo(1f, tween(2400, easing = LinearEasing))
        ready = true
    }
    LaunchedEffect(page) {
        if (page == last) askBluetooth() else if (band.phase == WhoopBle.Phase.Scanning) band.stopScanning()
    }

    fun next() {
        if (!ready) return
        // Pairing with nothing found would finish as if it worked; "Pair later" is for skipping.
        if (page == last && band.found.isEmpty() && !band.isPaired) return
        if (page == last) {
            val id = chosen ?: band.found.firstOrNull()?.id
            if (id != null) band.connect(id) else band.stopScanning()
            onFinish(); return
        }
        forward = true; page += 1
    }
    fun back() { if (page == 0) onBack() else { forward = false; page -= 1 } }
    BackHandler { back() }

    val insets = WindowInsets.systemBars.asPaddingValues()
    BoxWithConstraints(Modifier.fillMaxSize().background(hex(0x13171A))) {
        val w = maxWidth; val h = maxHeight
        val k = w / 393.dp
        val top = insets.calculateTopPadding(); val bottom = insets.calculateBottomPadding()

        Crossfade(page, animationSpec = tween(600), label = "stage") { p -> Stage(pages[p], k, motion) }

        Box(Modifier.fillMaxWidth().offset(y = h * (572f / 852f))) {
            AnimatedContent(page, transitionSpec = {
                (fadeIn(tween(550)) + slideInHorizontally(tween(550)) { full -> ((if (forward) 0.06f else -0.06f) * full).toInt() }) togetherWith fadeOut(tween(300))
            }, label = "copy") { p -> Copy(p, band, chosen, { chosen = it }) { help = if (p == 1) Help.FIT else Help.LIGHT } }
        }

        // Top row: back and Pair later.
        Row(Modifier.fillMaxWidth().offset(y = maxOf(top, 20.dp) + 4.dp).padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable(role = Role.Button) { back() }.semantics { contentDescription = tr("Back") }, contentAlignment = Alignment.Center) {
                Icon(Sym("chevron.backward"), null, tint = W.colors.textPrimary, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.weight(1f))
            WText(tr("Pair later"), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = W.colors.textSecondary,
                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { band.stopScanning(); onSkip() }
                    .padding(horizontal = 4.dp, vertical = 12.dp))
        }

        // Bottom row: page dots, the button's name, and the ring.
        Row(Modifier.fillMaxWidth().height(64.dp).offset(y = h - maxOf(bottom, 16.dp) - 24.dp - 64.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.semantics { contentDescription = tr("Page %lld of %lld", page + 1, pages.size) }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in pages.indices) {
                    val width by animateDpAsState(if (i == page) 18.dp else 6.dp, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow), label = "dot")
                    Box(Modifier.size(width, 6.dp).clip(CircleShape).background(W.colors.textPrimary.copy(alpha = if (i == page) 1f else 0.28f)))
                }
            }
            Spacer(Modifier.weight(1f))
            val labelAlpha by animateFloatAsState(if (ready) 1f else 0.45f, tween(350, easing = EaseOut), label = "label")
            WText(tr(pages[page].button).uppercase(), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.04.sp),
                modifier = Modifier.alpha(labelAlpha))
            NextRing(fill.value, ready && (page < last || band.found.isNotEmpty() || band.isPaired), tr(pages[page].button)) { next() }
        }
    }

    help?.let { kind ->
        WSheet({ help = null }, container = hex(0x1A1B1F)) {
            Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WText(tr(if (kind == Help.FIT) "Getting the fit right" else "No blue light?"), style = Type.title3)
                WText(tr(if (kind == Help.FIT)
                    "Wear the sensor on top of your wrist, about a finger's width above the wrist bone. It should not slide around when you move your arm, and you should still be able to fit a finger under the strap."
                else "Charge the sensor for at least 10 minutes, then slide the charger on again. If the band was paired with another phone, remove it from that phone's Bluetooth settings first, and keep it close to this iPhone."),
                    style = Type.body, color = W.colors.textSecondary)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The page's gradient with its clip on top, faded into it at the edges. */
@Composable
private fun Stage(p: PairPage, k: Float, motion: Boolean) {
    // New media settles from 102.5 % to 100 % over 0.9 s.
    val settle = remember { Animatable(if (motion) 1.025f else 1f) }
    LaunchedEffect(Unit) { if (motion) settle.animateTo(1f, tween(900, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))) }
    Box(Modifier.fillMaxSize().drawBehind {
        val h = size.height
        drawRect(Brush.verticalGradient(*p.stops.map { (minOf(1f, it.second / 852f)) to hex(it.first) }.toTypedArray(), startY = 0f, endY = h))
    }) {
        val fade = if (p.fadeTop) listOf(0f to Color.Transparent, 0.06f to Color.Black, 0.90f to Color.Black, 1f to Color.Transparent)
        else listOf(0f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent)
        Box(Modifier.offset(y = (p.top * k).dp).fillMaxWidth().height((p.height * k).dp).clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(*fade.toTypedArray()), blendMode = BlendMode.DstIn)
            }) {
            Box(Modifier.fillMaxSize().scale(settle.value)) {
                if (p.video) LoopingVideo(p.media, still = !motion)
                else Image(painterResource(p.media), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun Copy(page: Int, band: WhoopBle, chosen: String?, onChoose: (String) -> Unit, onLink: () -> Unit) {
    val c = W.colors
    val p = pages[page]
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WText(tr(p.title), style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.56).sp, lineHeight = 34.sp),
            modifier = Modifier.semantics { heading() })
        WText(tr(p.body), style = TextStyle(fontSize = 16.sp, lineHeight = 22.4.sp), color = c.textSecondary)
        p.link?.let { link ->
            WText(tr(link), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Link,
                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onLink).padding(vertical = 12.dp))
        }
        if (page == pages.size - 1) Box(Modifier.padding(top = 4.dp)) { FoundRow(band, chosen, onChoose) }
    }
}

@Composable
private fun FoundRow(band: WhoopBle, chosen: String?, onChoose: (String) -> Unit) {
    val found = band.found
    when {
        // A connected band doesn't advertise, so it would never be "found" again.
        found.isEmpty() && band.isPaired -> BandRow("Already paired", "Your band is set up. Tap the arrow to continue.", "Paired", true, 0)
        found.isEmpty() -> BandRow("Looking for your band…",
            (band.phase as? WhoopBle.Phase.Unavailable)?.reason ?: "Keep it close, with the blue light blinking", null, false, 0)
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in found.take(3)) {
                BandRow(f.name, if (found.size > 1) "Tap to choose this band" else "Ready to pair", "Found",
                    (chosen ?: found.first().id) == f.id, found.size, Modifier.clip(RoundedCornerShape(18.dp)).clickable { onChoose(f.id) })
            }
        }
    }
}

@Composable
private fun BandRow(title: String, detail: String, trailing: String?, selected: Boolean, count: Int, modifier: Modifier = Modifier) {
    val c = W.colors
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.08f)).border(1.dp, Color.White.copy(alpha = 0.12f), shape)
        .border(1.5.dp, Blue.copy(alpha = if (selected && count > 1) 0.8f else 0f), shape)
        .semantics(mergeDescendants = true) { this.selected = selected }
        .padding(vertical = 12.dp, horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Blue.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(Sym("dot.radiowaves.right"), null, tint = Blue, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(title), style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold))
            WText(tr(detail), style = TextStyle(fontSize = 13.sp), color = c.textSecondary)
        }
        if (trailing != null) WText(tr(trailing), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = Link)
        else com.wateen.android.ui.SmallSpinner(c.textSecondary)
    }
}

/** 52 dp button inside a 64 dp ring that fills clockwise from 12 o'clock. */
@Composable
private fun NextRing(fill: Float, ready: Boolean, label: String, onClick: () -> Unit) {
    val c = W.colors
    val haptic = LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "press")
    val on by animateFloatAsState(if (ready) 1f else 0f, tween(350, easing = EaseOut), label = "ready")
    LaunchedEffect(ready) { if (ready) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    Box(Modifier.size(64.dp).scale(press).clip(CircleShape)
        .clickable(src, null, enabled = ready, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(64.dp)) {
            val sw = 2.5.dp.toPx()
            val inset = sw / 2
            val arc = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
            drawCircle(Color.White.copy(alpha = 0.10f), radius = size.width / 2 - inset, style = Stroke(sw))
            drawArc(hex(0x3C8DFF).copy(alpha = 1f - on), -90f, 360f * fill, false, Offset(inset, inset), arc, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Box(Modifier.size(52.dp).alpha(on).shadow(10.dp * on, CircleShape, ambientColor = hex(0x2F6BEF).copy(alpha = 0.35f), spotColor = hex(0x2F6BEF).copy(alpha = 0.35f))
            .clip(CircleShape).drawBehind {
                drawRect(Brush.linearGradient(listOf(hex(0x5AB0FF), hex(0x2F6BEF)),
                    start = Offset(0.16f * size.width, 0.13f * size.height), end = Offset(0.84f * size.width, 0.87f * size.height)))
            })
        Box(Modifier.size(52.dp).border(1.5.dp, Color.White.copy(alpha = 0.28f * (1f - on)), CircleShape))
        Icon(Sym("arrow.forward"), null, tint = if (ready) Color.White else c.textPrimary.copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
    }
}

/** A looping, muted clip, cropped to fill like the iPhone's aspect-fill player. */
@Composable
private fun LoopingVideo(res: Int, still: Boolean) {
    val ctx = LocalContext.current
    val player = remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(res) { onDispose { player.value?.release(); player.value = null } }
    AndroidView(factory = {
        TextureView(it).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    val mp = MediaPlayer.create(ctx, res) ?: return
                    mp.setSurface(Surface(st))
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    crop(this@apply, mp.videoWidth, mp.videoHeight)
                    if (still) mp.seekTo(0) else mp.start()
                    player.value = mp
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    player.value?.let { mp -> crop(this@apply, mp.videoWidth, mp.videoHeight) }
                }
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { player.value?.release(); player.value = null; return true }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
    }, modifier = Modifier.fillMaxSize())
}

private fun crop(v: TextureView, vw: Int, vh: Int) {
    if (vw <= 0 || vh <= 0 || v.width <= 0 || v.height <= 0) return
    val w = v.width.toFloat(); val h = v.height.toFloat()
    val s = maxOf(w / vw, h / vh)
    v.setTransform(Matrix().apply { setScale(vw * s / w, vh * s / h, w / 2, h / 2) })
}

/** Rings rippling out from the band while it searches (PairingPulse). */
@Composable
fun PairingPulse(modifier: Modifier = Modifier) {
    val c = W.colors
    val phase = if (!com.wateen.android.ui.Motion.enabled) 0.45f else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse")
        t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(2400, easing = EaseOut)), label = "p").value
    }
    Box(modifier.fillMaxWidth().semantics { contentDescription = tr("Looking for your band") }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(120.dp)) {
            for (i in 0 until 3) {
                val p = (phase + i / 3f) % 1f
                val scale = 0.6f + p
                drawCircle(Brush.linearGradient(CategoryGradient.activity), radius = size.width / 2 * scale, alpha = 0.8f * (1 - p), style = Stroke(2.dp.toPx()))
            }
        }
        Box(Modifier.size(70.dp, 96.dp).clip(RoundedCornerShape(18.dp)).background(c.surface), contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp, 60.dp).clip(RoundedCornerShape(10.dp)).background(c.raised))
            Icon(Sym("dot.radiowaves.right"), null, tint = c.activity)
        }
    }
}
