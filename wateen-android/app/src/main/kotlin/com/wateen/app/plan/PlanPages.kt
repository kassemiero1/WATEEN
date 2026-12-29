package com.wateen.app.plan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wateen.app.age.AgeOrb
import com.wateen.app.age.LocalAge
import com.wateen.app.age.OrbLook
import com.wateen.app.ai.WithCoach
import com.wateen.app.design.*
import com.wateen.app.food.LocalFood
import com.wateen.app.home.SectionTitle
import com.wateen.app.home.TurningMark
import com.wateen.app.home.opens
import com.wateen.app.journal.LocalJournal
import com.wateen.app.pages.*
import com.wateen.app.settings.LocalChoices
import com.wateen.app.settings.LocalProfile
import com.wateen.app.settings.TodaySection
import com.wateen.app.setup.SetupButton
import com.wateen.shared.age.WateenAgeResult
import com.wateen.shared.ai.CoachPage
import com.wateen.shared.plan.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// My Plan (PlanViews.swift, PlanSetup.swift): Home's card, choosing, setting up, the week and its end.

@Composable
private fun planWords(): PlanWords { val w = LocalWords.current; val types = activityTypes(); val habits = LocalJournal.current.habits; return remember(w, types, habits) { PlanWords(w, types, habits) } }
@Composable
private fun levels() = PlanLevels(LocalProfile.current.proteinGoal, LocalChoices.current.sleepNeed * 60)
/** The habits adding the most years. */
private fun younger(age: WateenAgeResult?) = WeekPlan.younger(age?.contributions.orEmpty().associate { it.input to it.years })

// Pieces

/** Home's small ring: "3/7", or a percentage of a weekly time. */
@Composable
private fun PlanRing(share: Double, text: String) = LeftToRight {
    val track = Palette.track.now; val green = planGreen.now
    Box(Modifier.size(42.dp).drawBehind {
        val s = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(track, style = s)
        if (share > 0) drawArc(green, -90f, 360 * share.toFloat(), false, style = s)
    }.padding(horizontal = 5.dp), Alignment.Center) { W(text, 13.5, FontWeight.Bold, face = Face.NUMBER, lines = 1, shrinkTo = 0.6) }
}

/** The plan's seven days as one ring: each part fills by how much of that day's goals was met. [today]'s part has a dot under it. */
@Composable
private fun SevenRing(shares: List<Double>, today: Int? = null, size: Dp = 212.dp, middle: @Composable ColumnScope.() -> Unit) = LeftToRight {
    val track = Palette.track.now; val green = planGreen.now; val dot = Palette.text.now; val still = LocalStill.current
    val filled = shares.map { animateFloatAsState(it.toFloat(), if (still) snap() else tween(500), label = "day") }
    Box(Modifier.size(size).semantics(mergeDescendants = true) {}, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val s = Stroke(12.dp.toPx(), cap = StrokeCap.Round); val r = this.size.width / 2 - 7.dp.toPx(); val step = 360f / 7; val gap = 10f
            val at = Offset(center.x - r, center.y - r); val box = Size(2 * r, 2 * r)
            for (i in 0 until 7) {
                val from = i * step + gap / 2 - 90; val share = filled.getOrNull(i)?.value ?: 0f
                drawArc(track, from, step - gap, false, at, box, style = s)
                if (share > 0) drawArc(green, from, (step - gap) * share, false, at, box, style = s)
            }
            if (today != null && today < 7) { val a = (today + 0.5) * 2 * PI / 7; val d = this.size.width / 2 - 23.dp.toPx(); drawCircle(dot, 2.5.dp.toPx(), center + Offset((sin(a) * d).toFloat(), (-cos(a) * d).toFloat())) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = middle)
    }
}

private val onGreen = Tone(0xFFFFFF, 0x0B1A12)

/** A goal's seven days: a tick, a dash, or an empty circle. */
@Composable
private fun DayStrip(start: Moment, marks: List<PlanMark>, today: Int) = Row(Modifier.fillMaxWidth()) {
    val cal = remember { Cal() }
    marks.forEachIndexed { i, mark ->
        Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) {
            W(weekdayLetter(cal.addingDays(start, i), isArabic), 11.0, FontWeight.SemiBold, if (i == today) Palette.text else Palette.text3)
            Box(Modifier.size(26.dp).then(when (mark) {
                PlanMark.MET -> Modifier.background(planGreen.now, CircleShape); PlanMark.MISSED -> Modifier.background(Palette.track.now, CircleShape)
                PlanMark.OPEN -> Modifier.border(1.6.dp, if (i == today) Palette.text.now else Palette.track.now, CircleShape)
            }), Alignment.Center) {
                if (mark == PlanMark.MET) Glyph(Icon.CHECK, 13.dp, onGreen, 2.6.dp) else if (mark == PlanMark.MISSED) Box(Modifier.size(9.dp, 2.dp).background(Palette.text2.now, CircleShape))
            }
        }
    }
}

private val buttonFill = Tone(0xE4E7E9, 0x3E4143)

@Composable
private fun CardButton(title: String) = Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(40.dp).tap(onClick = opens("plan")).background(buttonFill.now, RoundedCornerShape(8.dp)), Alignment.Center) { Caps(tr(title), 11.0, lines = 1) }

/** Buttons that stay at the end of the page. */
@Composable
private fun BoxScope.AtTheEnd(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
    .background(Palette.pageBottom.now.let { Brush.verticalGradient(0f to it.copy(alpha = 0f), 0.5f to it, 1f to it) }).aboveNavigation().padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), content = content)

@Composable
private fun Reading() = Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) { TurningMark(24.dp, Modifier) }

// Home

/** My Plan on Home: how far the week is, or a way to start one. */
@Composable
fun PlanHome() {
    val c = LocalChoices.current; val store = LocalPlans.current; val plan = store.plan
    if (c.on(TodaySection.PLAN.hide)) return
    SectionTitle(tr("My Plan"), Modifier.padding(top = 26.dp)) {
        if (plan == null) Box(Modifier.size(44.dp, 36.dp).tap(tr("Hide %@", tr("My Plan"))) { c.turn(TodaySection.PLAN.hide, true) }, Alignment.CenterEnd) { Glyph(Icon.CLOSE, 14.dp, Palette.text2, 1.8.dp) }
    }
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().card(18.dp).padding(16.dp)) {
        if (plan == null) {
            W(tr("Set goals for your week"), 17.0, FontWeight.SemiBold)
            W(tr("Small steps from your own last 30 days, for 7 days."), 15.0, color = Palette.body, modifier = Modifier.padding(top = 4.dp))
            CardButton("Choose a plan")
        } else if (store.over) {
            Caps(tr(plan.kind.title), 12.0)
            W(tr("Week %lld finished", plan.week), 13.5, color = Palette.text2, modifier = Modifier.padding(top = 3.dp))
            Done(store.progress?.percent, "of your plan")
            CardButton("See your week")
        } else Running(plan, store.progress)
    }
}

@Composable
private fun Done(percent: Int?, words: String) = Column(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        W(percent?.let { percent(it.toDouble()) } ?: "—", 20.0, FontWeight.Bold, face = Face.NUMBER, modifier = Modifier.alignByBaseline())
        W(tr(words), 13.5, color = Palette.text2, modifier = Modifier.alignByBaseline())
    }
    Box(Modifier.fillMaxWidth().height(4.dp).background(Palette.track.now, CircleShape)) { Box(Modifier.fillMaxWidth((percent ?: 0) / 100f).fillMaxHeight().background(planGreen.now, CircleShape)) }
}

@Composable
private fun Running(plan: WeekPlan, p: PlanProgress?) {
    val c = LocalChoices.current; val say = planWords(); val closed = c.on("plan.closed"); val state = tr(if (closed) "Collapsed" else "Expanded")
    Row(Modifier.fillMaxWidth().semantics { stateDescription = state }.tap { c.turn("plan.closed", !closed) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Caps(tr(plan.kind.title), 12.0); W(p?.let(say::left) ?: " ", 13.5, color = Palette.text2) }
        Glyph(if (closed) Icon.CHEVRON_DOWN else Icon.CHEVRON_UP, 16.dp, Palette.text2, 2.dp)
    }
    Done(p?.percent, "done so far")
    AnimatedVisibility(!closed) {
        Column(Modifier.padding(top = 8.dp)) {
            for (g in (p ?: plan.progress(emptyList(), 0)).goals) {
                val name = say.short(g.goal); val line = say.line(g)
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clearAndSetSemantics { contentDescription = "$name, $line" }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    W(name, 16.0, FontWeight.Medium, modifier = Modifier.weight(1f)); PlanRing(if (p == null) 0.0 else g.share, if (p == null) "" else say.ring(g))
                }
            }
        }
    }
    CardButton("View my plan")
}

// The page

/** My Plan: choose one, follow it, and see how the week went. [choosing]: another one, in place of the one running. */
@Composable
fun PlanPage(now: Moment, week: List<Double>, choosing: Boolean = false) {
    val store = LocalPlans.current; val plan = store.plan; val p = store.progress; val go = LocalGo.current
    if (plan == null || choosing) return InnerPage("Choose a plan", trailing = { if (choosing) Box(Modifier.size(44.dp).tap(tr("Close")) { go("") }, Alignment.Center) { Glyph(Icon.CLOSE, 17.dp, Palette.text2, 2.dp) } }) { Choices { go("planSetup/${it.name}") } }
    var menu by remember { mutableStateOf(false) }; var ending by remember { mutableStateOf(false) }
    val edit = tr("Edit goals"); val other = tr("Choose another plan"); val end = tr("End this plan")
    val trailing: @Composable RowScope.() -> Unit = {
        Box {
            Box(Modifier.size(44.dp).tap(tr("More")) { menu = true }, Alignment.Center) { Glyph(Icon.MORE, 19.dp, Palette.text, 3.dp) }
            if (menu) DropMenu({ menu = false }, listOfNotNull(if (store.over) null else Line(edit, Icon.PENCIL) { go("planEdit") }, Line(other, Icon.SYNC) { go("plan/choose") }, Line(end, Icon.STOP, danger = true) { ending = true }))
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (store.over) Finished(plan, p, trailing)
        else WithCoach(CoachPage.PLAN, text = p?.let { tr("Your plan is %@ done. Ask how to reach your goals.", percent(it.percent.toDouble())) }) { InnerPage("My Plan", trailing = trailing) { ThisWeek(plan, p, now, week) } }
        if (ending) Question("End this plan?", "Your goals go away. Your data stays as it is.", "End this plan", true, { ending = false }) { store.save(null) }
    }
}

@Composable
private fun ColumnScope.ThisWeek(plan: WeekPlan, read: PlanProgress?, now: Moment, week: List<Double>) {
    val say = planWords(); val cal = remember { Cal() }; val c = LocalChoices.current; val food = LocalFood.current; val store = LocalPlans.current; val arabic = isArabic
    val p = read ?: plan.progress(emptyList(), plan.dayIndex(now, cal))
    val tip = read?.let { say.tip(plan.tip(it, store.days, cal.minuteOfDay(now) >= 18 * 60), c.plan(now, week, food.doses).bedtime) }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        W(tr(plan.kind.title), 25.0, FontWeight.SemiBold, modifier = Modifier.semantics { heading() }, align = TextAlign.Center)
        W("${dayMonth(plan.start, arabic)} - ${dayMonth(cal.addingDays(plan.start, 6), arabic)} · ${say.left(p)}", 15.0, color = Palette.text2, modifier = Modifier.padding(top = 5.dp), align = TextAlign.Center)
        Box(Modifier.padding(top = 18.dp)) { SevenRing(p.dayShares, p.today) { Percent(if (read == null) null else p.percent, 54.0, "done") } }
        Column(Modifier.padding(top = 14.dp, bottom = 6.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            W(if (read == null) " " else say.mood(p), 16.5, FontWeight.Medium, align = TextAlign.Center)
            if (tip != null) W(tip, 14.5, color = Palette.text2, align = TextAlign.Center)
        }
        for (g in p.goals) {
            val name = say.title(g.goal); val line = say.line(g)
            Column(Modifier.padding(top = 12.dp).fillMaxWidth().card(18.dp).padding(16.dp).clearAndSetSemantics { contentDescription = "$name, $line" }, Arrangement.spacedBy(12.dp)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(2.dp)) {
                    W(name, 16.5, FontWeight.SemiBold, lines = 1, modifier = Modifier.alignByBaseline().padding(end = 10.dp)); W(line, 14.0, color = Palette.text2, lines = 1, modifier = Modifier.alignByBaseline())
                }
                DayStrip(plan.start, g.marks, p.today)
            }
        }
    }
}

@Composable
private fun Percent(v: Int?, size: Double, words: String) { W(v?.let { percent(it.toDouble()) } ?: "—", size, FontWeight.Bold, face = Face.NUMBER, lines = 1); W(tr(words), 15.0, color = Palette.text2) }

// The end of the week

@Composable
private fun Finished(plan: WeekPlan, p: PlanProgress?, trailing: @Composable RowScope.() -> Unit) {
    val store = LocalPlans.current; val say = planWords(); val go = LocalGo.current; val levels = levels(); val arabic = isArabic
    InnerPage("My Plan", trailing = trailing, bottom = { if (p != null) AtTheEnd {
        SetupButton("Keep going with this plan", Modifier.fillMaxWidth()) { store.again(levels) }
        SetupButton("Choose another plan", Modifier.fillMaxWidth(), filled = false) { go("plan/choose") }
    } }) {
        if (p == null) return@InnerPage Reading()
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Caps(tr("Week %lld finished", plan.week), 12.0, Palette.text2, Modifier.padding(top = 16.dp))
            W(tr(if (p.percent >= 75) "Strong week." else if (p.percent >= 50) "Good week." else "A start to build on."), 28.0, FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp).semantics { heading() }, align = TextAlign.Center)
            Box(Modifier.padding(top = 22.dp)) { SevenRing(p.dayShares, size = 236.dp) { Percent(p.percent, 60.0, "of your plan") } }
            Column(Modifier.padding(top = 28.dp).fillMaxWidth().card(18.dp).padding(horizontal = 16.dp, vertical = 4.dp)) {
                p.goals.forEachIndexed { i, g ->
                    if (i > 0) Rule()
                    val old = g.goal.metric?.let { m -> g.goal.before?.let { say.value(m, it) } } ?: if (g.goal.kind == GoalKind.METRIC) null else tr("goal %lld", g.goal.days)
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        W(say.title(g.goal), 16.0, modifier = Modifier.weight(1f))
                        if (old != null) { W(old, 17.0, FontWeight.Bold, Palette.text2, face = Face.NUMBER); Glyph(Icon.ARROW, 13.dp, Palette.text3, 1.9.dp) }
                        W(say.result(g), 19.0, FontWeight.Bold, if (g.share >= 5.0 / 7) planGreen else Palette.text, face = Face.NUMBER)
                    }
                }
            }
            // The goals that go up, with their new numbers.
            val up = p.goals.map { it.goal }.zip(plan.next(p, plan.start, levels).goals).mapNotNull { (old, new) ->
                val m = new.metric
                if (m != null && new.target > old.target) "${say.title(new)} ${say.value(m, new.target)}" else if (new.kind == GoalKind.HABIT && new.days > old.days) "${say.title(new)} ${tr("%lld days", new.days)}" else null
            }
            W(if (up.isEmpty()) tr("Next week keeps the same goals.") else tr("Next week, a small step up:") + "\n" + up.joinToString(if (arabic) "، " else ", "), 16.0, color = Palette.body, modifier = Modifier.padding(top = 22.dp, bottom = 126.dp), align = TextAlign.Center)
        }
    }
}

// Choosing

private val bestFrom = Tone(0xD5F2E3, 0x16483A)
private val bestTo = Tone(0xFFFFFF, 0x1E2B2C)

@Composable
private fun ColumnScope.Choices(pick: (PlanKind) -> Unit) {
    val c = LocalChoices.current; val age = LocalAge.current?.age; val top = younger(age)
    W(tr("One plan at a time, for 7 days."), 15.0, color = Palette.text2, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), align = TextAlign.Center)
    if (age != null && top.isNotEmpty() && !c.ageHidden && c.ageRevealed) {
        val ends = listOf(bestFrom.now, bestTo.now).let { if (isArabic) it.reversed() else it }; val turned = isArabic
        Column(Modifier.padding(top = 18.dp).fillMaxWidth().tap { pick(PlanKind.YOUNGER_AGE) }.drawBehind {
            val b = if (turned) Brush.linearGradient(ends, Offset(0f, size.height), Offset(size.width, 0f)) else Brush.linearGradient(ends, Offset.Zero, Offset(size.width, size.height))
            drawRoundRect(b, cornerRadius = CornerRadius(18.dp.toPx()))
        }.padding(18.dp)) {
            Caps(tr("Best for you now"), 10.5, planGreen, Modifier.background(planGreen.now.copy(alpha = 0.14f), RoundedCornerShape(7.dp)).padding(horizontal = 8.dp, vertical = 5.dp))
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { W(tr(PlanKind.YOUNGER_AGE.title), 23.0, FontWeight.SemiBold); W(tr(PlanKind.YOUNGER_AGE.line), 15.0, color = Palette.body) }
                AgeOrb(74.dp, OrbLook.younger, age.pace ?: 1.0)
            }
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(9.dp)) {
                for ((m, years) in top) Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(5.dp)) {
                    W(tr(m.title), 15.5, modifier = Modifier.weight(1f).alignByBaseline())
                    LeftToRight { W(signed(years), 17.0, FontWeight.Bold, planOrange, face = Face.NUMBER, modifier = Modifier.alignByBaseline()) }
                    W(tr("years"), 13.0, color = Palette.text2, modifier = Modifier.alignByBaseline())
                }
            }
        }
    }
    W(tr("All plans"), 21.0, FontWeight.Medium, modifier = Modifier.padding(top = 26.dp).semantics { heading() })
    for (k in listOf(PlanKind.STEADY_SLEEP, PlanKind.STRONGER, PlanKind.FITTER_HEART, PlanKind.MOVE_MORE, PlanKind.OWN))
        Row(Modifier.padding(top = 10.dp).fillMaxWidth().tap { pick(k) }.card(18.dp).padding(14.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(k.tint.now.copy(alpha = 0.18f), RoundedCornerShape(12.dp)), Alignment.Center) { Glyph(k.icon, 22.dp, k.tint, 1.9.dp) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) { W(tr(if (k == PlanKind.OWN) "Make your own" else k.title), 16.5, FontWeight.SemiBold); W(tr(k.line), 14.0, color = Palette.text2) }
            Glyph(Icon.FORWARD, 15.dp, Palette.text2, 2.dp)
        }
}

// Setting it up

/** A plan's goals before it starts, or the running plan's when [kind] is null. */
@Composable
fun PlanSetup(kind: PlanKind?) {
    val store = LocalPlans.current; val running = store.plan; val go = LocalGo.current; val c = LocalChoices.current; val age = LocalAge.current?.age; val levels = levels()
    val k = kind ?: running?.kind ?: return InnerPage("") {}
    val before = store.before; val journalOff = c.hideJournal; val ready = kind == null || before != null
    // Null until changed: then the plan's own first numbers stand.
    var changed by remember { mutableStateOf<List<PlanGoal>?>(null) }
    val list = changed ?: if (kind == null) running!!.goals else WeekPlan.goals(kind, before.orEmpty(), levels, younger(age).map { it.first }).filter { !journalOff || it.kind != GoalKind.HABIT }
    var picking by remember { mutableStateOf(false) }
    val another = running != null
    Box(Modifier.fillMaxSize()) {
        InnerPage(if (kind == null) "Edit goals" else "Set up your plan", bottom = { AtTheEnd {
            SetupButton(if (kind == null) "Save" else "Start 7 days", Modifier.fillMaxWidth(), enabled = list.isNotEmpty() && ready) {
                if (kind == null) store.save(running!!.copy(goals = list)) else store.start(kind, list)
                go("="); if (kind != null && another) go("=")
            }
        } }) {
            W(tr(k.title), 28.0, FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            W(tr(k.detail), 16.0, color = Palette.body, modifier = Modifier.padding(top = 8.dp))
            if (!ready) Reading() else {
                Metrics(list, levels, before) { changed = it }
                if (!journalOff) Counted("Habits", GoalKind.HABIT, list, "Answered in your morning journal.", { changed = it }) { AddHabit(list) { changed = it } }
                Counted("Activities", GoalKind.ACTIVITY, list, null, { changed = it }) { Dashed("Add an activity") { picking = true } }
            }
            Spacer(Modifier.height(64.dp))
        }
        if (picking) TypePicker(null, { picking = false }) { id -> if (list.none { it.kind == GoalKind.ACTIVITY && it.key == id }) changed = list + PlanGoal.activity(id); picking = false }
    }
}

@Composable
private fun Section(title: String, kind: GoalKind, list: List<PlanGoal>, note: String? = null, rows: @Composable (editing: Boolean) -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
    var editing by remember { mutableStateOf(false) }; val any = list.any { it.kind == kind }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        W(tr(title), 21.0, FontWeight.Medium, modifier = Modifier.semantics { heading() })
        val word = tr(if (editing) "Done" else "Edit")
        if (any) Row(Modifier.heightIn(min = 44.dp).tap(word + " " + tr(title)) { editing = !editing }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Caps(word, 11.5); if (!editing) Glyph(Icon.PENCIL, 15.dp, Palette.text, 1.7.dp) }
    }
    rows(editing)
    if (note != null && any) W(tr(note), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 9.dp))
}

@Composable
private fun Dashed(title: String, menu: @Composable () -> Unit = {}, tap: () -> Unit) {
    val edge = Palette.text3.now.copy(alpha = 0.7f)
    Box(Modifier.padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).tap(onClick = tap).drawBehind {
            val w = 1.dp.toPx(); val d = 4.dp.toPx()
            drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(14.dp.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(d, d))))
        }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { Glyph(Icon.PLUS, 15.dp, Palette.text, 2.dp); Caps(tr(title), 11.5) }
        menu()
    }
}

private fun List<PlanGoal>.with(g: PlanGoal) = map { if (it.id == g.id) g else it }

@Composable
private fun Remove(g: PlanGoal, name: String, modifier: Modifier = Modifier, list: List<PlanGoal>, change: (List<PlanGoal>) -> Unit) =
    Box(modifier.size(40.dp, 44.dp).tap(tr("Remove %@", name)) { change(list.filter { it.id != g.id }) }, Alignment.Center) {
        Box(Modifier.size(21.dp).background(Palette.recoveryLow.now, CircleShape), Alignment.Center) { Box(Modifier.size(11.dp, 2.dp).background(Color.White, CircleShape)) }
    }

@Composable
private fun Nudge(icon: Icon, label: String, name: String, on: Boolean, go: () -> Unit) =
    Box(Modifier.size(44.dp).tap("$name: ${tr(label)}", enabled = on, onClick = go).padding(5.dp).background(Palette.track.now, CircleShape), Alignment.Center) { Glyph(icon, 15.dp, if (on) Palette.text else Palette.text3, 2.4.dp) }

@Composable
private fun Metrics(list: List<PlanGoal>, levels: PlanLevels, before: Map<PlanMetric, Double>?, change: (List<PlanGoal>) -> Unit) = Section("Goals", GoalKind.METRIC, list) { editing ->
    val say = planWords(); val mine = list.filter { it.metric != null }; val rest = PlanMetric.entries.filter { m -> mine.none { it.metric == m } }
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
        for (g in mine) { val m = g.metric ?: continue; val name = say.title(g); val was = g.before
            Column(Modifier.fillMaxWidth().card(18.dp).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(20.dp), Alignment.Center) { Glyph(m.icon, 17.dp, Palette.text2, 1.7.dp) }
                    Caps(name, 12.0, modifier = Modifier.weight(1f), lines = 1, shrinkTo = 0.8)
                    if (editing) Box(Modifier.height(24.dp).wrapContentHeight(unbounded = true)) { Remove(g, name, list = list, change = change) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Figure(was?.let { say.value(m, it) } ?: "—", "Your last 30 days", if (was == null) Palette.text3 else if (was < g.target) planOrange else planGreen)
                    Glyph(Icon.ARROW, 18.dp, Palette.text3, 1.9.dp)
                    if (editing) Nudge(Icon.MINUS, "Less", name, g.target > m.from) { change(list.with(g.copy(target = maxOf(m.from, g.target - m.nudge)))) }
                    Figure(say.value(m, g.target), if (m.weekly) "This week" else "Each day", Palette.text)
                    if (editing) Nudge(Icon.PLUS, "More", name, g.target < m.to) { change(list.with(g.copy(target = minOf(m.to, g.target + m.nudge)))) }
                }
            }
        }
        var menu by remember { mutableStateOf(false) }; val words = LocalWords.current
        if ((editing || mine.isEmpty()) && rest.isNotEmpty()) Dashed("Add a goal", { if (menu) DropMenu({ menu = false }, rest.map { m -> Line(words.tr(m.title), m.icon) { change(list + PlanGoal.metric(m, levels.step(m, before?.get(m)), before?.get(m))) } }) }) { menu = true }
    }
}

@Composable
private fun RowScope.Figure(value: String, name: String, color: Tone) = Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
    W(value, 25.0, FontWeight.Bold, color, face = Face.NUMBER, lines = 1, shrinkTo = 0.6, align = TextAlign.Center); W(tr(name), 12.5, color = Palette.text2, lines = 2, shrinkTo = 0.8, align = TextAlign.Center)
}

/** Habits or activities: how many days or times each. */
@Composable
private fun Counted(title: String, kind: GoalKind, list: List<PlanGoal>, note: String?, change: (List<PlanGoal>) -> Unit, add: @Composable () -> Unit) = Section(title, kind, list, note) { editing ->
    val say = planWords(); val mine = list.filter { it.kind == kind }
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp)) {
        if (mine.isNotEmpty()) Column(Modifier.fillMaxWidth().card(18.dp).padding(horizontal = 16.dp)) {
            mine.forEachIndexed { i, g ->
                if (i > 0) Rule()
                val name = say.title(g)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                    if (editing) Remove(g, name, Modifier.offset(x = (-10).dp), list, change) else Box(Modifier.width(22.dp), Alignment.Center) { Glyph(say.icon(g), 20.dp, Palette.text2, 1.7.dp) }
                    W(name, 16.0, modifier = Modifier.weight(1f))
                    if (editing) Nudge(Icon.MINUS, "Less", name, g.days > 1) { change(list.with(g.copy(days = g.days - 1))) }
                    W(tr(if (kind == GoalKind.HABIT) "%lld days" else "%lld times", g.days), 15.0, color = Palette.text2, lines = 1)
                    if (editing) Nudge(Icon.PLUS, "More", name, g.days < WeekPlan.LENGTH) { change(list.with(g.copy(days = g.days + 1))) }
                }
            }
        }
        if (editing || mine.isEmpty()) add()
    }
}

@Composable
private fun AddHabit(list: List<PlanGoal>, change: (List<PlanGoal>) -> Unit) {
    val journal = LocalJournal.current; val asked = journal.selected; val words = LocalWords.current; var menu by remember { mutableStateOf(false) }
    fun free(id: String) = list.none { it.kind == GoalKind.HABIT && it.key == id }
    val lines = PlanHabit.all.filter { free(it.id) && (it.id !in PlanHabit.askedOnly || it.id in asked) }.map { h -> Line(words.tr(h.title)) { change(list + PlanGoal.habit(h)) } } +
        journal.custom.all.filter { it.id in asked && free(it.id) }.map { h -> Line(h.title) { change(list + PlanGoal(GoalKind.HABIT, h.id, days = 3)) } }
    Dashed("Add a habit", { if (menu) DropMenu({ menu = false }, lines) }) { menu = true }
}
