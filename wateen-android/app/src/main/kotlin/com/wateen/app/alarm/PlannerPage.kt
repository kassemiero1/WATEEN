package com.wateen.app.alarm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wateen.app.design.*
import com.wateen.app.intro.FeatureIntro
import com.wateen.app.intro.IntroSet
import com.wateen.app.intro.IntroView
import com.wateen.app.pages.*
import com.wateen.app.settings.*
import com.wateen.shared.band.AlarmMode
import com.wateen.shared.band.Note
import com.wateen.shared.intake.CaffeineDose
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.launch

// SleepPlannerView.swift: tonight's bedtime for tomorrow's goal, the band alarm with its mode, and a wake time for each weekday.

private val pill = Tone(0xE4E8EC, 0x1B2026)

@Composable
fun PlannerPage(now: Moment, week: List<Double>, doses: List<CaffeineDose>) {
    val c = LocalChoices.current
    val tools = LocalAlarm.current
    val go = LocalGo.current
    val plan = c.plan(now, week, doses)
    var replay by remember { mutableStateOf(false) }
    var goals by remember { mutableStateOf(false) }
    var modes by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(false) }
    var schedule by remember { mutableStateOf(false) }
    var said by remember(tools.band) { mutableStateOf<Note?>(null) }
    val ground = Brush.verticalGradient(listOf(Tone(0xD5DCE2, 0x3A4650).now, Tone(0xEEF1F4, 0x0C0F12).now))
    FeatureIntro(IntroSet.SP)
    InnerPage("Sleep planner", behind = { Box(Modifier.fillMaxSize().background(ground)) }, titleView = {
        Row(Modifier.offset(x = 14.dp), Arrangement.spacedBy(0.dp), Alignment.CenterVertically) {
            Caps(tr("Sleep planner"), 15.0, lines = 1)
            Box(Modifier.size(44.dp).tap(tr("How it works")) { replay = true }, Alignment.Center) { Box(Modifier.size(20.dp).border(1.6.dp, Palette.brand.now, CircleShape), Alignment.Center) { Glyph(Icon.INFO, 14.dp, Palette.brand, 1.9.dp) } }
        }
    }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp).tap(tr("Schedule")) { schedule = true }.border(2.dp, Palette.text.now, CircleShape), Alignment.Center) { Glyph(Icon.CALENDAR_CLOCK, 25.dp, Palette.text, 1.6.dp) }
                val on = c.wakeSchedule.isNotEmpty()
                Box(Modifier.height(28.dp).background(Palette.text.now.copy(alpha = 0.08f), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp), Alignment.Center) { Caps(tr(if (on) "On" else "Off"), 11.0, if (on) Palette.text else Palette.text2) }
            }
            Box(Modifier.padding(top = 4.dp)) { WateenMark(48.dp) }
            val bed = plan.bedtime.clock
            W(when (c.sleepGoal) {
                SleepGoal.PEAK -> tr("Go to bed at %@ tonight to get all the sleep you need.", bed)
                SleepGoal.PERFORM -> tr("Go to bed at %@ tonight to get 85%% of your sleep need.", bed)
                SleepGoal.GET_BY -> tr("Go to bed at %@ tonight to get by tomorrow.", bed)
                SleepGoal.CONSISTENCY -> tr("Go to bed at %@ tonight to keep your schedule steady.", bed)
                SleepGoal.IMPROVE -> tr("Go to bed at %@ tonight to sleep a little more than last week.", bed)
            }, 23.0, align = TextAlign.Center, modifier = Modifier.padding(top = 22.dp).padding(horizontal = 20.dp))

            Caps(tr("Tomorrow I want to"), 13.0, Palette.text2, Modifier.padding(top = 48.dp))
            Box(Modifier.padding(top = 12.dp).fillMaxWidth(), Alignment.Center) {
                Box(Modifier.edges(16.dp).height(1.dp).background(Palette.text.now.copy(alpha = 0.25f)))
                Box(Modifier.height(48.dp).tap { goals = true }.background(pill.now, CircleShape).border(2.dp, Palette.text.now, CircleShape).padding(horizontal = 24.dp), Alignment.Center) { Caps(tr(c.sleepGoal.title), 13.0) }
            }

            Row(Modifier.padding(top = 52.dp).fillMaxWidth().padding(horizontal = 6.dp), Arrangement.SpaceBetween) { BigTime(plan.bedtime, "Suggested time to bed"); BigTime(plan.wake, "Your wake time") }
            BedBar(plan.bedtime, plan.wake)

            AlarmCard(now, { modes = true }, { time = true }) { said = it }
            (said ?: tools.band)?.takeIf { it.key.isNotEmpty() }?.let { W(tr(it), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 10.dp)) }
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().tap { go("alarmSettings") }.card().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Caps(tr("Alarm settings"), 12.5, modifier = Modifier.weight(1f)); W(tr("Strength, repeat, iPhone alarm"), 13.0, color = Palette.text2, lines = 1, shrinkTo = 0.7); Glyph(Icon.FORWARD, 12.dp, Palette.text3, 2.dp)
            }
        }
    }
    if (replay) FullSheet { IntroView(IntroSet.SP) { replay = false } }
    if (goals) FullSheet { TallSheet({ goals = false }, 0.62f) {
        SheetTitle("Tomorrow I want to")
        for (g in SleepGoal.entries) ListRow(g.title, g.detail, g == c.sleepGoal) { c.sleepGoal = g; goals = false }
    } }
    if (modes) FullSheet { TallSheet({ modes = false }, 0.55f) {
        SheetTitle("Alarm set to")
        for (m in AlarmMode.entries) { val locked = tools.nights < m.nightsNeeded
            ListRow(m.title, if (locked) tr("Unlocks after %lld nights with the band.", m.nightsNeeded) else tr(m.detail), m == c.alarmMode, locked) { c.alarmMode = m; modes = false } }
        W(tr("Smart modes move the buzz earlier, never later, using what the band records tonight. The band must stay connected overnight; if it can't sync, it wakes you at your wake-by time."), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 18.dp))
    } }
    if (time) FullSheet { Sheet({ time = false }) { Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        SheetTitle("Wake by") { time = false }
        TimeWheels(c.alarmMinutes) { c.alarmMinutes = it }
        W(tr("The latest the alarm goes off. Days on your Schedule use their own time."), 13.0, color = Palette.text2, align = TextAlign.Center)
    } } }
    if (schedule) FullSheet { ScheduleSheet { schedule = false } }
}

/** As wide as the page's own edges, past the [side] it stands in from. */
private fun Modifier.edges(side: Dp) = layout { m, limits ->
    val s = side.roundToPx(); val w = limits.maxWidth + 2 * s
    val p = m.measure(limits.copy(minWidth = w, maxWidth = w)); layout(limits.maxWidth, p.height) { p.place(-s, 0) }
}

@Composable
private fun BigTime(m: Moment, label: String) = Column(Modifier.widthIn(max = 160.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
    W(m.clock, 38.0, FontWeight.Bold, face = Face.NUMBER, lines = 1, shrinkTo = 0.7)
    Caps(tr(label), 12.0, Palette.text2, Modifier.widthIn(max = 132.dp), align = TextAlign.Center)
}

/** Dotted drops from the two times, the hatched time in bed with its length, and the dashed OPTIMAL bracket under it. */
@Composable
private fun BedBar(bed: Moment, wake: Moment) = Column(Modifier.padding(top = 4.dp).fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    val soft = Palette.text2.now; val ink = Palette.text.now; val blue = Palette.sleep.now.copy(alpha = 0.8f)
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 34.dp).drawBehind {
        for (x in listOf(1.dp.toPx(), size.width - 1.dp.toPx())) drawLine(soft, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), pathEffect = dashes(2.dp.toPx(), 4.dp.toPx()))
    }, Alignment.TopCenter) { Caps(tr("Time in bed"), 12.0, modifier = Modifier.padding(top = 28.dp)) }
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 34.dp)) {
            clipRect {
                var x = -size.height
                while (x < size.width) { drawLine(soft.copy(alpha = 0.7f), Offset(x, size.height), Offset(x + size.height, 0f), 1.2.dp.toPx()); x += 7.dp.toPx() }
                val tick = Size(2.dp.toPx(), size.height)
                drawRect(ink, Offset.Zero, tick); drawRect(ink, Offset(size.width - tick.width, 0f), tick)
            }
        }
        Box(Modifier.height(44.dp).background(Tone(0xE8ECEF, 0x14181C).now, CircleShape).border(2.5.dp, ink, CircleShape).padding(horizontal = 22.dp), Alignment.Center) { W(hoursText(wake.since(bed) / 3600), 20.0, FontWeight.Bold, face = Face.NUMBER, lines = 1) }
    }
    Box(Modifier.fillMaxWidth().height(50.dp), Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 34.dp)) {
            val c = 12.dp.toPx(); val gap = 56.dp.toPx(); val w = size.width; val h = size.height
            val p = Path().apply {
                moveTo(0f, 0f); lineTo(0f, h - c); quadraticTo(0f, h, c, h); lineTo(w / 2 - gap, h)
                moveTo(w / 2 + gap, h); lineTo(w - c, h); quadraticTo(w, h, w, h - c); lineTo(w, 0f)
            }
            drawPath(p, blue, style = Stroke(1.dp.toPx(), pathEffect = dashes(4.dp.toPx(), 4.dp.toPx())))
        }
        Caps(tr("Optimal"), 13.0, Palette.sleep, Modifier.offset(y = 8.dp))
    }
    W("${bed.clock} – ${wake.clock}", 15.0, FontWeight.SemiBold, Palette.sleep, Modifier.padding(top = 16.dp), Face.NUMBER, lines = 1)
}

@Composable
private fun AlarmCard(now: Moment, modes: () -> Unit, time: () -> Unit, said: (Note) -> Unit) {
    val c = LocalChoices.current
    val tools = LocalAlarm.current
    val scope = rememberCoroutineScope()
    var buzzing by remember { mutableStateOf(false) }
    val by = c.wakeBy(now); val byText = minuteText(by); val early = minuteText((by - 30 + 1440) % 1440)
    Column(Modifier.padding(top = 40.dp).edges(16.dp).background(Tone(0xDCE2E7, 0x3A4650).now, RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).padding(horizontal = 24.dp, vertical = 28.dp), Arrangement.spacedBy(22.dp), Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Box(Modifier.width(63.dp)) { Glyph(Icon.WATCH_RING, 38.dp, Palette.text, 1.3.dp) }
            Caps(tr("Alarm"), 15.0)
            Switch(c.alarmOn, Palette.recoveryHigh) { on -> if (on && c.alarmDays.isEmpty()) c.alarmDays = (1..7).toSet(); c.alarmOn = on }
        }
        Row(Modifier.fillMaxWidth().graphicsAlpha(if (c.alarmOn) 1f else 0.5f), Arrangement.spacedBy(14.dp)) {
            for ((label, value, tap) in listOf(Triple("Alarm set to", tr(c.alarmMode.title), modes), Triple("Wake time set to", byText, time)))
                Column(Modifier.weight(1f).heightIn(min = 88.dp).tap(enabled = c.alarmOn, onClick = tap).background(Palette.text.now.copy(alpha = 0.05f), RoundedCornerShape(6.dp)).border(2.dp, Palette.text.now.copy(alpha = 0.85f), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp),
                    Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Caps(tr(label), 12.5, Palette.text2, align = TextAlign.Center, lines = 1, shrinkTo = 0.7); Caps(value, 15.0, lines = 1, shrinkTo = 0.7) }
        }
        W(when (c.alarmMode) {
            AlarmMode.EXACT -> tr("Wakes you at %@.", byText)
            AlarmMode.SLEEP_GOAL -> tr("Wakes you between %@ and %@ once you've slept your goal, or at %@ at the latest.", early, byText, byText)
            AlarmMode.GREEN -> tr("Wakes you between %@ and %@ once your recovery is in the green, or at %@ at the latest.", early, byText, byText)
        }, 14.0, color = Palette.text2, align = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            Well(Icon.WAVEFORM, "Test buzz", Modifier.weight(1f), !buzzing) { scope.launch { buzzing = true; said(tools.test(c.alarmStrength.pattern)); buzzing = false } }
            Well(Icon.STOP, "Stop buzz", Modifier.weight(1f)) { scope.launch { said(tools.stop()) } }
        }
    }
}

/** A quiet filled button (WellButtonStyle). */
@Composable
fun Well(icon: Icon, title: String, modifier: Modifier = Modifier, enabled: Boolean = true, tap: () -> Unit) =
    Row(modifier.heightIn(min = 44.dp).graphicsAlpha(if (enabled) 1f else 0.5f).tap(enabled = enabled, onClick = tap).background(Palette.text.now.copy(alpha = 0.08f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Glyph(icon, 13.dp, Palette.text, 1.2.dp); Caps(tr(title), 12.0, lines = 1, shrinkTo = 0.7)
    }

@Composable
fun SheetTitle(title: String, done: (() -> Unit)? = null) = Box(Modifier.fillMaxWidth().heightIn(min = 32.dp)) {
    W(tr(title), 17.0, FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
    done?.let { Box(Modifier.align(Alignment.CenterEnd).tap(onClick = it).padding(6.dp)) { W(tr("Done"), 17.0, FontWeight.SemiBold, Palette.brand) } }
}

/** A choice in a list, with a tick or a lock. */
@Composable
private fun ListRow(title: String, detail: String, on: Boolean, locked: Boolean = false, tap: () -> Unit) = Column {
    Row(Modifier.fillMaxWidth().semantics { selected = on }.tap(enabled = !locked, onClick = tap).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { W(tr(title), 17.0, FontWeight.SemiBold, if (locked) Palette.text3 else Palette.text); W(tr(detail), 13.0, color = Palette.text2) }
        if (locked) Glyph(Icon.LOCK, 16.dp, Palette.text3) else if (on) Glyph(Icon.CHECK, 16.dp, Palette.brand, 2.4.dp)
    }
    Rule()
}

/** A wake time per weekday. The alarm uses it by itself. */
@Composable
fun ScheduleSheet(close: () -> Unit) = TallSheet(close) {
    val c = LocalChoices.current
    val cal = remember { Cal() }
    var times by remember { mutableStateOf(c.wakeSchedule) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val sunday = remember { Moment(1_798_000_000.0).let { cal.addingDays(it, 1 - cal.weekday(it)) } }
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Box(Modifier.tap(onClick = close).padding(6.dp)) { W(tr("Cancel"), 17.0, color = Palette.brand) }
        W(tr("Schedule"), 17.0, FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
        Box(Modifier.align(Alignment.CenterEnd).tap { c.wakeSchedule = times; close() }.padding(6.dp)) { W(tr("Save"), 17.0, FontWeight.SemiBold, Palette.brand) }
    }
    for (d in weekdays()) {
        val at = times[d]
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            W(weekday(cal.addingDays(sunday, d - 1), isArabic, false), 17.0, modifier = Modifier.weight(1f))
            if (at != null) Box(Modifier.tap { editing = d }.padding(6.dp)) { W(minuteText(at), 17.0, FontWeight.SemiBold, Palette.brand, lines = 1) }
            Switch(at != null, Palette.recoveryHigh) { on -> times = if (on) times + (d to c.usualWake) else times - d }
        }
        Rule()
    }
    W(tr("Days that are off use your usual wake time (%@). The alarm and tonight's bedtime follow the next day's time.", minuteText(c.usualWake)), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 14.dp))
    editing?.let { d -> FullSheet { TimeSheet(weekday(cal.addingDays(sunday, d - 1), isArabic, false), times[d] ?: c.usualWake, { times = times + (d to it) }) { editing = null } } }
}
