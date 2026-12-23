package com.wateen.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import com.wateen.app.MainActivity
import com.wateen.app.R
import com.wateen.app.WateenApp
import com.wateen.app.design.Icon
import com.wateen.app.design.Words
import com.wateen.app.design.arabicIndic
import com.wateen.app.settings.Profile
import com.wateen.shared.faith.FastingDay
import com.wateen.shared.health.Today
import com.wateen.shared.intake.CaffeineModel
import com.wateen.shared.intake.IntakeEntry
import com.wateen.shared.intake.doses
import com.wateen.shared.intake.on
import com.wateen.shared.intake.water
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

// The home-screen widgets (WateenWidget.swift, WateenBodyWidget.swift). They read the app's own sealed data, so no copy of it is
// kept for them. Each has a small and a wide form.

class FuelWidget : WateenWidget()
class BodyWidget : WateenWidget()

abstract class WateenWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = draw(context)
    private fun draw(context: Context) { val wait = goAsync(); Widgets.update(context.applicationContext as WateenApp) { wait?.finish() } }
}

object Widgets {
    private val work = Executors.newSingleThreadExecutor()
    /** Draws the widgets that are on the home screen. Nothing is read when there are none. */
    fun update(app: WateenApp, then: () -> Unit = {}) {
        work.execute {
            try {
                val manager = AppWidgetManager.getInstance(app) ?: return@execute
                val now = Moment.now(); val words = app.words
                for (kind in listOf(FuelWidget::class.java, BodyWidget::class.java)) {
                    val ids = manager.getAppWidgetIds(ComponentName(app, kind)); if (ids.isEmpty()) continue
                    val views: (Boolean) -> RemoteViews = if (kind == FuelWidget::class.java) { val all = app.food.entries.all; val p = app.profiles.read(); { wide -> fuel(app, words, all, p, app.choices.halfLife, now, wide) } }
                        else { val t = app.realStore.lastToday; { wide -> body(app, words, t, now, wide) } }
                    for (id in ids) manager.updateAppWidget(id,
                        if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(SizeF(110f, 110f) to views(false), SizeF(230f, 110f) to views(true)))
                        else views(manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 230))
                }
            } catch (e: Exception) { app.log.add("the widgets couldn't be drawn: ${e.javaClass.simpleName}") } finally { then() }
        }
    }

    private val food = intArrayOf(0xFFFFE8A1.toInt(), 0xFFFFCC57.toInt(), 0xFFE8A33B.toInt()); private val drink = intArrayOf(0xFFB5EDFF.toInt(), 0xFF4FC2F7.toInt())
    private val fasting = intArrayOf(0xFFA88CFF.toInt(), 0xFF7D7DFF.toInt(), 0xFF4A9CFF.toInt()); private val rested = intArrayOf(0xFF8CF2D4.toInt(), 0xFF3BD1C4.toInt(), 0xFF1A9EA8.toInt())
    private val ar = mapOf("kcal left" to "سعرة باقية", "kcal over" to "سعرة زيادة", "Iftar" to "الإفطار", "Suhoor ends" to "ينتهي السحور", "Water" to "الموية", "Protein" to "البروتين", "L" to "لتر", "g" to "غ",
        "Recovery" to "التعافي", "Sleep" to "النوم", "Strain" to "الإجهاد", "Resting HR" to "نبض الراحة", "Not scored" to "بدون تقييم", "No scores yet" to "ما فيه نتائج للحين", "Wear your band tonight." to "البس السوار الليلة.",
        "Open Wateen after you wake up." to "افتح وتين بعد ما تصحى.", "ms" to "مللي ث", "bpm" to "نبضة/د")

    private class Pen(val context: Context, val words: Words, layout: Int, page: String) {
        val v = RemoteViews(context.packageName, layout); val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        init {
            v.setInt(R.id.widget, "setLayoutDirection", if (words.arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
            v.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, layout, Intent(context, MainActivity::class.java).setAction(page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        fun t(s: String) = if (words.arabic) ar[s] ?: s else s
        fun d(s: String) = if (words.arabicDigits) arabicIndic(s) else s
        fun text(id: Int, s: String, color: Int? = null) { v.setTextViewText(id, d(s)); if (color != null) v.setTextColor(id, color) }
        fun pick(light: Long, dark: Long) = (if (night) dark else light).toInt()
        fun icon(id: Int, icon: Icon, vararg colors: Int) = v.setImageViewBitmap(id, bitmap(48, 48) { c -> val p = PathParser().parsePathString(icon.fill.ifEmpty { icon.line }).toPath().asAndroidPath(); c.scale(2f, 2f)
            c.drawPath(p, paint().apply { if (icon.fill.isEmpty()) { style = Paint.Style.STROKE; strokeWidth = 2.2f }; if (colors.size > 1) shader = LinearGradient(0f, 0f, 24f, 24f, colors, null, Shader.TileMode.CLAMP) else color = colors[0] }) })
        /** [share] of a full circle, from the top. */
        fun ring(share: Double, colors: IntArray, size: Int) = v.setImageViewBitmap(R.id.ring, (size * 3).let { px -> bitmap(px, px) { c ->
            val w = 27f; val box = RectF(w / 2, w / 2, px - w / 2, px - w / 2); val p = paint().apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND }
            p.color = track; c.drawOval(box, p)
            if (share > 0) { p.color = -1; p.shader = SweepGradient(px / 2f, px / 2f, colors, null).apply { setLocalMatrix(Matrix().apply { setRotate(-100f, px / 2f, px / 2f) }) }; c.drawArc(box, -90f, (share.coerceAtMost(1.0) * 360).toFloat(), false, p) }
        } })
        fun bar(id: Int, share: Double, colors: IntArray) = v.setImageViewBitmap(id, bitmap(480, 15) { c ->
            val p = paint().apply { color = track }; c.drawRoundRect(0f, 0f, 480f, 15f, 7.5f, 7.5f, p)
            val w = 480f * share.coerceIn(0.0, 1.0).toFloat(); if (words.arabic) c.scale(-1f, 1f, 240f, 0f)
            if (w > 0) { p.color = -1; p.shader = LinearGradient(0f, 0f, w, 0f, colors, null, Shader.TileMode.CLAMP); c.drawRoundRect(0f, 0f, w, 15f, 7.5f, 7.5f, p) }
        })
        private val track get() = if (night) 0x14FFFFFF else 0x14000000
        private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
        private fun bitmap(w: Int, h: Int, draw: (Canvas) -> Unit) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
        val waterText = pick(0xFF0A7AB0, 0xFF80D4F5); val coffeeText = pick(0xFF9E660D, 0xFFFFCC57)
    }
    private fun litres(ml: Double) = "%.2f".format(Locale.ROOT, ml / 1000).trimEnd('0').trimEnd('.')

    fun fuel(context: Context, w: Words, all: List<IntakeEntry>, p: Profile, halfLife: Double, now: Moment, wide: Boolean): RemoteViews = with(Pen(context, w, if (wide) R.layout.widget_fuel else R.layout.widget_small, "page/tab1")) {
        val today = all.on(now, Cal()); val meals = today.filter { it.kind == IntakeEntry.MEAL }; val kcal = meals.sumOf { it.amount }; val goal = maxOf(p.kcalGoal, 1.0); val over = kcal.roundedInt() > goal.roundedInt()
        val caffeine = CaffeineModel(halfLife).amount(now, all.doses).roundedInt(); val ml = today.water()
        ring(kcal / goal, food, if (wide) 96 else 84)
        text(R.id.big, (if (over) "\u200E+" else "") + abs(goal - kcal).roundedInt()); text(R.id.small, t(if (over) "kcal over" else "kcal left"))
        if (!wide) {
            icon(R.id.icon1, Icon.DROP_FILL, waterText); text(R.id.value1, "${litres(ml)} ${t("L")}", waterText); icon(R.id.icon2, Icon.CUP_FILL, coffeeText); text(R.id.value2, "$caffeine", coffeeText)
        } else {
            val protein = meals.sumOf { it.protein ?: 0.0 }
            text(R.id.name1, t("Water")); text(R.id.value1, "${litres(ml)} / ${litres(p.waterGoal)} ${t("L")}"); bar(R.id.bar1, ml / maxOf(p.waterGoal, 1.0), drink)
            text(R.id.name2, t("Protein")); text(R.id.value2, "${protein.roundedInt()} / ${p.proteinGoal.roundedInt()} ${t("g")}"); bar(R.id.bar2, protein / maxOf(p.proteinGoal, 1.0), food)
            icon(R.id.icon3, Icon.CUP_FILL, coffeeText); text(R.id.value3, if (w.arabic) "$caffeine ملغ كافيين نشط" else "$caffeine mg caffeine active")
            v.setViewVisibility(R.id.fast, if (p.fasting(now)) View.VISIBLE else View.GONE)
            if (p.fasting(now)) p.fast(now).let { f ->
                icon(R.id.fastIcon, Icon.MOON, *fasting); text(R.id.fastName, t(if (f.state == FastingDay.State.FASTING) "Iftar" else "Suhoor ends"))
                v.setChronometer(R.id.fastLeft, SystemClock.elapsedRealtime() + (f.nextChange.since(now) * 1000).toLong(), null, true)
            }
        }
        v
    }

    fun body(context: Context, w: Words, last: Today?, now: Moment, wide: Boolean): RemoteViews {
        // Yesterday's recovery shouldn't read as this morning's.
        val t = last?.takeIf { Cal().sameDay(it.at, now) && (it.recovery != null || it.night != null || it.strain != null) }
            ?: return with(Pen(context, w, R.layout.widget_empty, "page/")) { icon(R.id.mark, Icon.HEART, *rested); text(R.id.big, t("No scores yet")); text(R.id.small, t(if (last == null) "Wear your band tonight." else "Open Wateen after you wake up.")); v }
        return with(Pen(context, w, if (wide) R.layout.widget_body else R.layout.widget_small, "page/")) {
            val score = t.recovery?.score; val strain = t.strain?.let { "%.1f".format(Locale.ROOT, it.strain) }
            val asleep = t.night?.asleepMinutes?.roundedInt()?.let { m -> val h = m / 60; val r = m % 60; if (w.arabic) listOfNotNull("$h س".takeIf { h > 0 }, "$r د".takeIf { r > 0 || h == 0 }).joinToString(" ") else if (h == 0) "${r}m" else if (r == 0) "${h}h" else "${h}h ${"%02d".format(Locale.ROOT, r)}m" }
            val sleepText = pick(0xFFBD4D3D, 0xFFFFA894); val strainText = pick(0xFF146BC7, 0xFF78BDFF); val hrvText = pick(0xFF5C40CC, 0xFFBDA8FF); val hrText = pick(0xFFB85C0D, 0xFFFFB366)
            ring((score ?: 0) / 100.0, rested, if (wide) 96 else 84)
            v.setViewVisibility(R.id.big, if (score == null) View.GONE else View.VISIBLE); if (score != null) text(R.id.big, "$score%"); text(R.id.small, t(if (score == null) "Not scored" else "Recovery"))
            if (!wide) {
                for ((ids, value, look) in listOf(Triple(R.id.icon1 to R.id.value1, asleep, Icon.MOON to sleepText), Triple(R.id.icon2 to R.id.value2, strain, Icon.BOLT_FILL to strainText))) {
                    val on = if (value == null) View.GONE else View.VISIBLE; v.setViewVisibility(ids.first, on); v.setViewVisibility(ids.second, on)
                    if (value != null) { icon(ids.first, look.first, look.second); text(ids.second, value, look.second) }
                }
            } else {
                icon(R.id.icon1, Icon.MOON, sleepText); text(R.id.name1, t("Sleep")); text(R.id.value1, asleep ?: "–"); icon(R.id.icon2, Icon.BOLT_FILL, strainText); text(R.id.name2, t("Strain")); text(R.id.value2, strain ?: "–")
                icon(R.id.icon3, Icon.WAVEFORM, hrvText); text(R.id.name3, "HRV"); text(R.id.value3, t.night?.rmssd?.let { "${it.roundedInt()} ${t("ms")}" } ?: "–")
                icon(R.id.icon4, Icon.HEART, hrText); text(R.id.name4, t("Resting HR")); text(R.id.value4, t.night?.restingHR?.let { "${it.roundedInt()} ${t("bpm")}" } ?: "–")
            }
            v
        }
    }
}
