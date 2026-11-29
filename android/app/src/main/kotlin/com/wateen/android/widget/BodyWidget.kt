package com.wateen.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.wateen.android.MainActivity
import com.wateen.android.R
import com.wateen.android.WateenApp
import com.wateen.android.data.Prefs
import com.wateen.android.l10n.L10n
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

// MARK: - Home-screen widget: recovery, sleep and strain (WateenBodyWidget.swift)
//
// Small: the recovery ring with last night's sleep and today's strain.
// Medium adds HRV and resting heart rate. Reads the latest scores the app
// saves after each band sync; before the first scored night, or once the
// scores are a day old, it says so instead of showing stale numbers.

class BodyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { for (id in ids) draw(context, manager, id) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context, manager, id)

    /** The scores saved by MorningSummary ("insights.summary"). */
    data class Scores(val dateMs: Long, val recovery: Int?, val asleepMinutes: Double?, val strain: Double?,
                      val hrv: Double?, val restingHR: Double?, val notScored: Boolean) {
        companion object {
            fun load(): Scores? = runCatching {
                val o = org.json.JSONObject(Prefs.sp.getString("insights.summary", null) ?: return null)
                fun d(k: String) = if (o.has(k) && !o.isNull(k)) o.getDouble(k) else null
                Scores(o.getLong("date"), if (o.has("recovery")) o.getInt("recovery") else null, d("asleepMinutes"), d("strain"),
                    d("hrv"), d("restingHR"), o.optBoolean("notScored", false))
            }.getOrNull()
            val preview = Scores(System.currentTimeMillis(), 72, 433.0, 8.4, 54.0, 56.0, false)
        }
    }

    companion object {
        private val recovery = intArrayOf(Color.rgb(140, 242, 212), Color.rgb(59, 209, 196), Color.rgb(26, 158, 168))
        private val ar = mapOf(
            "Recovery" to "التعافي", "Sleep" to "النوم", "Strain" to "الإجهاد", "Resting HR" to "نبض الراحة",
            "Not scored" to "بدون تقييم", "No scores yet" to "ما فيه نتائج للحين", "Wear your band tonight." to "البس السوار الليلة.",
            "Open Wateen after you wake up." to "افتح وتين بعد ما تصحى.", "ms" to "مللي ث", "bpm" to "نبضة/د",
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
        /** "7h 13m" / "7 س 13 د", like the app. */
        private fun duration(minutes: Double): String {
            val total = max(0, minutes.roundToInt()); val h = total / 60; val m = total % 60
            if (L10n.isArabic) return d(if (h == 0) "$m د" else if (m == 0) "$h س" else "$h س $m د")
            return if (h == 0) "${m}m" else if (m == 0) "${h}h" else "${h}h ${"%02d".format(m)}m"
        }
        private fun one(v: Double) = d(String.format(Locale.US, "%.1f", v))

        private fun icon(ctx: Context, c: Canvas, res: Int, x: Float, baseline: Float, size: Float, tint: Int) {
            val dr = ContextCompat.getDrawable(ctx, res)?.mutate() ?: return
            dr.setTint(tint)
            val top = (baseline - size * 0.9f).toInt()
            dr.setBounds(x.toInt(), top, (x + size).toInt(), (top + size).toInt())
            dr.draw(c)
        }

        /** Redraws every placed widget (after a sync, a language change or demo mode). */
        fun redraw() {
            val ctx = WateenApp.ctx
            val m = AppWidgetManager.getInstance(ctx)
            for (id in m.getAppWidgetIds(ComponentName(ctx, BodyWidget::class.java))) draw(ctx, m, id)
        }

        fun draw(ctx: Context, manager: AppWidgetManager, id: Int) {
            val o = manager.getAppWidgetOptions(id)
            val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(110)
            val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(110)
            val density = ctx.resources.displayMetrics.density
            val bmp = render(ctx, (wDp * density).toInt(), (hDp * density).toInt(), density, wDp < 220, Scores.load())
            val views = RemoteViews(ctx.packageName, R.layout.widget_today)
            views.setImageViewBitmap(R.id.widget_image, bmp)
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_image, open)
            views.setContentDescription(R.id.widget_image, if (L10n.isArabic) "التعافي والنوم" else "Recovery & sleep")
            manager.updateAppWidget(id, views)
        }

        fun render(ctx: Context, w: Int, h: Int, dp: Float, small: Boolean, saved: Scores?, nowMs: Long = System.currentTimeMillis()): Bitmap {
            val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val bg = if (dark) Color.rgb(28, 28, 30) else Color.WHITE
            val primary = if (dark) Color.WHITE else Color.BLACK
            val secondary = if (dark) Color.argb(153, 235, 235, 245) else Color.argb(153, 60, 60, 67)
            val track = if (dark) Color.argb(20, 255, 255, 255) else Color.argb(20, 0, 0, 0)
            val sleepText = if (dark) Color.rgb(255, 168, 148) else Color.rgb(189, 77, 61)
            val strainText = if (dark) Color.rgb(120, 189, 255) else Color.rgb(20, 107, 199)
            val hrvText = if (dark) Color.rgb(189, 168, 255) else Color.rgb(92, 64, 204)
            val hrText = if (dark) Color.rgb(255, 179, 102) else Color.rgb(184, 92, 13)
            val rtl = L10n.isArabic

            val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = bg
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 22 * dp, 22 * dp, p)

            fun text(s: String, x: Float, y: Float, color: Int, size: Float, bold: Boolean, align: Paint.Align) {
                p.style = Paint.Style.FILL; p.shader = null; p.color = color; p.textSize = size * dp
                p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; p.textAlign = align
                c.drawText(s, x, y, p)
            }
            val pad = 16 * dp
            val zone = ZoneId.systemDefault()
            val s = saved?.takeIf { Instant.ofEpochMilli(it.dateMs).atZone(zone).toLocalDate() == Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate() }
            if (s == null || (s.recovery == null && s.asleepMinutes == null && s.strain == null)) {
                val x = if (rtl) w - pad else pad
                val align = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
                icon(ctx, c, R.drawable.ic_w_heart, if (rtl) x - 24 * dp else x, pad + 22 * dp, 24 * dp, recovery[1])
                text(t("No scores yet"), x, h - pad - 20 * dp, primary, 14f, true, align)
                text(t(if (saved != null) "Open Wateen after you wake up." else "Wear your band tonight."), x, h - pad - 2 * dp, secondary, 11f, false, align)
                return bmp
            }

            // The ring.
            val ring = if (small) 84 * dp else 96 * dp
            val stroke = 9 * dp
            val ringLeft = when { small -> (w - ring) / 2; rtl -> w - pad - ring; else -> pad }
            val ringTop = if (small) (h - ring) / 2 - 8 * dp else (h - ring) / 2
            val oval = RectF(ringLeft + stroke / 2, ringTop + stroke / 2, ringLeft + ring - stroke / 2, ringTop + ring - stroke / 2)
            p.style = Paint.Style.STROKE; p.strokeWidth = stroke; p.strokeCap = Paint.Cap.ROUND; p.color = track
            c.drawOval(oval, p)
            val frac = ((s.recovery ?: 0) / 100f).coerceIn(0f, 1f)
            if (frac > 0) {
                val sweep = SweepGradient(oval.centerX(), oval.centerY(), recovery + recovery[0], null)
                val m = android.graphics.Matrix(); m.setRotate(-90f, oval.centerX(), oval.centerY()); sweep.setLocalMatrix(m)
                p.shader = sweep
                c.drawArc(oval, -90f, if (rtl) -360f * frac else 360f * frac, false, p)
                p.shader = null
            }
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            if (s.recovery != null) {
                text(d("${s.recovery}") + "%", oval.centerX(), oval.centerY() + 3 * dp, primary, 20f, true, Paint.Align.CENTER)
                text(t("Recovery"), oval.centerX(), oval.centerY() + 17 * dp, secondary, 11f, false, Paint.Align.CENTER)
            } else {
                text(t("Not scored"), oval.centerX(), oval.centerY() + 4 * dp, secondary, 11f, true, Paint.Align.CENTER)
            }

            if (small) {
                p.textSize = 11 * dp; p.typeface = Typeface.DEFAULT_BOLD
                val items = listOfNotNull(
                    s.asleepMinutes?.let { Triple(R.drawable.ic_w_moon, duration(it), sleepText) },
                    s.strain?.let { Triple(R.drawable.ic_w_bolt, one(it), strainText) },
                )
                val iconSize = 12 * dp; val inner = 3 * dp; val between = 8 * dp
                val widths = items.map { iconSize + inner + p.measureText(it.second) }
                val total = widths.sum() + between * (items.size - 1).coerceAtLeast(0)
                val y = h - 14 * dp
                // Reading order: in Arabic the first item sits on the right.
                var x = if (rtl) (w + total) / 2 else (w - total) / 2
                items.forEachIndexed { i, (res, str, color) ->
                    val iw = widths[i]
                    val left = if (rtl) x - iw else x
                    p.textAlign = Paint.Align.LEFT; p.color = color
                    if (rtl) { c.drawText(str, left, y, p); icon(ctx, c, res, left + p.measureText(str) + inner, y, iconSize, color) }
                    else { icon(ctx, c, res, left, y, iconSize, color); p.color = color; c.drawText(str, left + iconSize + inner, y, p) }
                    x = if (rtl) x - iw - between else x + iw + between
                }
                return bmp
            }

            // Medium: four lines beside the ring.
            val gap = 14 * dp
            val left = if (rtl) pad else ringLeft + ring + gap
            val right = if (rtl) ringLeft - gap else w - pad
            val start = if (rtl) right else left
            val end = if (rtl) left else right
            val startAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val endAlign = if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
            val lines = listOf(
                Triple(R.drawable.ic_w_moon, "Sleep", s.asleepMinutes?.let { duration(it) }) to sleepText,
                Triple(R.drawable.ic_w_bolt, "Strain", s.strain?.let { one(it) }) to strainText,
                Triple(R.drawable.ic_w_wave, "HRV", s.hrv?.let { d("${it.roundToInt()} ") + t("ms") }) to hrvText,
                Triple(R.drawable.ic_w_heart, "Resting HR", s.restingHR?.let { d("${it.roundToInt()} ") + t("bpm") }) to hrText,
            )
            val step = 24 * dp
            var y = h / 2f - step * 1.5f + 5 * dp
            for ((l, tint) in lines) {
                val (res, title, value) = l
                val iconSize = 13 * dp
                icon(ctx, c, res, if (rtl) start - iconSize else start, y, iconSize, tint)
                text(t(title), start + (if (rtl) -1 else 1) * (iconSize + 6 * dp), y, secondary, 12f, true, startAlign)
                text(value ?: "–", end, y, primary, 12f, true, endAlign)
                y += step
            }
            return bmp
        }
    }
}
