package com.wateen.app.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.wateen.app.design.*
import com.wateen.app.pages.FixedSheet
import com.wateen.app.pages.FullSheet
import com.wateen.app.pages.shareFile
import com.wateen.shared.time.Moment
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The streak as a picture to send (StreakShare.swift). Always dark, as the picture is.

/** What stands under the number. Arabic counts change the word. */
internal fun streakUnit(n: Int, arabic: Boolean) = if (!arabic) "Day streak" else when { n == 1 -> "يوم"; n == 2 -> "يومان متتاليان"; n % 100 in 3..10 -> "أيام متتالية"; n % 100 in 11..99 -> "يومًا متتاليًا"; else -> "يوم متتالٍ" }

private val outer = PathParser().parsePathString("M42 2c4 17 30 31 30 60 0 21-14 36-32 36S8 84 8 63c0-14 7-22 12-31 2 7 5 11 9 13C27 29 31 13 42 2z")
private val inner = PathParser().parsePathString("M42 50c2 10 15 16 15 30 0 10-7 17-17 17s-17-7-17-17c0-8 5-12 8-17 1 4 3 6 5 7 0-8 1-14 6-20z")
@Composable
private fun BigFlame(height: Dp) = Canvas(Modifier.size(height * 0.8f, height)) {
    fun fade(a: Long, b: Long, top: Float, end: Float) = Brush.verticalGradient(listOf(hex(a), hex(b)), top, end)
    scale(size.width / 80, size.height / 100, Offset.Zero) { drawPath(outer.toPath(), fade(0xF59A5C, 0xE4602A, 2f, 98f)); drawPath(inner.toPath(), fade(0xF7C08A, 0xFBDDB0, 50f, 97f)) }
}

/** 276 by 372. [plain]: no ground, for putting over your own photo. */
@Composable
fun StreakCard(n: Int, since: Moment, plain: Boolean) = CompositionLocalProvider(LocalDark provides true, LocalStill provides true) {
    val said = tr("%lld day streak", n); val white = always(0xFFFFFF)
    Box(Modifier.size(276.dp, 372.dp).clearAndSetSemantics { contentDescription = said }.then(if (plain) Modifier else Modifier.clip(RoundedCornerShape(26.dp)).drawBehind {
        // An ellipse from the top: 110% as wide as the card and 75% as high.
        val r = size.width * 1.1f
        scale(1f, size.height * 0.75f / r, Offset(size.width / 2, 0f)) { drawRect(Brush.radialGradient(0f to hex(0xC65F26), 0.52f to hex(0x5A3019), 1f to hex(0x14181B), center = Offset(size.width / 2, 0f), radius = r), size = androidx.compose.ui.geometry.Size(size.width, size.height * 3)) }
    })) {
        val dark = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 8f), 34f)
        Column(Modifier.fillMaxWidth().padding(top = 54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BigFlame(128.dp)
            Box(Modifier.offset(y = (-34).dp).height(82.dp), Alignment.Center) { W("$n", 82.0, FontWeight.ExtraBold, white, face = Face.NUMBER, lines = 1, shadow = dark) }
            Column(Modifier.offset(y = (-24).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                W(streakUnit(n, isArabic), 22.0, FontWeight.SemiBold, white, lines = 1, shadow = if (plain) dark else null)
                W(tr("Since %@", dayMonthYear(since, isArabic)), 13.5, color = if (plain) white else always(0xC9CED1), modifier = Modifier.padding(top = 5.dp), lines = 1, shadow = if (plain) dark else null)
            }
        }
        LeftToRight { Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (!isArabic) WateenMark(17.dp, white, ring = false); W(if (isArabic) "وتين" else "Wateen", 13.0, FontWeight.SemiBold, white, lines = 1, shadow = if (plain) dark else null) } }
    }
}

@Composable
fun StreakShareSheet(n: Int, since: Moment, close: () -> Unit) = FullSheet { CompositionLocalProvider(LocalDark provides true) { FixedSheet(close, 0.86f, false) {
    val context = LocalContext.current; val words = LocalWords.current; val scope = rememberCoroutineScope()
    var plain by remember { mutableStateOf(false) }; var done by remember { mutableStateOf<String?>(null) }
    val layer = rememberGraphicsLayer()
    // Drawn out of sight at four times its size, whatever this screen's own sharpness.
    CompositionLocalProvider(LocalDensity provides Density(4f, 1f)) { Box(Modifier.size(0.dp)) { Box(Modifier.requiredSize(276.dp, 372.dp).absoluteOffset((-2000).dp).drawWithContent { layer.record(size = IntSize(1104, 1488)) { this@drawWithContent.drawContent() } }) { StreakCard(n, since, plain) } } }
    fun picture(then: suspend (File) -> Unit) { scope.launch { runCatching { val b = layer.toImageBitmap().asAndroidBitmap(); then(withContext(Dispatchers.IO) { keep(context, b) }) } } }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to hex(0x2B3237), 0.38f to hex(0x171C20), 1f to hex(0x0E1214))).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 40.dp, bottom = 24.dp).aboveNavigation()) {
        W(tr("Share your streak"), 23.0, FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Box(Modifier.padding(top = 20.dp).fillMaxWidth(), Alignment.Center) { StreakCard(n, since, plain) }
        Row(Modifier.padding(top = 22.dp).fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, Alignment.CenterVertically) { W(tr("Without the background"), 16.0, modifier = Modifier.weight(1f)); Switch(plain) { plain = it; done = null } }
        Row(Modifier.padding(top = 26.dp).fillMaxWidth()) {
            Key(if (done == "copy") "Copied" else "Copy", if (done == "copy") Icon.CHECK else Icon.COPY, 0xFFFFFF, 0x101214) { picture { copy(context, it); done = "copy" } }
            Key(if (done == "save") "Saved" else "Save", if (done == "save") Icon.CHECK else Icon.TO_TRAY, 0xFFFFFF, 0x101214) { picture { if (withContext(Dispatchers.IO) { save(context, it) }) done = "save" } }
            Key("Message", Icon.SPEECH, 0x2FC75A, 0xFFFFFF) { picture { message(context, it, words.tr("I'm on a %lld day streak with Wateen.", n)) } }
            Key("More", Icon.SHARE, 0x34393C, 0xFFFFFF) { picture { shareFile(context, it, "image/png") } }
        }
    }
} } }

@Composable
private fun RowScope.Key(title: String, icon: Icon, fill: Long, ink: Long, tap: () -> Unit) = Column(Modifier.weight(1f).tap(onClick = tap), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Box(Modifier.size(54.dp).background(hex(fill), RoundedCornerShape(15.dp)), Alignment.Center) { Glyph(icon, 24.dp, always(ink), 1.9.dp) }
    W(tr(title), 13.5, lines = 1, shrinkTo = 0.7)
}

private fun keep(c: Context, b: Bitmap): File = File(File(c.cacheDir, "shared").apply { mkdirs() }, "Wateen streak.png").also { f -> f.outputStream().use { (if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b).compress(Bitmap.CompressFormat.PNG, 100, it) } }
private fun uri(c: Context, f: File) = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
private fun copy(c: Context, f: File) = c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newUri(c.contentResolver, "Wateen", uri(c, f)))
/** Into the phone's own pictures; no permission is needed for adding one. */
private fun save(c: Context, f: File): Boolean = runCatching {
    val all = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val at = c.contentResolver.insert(all, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "Wateen streak.png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png"); put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Wateen") })!!
    c.contentResolver.openOutputStream(at)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
}.isSuccess
/** In the phone's messages app; the usual list when it has none. */
private fun message(c: Context, f: File, text: String) {
    val at = uri(c, f); val app = Telephony.Sms.getDefaultSmsPackage(c) ?: return shareFile(c, f, "image/png")
    runCatching { c.startActivity(Intent(Intent.ACTION_SEND).setPackage(app).setType("image/png").putExtra(Intent.EXTRA_STREAM, at).putExtra(Intent.EXTRA_TEXT, text).apply { clipData = ClipData.newRawUri(null, at) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { shareFile(c, f, "image/png") }
}
