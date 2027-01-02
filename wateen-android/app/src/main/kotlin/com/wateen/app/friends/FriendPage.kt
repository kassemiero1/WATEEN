package com.wateen.app.friends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wateen.app.design.*
import com.wateen.app.home.Spark
import com.wateen.app.home.WeekPoint
import com.wateen.app.pages.*
import com.wateen.shared.friends.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment

// One friend's day (FriendView.swift), and one number of theirs over time.

/** A number a friend shares, with its name, unit and look. */
enum class FriendMetric(val key: String, val title: String, val unit: String, val item: ShareItem, val tone: Tone, val of: (FriendDay) -> Double?, val text: (Double) -> String) {
    SLEEP("sleep", "Sleep", "%", ShareItem.SLEEP, Palette.sleep, { it.sleepScore?.toDouble() }, { decimal(it, 0) }),
    RECOVERY("recovery", "Recovery", "%", ShareItem.RECOVERY, Palette.recoveryHigh, { it.recovery?.toDouble() }, { decimal(it, 0) }),
    STRAIN("strain", "Strain", "", ShareItem.STRAIN, Palette.activity, { it.strain }, { decimal(it) }),
    HRV("hrv", "HRV", "ms", ShareItem.HEART, Palette.hrv, { it.hrv?.toDouble() }, { decimal(it, 0) }),
    RESTING("resting", "Resting HR", "bpm", ShareItem.HEART, Palette.streak, { it.restingHR?.toDouble() }, { decimal(it, 0) }),
    STEPS("steps", "Steps", "", ShareItem.STEPS, Palette.activity, { it.steps?.toDouble() }, { grouped(it) }),
    BURNED("burned", "Calories", "", ShareItem.STEPS, Palette.activity, { it.burned?.toDouble() }, { grouped(it) }),
    STRESS("stress", "Stress", "", ShareItem.STRESS, Palette.hrv, { it.stress }, { decimal(it) });
    companion object { val tiles = listOf(HRV, RESTING, STEPS, BURNED, STRESS) }
}

/** "yyyy-MM-dd" as a day here, at noon so no clock change moves it. */
fun dayOf(key: String): Moment = Moment(java.time.LocalDate.parse(key).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toEpochSecond().toDouble())

@Composable
fun FriendPage(f: Friend, now: Moment) {
    val go = LocalGo.current; val store = LocalFriends.current; val doing = rememberDoing(); val p = f.pack; val name = friendName(f.name); val words = LocalWords.current
    var back by remember { mutableIntStateOf(0) }; var menu by remember { mutableStateOf(false) }; var removing by remember { mutableStateOf(false) }
    val cal = Cal(); val today = friendToday(p, now, cal); val noon = dayOf(today)
    val day = FriendNumbers.key(cal.startOfDay(noon, -back)); val d = p?.days?.firstOrNull { it.day == day }
    val first = p?.days?.firstOrNull()?.day
    InnerPage(name, trailing = { Box(Modifier.size(34.dp, 44.dp).tap(tr("More")) { menu = true }, Alignment.Center) {
        Glyph(Icon.MORE, 22.dp, Palette.text, 2.4.dp)
        if (menu) DropMenu({ menu = false }, listOf(Line(words.tr("What %@ sees", name), Icon.EYE) { go("friendShare/${f.id}") }, Line(words.tr(if (f.choice.paused) "Resume sharing" else "Pause sharing"), if (f.choice.paused) Icon.PLAY else Icon.PAUSE) { doing { store.choose(f.id, f.choice.copy(paused = !f.choice.paused)) } },
            null, Line(words.tr("Remove %@", name), Icon.TRASH, danger = true) { removing = true }))
    } }) {
        if (p == null || p.paused || p.items.isEmpty()) return@InnerPage Column(Modifier.fillMaxWidth().padding(top = 90.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Face(f.name, f.id, 76.dp)
            W(tr(if (p?.paused == true) "Sharing is paused" else "Nothing shared yet"), 21.0, FontWeight.SemiBold, align = TextAlign.Center)
            W(tr(if (p?.paused == true) "New numbers show here when %@ resumes." else "Numbers show here once %@ opens Wateen.", name), 16.0, color = Palette.body, align = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
            DayArrow(Icon.BACK, "Previous day", first != null && day > first) { back++ }
            W(if (back == 0) tr("Today") else dayTitle(dayOf(day), isArabic), 15.0, FontWeight.SemiBold, modifier = Modifier.widthIn(min = 96.dp), align = TextAlign.Center, lines = 1)
            DayArrow(Icon.FORWARD, "Next day", back > 0) { back-- }
        }
        if (back == 0) p.nowAt(now.t * 1000)?.let { NowLine(it, 14.5, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) }
        Trio(d, 98.dp, 8.dp, 29.0) { go("friendTrend/${f.id}/$it") }
        Trouble(doing, Modifier.padding(top = 12.dp))
        AlertCard(p.alerts.orEmpty().filter { it.day == day })
        if (p.shares(ShareItem.AGE) && p.age != null) Row(Modifier.padding(top = 22.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 13.dp).semantics(mergeDescendants = true) {}, Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Caps(tr("Wateen Age"), 12.0); Number(decimal(p.age!!), tr("years"), 22.0)
        }
        if (p.shares(ShareItem.SLEEP)) Night(d, if (back == 0) "Last night" else "Sleep")
        val tiles = FriendMetric.tiles.filter { p.shares(it.item) }
        for (pair in tiles.chunked(2)) Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
            for (m in pair) Tile(m, d, (6 downTo 0).mapNotNull { b -> val k = FriendNumbers.key(cal.startOfDay(dayOf(day), -b)); p.days.firstOrNull { it.day == k }?.let(m.of)?.let { WeekPoint(b, it) } }, Modifier.weight(1f)) { go("friendTrend/${f.id}/${m.key}") }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
        if (p.shares(ShareItem.STRAIN)) Moves(d?.activities.orEmpty())
        if (p.shares(ShareItem.JOURNAL)) d?.journal?.let { j -> Lines("Journal", j.map { tr(it.title) to tr(if (it.yes) "Yes" else "No") }) }
        if (p.shares(ShareItem.FOOD) && d != null) Lines("Food and water", listOfNotNull(d.eaten?.let { tr("Food") to unit(grouped(it.toDouble()), "kcal") }, d.protein?.let { tr("Protein") to unit("$it", "g") }, d.carbs?.let { tr("Carbs") to unit("$it", "g") }, d.fat?.let { tr("Fat") to unit("$it", "g") },
            d.water?.let { tr("Water") to unit(grouped(it.toDouble()), "ml") }, d.caffeine?.let { tr("Caffeine") to unit("$it", "mg") }))
        if (p.shares(ShareItem.CYCLE) && d?.cycleDay != null) Lines("Cycle", listOf(tr("Day %lld", d.cycleDay!!) to (d.cyclePhase?.let { tr(phase(it)) } ?: "")))
        if (p.shares(ShareItem.WEIGHT)) p.days.lastOrNull { it.weight != null && it.day <= day }?.weight?.let { Lines("Weight", listOf(tr("Weight") to unit(decimal(it), "kg"))) }
        if (p.shares(ShareItem.LABS)) p.labs?.let { l -> Lines("Lab results", l.map { tr(it.id) to ("\u2066" + decimal(it.value, if (it.value % 1.0 == 0.0) 0 else 1) + " " + it.unit + "\u2069") }) }
        W(tr("Updated %@", com.wateen.app.claude.relative(Moment(p.sent / 1000), now, isArabic)), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 18.dp).fillMaxWidth(), align = TextAlign.Center)
    }
    if (removing) RemoveFriend(f, { removing = false }) { doing { store.doing { remove(f.id) }; go("") } }
}

@Composable @ReadOnlyComposable private fun unit(v: String, u: String) = v + " " + tr(u)
private fun phase(s: String) = when (s) { "menstrual" -> "Menstrual"; "follicular" -> "Follicular"; "ovulation" -> "Ovulation"; else -> "Luteal" }

@Composable
private fun Number(v: String, unit: String, size: Double) = NumberAndUnit(unit.ifEmpty { null }) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { W(v, size, FontWeight.Bold, modifier = Modifier.alignByBaseline(), face = Face.NUMBER, lines = 1); if (unit.isNotEmpty()) W(unit, 13.0, color = Palette.text2, modifier = Modifier.alignByBaseline(), lines = 1) }
}

private val awakeTint = Tone(0x8B9297, 0x8B9297)
@Composable
private fun Night(d: FriendDay?, title: String) = Column(Modifier.padding(top = 12.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 15.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Caps(tr(title), 12.0); W(d?.asleep?.let { clock(it.toDouble()) } ?: "–", 22.0, FontWeight.Bold, face = Face.NUMBER) }
    val parts = listOf("Awake" to d?.awake, "Light" to d?.light, "Deep" to d?.deep, "REM" to d?.rem); val tints = listOf(awakeTint.now, StageTint.light, StageTint.deep, StageTint.rem)
    if (parts.all { it.second == null }) return@Column
    Row(Modifier.padding(top = 13.dp, bottom = 12.dp).fillMaxWidth(), Arrangement.spacedBy(3.dp)) { parts.forEachIndexed { i, (_, v) -> if (v != null && v > 0) Box(Modifier.weight(v.toFloat()).height(10.dp).background(tints[i], RoundedCornerShape(3.dp))) } }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { parts.forEachIndexed { i, (name, v) -> Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).background(tints[i], CircleShape)); W(tr(name), 13.0, color = Palette.text2, lines = 1) }
        W(v?.let { clock(it.toDouble()) } ?: "–", 17.0, FontWeight.Bold, face = Face.NUMBER)
    } } }
    if (d?.bed != null && d.wake != null) W(tr("%@ to %@", hour(d.bed!!), hour(d.wake!!)), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 10.dp))
}
/** "23:40" as this phone writes times. */
@Composable @ReadOnlyComposable
private fun hour(s: String) = timeText(Moment(java.time.LocalDate.now().atTime(java.time.LocalTime.parse(s)).atZone(java.time.ZoneId.systemDefault()).toEpochSecond().toDouble()), isArabic)

@Composable
private fun Tile(m: FriendMetric, d: FriendDay?, week: List<WeekPoint>, modifier: Modifier, open: () -> Unit) = Column(modifier.fillMaxHeight().tap(tr(m.title), onClick = open).card(14.dp).padding(horizontal = 14.dp, vertical = 13.dp)) {
    W(tr(m.title), 13.5, FontWeight.Medium, Palette.text2, lines = 1, shrinkTo = 0.7)
    Spacer(Modifier.height(3.dp)); val v = d?.let(m.of); Number(v?.let(m.text) ?: "–", if (v == null || m.unit.isEmpty()) "" else tr(m.unit), 25.0)
    if (week.size > 1) Spark(week, m.tone.now) else Spacer(Modifier.height(40.dp))
}

@Composable
private fun Moves(all: List<FriendActivity>) {
    W(tr("Activities"), 21.0, FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp).semantics { heading() })
    if (all.isEmpty()) W(tr("No activities this day."), 15.0, color = Palette.text2, modifier = Modifier.padding(top = 10.dp))
    val types = activityTypes()
    for (a in all) Row(Modifier.padding(top = 10.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 13.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val t = types.firstOrNull { it.id == a.id }
        Glyph(iconOf(t?.symbol), 22.dp, Palette.activity, 1.7.dp)
        Column(Modifier.weight(1f)) { W(if (t == null || a.name == t.name || a.name == "Activity") tr(if (a.name == "Activity") "Activity" else t?.name ?: a.name) else a.name, 16.0, FontWeight.Medium); W(hour(a.at) + " · " + duration(a.minutes.toDouble(), isArabic), 13.0, color = Palette.text2) }
        a.strain?.let { W(decimal(it), 18.0, FontWeight.Bold, face = Face.NUMBER) }
    }
}

@Composable
private fun Lines(title: String, rows: List<Pair<String, String>>) {
    if (rows.isEmpty()) return
    W(tr(title), 21.0, FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp).semantics { heading() })
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 4.dp)) {
        rows.forEachIndexed { i, (a, b) -> if (i > 0) Rule(); Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { W(a, 16.0, modifier = Modifier.weight(1f)); W(b, 16.0, FontWeight.SemiBold) } }
    }
}

/** One number over the days a friend shares. */
@Composable
fun FriendTrend(f: Friend, what: String, now: Moment) {
    val m = FriendMetric.entries.firstOrNull { it.key == what } ?: return InnerPage("") {}
    val p = f.pack; val cal = Cal(); val noon = dayOf(friendToday(p, now, cal)); val most = p?.span ?: 0
    val choices = listOf(7 to "7 days", 30 to "30 days", 180 to "6 months").filter { it.first <= maxOf(7, most) }
    var span by remember { mutableIntStateOf(if (most >= 30) 30 else 7) }; var picked by remember { mutableStateOf<Int?>(null) }
    val first = cal.startOfDay(noon, 1 - span)
    val points = remember(p, span) { p?.days.orEmpty().mapNotNull { d -> val b = cal.daysBetween(first, dayOf(d.day)); if (b in 0 until span) m.of(d)?.let { b to it } else null } }
    InnerPage(tr(m.title), titleView = null) {
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Face(f.name, f.id, 30.dp); W(friendName(f.name), 17.0, FontWeight.SemiBold) }
        if (choices.size > 1) Segments(choices, span, Modifier.padding(top = 16.dp)) { span = it; picked = null }
        if (points.isEmpty()) return@InnerPage W(tr("Nothing shared yet"), 16.0, color = Palette.text2, modifier = Modifier.padding(top = 40.dp).fillMaxWidth(), align = TextAlign.Center)
        val shown = points.firstOrNull { it.first == picked }
        Column(Modifier.padding(top = 20.dp)) {
            W(shown?.let { dayTitle(cal.startOfDay(first, it.first), isArabic) } ?: tr("Average"), 14.0, color = Palette.text2)
            Number(m.text(shown?.second ?: points.map { it.second }.average()), if (m.unit.isEmpty()) "" else tr(m.unit), 40.0)
        }
        LeftToRight { BoxWithConstraints(Modifier.padding(top = 14.dp).fillMaxWidth().height(220.dp).card(14.dp)) {
            val lo = points.minOf { it.second }; val hi = points.maxOf { it.second }; val tone = m.tone.now; val line = Palette.separator.now
            Canvas(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp).pointerAt(span) { at -> picked = points.minByOrNull { kotlin.math.abs(it.first - at) }?.first }) {
                fun at(x: Pair<Int, Double>) = Offset(size.width * x.first / (span - 1), if (hi > lo) size.height * (1 - ((x.second - lo) / (hi - lo)).toFloat()) else size.height / 2)
                for (i in 0..2) drawLine(line, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1f)
                val path = Path(); points.forEachIndexed { i, x -> at(x).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, tone, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(tone, 4.5.dp.toPx(), at(shown ?: points.last()))
            }
        } }
        Row(Modifier.padding(top = 8.dp).fillMaxWidth(), Arrangement.SpaceBetween) { W(dayMonth(first, isArabic), 12.5, color = Palette.text2); W(dayMonth(noon, isArabic), 12.5, color = Palette.text2) }
        Lines("Over this time", listOf(tr("Highest") to m.text(points.maxOf { it.second }), tr("Average") to m.text(points.map { it.second }.average()), tr("Lowest") to m.text(points.minOf { it.second })).map { (a, b) -> a to if (m.unit == "%") "$b%" else if (m.unit.isEmpty()) b else b + " " + tr(m.unit) })
    }
}

/** Where across [span] days a touch or a sideways drag is. */
private fun Modifier.pointerAt(span: Int, at: (Int) -> Unit) = pointerInput(span) {
    fun day(x: Float) = (x / size.width * (span - 1) + 0.5f).toInt().coerceIn(0, span - 1)
    awaitEachGesture {
        at(day(awaitFirstDown(requireUnconsumed = false).position.x))
        awaitHorizontalTouchSlopOrCancellation(currentEvent.changes.first().id) { c, _ -> c.consume() }?.let { horizontalDrag(it.id) { c -> at(day(c.position.x)); c.consume() } }
    }
}
