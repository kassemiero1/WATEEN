package com.wateen.app.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wateen.app.design.shortTime
import com.wateen.app.design.weekday
import com.wateen.shared.intake.CaffeineModel
import com.wateen.shared.intake.SleepPlan
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.delay

/** The time, moving on once a minute while Home is open. */
@Composable
fun everyMinute(): Moment {
    var now by remember { mutableStateOf(Moment.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); now = Moment.now() } }
    return now
}

/** SleepPlanner on the iPhone, with its starting settings (wake 7:00, 8 hours) until Android has those settings. */
fun tonight(now: Moment): Tonight = SleepPlan.of(now, 7 * 60, 8.0, CaffeineModel(), emptyList(), 50.0).let { Tonight(shortTime(it.bedtime), shortTime(it.wake)) }

/** This week, Sunday to Saturday. Nothing is logged until Android has a Journal. */
fun week(now: Moment, arabic: Boolean, cal: Cal = Cal()): List<JournalDay> {
    val today = cal.startOfDay(now)
    val sunday = cal.addingDays(today, 1 - cal.weekday(today))
    return (0..6).map { cal.addingDays(sunday, it) }.map { JournalDay(weekday(it, arabic, true), weekday(it, arabic, false), false, it == today) }
}
