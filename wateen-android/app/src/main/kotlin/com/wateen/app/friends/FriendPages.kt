package com.wateen.app.friends

import android.content.ClipData
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.wateen.app.alarm.BarcodeCamera
import com.wateen.app.claude.relative
import com.wateen.app.design.*
import com.wateen.app.home.PendingNote
import com.wateen.app.pages.*
import com.wateen.app.profile.LocalShareText
import com.wateen.app.settings.Field
import com.wateen.app.settings.LocalChoices
import com.wateen.app.settings.LocalProfile
import com.wateen.app.settings.LocalSettings
import com.wateen.app.settings.OutlinedPill
import com.wateen.app.settings.SettingsNote
import com.wateen.app.settings.SettingsPage
import com.wateen.app.settings.settingsFill
import com.wateen.shared.friends.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Friends (FriendsViews.swift): the list, adding someone, and what each friend sees. A friend's own page is in FriendPage.kt.

/** "friends", "friend/<id>", "friendTrend/<id>/<what>", "friendShare/<id>" (or "found"), "friendAdd", "friendEnter/<code>". */
val friendPages = setOf("friends", "friend", "friendTrend", "friendShare", "friendAdd", "friendEnter")

@Composable
fun FriendsPageOf(route: String, now: Moment) {
    val f = LocalFriends.current; val about = route.substringAfter('/', "")
    when (route.substringBefore('/')) {
        "friends" -> FriendsPage(f, now)
        "friend" -> f.friend(about)?.let { FriendPage(it, now) } ?: InnerPage("Friends") {}
        "friendTrend" -> f.friend(about.substringBefore('/'))?.let { FriendTrend(it, about.substringAfter('/'), now) } ?: InnerPage("Friends") {}
        "friendShare" -> SharePage(f, about)
        "friendAdd" -> AddFriendPage(f)
        "friendEnter" -> EnterCodePage(f, about)
    }
}

// Shared pieces

private val greys = hex(0x7E8A94) to hex(0x4B555D)
private val faces = listOf(hex(0x6D7BE0) to hex(0x4A4FA8), hex(0x3E9C8F) to hex(0x1F5F66), hex(0xC7795B) to hex(0x8A4350), hex(0x4E8FD0) to hex(0x2C5A94), hex(0xC9A04E) to hex(0x8A5F26))

/** A friend's first letter on their own colour; grey until you are connected. */
@Composable
fun Face(name: String, id: String?, size: Dp) {
    val (from, to) = if (id == null) greys else faces[(id.take(6).toIntOrNull(16) ?: 0) % faces.size]
    Box(Modifier.size(size).background(Brush.linearGradient(listOf(from, to)), CircleShape).clearAndSetSemantics {}, Alignment.Center) {
        W(name.ifEmpty { "?" }.let { it.substring(0, it.offsetByCodePoints(0, 1)) }.uppercase(), size.value * 0.42, FontWeight.SemiBold, always(0xFFFFFF), lines = 1)
    }
}
@Composable @ReadOnlyComposable fun friendName(name: String) = name.ifEmpty { tr("Friend") }

/** One thing asked of the server at a time, and what went wrong. */
class Doing(private val run: (suspend () -> Unit, (Exception) -> Unit, () -> Unit) -> Unit, private val words: Words) {
    var busy by mutableStateOf(false); private set
    var trouble by mutableStateOf<String?>(null)
    operator fun invoke(block: suspend () -> Unit) {
        if (busy) return
        busy = true; trouble = null
        run(block, { e -> trouble = words.tr((e as? FriendsException)?.let(FriendsStore::words) ?: com.wateen.shared.band.Note("The Friends server answered with an error. Try again later.")) }) { busy = false }
    }
}
@Composable
fun rememberDoing(): Doing {
    val scope = rememberCoroutineScope(); val words = LocalWords.current
    return remember(words) { Doing({ block, failed, done -> scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { failed(e) } finally { done() } } }, words) }
}
@Composable fun Trouble(d: Doing, modifier: Modifier = Modifier) { d.trouble?.let { W(it, 14.5, color = Palette.alert, modifier = modifier.fillMaxWidth(), align = TextAlign.Center) } }

private val quiet = Tone(0xE6E9EB, 0x31383D)
/** The mockups' wide keys: solid, quiet or outlined. */
@Composable
fun WideKey(title: String, look: Int = 0, color: Tone? = null, icon: Icon? = null, enabled: Boolean = true, modifier: Modifier = Modifier, tap: () -> Unit) {
    val shape = RoundedCornerShape(14.dp); val ink = color ?: if (look == 0) Palette.onInk else Palette.text
    Row(modifier.fillMaxWidth().graphicsAlpha(if (enabled) 1f else 0.4f).heightIn(min = 50.dp).tap(enabled = enabled, onClick = tap)
        .then(when (look) { 0 -> Modifier.background(Palette.ink.now, shape); 1 -> Modifier.background(quiet.now, shape); else -> Modifier.border(1.dp, Palette.text.now.copy(alpha = 0.22f), shape) }).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { if (icon != null) Glyph(icon, 19.dp, ink, 1.8.dp); Caps(title, 13.0, ink, align = TextAlign.Center) }
}

/** People at the top of Home, with a dot when someone wants to connect. */
@Composable
fun FriendsKey() {
    val f = LocalFriends.current; val go = LocalGo.current; val waiting = f.requests.isNotEmpty()
    val said = tr("Friends") + if (waiting) ", " + tr("Someone wants to connect") else ""
    Box(Modifier.size(28.dp, 32.dp).clearAndSetSemantics { contentDescription = said }.tap { go("friends") }, Alignment.Center) {
        Glyph(Icon.FRIENDS, 22.dp, Palette.text2, 1.6.dp)
        if (waiting) Box(Modifier.align(Alignment.TopEnd).offset(1.dp, 4.dp).size(8.5.dp).background(Palette.activity.now, CircleShape).border(1.2.dp, Palette.background.now, CircleShape))
    }
}

/** Profile's row. */
@Composable
fun FriendsRow(modifier: Modifier) {
    val f = LocalFriends.current; val go = LocalGo.current; val n = f.state.friends.count { !it.waiting }
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp).tap { go("friends") }.card(12.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Caps(tr("Friends"), 13.0, modifier = Modifier.weight(1f))
        Glyph(Icon.FRIENDS, 20.dp, Palette.text2, 1.6.dp); if (n > 0) W("$n", 16.0); Glyph(Icon.FORWARD, 15.dp, Palette.text2, 1.8.dp, Modifier.padding(start = 6.dp))
    }
}

/** The day a friend's "today" is: after midnight, theirs is still yesterday until they have slept. */
fun friendToday(p: FriendPack?, now: Moment, cal: Cal = Cal()): String {
    val key = FriendNumbers.key(now)
    if (p == null || p.days.any { it.day == key } || now.since(cal.startOfDay(now)) >= 4 * 3600) return key
    return FriendNumbers.key(cal.startOfDay(now, -1))
}

// The list

@Composable
fun FriendsPage(f: FriendsStore, now: Moment) {
    val go = LocalGo.current; val doing = rememberDoing()
    LaunchedEffect(f.ready) { f.load(); if (f.ready) while (true) { doing { f.sync() }; delay(60_000) } }
    val friends = f.state.friends; val tools = LocalSettings.current
    // A friend's alerts need this phone's leave to show.
    val alerted = friends.any { it.pack?.alerting == true }; val still = LocalStill.current
    LaunchedEffect(alerted) { if (alerted && !still) tools.notices() }
    InnerPage("Friends", trailing = { if (f.ready) Box(Modifier.size(34.dp, 44.dp).tap(tr("Add a friend")) { go("friendAdd") }, Alignment.Center) { Glyph(Icon.PLUS, 24.dp, Palette.text, 2.dp) } }) {
        if (!f.ready) return@InnerPage Empty(if (f.isDemo) "Friends is off in demo mode" else "Friends isn't ready yet", if (f.isDemo) "Turn off demo mode in Settings to use it." else "It opens once Wateen's Friends server is on.", null)
        if (!f.loaded) return@InnerPage
        for (r in f.requests) Row(Modifier.padding(top = 14.dp).fillMaxWidth().tap { go("friendShare/${r.id}") }.card(14.dp).border(1.dp, Palette.activity.now.copy(alpha = 0.45f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Face(r.name, null, 42.dp)
            Column(Modifier.weight(1f)) { W(tr("%@ wants to connect", friendName(r.name)), 16.0, FontWeight.SemiBold); W(tr("Choose what %@ can see", friendName(r.name)), 13.5, color = Palette.text2) }
            Glyph(Icon.FORWARD, 15.dp, Palette.text2, 1.8.dp)
        }
        Trouble(doing, Modifier.padding(top = 14.dp))
        if (friends.isEmpty()) { if (f.requests.isEmpty()) Empty("See how your friends are doing", "Add a friend to see each other's sleep, recovery and strain. You choose what each one sees.") { go("friendAdd") }; return@InnerPage }
        val here = friends.filter { !it.waiting }
        if (here.isNotEmpty()) Row(Modifier.padding(top = 26.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { W(tr("Today"), 21.0, FontWeight.SemiBold, modifier = Modifier.semantics { heading() }); W(tr(if (here.size == 1) "%lld friend" else "%lld friends", here.size), 14.0, color = Palette.text2) }
        for (x in here) FriendCard(x, now) { go("friend/${x.id}") }
        for (x in friends.filter { it.waiting }) Row(Modifier.padding(top = 12.dp).fillMaxWidth().tap { go("friendShare/${x.id}") }.card(14.dp).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Face(x.name, null, 38.dp)
            Column(Modifier.weight(1f)) { W(friendName(x.name), 17.0, FontWeight.SemiBold); W(tr("Waiting for an answer"), 13.0, color = Palette.text2) }
            Glyph(Icon.FORWARD, 15.dp, Palette.text2, 1.8.dp)
        }
    }
}

@Composable
private fun Empty(title: String, text: String, add: (() -> Unit)?) = Column(Modifier.fillMaxWidth().padding(top = 90.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Glyph(Icon.FRIENDS, 52.dp, Palette.text2, 1.6.dp)
    W(tr(title), 21.0, FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp).semantics { heading() }, align = TextAlign.Center)
    W(tr(text), 16.0, color = Palette.body, align = TextAlign.Center)
    if (add != null) {
        WideKey(tr("Add a friend"), modifier = Modifier.padding(top = 22.dp), tap = add)
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { Glyph(Icon.LOCK, 16.dp, Palette.text2, 1.6.dp); W(tr("Your data is locked on this phone before it is sent. Only your friend's phone can open it."), 13.5, color = Palette.text2, modifier = Modifier.weight(1f, false)) }
    }
}

/** What the line under a friend's name says. */
@Composable
private fun friendLine(f: Friend, now: Moment): String {
    val p = f.pack ?: return tr("Nothing shared yet")
    if (p.paused) return tr("Sharing is paused")
    val daily = ShareItem.daily.filter { it != ShareItem.ASLEEP && p.shares(it) }.map { tr(shortName(it)) }
    return when (daily.size) { 3 -> tr("Updated %@", relative(Moment(p.sent / 1000), now, isArabic)); 2 -> tr("Shares %@ and %@", daily[0], daily[1]); 1 -> tr("Shares %@", daily[0]); else -> tr("Updated %@", relative(Moment(p.sent / 1000), now, isArabic)) }
}
private fun shortName(i: ShareItem) = when (i) { ShareItem.SLEEP -> "Sleep"; ShareItem.RECOVERY -> "Recovery"; ShareItem.STRAIN -> "Strain"; else -> title(i) }

@Composable
private fun FriendCard(f: Friend, now: Moment, open: () -> Unit) = Column(Modifier.padding(top = 12.dp).fillMaxWidth().tap(onClick = open).card(14.dp).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 15.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Face(f.name, f.id, 38.dp)
        Column(Modifier.weight(1f)) { W(friendName(f.name), 17.0, FontWeight.SemiBold, lines = 1, shrinkTo = 0.7); f.pack?.nowAt(now.t * 1000)?.let { NowLine(it, 13.0) } ?: W(friendLine(f, now), 13.0, color = Palette.text2) }
        Glyph(Icon.FORWARD, 15.dp, Palette.text2, 1.8.dp)
    }
    Spacer(Modifier.height(14.dp))
    val day = friendToday(f.pack, now); Trio(f.pack?.days?.firstOrNull { it.day == day }, 66.dp, 5.5.dp, 19.0)
}

/** Sleep, Recovery and Strain as rings; a dash for what isn't there. [open]: a tap on one. */
@Composable
fun Trio(d: FriendDay?, size: Dp, line: Dp, text: Double, open: ((String) -> Unit)? = null) = Row(Modifier.fillMaxWidth()) {
    @Composable fun cell(name: String, what: String, share: Double?, tone: Tone, value: String?) = Column(Modifier.weight(1f).then(if (open != null && value != null) Modifier.tap(tr(name)) { open(what) } else Modifier).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Dial(share, tone, size, line) { W(value ?: "–", text, FontWeight.Bold, if (value == null) Palette.text2 else Palette.text, face = Face.NUMBER, lines = 1) }
        Caps(tr(name), 10.5, Palette.text2, Modifier.padding(top = 8.dp), lines = 1)
    }
    cell("Sleep", "sleep", d?.sleepScore?.let { it / 100.0 }, Palette.sleep, d?.sleepScore?.let { "$it%" })
    cell("Recovery", "recovery", d?.recovery?.let { it / 100.0 }, d?.recovery?.let(Palette::recovery) ?: Palette.recoveryHigh, d?.recovery?.let { "$it%" })
    cell("Strain", "strain", d?.strain?.let { it / 21 }, Palette.activity, d?.strain?.let { decimal(it) })
}

// Adding

@Composable
fun AddFriendPage(f: FriendsStore) {
    val go = LocalGo.current; val me = LocalProfile.current; val edit = LocalSettings.current.edit; val share = LocalShareText.current; val words = LocalWords.current
    val doing = rememberDoing(); val clip = LocalClipboard.current; val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }; var invite by remember { mutableStateOf<FriendInvite?>(null) }; var copied by remember { mutableStateOf(false) }
    LaunchedEffect(me.name) { if (me.name.isNotBlank() && invite == null) doing { invite = f.doing { invite(me.name) } } }
    val code = invite?.let { FriendCode(it.code) }
    InnerPage("Add a friend", bottom = {
        if (me.name.isNotBlank()) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aboveNavigation().padding(horizontal = 16.dp).padding(bottom = 20.dp), Arrangement.spacedBy(10.dp)) {
            WideKey(tr("Send the code"), enabled = code != null) { code?.let { share(words.tr("Add me as a friend in Wateen with this code: %@", it.shown) + "\n" + it.scanned) } }
            WideKey(tr("Scan or enter a code"), 2, icon = Icon.SCAN, modifier = Modifier.background(Palette.background.now, RoundedCornerShape(14.dp))) { go("friendEnter") }
        }
    }) {
        if (me.name.isBlank()) return@InnerPage Column(Modifier.padding(top = 30.dp).fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            W(tr("What should your friends call you?"), 21.0, FontWeight.SemiBold)
            Field(typed, tr("Your name"), Modifier.fillMaxWidth().background(settingsFill.now, RoundedCornerShape(12.dp)).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 14.dp)) { typed = it.take(40) }
            WideKey(tr("Continue"), enabled = FriendText.clean(typed).isNotEmpty()) { edit(me.copy(name = FriendText.clean(typed))) }
        }
        W(tr("Your friend scans this with Wateen. You both choose what to share."), 16.0, color = Palette.body, modifier = Modifier.padding(top = 10.dp, bottom = 22.dp).padding(horizontal = 20.dp).fillMaxWidth(), align = TextAlign.Center)
        Box(Modifier.align(Alignment.CenterHorizontally).size(262.dp).background(Color.White, RoundedCornerShape(26.dp)).clearAndSetSemantics { contentDescription = words.tr("Your friend code as a picture to scan") }, Alignment.Center) { if (code != null) QRPicture(code.scanned, 214.dp) }
        Row(Modifier.padding(top = 22.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                W(tr("Or send this code"), 13.0, color = Palette.text2)
                LeftToRight { W(code?.shown ?: "···· ····", 25.0, FontWeight.Bold, face = Face.NUMBER, tracking = 2.0, lines = 1) }
            }
            if (code != null) Box(Modifier.size(44.dp).tap(tr(if (copied) "Copied" else "Copy")) { scope.launch { clip.setClipEntry(ClipEntry(ClipData.newPlainText("Wateen", code.shown))) }; copied = true }, Alignment.Center) { Glyph(if (copied) Icon.CHECK else Icon.COPY, 23.dp, Palette.text, 1.7.dp) }
        }
        W(tr("Works once, for 24 hours."), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 9.dp).fillMaxWidth(), align = TextAlign.Center)
        Trouble(doing, Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(130.dp))
    }
}

/** The code as rounded squares with the mark in the middle; the strongest error correction leaves room for it. */
@Composable
fun QRPicture(text: String, size: Dp) = LeftToRight {
    val m = remember(text) { Encoder.encode(text, ErrorCorrectionLevel.H).matrix }
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val n = m.width; val u = this.size.width / n; val ink = hex(0x101214); val mid = (n - 1) / 2f
            fun eye(r: Int, c: Int) = (r < 7 || r >= n - 7) && c < 7 || r < 7 && c >= n - 7
            for (r in 0 until n) for (c in 0 until n) if (m[c, r].toInt() == 1 && !eye(r, c) && (r - mid) * (r - mid) + (c - mid) * (c - mid) > 9.6f) drawRoundRect(ink, Offset(c * u, r * u), Size(u * 0.94f, u * 0.94f), CornerRadius(u * 0.3f))
            for ((r, c) in listOf(0 to 0, 0 to n - 7, n - 7 to 0)) {
                drawRoundRect(ink, Offset((c + 0.5f) * u, (r + 0.5f) * u), Size(6 * u, 6 * u), CornerRadius(1.6f * u), style = Stroke(u))
                drawRoundRect(ink, Offset((c + 2) * u, (r + 2) * u), Size(3 * u, 3 * u), CornerRadius(0.8f * u))
            }
        }
        Box(Modifier.size(40.dp).background(hex(0x1B2140), CircleShape).border(2.dp, hex(0x6E7BFF), CircleShape), Alignment.Center) { WateenMark(22.dp, always(0xFFFFFF), ring = false) }
    }
}

@Composable
fun EnterCodePage(f: FriendsStore, given: String) {
    val go = LocalGo.current; val doing = rememberDoing(); val context = androidx.compose.ui.platform.LocalContext.current; val me = LocalProfile.current
    fun allowed() = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var ready by remember { mutableStateOf(allowed()) }; var asked by remember { mutableStateOf(ready) }; var broken by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf(FriendCode.of(given)?.shown.orEmpty()) }
    fun find(text: String) { if (!doing.busy) doing { f.found = f.doing { this.find(text) }; go("="); go("friendShare/found") } }
    if (!LocalStill.current && given.isEmpty()) {
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ready = it; asked = true }
        LaunchedEffect(Unit) { if (!ready) ask.launch(android.Manifest.permission.CAMERA) }
    } else asked = true
    LaunchedEffect(given) { if (given.isNotEmpty() && me.name.isNotBlank()) find(given) }
    // Your own name goes with the request.
    if (me.name.isBlank()) return AddFriendPage(f)
    InnerPage("Scan or enter a code") {
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().imePadding(), Arrangement.spacedBy(16.dp)) {
            var last by remember { mutableStateOf("") }
            if (given.isEmpty()) { if (ready && !broken) BarcodeCamera(360.dp, { broken = true }) { c -> if (c != last) { last = c; find(c) } }
                else if (asked) PendingNote(tr("The camera isn't available. Allow it for Wateen in Settings, or type the code.")) }
            Field(typed, "K7RM 4XPD", Modifier.fillMaxWidth().background(settingsFill.now, RoundedCornerShape(12.dp)).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 14.dp), 22.0) { typed = it.take(40) }
            WideKey(tr(if (doing.busy) "Looking…" else "Continue"), enabled = !doing.busy && typed.isNotBlank()) { find(typed) }
            Trouble(doing)
        }
    }
}

// What one friend sees

fun title(i: ShareItem) = when (i) {
    ShareItem.SLEEP -> "Sleep"; ShareItem.RECOVERY -> "Recovery"; ShareItem.STRAIN -> "Strain and activities"; ShareItem.ASLEEP -> "Asleep or awake"; ShareItem.HEART -> "HRV and resting heart rate"; ShareItem.STRESS -> "Stress"; ShareItem.STEPS -> "Steps and calories"
    ShareItem.AGE -> "Wateen Age"; ShareItem.JOURNAL -> "Journal"; ShareItem.FOOD -> "Food and water"; ShareItem.CYCLE -> "Cycle"; ShareItem.LABS -> "Lab results"; ShareItem.WEIGHT -> "Weight"
}
private fun icon(i: ShareItem) = when (i) {
    ShareItem.SLEEP -> Icon.MOON_LINE; ShareItem.RECOVERY -> null; ShareItem.STRAIN -> Icon.FLAME_LINE; ShareItem.ASLEEP -> Icon.MOON_LINE; ShareItem.HEART -> Icon.HEART_LINE; ShareItem.STRESS -> Icon.PULSE; ShareItem.STEPS -> Icon.STEPS
    ShareItem.AGE -> Icon.CLOCK; ShareItem.JOURNAL -> Icon.BOOK_CLOSED; ShareItem.FOOD -> Icon.FORK; ShareItem.CYCLE -> Icon.DROP; ShareItem.LABS -> Icon.TUBES; ShareItem.WEIGHT -> Icon.SCALES
}

/** [who]: "found" for someone whose code was entered, a request's id, or a friend's. */
@Composable
fun SharePage(f: FriendsStore, who: String) {
    val go = LocalGo.current; val doing = rememberDoing(); val me = LocalProfile.current
    val found = f.found.takeIf { who == "found" }; val request = f.request(who); val friend = f.friend(who).takeIf { request == null }
    var fresh by remember { mutableStateOf(ShareChoice()) }; var removing by remember { mutableStateOf(false) }
    val name = friendName(found?.name ?: request?.name ?: friend?.name ?: "")
    if (found == null && request == null && friend == null) return InnerPage("Friends") {}
    val choice = friend?.choice ?: fresh
    fun set(c: ShareChoice) { if (friend == null) fresh = c else doing { f.choose(friend.id, c) } }
    InnerPage(tr("What %@ sees", name)) {
        W(tr(if (friend == null) "%@ sees this once you are both connected. You can change it any time." else "Only %@. Change it any time.", name), 14.5, color = Palette.text2, modifier = Modifier.padding(top = 2.dp).fillMaxWidth(), align = TextAlign.Center)
        Group("Daily scores", null, ShareItem.daily, choice, ::set)
        if (LocalChoices.current.hideRecovery) W(tr("Your sleep and recovery scores are hidden in Wateen, so they aren't sent."), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 8.dp))
        Group("Body", null, ShareItem.body, choice, ::set)
        Group("Private", "Off until you turn it on", ShareItem.private, choice, ::set)
        Head("How far back", null)
        Spans(choice.span) { set(choice.copy(span = it)) }
        SendAlerts(name, choice, ::set)
        if (friend == null) {
            Trouble(doing, Modifier.padding(top = 20.dp))
            WideKey(tr(if (doing.busy) "Connecting…" else if (request != null) "Accept" else "Ask to connect"), enabled = !doing.busy, modifier = Modifier.padding(top = 26.dp)) {
                doing { if (request != null) f.doing { accept(request, fresh) } else f.doing { request(found!!, me.name, fresh) }; f.found = null; go(""); f.syncIfDue(0.0) }
            }
            if (request != null) WideKey(tr("Decline"), 2, Palette.alert, enabled = !doing.busy, modifier = Modifier.padding(top = 10.dp)) { doing { f.doing { decline(request) }; go("") } }
            if (request != null) W(tr("Only accept someone you know."), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 10.dp).fillMaxWidth(), align = TextAlign.Center)
        } else {
            if (!friend.waiting) { Head(tr("%@ shares with you", name), null); W(sharedList(friend.pack), 16.0, color = Palette.body, modifier = Modifier.padding(top = 6.dp)) }
            if (friend.pack?.alerting == true) GetAlerts(name, friend) { k -> doing { f.doing { hush(friend.id, k) } } }
            Trouble(doing, Modifier.padding(top = 20.dp))
            if (!friend.waiting) WideKey(tr(if (choice.paused) "Resume sharing" else "Pause sharing"), 1, modifier = Modifier.padding(top = 26.dp)) { set(choice.copy(paused = !choice.paused)) }
            WideKey(tr(if (friend.waiting) "Cancel the request" else "Remove %@", name), 2, Palette.alert, enabled = !doing.busy, modifier = Modifier.padding(top = if (friend.waiting) 26.dp else 10.dp)) { removing = true }
            if (!friend.waiting) W(tr("%@ gets nothing new after this, but may keep what was already shown.", name), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 10.dp).fillMaxWidth(), align = TextAlign.Center)
        }
    }
    if (removing && friend != null) RemoveFriend(friend, { removing = false }) { doing { f.doing { remove(friend.id) }; go("friends") } }
}

@Composable
fun RemoveFriend(f: Friend, close: () -> Unit, remove: () -> Unit) = FullSheet {
    Question(tr(if (f.waiting) "Cancel the request?" else "Remove %@?", friendName(f.name)), tr(if (f.waiting) "Your request is taken back." else "You stop seeing each other's numbers."), tr(if (f.waiting) "Cancel the request" else "Remove"), true, close) { close(); remove() }
}

@Composable
private fun sharedList(p: FriendPack?): String {
    if (p == null) return tr("Nothing shared yet"); if (p.paused) return tr("Sharing is paused")
    return ShareItem.entries.filter(p::shares).map { tr(title(it)) }.joinToString(if (isArabic) "، " else ", ").ifEmpty { tr("Nothing shared yet") }
}

@Composable
internal fun Head(title: String, note: String?) = Row(Modifier.padding(top = 24.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { W(tr(title), 19.0, FontWeight.SemiBold, modifier = Modifier.semantics { heading() }); if (note != null) W(tr(note), 13.5, color = Palette.text2) }

@Composable
private fun Group(title: String, note: String?, items: List<ShareItem>, c: ShareChoice, set: (ShareChoice) -> Unit) {
    Head(title, note)
    Column(Modifier.padding(top = 9.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 2.dp)) {
        items.forEachIndexed { n, i ->
            if (n > 0) Rule()
            SwitchRow(tr(title(i)), icon(i), c.has(i)) { set(c.turn(i, it)) }
        }
    }
}
/** [icon]: null draws Recovery's open ring. */
@Composable
internal fun SwitchRow(text: String, icon: Icon?, on: Boolean, mark: Boolean = true, turn: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    if (mark) { if (icon != null) Glyph(icon, 20.dp, Palette.text2, 1.7.dp) else OpenRing() }
    W(text, 16.0, modifier = Modifier.weight(1f).padding(vertical = 6.dp)); Switch(on, Palette.brand, turn)
}
@Composable private fun OpenRing() { val c = Palette.text2.now; Canvas(Modifier.size(20.dp)) { val w = 1.7.dp.toPx(); val m = 3.dp.toPx(); drawArc(c, 270f, 290f, false, Offset(m, m), Size(size.width - 2 * m, size.height - 2 * m), style = Stroke(w, cap = StrokeCap.Round)) } }

private val spans = listOf(ShareSpan.TODAY to "Today", ShareSpan.WEEK to "7 days", ShareSpan.MONTH to "30 days", ShareSpan.ALL to "All")
@Composable
private fun Spans(picked: ShareSpan, pick: (ShareSpan) -> Unit) = Row(Modifier.padding(top = 9.dp).fillMaxWidth().background(quiet.now, RoundedCornerShape(11.dp)).padding(3.dp)) {
    for ((s, name) in spans) Box(Modifier.weight(1f).heightIn(min = 36.dp).semantics { selected = s == picked }.tap { pick(s) }.background(if (s == picked) Tone(0xFFFFFF, 0x59616A).now else Color.Transparent, RoundedCornerShape(9.dp)), Alignment.Center) {
        W(tr(name), 14.0, if (s == picked) FontWeight.SemiBold else FontWeight.Medium, if (s == picked) Palette.text else Palette.text2, lines = 1)
    }
}

// Settings > Friends

@Composable
fun FriendsSettings() = SettingsPage("Friends") {
    val f = LocalFriends.current; val go = LocalGo.current; val doing = rememberDoing(); var asking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { f.load() }
    OutlinedPill("Open Friends") { go("friends") }
    SettingsNote("Your data is locked on this phone before it is sent. Only your friend's phone can open it, and the server can't read it. Friends isn't in backups: on a new phone, add your friends again.")
    if (f.ready) { OutlinedPill(if (doing.busy) "Turning off…" else "Turn off Friends", Palette.alert, !doing.busy) { asking = true }; SettingsNote("Removes all your friends and deletes everything of yours from the server.") }
    Trouble(doing)
    if (asking) FullSheet { Question("Turn off Friends?", "All your friends are removed, and everything of yours is deleted from the server.", "Turn off", true, { asking = false }) { asking = false; doing { f.leave() } } }
}
