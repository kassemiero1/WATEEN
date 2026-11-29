package com.wateen.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.wateen.android.MainActivity
import com.wateen.android.R
import com.wateen.android.data.TodaySnapshot
import com.wateen.android.data.WidgetSync
import com.wateen.android.l10n.L10n
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.ramadan.FastingDay
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

// MARK: - Home-screen widget: today's fuel at a glance (WateenWidget.swift)
//
// Small: calories ring with water and caffeine. Medium adds protein and, in
// Ramadan, the fasting countdown. Drawn as one picture so it looks the same
// on every launcher; redrawn when you log and every 30 minutes so the
// caffeine estimate keeps falling.

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (TodaySnapshot.load() == null) WidgetSync.update() else for (id in ids) draw(context, manager, id)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context, manager, id)

    companion object {
        private val nutrition = intArrayOf(Color.rgb(255, 232, 161), Color.rgb(255, 204, 87), Color.rgb(232, 163, 59))
        private val water = intArrayOf(Color.rgb(181, 237, 255), Color.rgb(79, 194, 247))
        private val ai = intArrayOf(Color.rgb(168, 140, 255), Color.rgb(125, 125, 255), Color.rgb(74, 156, 255))
        private val ar = mapOf(
            "kcal left" to "سعرة باقية", "kcal over" to "سعرة زيادة", "Iftar" to "الإفطار", "Suhoor ends" to "ينتهي السحور",
            "Water" to "الموية", "Protein" to "البروتين", "L" to "لتر", "g" to "غ",
        )
        private fun t(s: String) = if (L10n.isArabic) ar[s] ?: s else s
        private fun d(s: String): String {
            if (!L10n.arabicDigits) return s
            val out = StringBuilder()
            s.forEachIndexed { i, c ->
                when {
                    c in '0'..'9' -> out.append('٠' + (c - '0'))
                    c == '.' && i > 0 && i < s.length - 1 && s[i - 1].isDigit() && s[i + 1].isDigit() -> out.append('٫')
                    else -> out.append(c)
                }
            }
            return out.toString()
        }
        private fun litres(ml: Double): String = String.format(Locale.US, "%.2f", ml / 1000).trimEnd('0').trimEnd('.')
        private fun whole(v: Double) = v.roundToLong()

        /** A small tinted icon whose centre sits on the text's middle at [baseline]. */
        private fun icon(ctx: Context, c: Canvas, res: Int, x: Float, baseline: Float, size: Float, tint: Int) {
            val dr = ContextCompat.getDrawable(ctx, res)?.mutate() ?: return
            dr.setTint(tint)
            val top = (baseline - size * 0.9f).toInt()
            dr.setBounds(x.toInt(), top, (x + size).toInt(), (top + size).toInt())
            dr.draw(c)
        }

        fun draw(ctx: Context, manager: AppWidgetManager, id: Int) {
            val o = manager.getAppWidgetOptions(id)
            val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(110)
            val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(110)
            val density = ctx.resources.displayMetrics.density
            val bmp = render(ctx, (wDp * density).toInt(), (hDp * density).toInt(), density, wDp < 220, TodaySnapshot.load())
            val views = RemoteViews(ctx.packageName, R.layout.widget_today)
            views.setImageViewBitmap(R.id.widget_image, bmp)
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_image, open)
            views.setContentDescription(R.id.widget_image, if (L10n.isArabic) "أكلك وموية اليوم" else "Today's fuel")
            manager.updateAppWidget(id, views)
        }

        fun render(ctx: Context, w: Int, h: Int, dp: Float, small: Boolean, snap: TodaySnapshot?, nowMs: Long = System.currentTimeMillis()): Bitmap {
            val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val bg = if (dark) Color.rgb(28, 28, 30) else Color.WHITE
            val primary = if (dark) Color.WHITE else Color.BLACK
            val secondary = if (dark) Color.argb(153, 235, 235, 245) else Color.argb(153, 60, 60, 67)
            val track = if (dark) Color.argb(20, 255, 255, 255) else Color.argb(20, 0, 0, 0)
            val waterText = if (dark) Color.rgb(128, 212, 245) else Color.rgb(10, 122, 176)
            val caffeineText = if (dark) Color.rgb(255, 204, 87) else Color.rgb(158, 102, 13)
            val rtl = L10n.isArabic

            val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = bg
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 22 * dp, 22 * dp, p)

            val zone = ZoneId.systemDefault()
            val today = snap != null && Instant.ofEpochMilli(snap.day).atZone(zone).toLocalDate() == Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            val kcal = if (today) snap!!.kcal else 0.0
            val goal = max(snap?.kcalGoal ?: 2300.0, 1.0)
            val waterMl = if (today) snap!!.waterML else 0.0
            val waterGoal = max(snap?.waterGoalML ?: 2500.0, 1.0)
            val caffeine = snap?.let { CaffeineModel(it.caffeineHalfLife).amount(nowMs, it.doses.filter { d -> d.timeMs <= nowMs }) } ?: 0.0

            val pad = 16 * dp
            val ring = if (small) 84 * dp else 96 * dp
            val stroke = 9 * dp
            val ringLeft = when {
                small -> (w - ring) / 2
                rtl -> w - pad - ring
                else -> pad
            }
            val ringTop = if (small) (h - ring) / 2 - 8 * dp else (h - ring) / 2
            val oval = RectF(ringLeft + stroke / 2, ringTop + stroke / 2, ringLeft + ring - stroke / 2, ringTop + ring - stroke / 2)
            p.style = Paint.Style.STROKE; p.strokeWidth = stroke; p.strokeCap = Paint.Cap.ROUND
            p.color = track; p.shader = null
            c.drawOval(oval, p)
            val frac = min(1.0, kcal / goal).toFloat()
            if (frac > 0) {
                val sweep = SweepGradient(oval.centerX(), oval.centerY(), nutrition + nutrition[0], null)
                val m = android.graphics.Matrix(); m.setRotate(-90f, oval.centerX(), oval.centerY()); sweep.setLocalMatrix(m)
                p.shader = sweep
                if (rtl) c.drawArc(oval, -90f, -360f * frac, false, p) else c.drawArc(oval, -90f, 360f * frac, false, p)
                p.shader = null
            }
            p.style = Paint.Style.FILL
            val over = Math.round(kcal) > Math.round(goal)
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD); p.textAlign = Paint.Align.CENTER; p.color = primary; p.textSize = 20 * dp
            c.drawText(d((if (over) "+" else "") + whole(abs(goal - kcal))), oval.centerX(), oval.centerY() + 3 * dp, p)
            p.typeface = Typeface.DEFAULT; p.color = secondary; p.textSize = 11 * dp
            c.drawText(t(if (over) "kcal over" else "kcal left"), oval.centerX(), oval.centerY() + 17 * dp, p)

            if (small) {
                p.textSize = 11 * dp; p.typeface = Typeface.DEFAULT_BOLD; p.textAlign = Paint.Align.LEFT
                val a = d("${litres(waterMl)} ${t("L")}")
                val b = d("${whole(caffeine)}")
                val iconSize = 12 * dp; val inner = 3 * dp; val between = 8 * dp
                val wa = iconSize + inner + p.measureText(a); val wb = iconSize + inner + p.measureText(b)
                val y = h - 14 * dp
                // Leading item first in reading order: right-to-left puts water on the right.
                val x0 = (w - wa - between - wb) / 2
                val (xa, xb) = if (rtl) (x0 + wb + between) to x0 else x0 to (x0 + wa + between)
                fun item(x: Float, res: Int, s: String, color: Int) {
                    if (rtl) { p.color = color; c.drawText(s, x, y, p); icon(ctx, c, res, x + p.measureText(s) + inner, y, iconSize, color) }
                    else { icon(ctx, c, res, x, y, iconSize, color); p.color = color; c.drawText(s, x + iconSize + inner, y, p) }
                }
                item(xa, R.drawable.ic_w_drop, a, waterText)
                item(xb, R.drawable.ic_w_cup, b, caffeineText)
                return bmp
            }

            // Medium: rows beside the ring.
            val gap = 14 * dp
            val left = if (rtl) pad else ringLeft + ring + gap
            val right = if (rtl) ringLeft - gap else w - pad
            var y = (h - (if (snap?.ramadan == true) 104 else 84) * dp) / 2 + 10 * dp
            fun text(s: String, x: Float, yy: Float, color: Int, size: Float, bold: Boolean, align: Paint.Align) {
                p.color = color; p.textSize = size * dp; p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; p.textAlign = align; p.shader = null
                c.drawText(s, x, yy, p)
            }
            val start = if (rtl) right else left
            val end = if (rtl) left else right
            val startAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val endAlign = if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
            if (snap?.ramadan == true) {
                val f = FastingDay(nowMs, snap.suhoorEndMinutes, snap.iftarMinutes, zone)
                val mins = max(0L, (f.nextChangeMs - nowMs) / 60000)
                val rel = if (L10n.isArabic) d("بعد ${mins / 60} س ${mins % 60} د") else "in ${mins / 60} hr, ${mins % 60} min"
                icon(ctx, c, R.drawable.ic_w_moon, if (rtl) start - 13 * dp else start, y, 13 * dp, ai[1])
                text(t(if (f.state == FastingDay.State.FASTING) "Iftar" else "Suhoor ends") + " " + rel, start + (if (rtl) -16 else 16) * dp, y, primary, 12f, true, startAlign)
                y += 20 * dp
            }
            fun row(title: String, value: String, v: Double, colors: IntArray) {
                text(title, start, y, secondary, 11f, true, startAlign)
                text(d(value), end, y, primary, 11f, true, endAlign)
                val by = y + 6 * dp
                val r = RectF(min(left, right), by, max(left, right), by + 5 * dp)
                p.shader = null; p.color = track; c.drawRoundRect(r, 3 * dp, 3 * dp, p)
                val fw = (r.width() * min(1.0, max(0.0, v))).toFloat()
                if (fw > 0) {
                    val fr = if (rtl) RectF(r.right - fw, r.top, r.right, r.bottom) else RectF(r.left, r.top, r.left + fw, r.bottom)
                    p.shader = LinearGradient(if (rtl) fr.right else fr.left, 0f, if (rtl) fr.left else fr.right, 0f, colors, null, Shader.TileMode.CLAMP)
                    c.drawRoundRect(fr, 3 * dp, 3 * dp, p); p.shader = null
                }
                y += 30 * dp
            }
            row(t("Water"), "${litres(waterMl)} / ${litres(waterGoal)} ${t("L")}", waterMl / waterGoal, water)
            val protein = if (today) snap!!.protein else 0.0
            val pGoal = snap?.proteinGoal ?: 140.0
            row(t("Protein"), "${whole(protein)} / ${whole(pGoal)} ${t("g")}", protein / max(pGoal, 1.0), nutrition)
            icon(ctx, c, R.drawable.ic_w_cup, if (rtl) start - 12 * dp else start, y - 4 * dp, 12 * dp, caffeineText)
            text(d(if (L10n.isArabic) "${whole(caffeine)} ملغ كافيين نشط" else "${whole(caffeine)} mg caffeine active"), start + (if (rtl) -16 else 16) * dp, y - 4 * dp, secondary, 11f, false, startAlign)
            return bmp
        }
    }
}
