package com.wateen.android.data

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import com.wateen.android.WateenApp
import com.wateen.android.widget.TodayWidget
import com.wateen.core.intake.CaffeineDose
import com.wateen.core.intake.CaffeineModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the home-screen widget shows (TodaySnapshot in WateenCore). */
@Serializable
data class TodaySnapshot(
    val day: Long, val kcal: Double, val kcalGoal: Double, val protein: Double, val proteinGoal: Double,
    val waterML: Double, val waterGoalML: Double, val caffeine: List<Dose>, val caffeineHalfLife: Double,
    val ramadan: Boolean, val suhoorEndMinutes: Int, val iftarMinutes: Int,
) {
    @Serializable data class Dose(val mg: Double, val at: Long)
    val doses: List<CaffeineDose> get() = caffeine.map { CaffeineDose(it.mg, it.at) }

    companion object {
        private const val KEY = "widget.snapshot"
        fun load(): TodaySnapshot? = Prefs.sp.getString(KEY, null)?.let { runCatching { Json.decodeFromString(serializer(), it) }.getOrNull() }
        fun save(s: TodaySnapshot) { Prefs.sp.edit().putString(KEY, Json.encodeToString(serializer(), s)).apply() }
        val preview = TodaySnapshot(System.currentTimeMillis(), 1240.0, 2300.0, 72.0, 140.0, 1250.0, 2500.0,
            listOf(Dose(95.0, System.currentTimeMillis() - 7_200_000)), 5.0, false, 290, 1065)
    }
}

/** Writes today's totals for the home-screen widget and asks it to redraw (WidgetSync.swift). */
object WidgetSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun update(nowMs: Long = System.currentTimeMillis()) {
        scope.launch {
            runCatching {
                val start = com.wateen.android.l10n.Fmt.startOfDay(nowMs)
                val since = minOf(start, nowMs - CaffeineModel(S.caffeineHalfLife).lookbackMs)
                val entries = Intake.db.intake().allNow().filter { it.date >= since }
                val today = entries.filter { it.date >= start }
                val meals = today.filter { it.kind == IntakeKind.MEAL }
                TodaySnapshot.save(TodaySnapshot(
                    day = nowMs,
                    kcal = meals.sumOf { it.amount }, kcalGoal = S.kcalGoal,
                    protein = meals.sumOf { it.protein ?: 0.0 }, proteinGoal = S.proteinGoal,
                    waterML = today.filter { it.kind == IntakeKind.WATER }.sumOf { it.amount }, waterGoalML = S.waterGoal,
                    caffeine = entries.filter { it.kind == IntakeKind.CAFFEINE }.map { TodaySnapshot.Dose(it.amount, it.date) },
                    caffeineHalfLife = S.caffeineHalfLife,
                    ramadan = RamadanSchedule.isActive(nowMs), suhoorEndMinutes = RamadanSchedule.suhoorEnd, iftarMinutes = RamadanSchedule.iftar(nowMs),
                ))
                redraw()
            }
        }
    }

    fun redraw() {
        val ctx = WateenApp.ctx
        val m = AppWidgetManager.getInstance(ctx)
        val ids = m.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
        for (id in ids) TodayWidget.draw(ctx, m, id)
        runCatching { com.wateen.android.widget.BodyWidget.redraw() }
    }
}
